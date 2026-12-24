package me.akshitbansal.edgepad.link.xfer

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.Log
import me.akshitbansal.edgepad.link.Laptop
import me.akshitbansal.edgepad.link.LinkHooks
import me.akshitbansal.edgepad.link.ManagedLink
import me.akshitbansal.edgepad.link.PhoneFeatures
import me.akshitbansal.edgepad.link.Target
import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.blob.BlobSender
import me.akshitbansal.edgepad.link.net.LinkKeys
import me.akshitbansal.edgepad.protocol.DeviceOs
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import java.io.IOException
import java.net.InetAddress
import java.util.IdentityHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/**
 * The file transfers of every connected link, process-wide so a transfer outlives the activity that began it. One
 * [Link] a connected laptop: the receiving half is built on the first XFER frame, on the link's reading thread, and
 * the sending half does its work on the thread of whoever calls [Link.sendAll], or on the one [Link.enqueue] starts.
 * Frames from the second socket take the same road as the control link's. Nothing here runs while no transfer
 * does: no timer, no thread of its own. Main thread only for [attach] and [link].
 */
object Transfers {
    private val links = IdentityHashMap<ManagedLink, Link>()
    private val main = Handler(Looper.getMainLooper())

    // By the address the laptop is reached at, so a link lost and made again goes on filling the same folder.
    private val folderPlaces = HashMap<String, FolderPlaces>()

    /** The one batch running, in either direction, for the card. */
    val progress = XferProgress(post = { work -> main.post(work) })

    // A receiving batch: the laptop never says how many files come, so it ends a while after the last one.
    private val receiveLock = Any()
    private var receiveOpen = false
    private var receiveName: String? = null
    private var receiveArmedAt = 0L

    // The link whose files the card and the notification show, until its batch ends. Under receiveLock.
    private val receiveOwner = ReceiveOwner()

    // What a TEXT 50 promised before the receiving batch opened, which it then counts to. Under receiveLock.
    private var receiveExpected: Pair<Any, FolderAnnouncement>? = null

    // Under receiveLock, so a receive never opens over a send that has just begun.
    private var sendBatches = 0

    // The last send batch and the laptop it went to, for Try again. Kept after the link is let go: its failed files
    // go out again on that laptop's next link.
    @Volatile private var lastBatch: XferBatcher<SendItem>? = null

    @Volatile private var lastIdentity = ""
    private val endReceive = Runnable { closeReceive(null, XferFailure.TIMED_OUT) }

    /** Brings the links in line with the laptops: a link that is gone is let go, a new connected one is taken. */
    fun attach(
        context: Context,
        laptops: List<Laptop>,
    ) {
        val app = context.applicationContext
        val live = laptops.filter { it.connected && it.link != null }
        val iterator = links.entries.iterator()
        while (iterator.hasNext()) {
            val held = iterator.next()
            if (live.none { it.link === held.key }) {
                held.value.end()
                held.key.xfer = null
                iterator.remove()
            }
        }
        for (laptop in live) {
            val managed = laptop.link ?: continue
            if (links.containsKey(managed)) continue
            val state = laptop.state
            val made =
                Link(
                    app,
                    managed,
                    laptop.kind,
                    laptop.target as? Target.Network,
                    notice(app),
                    laptopBigFiles = { bigFilesWith(state.features) },
                    laptopFolders = { PhoneFeatures.on(Feature.FOLDERS, state.features) },
                    places = folderPlaces.getOrPut(laptop.address) { FolderPlaces() },
                    identity = provenIdentity(laptop),
                    laptopWindows = { state.os == DeviceOs.WINDOWS },
                )
            managed.xfer = made::take
            links[managed] = made
        }
        // A card with failures on it may gain or lose Try again as its laptop comes and goes.
        if (lastBatch != null) progress.republish()
    }

    /** Whether `bigfiles` is in force with a laptop that named [laptopFeatures]: only when both ends name it. */
    internal fun bigFilesWith(laptopFeatures: Set<Feature>): Boolean =
        PhoneFeatures.on(Feature.BIG_FILES, laptopFeatures)

    /** The transfers of [laptop]'s current link, or null when it has none. */
    fun link(laptop: Laptop): Link? = laptop.link?.let { links[it] }

    /** The Cancel of the notification: stops whatever is moving, in either direction. */
    fun cancel() {
        for (link in links.values.toList()) link.cancel()
    }

    /** Whether either end holds the transfer on the card now. */
    val isPaused: Boolean get() = progress.snapshot.paused

    /**
     * Holds whatever is moving, in either direction, after the chunk in flight; the receiving side keeps its part.
     * Asked between the files of a batch it holds the next one. True when a link took it. Main thread, like [cancel].
     */
    fun pause(): Boolean = links.values.toList().fold(false) { taken, link -> link.pause() || taken }

    /** Lets go of this end's hold on whatever is held. True when a link had one to let go. Main thread. */
    fun resume(): Boolean = links.values.toList().fold(false) { taken, link -> link.resume() || taken }

    /** Whether [retryLast] has a laptop to send to and something it can send there. Main thread. */
    fun canRetry(): Boolean = retryTarget() != null

    /**
     * Try again: the failed files of the last send batch, on the same laptop's link now. False when it is not
     * connected or nothing can go.
     */
    fun retryLast(): Boolean {
        val (link, items) = retryTarget() ?: return false
        link.enqueue(items)
        return true
    }

    // The laptops place folders per session, so a folder's files on a new link go behind a new TEXT 50.
    private fun retryTarget(): Pair<Link, List<SendItem>>? {
        val batch = lastBatch ?: return null
        val last = links.values.firstOrNull { it.batch === batch }
        val now = retryLink(last, lastIdentity, links.values, { it.identity }, { it.connected }) ?: return null
        val failed = batch.failed
        val items =
            if (now === last) {
                failed
            } else {
                announceAgain(failed, now.foldersOn, { it.announce }) { item, notice -> item.copy(announce = notice) }
            }
        return if (items.isEmpty()) null else now to items
    }

    /** The file name a picked document goes by, or null when its provider gives none. Does I/O: not the main thread. */
    fun displayName(
        context: Context,
        uri: Uri,
    ): String? = query(context, uri)?.first

    private fun query(
        context: Context,
        uri: Uri,
    ): Pair<String, Long>? {
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            val name = cursor.getString(0) ?: uri.lastPathSegment ?: return null
            return if (cursor.isNull(1)) null else name to cursor.getLong(1)
        }
        return null
    }

    private fun notice(app: Context): XferNotification {
        val cancel =
            PendingIntent.getBroadcast(
                app,
                0,
                Intent(app, XferCancelReceiver::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val pause =
            PendingIntent.getBroadcast(
                app,
                1,
                Intent(app, XferCancelReceiver::class.java).setAction(XferCancelReceiver.PAUSE),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        return XferNotification(app, cancel, pause)
    }

    // A send batch took the card: a receive running alongside stops feeding it.
    private fun sendBegan(link: Link) {
        lastBatch = link.batch
        lastIdentity = link.identity
        synchronized(receiveLock) {
            sendBatches++
            receiveOpen = false
            receiveName = null
            receiveExpected = null
            receiveOwner.release()
            main.removeCallbacks(endReceive)
        }
    }

    private fun sendEnded() {
        synchronized(receiveLock) { sendBatches-- }
    }

    private fun otherReceives(link: Any): Boolean = synchronized(receiveLock) { receiveOwner.heldByAnother(link) }

    private fun besideCount(): Int = synchronized(receiveLock) { receiveOwner.countBeside() }

    // A chunk of [name] arrived on [link]; false when another link's receive is shown. Re-arms the stall check at most once a second, so a chunk costs no post. While a
    // send runs, or its failures and Try again are on the card, the receive is the notification's alone.
    private fun receiving(
        link: Any,
        name: String,
        held: Long,
        size: Long,
    ): Boolean {
        synchronized(receiveLock) {
            if (!receiveOwner.claim(link)) return false
            if (!receiveOpen) {
                if (!receiveMayOpen(sendBatches, progress)) return true
                receiveOpen = true
                progress.beginBatch(sending = false, total = 0)
                receiveExpected
                    ?.takeIf { it.first === link }
                    ?.second
                    ?.let { progress.expect(it.files, it.bytes, it.name) }
                receiveExpected = null
            }
            val now = SystemClock.uptimeMillis()
            if (name != receiveName) {
                receiveName = name
                progress.startFile(name, size)
                arm(now, XferLimits.IDLE_MS + RECEIVE_END_MS)
            } else if (now - receiveArmedAt >= REARM_MS) {
                arm(now, XferLimits.IDLE_MS + RECEIVE_END_MS)
            }
        }
        progress.bytes(held)
        return true
    }

    // A folder is coming: the card counts to its totals, in the receiving batch open or in the one its files open.
    private fun expectReceive(
        link: Any,
        folder: FolderAnnouncement,
    ) {
        synchronized(receiveLock) {
            if (receiveOwner.heldByAnother(link)) return
            if (receiveOpen) {
                progress.expect(folder.files, folder.bytes, folder.name)
            } else if (receiveMayOpen(sendBatches, progress)) {
                receiveExpected = link to folder
            }
        }
    }

    private fun received(
        link: Any,
        name: String,
        top: String,
    ) {
        // An empty file has no chunk, so it starts here, or it would count the file before it twice.
        if (synchronized(receiveLock) { name != receiveName }) receiving(link, name, 0, 0)
        synchronized(receiveLock) {
            if (receiveOwner.heldByAnother(link)) return
            // With no card there is no batch to hold on to.
            if (!receiveOpen) {
                receiveOwner.release()
                return
            }
            receiveName = null
            progress.savedIn(top)
            progress.fileDone(name, null)
            val at = progress.snapshot
            // Files a folder still promises may take longer than the usual gap to start.
            val more = at.total > at.done + at.failed.size
            arm(SystemClock.uptimeMillis(), if (more) XferLimits.IDLE_MS + RECEIVE_END_MS else RECEIVE_END_MS)
        }
    }

    // The file is all here. The laptop is silent while it is saved, so the stall check stops; the save's end arms it.
    private fun receiveSaving(link: Any) {
        synchronized(receiveLock) {
            if (receiveOpen && !receiveOwner.heldByAnother(link)) main.removeCallbacks(endReceive)
        }
    }

    // The receiver's file started or stopped being held, called in order under the receiver's lock. Held, the stall
    // check stops (the receiver's own cap is the only timer); let go, it starts over. Only a receive on the card shows it.
    private fun receiveHeld(
        link: Any,
        held: Boolean,
    ) {
        synchronized(receiveLock) {
            if (!receiveOpen || receiveOwner.heldByAnother(link)) return
            if (held) {
                main.removeCallbacks(endReceive)
            } else {
                arm(SystemClock.uptimeMillis(), XferLimits.IDLE_MS + RECEIVE_END_MS)
            }
            progress.setPaused(held)
        }
    }

    // Under receiveLock.
    private fun arm(
        now: Long,
        delayMs: Long,
    ) {
        receiveArmedAt = now
        main.removeCallbacks(endReceive)
        main.postDelayed(endReceive, delayMs)
    }

    // Ends [link]'s receiving batch, or with null whoever's it is; a file still arriving is marked [failure].
    private fun closeReceive(
        link: Any?,
        failure: XferFailure,
    ) {
        synchronized(receiveLock) {
            if (link != null && receiveOwner.heldByAnother(link)) return
            receiveOwner.release()
            if (!receiveOpen) return
            receiveName?.let { progress.fileDone(it, failure) }
            receiveOpen = false
            receiveName = null
            main.removeCallbacks(endReceive)
            progress.endBatch()
        }
    }

    /**
     * One link's two directions. [laptopBigFiles] and [laptopFolders] say whether `bigfiles` and `folders` are in force
     * with the laptop.
     */
    class Link internal constructor(
        private val app: Context,
        private val link: ManagedLink,
        private val transport: Transport,
        private val network: Target.Network?,
        private val notice: XferNotification,
        private val laptopBigFiles: () -> Boolean,
        private val laptopFolders: () -> Boolean,
        private val places: FolderPlaces,
        // What the link proved about the laptop; see [provenIdentity]. Never anything the laptop says about itself.
        internal val identity: String,
        private val laptopWindows: () -> Boolean,
    ) {
        // The direct link is not in this version: nothing here joins the laptop's group, so no route is built and every file
        // goes the router's way.
        private val direct: DirectRoute? = null

        // Not under a batch that began while this waited, or while an older one was finishing.
        private val releaseDirect = Runnable { releaseIfIdle() }

        // Whether the second socket now set goes over the direct link.
        @Volatile private var bulkDirect = false

        // Whether the file going out moved onto the direct link part way. The sending thread's.
        private var movedDirect = false

        // A direct link that vanished leaves a write blocked for minutes: closing the socket ends it.
        private val watchDirect =
            object : Runnable {
                override fun run() {
                    val socket = bulkSocket?.takeIf { bulkDirect && it.isOpen } ?: return
                    if (socket.stalled(STALL_MS)) socket.close() else idle.postDelayed(this, WATCH_MS)
                }
            }

        @Volatile private var bulk: ((Frame) -> Unit)? = null

        // Pushes out what the second socket has gathered; nothing while there is no second socket.
        @Volatile private var flushBulk: () -> Unit = {}

        @Volatile private var bulkSocket: BulkSocket? = null

        // Where the open second socket goes: the router address or the direct link's.
        @Volatile private var bulkHost: InetAddress? = null

        // Whether the second socket is up and carrying the chunks, which lifts the fixed pace.
        @Volatile private var bulkOpen: () -> Boolean = { false }

        @Volatile private var writeBulk: (ByteArray, Int) -> Unit = { _, _ -> }

        private val bluetooth = transport == Transport.BLUETOOTH

        // `bigfiles` lifts the cap on a network link only; on Bluetooth the plain scheme and 2 GiB stay.
        private val bigFiles = { !bluetooth && laptopBigFiles() }

        // The receiver's idle check: one delayed post while a file is arriving, none otherwise.
        private val idle = Handler(Looper.getMainLooper())

        private var nextId = 0

        private val batcher =
            XferBatcher<SendItem>(
                progress = progress,
                sharing = LinkHooks.sharing,
                // A file of a folder goes by its wire name, `Top/sub/file`; any other by its own name alone.
                describe = { item ->
                    query(app, item.uri)?.let { (name, size) ->
                        (item.wireName ?: name.substringAfterLast('/')) to size
                    }
                },
                label = { item -> labelOf(item.uri) },
                folderOf = { item -> item.announce?.let { FolderAnnouncement.parse(it.text)?.name } },
                sendOne = ::sendOne,
                began = {
                    idle.removeCallbacks(releaseDirect)
                    sendBegan(this)
                },
                finished = ::finished,
                cap = { XferLimits.capFor(bigFiles(), bluetooth) },
            )

        // Lock order: bulkLock only orders opening and closing the second socket, and BulkSocket's own lock only orders
        // writes to it; neither is ever taken under the other, and under bulkLock the receiver may be asked whether a file
        // is arriving, never the other way round. The sending thread holds bulkLock while it connects, so
        // the reading thread only tries it and the main thread never takes it: they close the socket without it.
        private val bulkLock = ReentrantLock()

        // When the laptop last said something of a file it is sending.
        @Volatile private var laptopSaidAt = 0L

        // The laptop sends files on this socket, so the phone does not close it: the laptop does, after 30 s of
        // silence.
        @Volatile private var laptopSends = false

        // Set when opening for a file arriving was slow to fail, so a batch of files does not pay that each time.
        private var noBulkUntil = 0L

        private val route =
            ReceiveRoute(
                control = link::send,
                second = { bulk?.takeIf { bulkOpen() } },
                open = ::openForReceive,
                finished = { idle.postDelayed(::closeMeasured, LAB_CLOSE_MS) },
            )

        private val sender =
            XferSender(
                write = { frame -> (bulk ?: link::send)(frame) },
                transport = transport,
                lastInputMs = link::lastInputMs,
                ended = { !link.connected },
                backlog = link::queued,
                pausedChanged = { held ->
                    if (batcher.owns) progress.setPaused(held)
                    notice.held(held)
                },
                flush = { flushBulk() },
                onBulkSocket = { bulkOpen() },
                writeBulk = { frames, length -> writeBulk(frames, length) },
                bigFiles = bigFiles,
                onDirect = { bulkDirect },
                leaveDirect = ::leaveDirect,
                // Not while the laptop sends on the socket there now: it would lose what is in flight.
                directReady = { !bulkDirect && direct?.host != null && !laptopSending() },
                moveDirect = ::moveDirect,
            )

        private fun releaseIfIdle() {
            batcher.ifIdle {
                if (laptopOnDirect()) {
                    idle.postDelayed(releaseDirect, DIRECT_IDLE_MS)
                } else {
                    // Closed, not cleared: the next transfer finds it shut and opens one on the router.
                    if (bulkDirect) bulkSocket?.close()
                    direct?.close()
                }
            }
        }

        // False when it stays on the direct link: a slow one is not left while the laptop sends on it.
        private fun leaveDirect(slow: Boolean): Boolean {
            if (slow && laptopOnDirect()) return false
            val why = if (slow) "slower than 3 MB/s" else "its socket broke"
            Log.i(TAG_DIRECT, "Direct link: fell back to the router, $why")
            if (slow) direct?.ban() else direct?.fail()
            bulkLock.withLock {
                closeBulk(bulkSocket)
                if (!batcher.cancelled()) openBulk(via = null)
            }
            return true
        }

        // The laptop holds all of the file sent so far: its socket goes to the direct link, or back to the router's.
        private fun moveDirect() {
            val via = direct?.host?.let { InetAddress.getByName(it) } ?: return
            bulkLock.withLock<Unit> { if (!batcher.cancelled() && !laptopSending()) openBulk(via) }
            if (!bulkDirect) return
            movedDirect = true
            Log.i(TAG_DIRECT, "Direct link: the file moved onto it")
        }

        // Built on the first XFER frame: its start purges old parts, which is file work the main thread must not do.
        // The top folder of the file saved last, for "Open folder"; set just before `arrived`, on the same thread.
        @Volatile private var lastTop = ""

        private val receiverOnce =
            lazy {
                XferReceiver(
                    store = AndroidXferStore(app, identity),
                    reply = route::reply,
                    savedIn = { top -> lastTop = top },
                    savingStarted = { receiveSaving(this) },
                    arrived = { name ->
                        if (!otherReceives(this)) {
                            notice.finish(name, true, lastTop)
                            received(this, name, lastTop)
                        } else {
                            // Another laptop's receive keeps the card: this one is counted beside it.
                            notice.gotBeside(besideCount())
                        }
                    },
                    progress = { name, held, size ->
                        if (receiving(this, name, held, size)) {
                            // The batch only when the card is this receive's: a send running keeps its own.
                            val batch = progress.snapshot.takeIf { !it.sending && it.name == name }
                            notice.progress(name, held, size, false, batch = batch)
                        }
                    },
                    failed = { name, code ->
                        // Another laptop's receive keeps the card and the notification: this is said beside them.
                        if (otherReceives(this)) {
                            notice.missed(1)
                        } else {
                            notice.finish(name, false)
                            closeReceive(this, failureOf(code) ?: XferFailure.NOT_SENT)
                        }
                    },
                    after = { delayMs, work ->
                        val task = Runnable(work)
                        idle.postDelayed(task, delayMs)
                        val stop: () -> Unit = { idle.removeCallbacks(task) }
                        stop
                    },
                    pausedChanged = { held ->
                        receiveHeld(this, held)
                        if (!otherReceives(this)) notice.held(held)
                    },
                    sendingId = { sender.sendingId },
                    bigFiles = bigFiles,
                    bluetooth = bluetooth,
                    folders = laptopFolders,
                    places = places,
                    folderAnnounced = { expectReceive(this, it) },
                )
            }
        private val receiver by receiverOnce

        internal val connected: Boolean get() = link.connected

        /** Whether `folders` is in force with the laptop, so a folder may be sent. */
        val foldersOn: Boolean get() = laptopFolders()

        /** Takes an XFER frame on the link's reading thread: the laptop's answer to a file sent, else a file arriving. */
        internal fun take(frame: Frame) {
            if (frame is Frame.Text && frame.kind == TextKind.DIRECT_OFFER.id) {
                direct?.offered(frame.text)
                return
            }
            route.beforeBegin(frame)
            deliver(frame)
        }

        // A frame from either socket.
        private fun deliver(frame: Frame) {
            if (frame is Frame.Text && frame.text == SpeedLab.DONE) {
                SpeedLab.done.countDown()
                return
            }
            if (frame is Frame.XferBegin) laptopSends = true
            if (frame is Frame.XferBegin || frame is Frame.XferChunk || frame is Frame.XferEnd) {
                laptopSaidAt = SystemClock.uptimeMillis()
            }
            routeXfer(frame, sender) { receiver }
        }

        // Whether a file is coming from the laptop now, or one was within the gap between two files of its batch. A
        // switch or a release the phone makes on its own waits for this to end.
        private fun laptopSending(): Boolean =
            laptopSends &&
                (
                    (receiverOnce.isInitialized() && receiver.busy) ||
                        SystemClock.uptimeMillis() - laptopSaidAt < RECEIVE_END_MS
                )

        private fun laptopOnDirect(): Boolean = bulkDirect && bulkSocket?.isOpen == true && laptopSending()

        // The speed lab: a measured file's socket is let go, so the next file opens one with its own variant.
        private fun closeMeasured() {
            if (!batcher.busy && !receiver.busy) closeBulk(bulkSocket)
        }

        // A BEGIN on the control link means the laptop holds no second socket of this phone's, so one still open here
        // is dead unless a send is using it. On the link's reading thread, before the receiver answers.
        private fun openForReceive() {
            if (batcher.busy) return
            // Never waited for: the sending thread may be opening one, and this is the thread that reads the link.
            if (!bulkLock.tryLock()) return
            try {
                SpeedLab.forget()
                closeBulk(bulkSocket)
                val began = SystemClock.uptimeMillis()
                if (began < noBulkUntil) return
                SpeedLab.Trace.out = { Log.i(SpeedLab.TAG, it) }
                SpeedLab.beginReceive()
                // The router's socket only: a file arriving never starts a direct link.
                val opened = openBulk(via = null, timeoutMs = OPEN_FOR_RECEIVE_MS)
                // No socket, nothing to time: the file comes on the control link.
                if (opened == null) SpeedLab.forget()
                if (opened == null && SystemClock.uptimeMillis() - began >= OPEN_SLOW_MS) {
                    noBulkUntil = SystemClock.uptimeMillis() + OPEN_RETRY_MS
                }
            } finally {
                bulkLock.unlock()
            }
        }

        // Chunks or an END may have been lost with the socket.
        private fun socketEnded() {
            if (receiverOnce.isInitialized()) receiver.report()
        }

        // The link is gone. A file arriving keeps its part, held or not (the next BEGIN of it resumes, and an old part is
        // purged after XferLimits.PARTIAL_KEPT_MS), so a Wi-Fi blip does not throw away what already came.
        internal fun end() {
            // A send on this link finds out by itself and says the link was lost; only a write stuck in its socket
            // needs waking.
            bulkSocket?.close()
            idle.removeCallbacks(releaseDirect)
            direct?.close()
            // A file already being saved finishes on its own and is reported as arrived: no failure for it.
            // Between files too, the card is let go at once, so this laptop's next link can take it.
            if (receiverOnce.isInitialized() && (!receiver.busy || receiver.close())) {
                closeReceive(this, XferFailure.LINK_LOST)
            }
        }

        /** Holds the file moving, or the next of a batch. True when there is a transfer on this link to hold. */
        internal fun pause(): Boolean {
            if (batcher.busy) {
                sender.pause()
                return true
            }
            // Only what the card shows: a hold on another laptop's file would have no Resume to end it.
            return receiverOnce.isInitialized() && !otherReceives(this) && receiver.pause()
        }

        /** Lets go of this end's hold. True when one was let go. */
        internal fun resume(): Boolean {
            val sent = batcher.busy && sender.resume()
            val received = receiverOnce.isInitialized() && receiver.resume()
            return sent || received
        }

        internal fun cancel() {
            if (batcher.busy) {
                batcher.cancel()
                // A write stuck in a silent socket would not see the flag; the word goes on the control link.
                bulkSocket?.close()
            }
            if (receiverOnce.isInitialized() && receiver.busy && receiver.cancel()) {
                closeReceive(this, XferFailure.CANCELLED)
            }
        }

        /**
         * Sends [uris] one after another and blocks until the last is answered, so never on the main thread. The
         * second socket carries the chunks when the laptop is on the network and lets it; otherwise, or when it
         * breaks, they go on the control link. Every file BUSY when a batch is already going out.
         */
        fun sendAll(uris: List<Uri>): XferBatchResult {
            SpeedLab.enqueuedAt = SystemClock.uptimeMillis()
            SpeedLab.Trace.out = { Log.i(SpeedLab.TAG, it) }
            SpeedLab.Trace.start()
            return batcher.run(uris.map { SendItem(it) })
                ?: XferBatchResult(0, uris.map { XferFailed(labelOf(it), XferFailure.BUSY) })
        }

        private val folderNames = FolderNames()

        /** The name a folder called [name] goes out under, apart from the others of the batch going out. */
        fun folderName(name: String): String = folderNames.take(name, sending = batcher.busy)

        /** Sends [items] on a worker of its own, or adds them to the batch already going out. Returns at once. */
        fun enqueue(items: List<SendItem>) {
            SpeedLab.enqueuedAt = SystemClock.uptimeMillis()
            SpeedLab.Trace.out = { Log.i(SpeedLab.TAG, it) }
            SpeedLab.Trace.start()
            batcher.enqueue(items) { work -> thread(name = "edgepad-send-files", block = work) }
        }

        /** The files of the last batch of this link that did not arrive. */
        internal val batch: XferBatcher<SendItem> get() = batcher

        private fun labelOf(uri: Uri) = uri.lastPathSegment ?: uri.toString()

        private fun sendOne(
            item: SendItem,
            name: String,
            size: Long,
        ): XferCode {
            val via = directHost(size)
            movedDirect = false
            val started = System.nanoTime()
            val code = sendVia(item, name, size, via)
            if (via != null || movedDirect) {
                // Over the whole file, its hashing and saving included: what the user waits for.
                val tenths = size * 10_000 / (System.nanoTime() - started).coerceAtLeast(1)
                Log.i(TAG_DIRECT, "Direct link: file ended $code at ${tenths / 10}.${tenths % 10} MB/s")
            }
            // A direct link that died under the file: the laptop kept what came, so the router path goes on from there.
            val stalled = code == XferCode.TIMED_OUT || code == XferCode.BUSY
            if ((via == null && !movedDirect) || !stalled || batcher.cancelled()) return code
            // A group the laptop is sending on is not torn down, whatever became of this file.
            if (!laptopOnDirect()) direct?.fail()
            return sendVia(item, name, size, null)
        }

        // The laptop's address on a direct link ready for this file, or null for the router path. A batch over
        // [DirectRoute.ASK_BYTES] asks, and nothing waits: a link that becomes ready takes the file over part way.
        private fun directHost(size: Long): InetAddress? {
            val route = direct ?: return null
            val batch = maxOf(size, if (batcher.owns) progress.snapshot.batchBytes else 0L)
            if (batch > DirectRoute.ASK_BYTES && laptopWindows()) route.ask()
            // A validated dotted quad, so this looks nothing up.
            return route.host?.let { InetAddress.getByName(it) }
        }

        private fun sendVia(
            item: SendItem,
            name: String,
            size: Long,
            via: InetAddress?,
        ): XferCode {
            val uri = item.uri
            SpeedLab.Trace.lap("route")
            // One second socket for a whole batch: its connect and handshake are paid once, not for every file.
            // A link that became ready since takes over here, between files, unless the laptop is sending on the old one.
            // The speed lab opens a socket of its own for each file, so each variant starts from a new one.
            val lab =
                if (network != null && !bluetooth && via == null && !laptopSending()) SpeedLab.begin() else null
            val since = SystemClock.uptimeMillis() - SpeedLab.enqueuedAt
            val socket =
                bulkLock.withLock {
                    val kept =
                        bulkSocket?.takeIf {
                            lab == null &&
                                keepsSocket(it.isOpen, it.isFresh, via == null || bulkHost == via, laptopSending())
                        }
                    kept ?: SpeedLab.timed({ t, ns -> t.open += ns }) { openBulk(via) }
                }
            if (lab != null) socket?.tune(lab)
            SpeedLab.Trace.lap("tune")
            var code: XferCode? = null
            try {
                // TEXT 50 goes down the stream the file does (the transfer socket when there is one), so one
                // stream orders it ahead of the BEGIN.
                item.announce?.takeUnless { it.sent }?.let {
                    (bulk ?: link::send)(TextKind.XFER_FOLDER.frame(it.text))
                    it.sent = true
                }
                if (lab != null) bulk?.invoke(TextKind.XFER_FOLDER.frame("${SpeedLab.MARK}${lab.variant}:$size"))
                SpeedLab.Trace.lap("announce")
                val today = lab == null || lab.variant == SpeedLab.Variant.A
                val result =
                    when {
                        socket == null -> sendOn(uri, name, size)
                        today -> socket.background { sendOn(uri, name, size) }
                        lab?.variant == SpeedLab.Variant.F -> normal { raw(socket, size, lab) }
                        else -> normal { sendOn(uri, name, size) }
                    }
                code = result
                SpeedLab.Trace.lap("cleanup")
                return result
            } finally {
                if (lab != null) {
                    val sent = if (socket == null) 0L else size
                    Log.i(SpeedLab.TAG, "${lab.line(code, sent)} sinceShare=$since control=${socket == null}")
                    SpeedLab.end()
                }
                // A file that did not arrive may have left bytes queued on the socket: the next one gets a new one.
                if ((code != XferCode.SAVED || lab != null) && !laptopSends) {
                    closeBulk(socket)
                    // The router socket that took over from the direct link under this file.
                    if (batcher.owns) closeBulk(bulkSocket)
                }
                SpeedLab.Trace.lap("close")
            }
        }

        // At normal priority on the sending thread, which gets its own back after.
        private fun <T> normal(block: () -> T): T {
            val now = Thread.currentThread()
            val before = now.priority
            now.priority = Thread.NORM_PRIORITY
            try {
                return block()
            } finally {
                now.priority = before
            }
        }

        // The speed lab's F: the same socket and encryption, bytes from memory, which the laptop reads and drops. The
        // busy rule is the one a file has. No file arrives.
        private fun raw(
            socket: BulkSocket,
            size: Long,
            lab: SpeedLab.Times,
        ): XferCode {
            val bytes = ByteArray(RAW_BYTES)
            var at = 0L
            while (at < size) {
                if (batcher.cancelled() || !link.connected || !socket.isOpen) return XferCode.CANCELLED
                val busy = System.nanoTime() / NANOS_PER_MS - link.lastInputMs < BlobSender.INPUT_QUIET_MS
                val count = minOf(if (busy) RAW_BUSY_BYTES.toLong() else RAW_BYTES.toLong(), size - at).toInt()
                lab.batches++
                socket.writeRaw(bytes, count)
                at += count
                if (batcher.owns) progress.bytes(at)
                if (lab.pingDue()) link.send(Frame.Ping(System.nanoTime()))
                if (busy) {
                    lab.busy++
                    lab.busyBy += SpeedLab.lastInput
                    SpeedLab.timed({ t, ns -> t.pause += ns }) { Thread.sleep(BlobSender.TICK_MS.toLong()) }
                }
            }
            SpeedLab.Trace.lap("rawData")
            lab.endAt = System.nanoTime()
            val read = SpeedLab.done.await(XferLimits.ANSWER_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            SpeedLab.Trace.lap("rawAnswer")
            return if (read) XferCode.SAVED else XferCode.TIMED_OUT
        }

        private fun closeBulk(socket: BulkSocket?): Unit =
            bulkLock.withLock {
                // Not a newer batch's socket: this thread may be a late one.
                if (bulkSocket === socket) forgetBulk()
                socket?.close()
            }

        // Under bulkLock.
        private fun forgetBulk() {
            bulk = null
            flushBulk = {}
            bulkOpen = { false }
            writeBulk = { _, _ -> }
            bulkDirect = false
            bulkSocket = null
            laptopSends = false
        }

        private fun sendOn(
            uri: Uri,
            name: String,
            size: Long,
        ): XferCode {
            nextId = nextId % MAX_ID + 1
            // Not the id of the file arriving the other way: a status names only an id.
            if (receiverOnce.isInitialized() && receiver.arrivingId == nextId) nextId = nextId % MAX_ID + 1
            val report: (Long) -> Unit = { sent ->
                if (batcher.owns) {
                    progress.bytes(sent)
                    val at = progress.snapshot
                    notice.progress(name, sent, size, true, at.index, at.total, at)
                }
            }
            val lab = SpeedLab.mine()
            val off = if (lab != null && lab.variant >= SpeedLab.Variant.E) SpeedLab.Progress(report) else null
            try {
                return sender.send(
                    open = { app.contentResolver.openInputStream(uri) ?: throw IOException("No stream for $uri") },
                    name = name,
                    size = size,
                    id = nextId,
                    cancelled = batcher::cancelled,
                    progress = { sent ->
                        if (lab?.pingDue() == true) link.send(Frame.Ping(System.nanoTime()))
                        if (off != null) off.post(sent) else report(sent)
                    },
                )
            } finally {
                off?.stop()
            }
        }

        private fun finished(result: XferBatchResult) {
            val took = SystemClock.uptimeMillis() - SpeedLab.enqueuedAt
            Log.i(SpeedLab.TAG, "batch files=${result.total} sent=${result.sent} ms=$took")
            sendEnded()
            if (!batcher.busy && !laptopSends) closeBulk(bulkSocket)
            idle.postDelayed(releaseDirect, DIRECT_IDLE_MS)
            sender.clearPending()
            // A batch that lost the card leaves the newer notification alone, but still tells its failures.
            if (!batcher.owns) {
                SpeedLab.Trace.end()
                if (result.failed.isNotEmpty()) notice.missed(result.failed.size)
                return
            }
            if (result.total <= 1) {
                notice.finish(result.failed.firstOrNull()?.name ?: progress.snapshot.name, result.allSent)
            } else {
                notice.finishBatch(result.sent, result.failed.size)
            }
            SpeedLab.Trace.lap("notify")
            idle.post {
                SpeedLab.Trace.lap("mainThread")
                SpeedLab.Trace.end()
            }
        }

        // The second socket, when this link is a network one and the laptop accepts it; null means the control link.
        // Under bulkLock.
        private fun openBulk(
            via: InetAddress?,
            timeoutMs: Int? = null,
        ): BulkSocket? {
            closeBulk(bulkSocket)
            val target = network ?: return null
            // A link that ended must not attach to the session that followed it.
            if (!link.connected) return null
            if (via != null) {
                connectBulk(via, target, timeoutMs)?.let { return it }
                if (batcher.cancelled()) return null
                // The group's address can be there a moment before its route is.
                Thread.sleep(REOPEN_MS)
                if (batcher.cancelled()) return null
                connectBulk(via, target, timeoutMs)?.let { return it }
                if (batcher.cancelled()) return null
                Log.i(TAG_DIRECT, "Direct link: fell back to the router, no socket opened on it")
                direct?.fail()
            }
            return connectBulk(link.peer ?: return null, target, timeoutMs)
        }

        private fun connectBulk(
            host: InetAddress,
            target: Target.Network,
            timeoutMs: Int?,
        ): BulkSocket? {
            val keys = LinkKeys.open(app)
            SpeedLab.Trace.lap("linkKeys")
            val socket =
                BulkSocket(
                    host = host,
                    transport = transport,
                    laptopId = target.laptopId,
                    keys = { keys },
                    onFrame = ::deliver,
                    connectTimeoutMs = timeoutMs ?: BULK_CONNECT_MS,
                    ackTimeoutMs = timeoutMs ?: BULK_ACK_MS,
                    onClosed = ::socketEnded,
                )
            // Known before it connects, so a Stop or a lost link can close it at any point.
            bulkSocket = socket
            if (!socket.open()) {
                bulkSocket = null
                return null
            }
            bulkHost = host
            bulk = socket.writer(link::send)
            flushBulk = socket::flush
            writeBulk = socket::writeRaw
            bulkOpen = { socket.isOpen }
            bulkDirect = host != link.peer
            if (bulkDirect) {
                Log.i(TAG_DIRECT, "Direct link: socket opened on it")
                idle.removeCallbacks(watchDirect)
                idle.postDelayed(watchDirect, WATCH_MS)
            }
            return socket
        }
    }

    private const val MAX_ID = 255
    private const val LAB_CLOSE_MS = 2_000L
    private const val RAW_BYTES = 256 * 1024
    private const val RAW_BUSY_BYTES = 16 * 1024
    private const val NANOS_PER_MS = 1_000_000L
    private const val RECEIVE_END_MS = 5_000L
    private const val REARM_MS = 1_000L

    // How long the direct link is kept after a batch, for the next one.
    private const val DIRECT_IDLE_MS = 10_000L
    private const val REOPEN_MS = 300L
    private const val TAG_DIRECT = "Transfers"
    private const val STALL_MS = 8_000L
    private const val WATCH_MS = 1_000L
    private const val BULK_CONNECT_MS = 3_000
    private const val BULK_ACK_MS = 10_000

    // Shorter for a file arriving: the control link is not read while the socket opens.
    private const val OPEN_FOR_RECEIVE_MS = 2_000
    private const val OPEN_SLOW_MS = 1_000L
    private const val OPEN_RETRY_MS = 60_000L
}

/**
 * Whether the next file of a batch goes on the second socket already there: an open one the laptop is sending on is
 * never replaced; else it must have been written to lately and lead where the file should go.
 */
internal fun keepsSocket(
    open: Boolean,
    fresh: Boolean,
    sameHost: Boolean,
    laptopSending: Boolean,
): Boolean = open && (laptopSending || (fresh && sameHost))

/** How a batch ended: [sent] files arrived, [failed] did not, in order. */
data class XferBatchResult(
    val sent: Int,
    val failed: List<XferFailed>,
) {
    val total: Int get() = sent + failed.size
    val allSent: Boolean get() = failed.isEmpty()
}

/** Which link's files are shown as arriving: the first to claim it, until released. Not thread-safe. */
internal class ReceiveOwner {
    private var owner: Any? = null
    private var beside = 0

    /** True when [link] owns it, having taken it if nobody had. */
    fun claim(link: Any): Boolean {
        if (owner == null) owner = link
        return owner === link
    }

    fun heldByAnother(link: Any): Boolean = owner != null && owner !== link

    /** Another file saved beside the owner's batch: how many so far, counted until it is released. */
    fun countBeside(): Int = ++beside

    fun release() {
        owner = null
        beside = 0
    }
}

/**
 * Whether a chunk arriving may open a receiving batch on the card: not while [sendsRunning] sends go out, and not over
 * a finished send whose failures and Try again are still shown, until it is dismissed or a new send begins.
 */
internal fun receiveMayOpen(
    sendsRunning: Int,
    card: XferProgress,
): Boolean = sendsRunning == 0 && !card.holdsFailedSend()

/**
 * The queue of one link's outgoing files: one batch at a time, files one after another, more appended while it runs.
 * A fault of one file moves on to the next; a cancel or a lost link stops the batch and the rest are NOT_SENT. Pure
 * over [T] (a Uri in the app), so a JVM test runs it.
 *
 * @param describe The name and size of an item, or null when it cannot be read. Does I/O.
 * @param label The name an unreadable item is listed under.
 * @param sendOne Sends one item and blocks for the laptop's answer. May throw when the item cannot be read.
 * @param began Called once a batch has begun, under the queue's lock.
 * @param finished Called once a batch has ended, on the thread that ran it.
 * @param cap The most one file may be now; a bigger one is TOO_BIG and never begun.
 */
internal class XferBatcher<T>(
    private val progress: XferProgress,
    private val sharing: AtomicInteger,
    private val describe: (T) -> Pair<String, Long>?,
    private val label: (T) -> String,
    private val sendOne: (T, String, Long) -> XferCode,
    private val began: () -> Unit = {},
    private val finished: (XferBatchResult) -> Unit = {},
    private val cap: () -> Long = { XferLimits.MAX_BYTES },
    private val folderOf: (T) -> String? = { null },
) {
    // What describe said, kept so each item is read once: the sizes are summed before the first file goes. Only the
    // batch's own thread touches it.
    private val read = IdentityHashMap<Any, Pair<String, Long>?>()
    private val lock = Any()
    private val pending = ArrayDeque<T>()

    // Joined the batch and not yet sized, so no item is looked at twice.
    private val unsized = ArrayDeque<T>()
    private var running = false
    private var lastFailed: List<T> = emptyList()

    // Set by a cancel, cleared only when the next batch begins: a file starting never clears it.
    @Volatile private var stop = false

    /** Whether a cancel stopped the batch running. Read by the sender between chunks. */
    fun cancelled(): Boolean = stop

    val busy: Boolean get() = synchronized(lock) { running }

    /** Runs [block] only when no batch is running, and lets none begin until it has returned. */
    fun ifIdle(block: () -> Unit) {
        synchronized(lock) { if (!running) block() }
    }

    // The card's batch number when this queue's batch began.
    @Volatile private var mine = 0

    /** Whether the card still shows this queue's batch, not one begun since. */
    val owns: Boolean get() = progress.batch == mine

    /** The items of the last batch that did not arrive. */
    val failed: List<T> get() = synchronized(lock) { lastFailed }

    fun cancel() {
        stop = true
        if (owns) progress.requestCancel()
    }

    /** Runs a batch of [items] on the calling thread to its end; null when one is already running. */
    fun run(items: List<T>): XferBatchResult? {
        synchronized(lock) {
            if (running) return null
            begin(items)
        }
        return drain()
    }

    /** Appends [items] to the batch running, or begins one and hands its loop to [start]. */
    fun enqueue(
        items: List<T>,
        start: (() -> Unit) -> Unit,
    ) {
        if (items.isEmpty()) return
        synchronized(lock) {
            if (running) {
                pending.addAll(items)
                unsized.addAll(items)
                if (owns) progress.addToBatch(items.size, commonFolder(items))
                return
            }
            begin(items)
        }
        sharing.incrementAndGet()
        start {
            try {
                drain()
            } finally {
                sharing.decrementAndGet()
            }
        }
    }

    // Under the lock.
    private fun begin(items: List<T>) {
        running = true
        stop = false
        lastFailed = emptyList()
        pending.clear()
        pending.addAll(items)
        unsized.clear()
        unsized.addAll(items)
        progress.beginBatch(sending = true, total = items.size, folder = commonFolder(items))
        mine = progress.batch
        began()
    }

    private fun commonFolder(items: List<T>): String = items.map(folderOf).distinct().singleOrNull() ?: ""

    // Reads the size of every item that joined since the last call, for one bar over the whole batch.
    private fun sizeUp() {
        val fresh = synchronized(lock) { unsized.toList().also { unsized.clear() } }
        var bytes = 0L
        for (item in fresh) {
            if (stop) break
            if (read.containsKey(item as Any)) continue
            val info = described(item)
            read[item as Any] = info
            bytes += info?.second ?: 0
        }
        if (bytes > 0 && owns) progress.addBytes(bytes)
    }

    private fun drain(): XferBatchResult {
        var sent = 0
        val failures = mutableListOf<XferFailed>()
        val failedItems = mutableListOf<T>()
        var stopped = false
        read.clear()
        SpeedLab.Trace.lap("thread")
        var files = 0
        try {
            while (true) {
                val item = next(failedItems) ?: break
                // Each file after the first has a line of its own; the last one ends on the main thread.
                if (files++ > 0) {
                    SpeedLab.Trace.end()
                    SpeedLab.Trace.start()
                }
                if (stop) stopped = true
                if (!stopped) sizeUp()
                SpeedLab.Trace.lap("query")
                val failure: XferFailure?
                val name: String
                if (stopped) {
                    name = label(item)
                    failure = XferFailure.NOT_SENT
                } else {
                    val info = if (read.containsKey(item as Any)) read[item as Any] else described(item)
                    name = info?.first ?: label(item)
                    if (owns) progress.startFile(name, info?.second ?: 0)
                    SpeedLab.Trace.lap("startFile")
                    failure =
                        when {
                            info == null -> XferFailure.UNREADABLE
                            info.second > cap() -> XferFailure.TOO_BIG
                            else -> sent(item, name, info.second)
                        }
                }
                if (owns) progress.fileDone(name, failure)
                SpeedLab.Trace.lap("cardDone")
                if (failure == null) {
                    sent++
                } else {
                    failures += XferFailed(name, failure)
                    failedItems += item
                    if (!continuesAfter(failure)) stopped = true
                }
            }
        } finally {
            // Still running only after a throw: what is left is not sent, and the queue is free again.
            synchronized(lock) {
                if (running) {
                    failedItems += pending
                    pending.clear()
                    running = false
                    lastFailed = failedItems.toList()
                    if (owns) progress.endBatch()
                }
            }
            finished(XferBatchResult(sent, failures.toList()))
        }
        return XferBatchResult(sent, failures)
    }

    // The next item, or null with the batch closed in the same step, so an append never lands after the end.
    private fun next(failedItems: List<T>): T? =
        synchronized(lock) {
            pending.removeFirstOrNull() ?: run {
                running = false
                lastFailed = failedItems.toList()
                if (owns) progress.endBatch()
                null
            }
        }

    // A revoked grant or a dead provider throws, as any runtime exception across binder: the item cannot be read.
    private fun described(item: T): Pair<String, Long>? =
        try {
            describe(item)
        } catch (e: IOException) {
            null
        } catch (e: RuntimeException) {
            null
        }

    private fun sent(
        item: T,
        name: String,
        size: Long,
    ): XferFailure? =
        try {
            failureOf(sendOne(item, name, size))
        } catch (e: IOException) {
            XferFailure.UNREADABLE
        } catch (e: RuntimeException) {
            XferFailure.UNREADABLE
        }
}

/**
 * [failed] as a new link of the same laptop can take them: loose files as they are, and the files of each folder
 * behind one new announcement of what is left of it, or not at all without [folders].
 */
internal fun <T> announceAgain(
    failed: List<T>,
    folders: Boolean,
    noticeOf: (T) -> FolderNotice?,
    with: (T, FolderNotice) -> T,
): List<T> {
    val kept = if (folders) failed else failed.filter { noticeOf(it) == null }
    val left = kept.groupingBy(noticeOf).eachCount()
    val again = IdentityHashMap<FolderNotice, FolderNotice>()
    return kept.map { item ->
        val old = noticeOf(item) ?: return@map item
        val notice =
            again.getOrPut(old) {
                val told = FolderAnnouncement.parse(old.text)
                // The bytes left are not known without reading every size again; 0 counts the files instead.
                val counted = told?.let { FolderAnnouncement(left.getValue(old), 0, it.name) }
                FolderNotice(counted?.format() ?: old.text)
            }
        with(item, notice)
    }
}

/**
 * Who a link's handshake proved the laptop to be: the pinned id whose pairing key it holds on a network link, the
 * bonded device's address on Bluetooth. The id a laptop sends in TEXT DEVICE is its own claim, so it is never used to
 * pick where files go or whose part they resume. One laptop over Wi-Fi and over Bluetooth is therefore two.
 */
internal fun provenIdentity(laptop: Laptop): String = laptop.address

/**
 * The link Try again sends on: [last], the one that ran the batch, while it is connected, else the only connected one
 * of [lastIdentity], else none.
 */
internal fun <L> retryLink(
    last: L?,
    lastIdentity: String,
    links: Collection<L>,
    identity: (L) -> String,
    connected: (L) -> Boolean,
): L? =
    if (last != null && connected(last)) {
        last
    } else {
        links.filter { connected(it) && identity(it) == lastIdentity }.singleOrNull()
    }

/**
 * Where an XFER frame goes: a status that answers the file being sent to [sender], anything else to the receiver, which
 * is built only now. The control link and the bulk socket both come through here.
 */
internal fun routeXfer(
    frame: Frame,
    sender: XferSender,
    receiver: () -> XferReceiver,
) {
    if (frame is Frame.XferStatus && sender.take(frame)) return
    receiver().take(frame)
}

/**
 * The Stop and Pause or Resume actions of the transfer notification. Not exported: only this app's own PendingIntents
 * reach it.
 */
class XferCancelReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != PAUSE) {
            Transfers.cancel()
        } else if (Transfers.isPaused) {
            Transfers.resume()
        } else {
            Transfers.pause()
        }
    }

    companion object {
        /** The action of the Pause or Resume button; an intent with none is Stop. */
        const val PAUSE = "me.akshitbansal.edgepad.XFER_PAUSE"
    }
}
