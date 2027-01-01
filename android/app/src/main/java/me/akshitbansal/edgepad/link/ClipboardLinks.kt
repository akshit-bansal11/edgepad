package me.akshitbansal.edgepad.link

import android.content.Context
import me.akshitbansal.edgepad.link.blob.BlobSender
import me.akshitbansal.edgepad.link.blob.ClipboardSurface
import me.akshitbansal.edgepad.link.blob.ClipboardSync
import me.akshitbansal.edgepad.protocol.BlobKind
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import kotlin.concurrent.thread

/**
 * The shared clipboard across every laptop: one [ClipboardSync] a link, and SET CLIPBOARD so that only the selected
 * laptop shares. The phone sets 1 there and 0 on every other laptop that offers it, which makes "selected only" the
 * rule in both directions: a copy here reaches that laptop alone, and a copy made on a laptop that is not being driven
 * never replaces what is on this phone.
 *
 * Only a laptop that named [Feature.CLIPBOARD] has a share; for any other nothing is sent and its blobs are dropped
 * by the link. A new selection pushes nothing: [settle] is called as sharing moves, and the next copy is the first
 * thing the laptop gets. A link that only dropped is not a move: back on the same laptop, a copy made meanwhile goes.
 *
 * Main thread only, except [ClipboardSync]'s own entry points, which the links call on their reading threads.
 *
 * @param surface This phone's clipboard.
 * @param allowed The owner's own toggle, read every time.
 * @param settle Called just before sharing turns on for a laptop, so what is on the clipboard now is not sent to it.
 * @param routes Where a link's blobs are shared with the other features that take them, so this takes the clipboard's.
 * @param onNoLinks Called when a refresh leaves no link at all, so what was kept for those links can go.
 * @param afterWrite Runs work once a laptop has had time to write a clip, for tests.
 * @param syncFor Makes a link's [ClipboardSync], so a test can give it a clock and a scheduler of its own.
 */
class ClipboardLinks(
    private val surface: ClipboardSurface,
    private val allowed: () -> Boolean,
    private val settle: () -> Unit = {},
    private val routes: BlobRoutes = BlobRoutes(),
    private val onNoLinks: () -> Unit = {},
    private val afterWrite: (() -> Unit) -> Unit = { work ->
        thread(name = "edgepad-clipboard-off") {
            Thread.sleep(LAPTOP_WRITE_MS)
            work()
        }
    },
    private val syncFor: (ClipboardSurface, BlobSender, () -> Boolean, () -> Boolean) -> ClipboardSync =
        { surface, sender, allowed, ended -> ClipboardSync(surface, sender, allowed, ended) },
) {
    private class Share(
        val laptop: Laptop,
        val link: ManagedLink,
        val sync: ClipboardSync,
    ) {
        /** [Laptop.letGo] as sharing turned on. */
        var letGo = 0

        /** What this laptop was last told, so a refresh that changes nothing sends nothing; null before the first. */
        @Volatile var on: Boolean? = null
    }

    /** A share that was on when its link went, until the same laptop is back or something else ends it. */
    private class Dropped(
        val laptop: Laptop,
        val sync: ClipboardSync,
        val letGo: Int,
    )

    private val shares = ArrayList<Share>()
    private var dropped: Dropped? = null

    /**
     * Brings every link in line with who is [selected]: links that are gone are let go, every other laptop that
     * offers the clipboard is turned off, and then the selected one is turned on. The offs go first so that for no
     * moment is the old laptop still sharing when the new one is.
     */
    fun refresh(
        laptops: List<Laptop>,
        selected: Laptop?,
    ) {
        // A guest is a gamepad and nothing else: the laptop drops what it sends.
        val live = laptops.filter { it.connected && !it.state.guest && Feature.CLIPBOARD in it.state.features }
        val iterator = shares.iterator()
        while (iterator.hasNext()) {
            val share = iterator.next()
            if (live.none { it.link === share.link }) {
                if (share.on == true && !share.link.connected) {
                    // Not setShared(0), which forgets what was agreed. With the link gone it does nothing more.
                    dropped = Dropped(share.laptop, share.sync, share.letGo)
                } else {
                    share.sync.setShared(0)
                }
                routes.attach(share.link, BlobRoutes.Lane.CLIPBOARD, null)
                iterator.remove()
            }
        }
        if (shares.isEmpty()) onNoLinks()
        if (dropped?.let { over(it, selected) } == true) dropped = null
        val chosen = live.firstOrNull { it === selected && allowed() }
        for (laptop in live) {
            if (laptop !== chosen) shareOf(laptop)?.let(::turnOff)
        }
        chosen?.let(::shareOf)?.let(::turnOn)
    }

    // Sharing with it ended after all: switched off here or there, another laptop chosen, or the person let it go.
    private fun over(
        was: Dropped,
        selected: Laptop?,
    ): Boolean {
        val laptop = was.laptop
        val features = laptop.state.features
        val refused = laptop.state.guest || (features.isNotEmpty() && Feature.CLIPBOARD !in features)
        return !allowed() ||
            (selected != null && selected !== laptop) ||
            laptop.letGo != was.letGo ||
            (laptop.connected && refused)
    }

    /** The platform saw the clipboard change. Each share decides for itself whether it is sharing. */
    fun localChanged() {
        for (share in shares.toList()) share.sync.localChanged()
    }

    /** The sync that is sharing with [laptop] right now, or null when it is not the one being shared with. */
    fun activeSync(laptop: Laptop): ClipboardSync? =
        shares.firstOrNull { !laptop.state.guest && it.link === laptop.link && it.on == true }?.sync

    /**
     * The send behind the notification's Send copied, or null when [laptop] does not offer the clipboard, which is its
     * own switch being off. Taken on the main thread; the send itself blocks, so it is made off it.
     */
    fun tappedSender(laptop: Laptop): ((BlobKind, ByteArray) -> Boolean)? {
        if (laptop.state.guest) return null
        if (laptop.state.features.isNotEmpty() && Feature.CLIPBOARD !in laptop.state.features) return null
        val share = shares.firstOrNull { it.link === laptop.link } ?: return null
        if (share.on == true) return share.sync::sendNow
        return { kind, data -> sendWhileOff(share, kind, data) }
    }

    // A laptop takes a clip only while it is told to share, and drops one not yet written when told to stop, so the 0
    // waits. Anything the laptop sends meanwhile is refused here, as this share is off on the phone.
    private fun sendWhileOff(
        share: Share,
        kind: BlobKind,
        data: ByteArray,
    ): Boolean {
        share.link.send(ControlId.CLIPBOARD.set(1))
        try {
            return share.sync.sendOnce(kind, data)
        } finally {
            afterWrite {
                // Unless sharing was turned on for this laptop while waiting.
                if (share.on != true) share.link.send(ControlId.CLIPBOARD.set(0))
            }
        }
    }

    private fun shareOf(laptop: Laptop): Share? {
        val link = laptop.link ?: return null
        shares.firstOrNull { it.link === link }?.let { return it }
        val ended = { !link.connected }
        // The link's own lock, which a phone notification's blob takes too.
        val sender =
            BlobSender(link::send, laptop.kind, link::lastInputMs, ended, backlog = link::queued, lock = link.id)
        val sync = syncFor(surface, sender, allowed, ended)
        routes.attach(link, BlobRoutes.Lane.CLIPBOARD) { frame -> sync.take(frame) }
        return Share(laptop, link, sync).also { shares.add(it) }
    }

    private fun turnOn(share: Share) {
        if (share.on == true) return
        val resumed = dropped?.takeIf { it.laptop === share.laptop }
        if (resumed == null) settle()
        if (!share.sync.setShared(1)) return
        share.link.send(ControlId.CLIPBOARD.set(1))
        share.on = true
        share.letGo = share.laptop.letGo
        dropped = null
        if (resumed != null) {
            share.sync.resume(resumed.sync.agreed())
            // One read, as on focus; with Edgepad behind it reads nothing, and the focus read does it later.
            share.sync.localChanged()
        }
    }

    private fun turnOff(share: Share) {
        // Said once even when it was never on: a laptop that has not been told is only assumed to be off.
        if (share.on == false) return
        share.sync.setShared(0)
        share.link.send(ControlId.CLIPBOARD.set(0))
        share.on = false
    }
}

/** Long enough for a laptop to put a clip it just received on its clipboard. */
private const val LAPTOP_WRITE_MS = 2_000L

/** The clipboard's two halves, kept together because they outlive the activity together. */
class ClipboardShare(
    val bridge: ClipboardBridge,
    val links: ClipboardLinks,
    val history: ClipboardHistory,
)

/**
 * The real clipboard shared across the links. [context] must be the application's: this outlives the activity, like the
 * manager. [routes] is shared with the other features that take a link's blobs. [allowed] is the owner's own toggle,
 * and must not hold the activity either.
 */
fun clipboardShare(
    context: Context,
    routes: BlobRoutes,
    allowed: () -> Boolean,
): ClipboardShare {
    val bridge = ClipboardBridge(AndroidClipboard(context))
    val history = ClipboardHistory()
    val links = ClipboardLinks(RecordingSurface(bridge, history), allowed, bridge::settle, routes, history::clear)
    bridge.onChanged = links::localChanged
    return ClipboardShare(bridge, links, history)
}
