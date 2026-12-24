package me.akshitbansal.edgepad.link.xfer

import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * Takes one file at a time from the laptop: XFER_BEGIN, XFER_CHUNKs and XFER_END in, XFER_STATUS out. Chunks must
 * arrive contiguously; one that does not is answered with the bytes held, and the sender restarts there. The file
 * grows as `name.size.part` in the store, hashed as it arrives, and is published (never over a file, never opened)
 * only when the laptop's SHA-256 matches. A session that ends keeps the part, and a BEGIN for the same name and size
 * resumes it, re-hashing what is held; PAUSED goes first, so the sender's wait for READY cannot run out over a long
 * read, and RESUME and READY follow it. Frames come in on the link's reading thread; the publish, the one long copy,
 * runs on [runner]'s own thread so the link keeps being read. [cancel] may come from any thread.
 *
 * @param reply Takes one status for the laptop.
 * @param arrived Takes the name a file was published under.
 * @param progress Takes the bytes held after each chunk, for the notification to gate.
 * @param failed Takes the name and code of a file that was arriving and ended unsaved (CANCELLED by either end or by
 * the idle drop, BAD_HASH, REJECTED, WRITE_FAILED, SESSION_ENDED), so its notification can end.
 * @param runner Runs the publish; tests run it in place.
 * @param after Runs the work once after the delay and answers how to cancel it. One is pending per file arriving: it
 * drops a file that has been [XferLimits.IDLE_MS] without a chunk (the part stays, the laptop is told CANCELLED), so
 * a sender that gave up does not leave the receiver answering BUSY. While either end holds the file that same check
 * is the only one pending, set for [XferLimits.PAUSE_CAP_MS]: a held file is never idle-dropped, and a hold that runs
 * out ends CANCELLED with the part kept.
 * @param pausedChanged Told, in order and under the receiver's lock, when the file starts or stops being held.
 * @param sendingId The id of the file this end is sending, or -1. Both ends number their files from 1, and a status
 * names only an id, so a BEGIN with the id of a file going the other way is answered BUSY rather than mixed up.
 * @param bigFiles True while `bigfiles` is in force with the laptop: the digest is the [BlockDigest], the finished
 * blocks' digests are kept in a [PartSidecar] so a resume re-reads only the tail block, and [XferLimits.capFor] lifts
 * the cap on a network link, leaving free space as the only one.
 * @param bluetooth Whether Bluetooth carries the link, which keeps [XferLimits.MAX_BYTES].
 * @param folders True while `folders` is in force with the laptop: a `/` in a BEGIN name is then a file of a folder,
 * made safe by [WirePath] and saved under that folder, and TEXT 50 XFER_FOLDER is taken. Before that a name is cut to
 * its last segment, as always.
 * @param places Where the folder arriving goes, kept by the caller for the laptop and not for one link.
 * @param folderAnnounced Takes what a TEXT 50 promises, for the card; never for a folder it refuses.
 * @param savingStarted Told, under the receiver's lock, when the file is all here and its saving begins.
 * @param savedIn Takes, just before [arrived], the top folder the file was saved in; empty for the save folder itself.
 */
class XferReceiver(
    private val store: XferStore,
    private val reply: (Frame.XferStatus) -> Unit,
    private val arrived: (String) -> Unit = {},
    private val progress: (name: String, held: Long, size: Long) -> Unit = { _, _, _ -> },
    private val failed: (name: String, code: XferCode) -> Unit = { _, _ -> },
    private val runner: (() -> Unit) -> Unit = { work -> thread(name = "edgepad-xfer-save", block = work) },
    private val now: () -> Long = System::currentTimeMillis,
    private val after: (Long, () -> Unit) -> (() -> Unit) = { _, _ -> {} },
    private val pausedChanged: (Boolean) -> Unit = {},
    private val sendingId: () -> Int = { -1 },
    private val bigFiles: () -> Boolean = { false },
    private val bluetooth: Boolean = false,
    private val blockBytes: Int = BlockDigest.BLOCK_BYTES,
    private val folders: () -> Boolean = { false },
    private val places: FolderPlaces = FolderPlaces(),
    private val folderAnnounced: (FolderAnnouncement) -> Unit = {},
    private val savedIn: (topFolder: String) -> Unit = {},
    private val savingStarted: () -> Unit = {},
    private val peer: String = "",
    private val unconfirmed: UnconfirmedSaves? = null,
    private val tellStop: (id: Int) -> Unit = {},
) {
    private val lock = Any()
    private var active: Active? = null
    private var gone = false

    // Names this link in the unconfirmed saves without keeping it alive.
    private val token = Any()

    init {
        store.purge(now() - XferLimits.PARTIAL_KEPT_MS)
    }

    /** The id of the file arriving, or -1 when none is. */
    val arrivingId: Int get() = synchronized(lock) { active?.id ?: -1 }

    /** Whether a file is arriving. */
    val busy: Boolean get() = synchronized(lock) { active != null }

    /** Whether a file is arriving and either end holds it. */
    val held: Boolean get() = synchronized(lock) { (active?.heldSince ?: -1L) >= 0 }

    /**
     * Something came from the laptop on the link itself, of any kind: what a saved file's SAVED needed to be confirmed
     * ([UnconfirmedSaves]).
     */
    fun heard() {
        unconfirmed?.heard(token, now())
    }

    /** Takes any XFER frame. False when it is not for the file arriving, or is not this side's to take. */
    fun take(frame: Frame): Boolean =
        when (frame) {
            is Frame.XferBegin -> begin(frame)
            is Frame.XferChunk -> chunk(frame)
            is Frame.XferEnd -> end(frame)
            is Frame.XferStatus -> status(frame)
            is Frame.Text -> frame.kind == TextKind.XFER_FOLDER.id && takeFolder(frame.text)
            else -> false
        }

    /**
     * TEXT 50 XFER_FOLDER, sent before the first file of a folder: starts a new folder here, so a second folder of the
     * same name is named around the first. The counts are the sender's promise and only shown; a folder announced over
     * the file limit or the byte cap has its files refused. False, and dropped, when folders are off or it is
     * malformed.
     */
    private fun takeFolder(value: String): Boolean {
        if (!folders()) return false
        val announced = FolderAnnouncement.parse(value) ?: return false
        val refused = announced.files > WirePath.MAX_FILES || announced.bytes > XferLimits.capFor(bigFiles(), bluetooth)
        synchronized(lock) {
            places.tops.remove(announced.name)
            if (refused) places.tops[announced.name] = FolderPlaces.Top(announced.name, WirePath.MAX_FILES)
        }
        if (!refused) folderAnnounced(announced)
        return true
    }

    /**
     * Places a file of a folder: the folder path under the save location that holds [relative], its top folder as it is
     * named here, or null when its folder was announced too big or already holds [WirePath.MAX_FILES] files saved (a
     * file tried again is not counted twice). The first file of a folder gives it a name no file or folder holds. Under
     * the lock.
     */
    private fun place(relative: String): String? {
        val parts = relative.split('/')
        val top = places.tops[parts[0]]
        val files = top?.files ?: 0
        if (files >= WirePath.MAX_FILES) return null
        val local = top?.local ?: SafeName.unique(parts[0]) { store.folderTaken(it) || reserved(it) }
        if (top == null) places.tops[parts[0]] = FolderPlaces.Top(local, files)
        return (listOf(local) + parts.subList(1, parts.size - 1)).joinToString("/")
    }

    /** A name a folder was given here and has not made yet: no other folder takes it. Under the lock. */
    private fun reserved(name: String): Boolean = places.tops.values.any { it.local.equals(name, ignoreCase = true) }

    /**
     * Says again how much is held, for when the socket carrying the file ended: chunks or an END may have been lost in
     * it, and the sender goes back to this offset. False when no file is taking chunks.
     */
    fun report(): Boolean =
        synchronized(lock) {
            val a = active?.takeUnless { it.saving || it.hashing } ?: return false
            say(a.id, XferCode.PROGRESS, a.held)
            true
        }

    /** Stops the file arriving, deletes its part and tells the laptop. False when none is, or it is being saved. */
    fun cancel(): Boolean =
        synchronized(lock) {
            val a = active?.takeUnless { it.saving } ?: return false
            finish(deletePart = true)
            tellStop(a.id)
            say(a.id, XferCode.CANCELLED, 0)
            failed(a.name, XferCode.STOPPED)
            true
        }

    /** TEXT XFER_STOP from the laptop. False when [id] is not the file arriving. */
    fun takeStop(id: Int): Boolean =
        synchronized(lock) {
            val a = active?.takeIf { it.id == id } ?: return false
            a.stoppedByLaptop = true
            true
        }

    /**
     * Holds the file arriving: the laptop is told with PAUSED and stops after its chunk in flight, which is still
     * taken; the idle drop stops until [resume]. False when none arrives, it is being saved, or it is held already.
     */
    fun pause(): Boolean =
        synchronized(lock) {
            val a = active?.takeUnless { it.saving || it.paused } ?: return false
            setHold(a, own = true)
            say(a.id, XferCode.PAUSED, a.held)
            true
        }

    /**
     * Lets go of this end's hold: RESUME, then READY at the bytes held so the sender goes on from there. Where the
     * laptop still holds it, only RESUME goes and the laptop's own RESUME is answered with the READY. False when this
     * end does not hold it.
     */
    fun resume(): Boolean =
        synchronized(lock) {
            val a = active?.takeUnless { it.saving || !it.paused } ?: return false
            a.lastChunkAt = now()
            setHold(a, own = false)
            // While the part is read the laptop stays held: a RESUME now would start its wait for READY.
            if (!a.hashing) {
                say(a.id, XferCode.RESUME, a.held)
                if (!a.peerPaused) say(a.id, XferCode.READY, a.held)
            }
            true
        }

    /**
     * The session is over: the part stays, for the next BEGIN of the same name and size. True when a file was closed;
     * false when none is arriving, or it is already being saved and will finish on its own.
     */
    fun close(): Boolean =
        synchronized(lock) {
            gone = true
            val a = active?.takeUnless { it.saving } ?: return false
            finish(deletePart = false)
            failed(a.name, XferCode.SESSION_ENDED)
            true
        }

    private fun begin(frame: Frame.XferBegin): Boolean {
        // Asked outside the lock: the sender has its own, and the two are never taken together.
        if (frame.id == sendingId()) {
            say(frame.id, XferCode.BUSY, 0)
            return true
        }
        return beginFile(frame)
    }

    private fun beginFile(frame: Frame.XferBegin): Boolean =
        synchronized(lock) {
            unconfirmed?.wentOn(token)
            // A "/" in the name is a file of a folder once `folders` is in force. Its part is then named by a hash of
            // the whole path, so two files of one name in different folders never share a part.
            val inFolder = '/' in frame.name && folders()
            val relative = if (inFolder) WirePath.clean(frame.name) else null
            val name = if (inFolder) relative?.substringAfterLast('/') else SafeName.clean(frame.name)
            val key = relative?.let(this::partKey) ?: name
            active?.let { current ->
                // The same file begun again while held: the sender gave up first (its cap runs out before ours) and
                // is back. The held transfer is let go, its part kept, and the begin resumes from it. So is one whose
                // part is still being read: its sender gave up too.
                val sameFile = key == current.key && frame.size == current.size.toULong()
                val same = (current.heldSince >= 0 || current.hashing) && !current.saving && sameFile
                if (!same) {
                    say(frame.id, XferCode.BUSY, 0)
                    return true
                }
                finish(deletePart = false)
            }
            val blocks = bigFiles()
            if (name == null || key == null || frame.size > XferLimits.capFor(blocks, bluetooth).toULong()) {
                say(frame.id, XferCode.REJECTED, 0)
                return true
            }
            val size = frame.size.toLong()
            try {
                val folder = relative?.let(this::place)
                // A part held for a resume already has its bytes on disk; the copy out still needs room for all of
                // them. freeBytes is half the free space, so the held bytes count half.
                val part = store.part(key, size).length()
                val held = if (part <= size) part else 0L
                val need = size - held / 2 + XferLimits.FREE_SPACE_MARGIN
                if (store.freeBytes() < need || (relative != null && folder == null)) {
                    say(frame.id, XferCode.REJECTED, 0)
                } else {
                    open(frame.id, size, name, key, folder, blocks, relative?.substringBefore('/'))
                }
            } catch (e: IOException) {
                say(frame.id, XferCode.WRITE_FAILED, 0)
            } catch (e: SecurityException) {
                say(frame.id, XferCode.WRITE_FAILED, 0)
            }
            true
        }

    /**
     * Opens the part, new or held. With [blocks] (`bigfiles` in force) the digest is per block: a sealed sidecar that
     * matches the part gives the whole blocks' digests and only the tail after them is read; without one the whole part
     * is read once, as in the plain scheme, and a new sidecar is built from that read.
     */
    private fun open(
        id: Int,
        size: Long,
        name: String,
        key: String,
        folder: String?,
        blocks: Boolean,
        top: String?,
    ) {
        val part = store.part(key, size)
        var known = if (blocks) PartSidecar.load(part, blockBytes) else null
        val digest = MessageDigest.getInstance("SHA-256")
        val file = RandomAccessFile(part, "rw")
        try {
            if (file.length() > size) {
                file.setLength(0)
                known = null
            }
            var held = file.length()
            val hasher = if (blocks) BlockHasher(blockBytes) else null
            if (hasher != null && known != null) {
                hasher.done += known
                file.seek(known.size.toLong() * blockBytes)
            }
            val copy = if (held == 0L && size > 0) savedBefore(key, size, folder) else null
            // Answered as all here but its last byte, so that END brings the digest to check the saved file against.
            // The byte left over lets a mismatch be answered with PROGRESS 0, which every sender takes as a rewind.
            if (copy != null) held = size - 1
            val a = Active(id, size, name, part, file, digest, held, hasher, key, folder, top)
            a.copy = copy
            a.lastChunkAt = now()
            // What is held is hashed again from disk, as the digest at the far end is of the whole file, not of this
            // run. That can be gigabytes, so it runs off the link's reading thread; READY waits for it.
            a.hashing = copy == null && held > file.filePointer
            active = a
            arm(a, XferLimits.IDLE_MS)
            if (a.hashing) {
                say(id, XferCode.PAUSED, held)
                runner { rehash(a) }
            } else {
                keepBlocks(a)
                say(id, XferCode.READY, a.held)
            }
        } catch (e: IOException) {
            file.close()
            throw e
        }
    }

    // The unconfirmed save this file may be again, when that file is still there as it was saved. Under the lock.
    private fun savedBefore(
        key: String,
        size: Long,
        folder: String?,
    ): UnconfirmedSaves.Save? {
        val save = unconfirmed?.find(peer, key, size, token, now()) ?: return null
        return save.takeIf { it.folder == folder && unchanged(it) != null }
    }

    private fun unchanged(save: UnconfirmedSaves.Save): SavedFile? =
        try {
            store.saved(save.name, save.folder)?.takeIf { it.size == save.size && it.modified == save.modified }
        } catch (e: RuntimeException) {
            // MediaStore throws on a bad volume or a revoked grant: unknown is not unchanged.
            null
        }

    // Under the lock, once what is held is hashed: in the block scheme, a new sidecar from the digests so far.
    private fun keepBlocks(a: Active) {
        a.sidecar = a.blocks?.let { PartSidecar.create(a.part, it.done) }
    }

    // Reads the part held into the digest, then answers RESUME and READY. The file may be closed under it by a cancel:
    // the read fails or the file is no longer the active one, and either way there is nothing left to answer.
    private fun rehash(a: Active) {
        try {
            val buffer = ByteArray(XferLimits.BUFFER_BYTES)
            val blocks = a.blocks
            var read = a.file.read(buffer)
            while (read > 0) {
                if (blocks != null) blocks.append(buffer, 0, read) else a.digest.update(buffer, 0, read)
                read = a.file.read(buffer)
            }
        } catch (e: IOException) {
            unread(a)
            return
        } catch (e: RuntimeException) {
            // Whatever it was, the file must not stay being read for good, and this thread has nobody to tell.
            unread(a)
            return
        }
        synchronized(lock) {
            if (active !== a) return
            a.hashing = false
            keepBlocks(a)
            a.lastChunkAt = now()
            // This end's hold stays, for [resume]. The laptop's stays too, but the one set here over the read is
            // lifted either way, and its own RESUME is then answered with the READY.
            if (a.paused) return
            say(a.id, XferCode.RESUME, a.held)
            if (!a.peerPaused) say(a.id, XferCode.READY, a.held)
        }
    }

    // The part held could not be read: it stays, and the transfer ends.
    private fun unread(a: Active) {
        synchronized(lock) {
            if (active !== a) return
            finish(deletePart = false)
            say(a.id, XferCode.WRITE_FAILED, 0)
            failed(a.name, XferCode.WRITE_FAILED)
        }
    }

    private fun chunk(frame: Frame.XferChunk): Boolean =
        synchronized(lock) {
            val a = active?.takeIf { it.id == frame.id && !it.saving && !it.hashing } ?: return false
            a.lastChunkAt = now()
            if (frame.offset != a.held.toULong()) {
                say(a.id, XferCode.PROGRESS, a.held)
                return true
            }
            // The file is held already, saved: what comes is only counted, and END is checked against it.
            if (a.copy != null && a.held.toULong() + frame.data.size.toULong() <= a.size.toULong()) {
                a.held += frame.data.size
                progress(a.name, a.held, a.size)
                return true
            }
            if (a.held.toULong() + frame.data.size.toULong() > a.size.toULong()) {
                finish(deletePart = true)
                say(frame.id, XferCode.REJECTED, 0)
                failed(a.name, XferCode.REJECTED)
                return true
            }
            try {
                a.file.write(frame.data)
            } catch (e: IOException) {
                // A full disk is not a bad file: the part and its sidecar stay, for a resume once there is room. Bytes
                // this write did land are the file's own next ones, and a resume hashes the part from disk, as long as
                // it then is.
                finish(deletePart = false)
                say(frame.id, XferCode.WRITE_FAILED, 0)
                failed(a.name, XferCode.WRITE_FAILED)
                return true
            }
            val blocks = a.blocks
            if (blocks != null) {
                blocks.append(frame.data) { digest -> a.sidecar?.add(digest) }
            } else {
                a.digest.update(frame.data)
            }
            a.held += frame.data.size
            if (a.held - a.reported >= XferLimits.PROGRESS_EVERY_BYTES) {
                a.reported = a.held
                say(a.id, XferCode.PROGRESS, a.held)
            }
            progress(a.name, a.held, a.size)
            true
        }

    private fun end(frame: Frame.XferEnd): Boolean =
        synchronized(lock) {
            val a = active?.takeIf { it.id == frame.id && !it.saving && !it.hashing } ?: return false
            // Short of the size is not a bad file, it is not all of it yet: say where it stands.
            if (a.held != a.size) {
                say(a.id, XferCode.PROGRESS, a.held)
                return true
            }
            val copy = a.copy
            if (copy != null) {
                a.saving = true
                savingStarted()
                runner { verify(a, copy, frame.sha256) }
                return true
            }
            if (!MessageDigest.isEqual(a.blocks?.final() ?: a.digest.digest(), frame.sha256)) {
                finish(deletePart = true)
                say(frame.id, XferCode.BAD_HASH, 0)
                failed(a.name, XferCode.BAD_HASH)
                return true
            }
            a.saving = true
            savingStarted()
            runner { save(a) }
            true
        }

    /**
     * The laptop's CANCELLED, PAUSED or RESUME. Any other status is the sender's to receive, not this side's. PAUSED
     * holds the transfer here too (no idle drop). RESUME is answered with READY at the bytes held, unless this end
     * holds it as well, when [resume] answers.
     */
    private fun status(frame: Frame.XferStatus): Boolean =
        synchronized(lock) {
            // Kept in mind while a saved file is being checked: a mismatch then has nobody left to send it again.
            if (frame.status == XferCode.CANCELLED.value) active?.takeIf { it.id == frame.id }?.cancelled = true
            val a = active?.takeIf { it.id == frame.id && !it.saving } ?: return false
            when (frame.status) {
                XferCode.CANCELLED.value -> {
                    finish(deletePart = true)
                    failed(a.name, if (a.stoppedByLaptop) XferCode.STOPPED else XferCode.CANCELLED)
                    true
                }

                XferCode.PAUSED.value -> {
                    setHold(a, peer = true)
                    true
                }

                XferCode.RESUME.value -> {
                    a.lastChunkAt = now()
                    setHold(a, peer = false)
                    if (!a.paused && !a.hashing) say(a.id, XferCode.READY, a.held)
                    true
                }

                else -> {
                    false
                }
            }
        }

    // Under the lock: sets this end's hold, the laptop's, or both. The one pending check follows it: the cap while
    // held, the idle drop otherwise. The owner is told when the file starts or stops being held.
    private fun setHold(
        a: Active,
        own: Boolean? = null,
        peer: Boolean? = null,
    ) {
        val was = a.paused || a.peerPaused
        a.paused = own ?: a.paused
        a.peerPaused = peer ?: a.peerPaused
        val holding = a.paused || a.peerPaused
        a.heldSince =
            if (!holding) {
                -1
            } else if (a.heldSince >= 0) {
                a.heldSince
            } else {
                now()
            }
        if (holding == was) return
        a.stopTimer()
        arm(a, if (holding) XferLimits.PAUSE_CAP_MS else XferLimits.IDLE_MS)
        pausedChanged(holding)
    }

    private fun save(a: Active) {
        // A new thread takes its maker's priority, which on the second socket is the lowest, and the copy into the
        // save folder then crawls. Normal is below the threads that carry touches and keys.
        Thread.currentThread().priority = Thread.NORM_PRIORITY
        val published =
            try {
                a.file.close()
                // The part is published and gone, or kept without its sidecar: a later resume hashes it in full.
                a.sidecar?.delete()
                store.publish(a.part, a.name, a.folder)
            } catch (e: IOException) {
                null
            } catch (e: RuntimeException) {
                // MediaStore throws these (IllegalState, IllegalArgument, Security, UnsupportedOperation) on a bad
                // volume or a revoked grant; uncaught on this thread one would end the process.
                null
            }
        synchronized(lock) {
            if (active === a) active = null
            a.stopTimer()
            if (published == null) {
                say(a.id, XferCode.WRITE_FAILED, 0)
                failed(a.name, XferCode.WRITE_FAILED)
            } else {
                saved(a, published, a.folder)
            }
        }
        if (published != null) {
            savedIn(a.folder?.substringBefore('/').orEmpty())
            arrived(published)
        }
    }

    // Under the lock, the file published as [name]: counts it, keeps it as unconfirmed and says SAVED.
    private fun saved(
        a: Active,
        name: String,
        folder: String?,
    ) {
        val counted = a.top?.let { places.tops[it] }
        if (counted != null) places.tops[a.top] = FolderPlaces.Top(counted.local, counted.files + 1)
        if (unconfirmed != null) {
            val modified =
                try {
                    store.saved(name, folder)?.modified
                } catch (e: RuntimeException) {
                    // Not remembered: a second send of it is saved again.
                    null
                }
            if (modified != null) {
                val save = UnconfirmedSaves.Save(peer, a.key, a.size, folder, name, modified, now(), token)
                unconfirmed.add(save)
            }
        }
        say(a.id, XferCode.SAVED, a.size)
    }

    // END of a file answered as held: SAVED, with nothing written, when the saved file is still as it was and has the
    // laptop's digest. Else the file is taken from its start, as any other.
    private fun verify(
        a: Active,
        copy: UnconfirmedSaves.Save,
        sha256: ByteArray,
    ) {
        val same = matches(copy, sha256, a.blocks != null)
        synchronized(lock) {
            if (active !== a) return
            if (same) {
                finish(deletePart = true)
                saved(a, copy.name, copy.folder)
            } else {
                unconfirmed?.forget(copy)
                if (gone || a.cancelled) {
                    finish(deletePart = true)
                    val cancelled = if (a.stoppedByLaptop) XferCode.STOPPED else XferCode.CANCELLED
                    failed(a.name, if (gone) XferCode.SESSION_ENDED else cancelled)
                } else {
                    a.copy = null
                    a.saving = false
                    a.held = 0
                    a.reported = 0
                    a.lastChunkAt = now()
                    a.stopTimer()
                    arm(a, XferLimits.IDLE_MS)
                    say(a.id, XferCode.PROGRESS, 0)
                }
            }
        }
        if (same) {
            savedIn(copy.folder?.substringBefore('/').orEmpty())
            arrived(copy.name)
        }
    }

    private fun matches(
        copy: UnconfirmedSaves.Save,
        sha256: ByteArray,
        blocks: Boolean,
    ): Boolean =
        try {
            val digest =
                unchanged(copy)?.open?.invoke()?.use { input ->
                    if (blocks) {
                        BlockDigest.of(input, blockBytes)
                    } else {
                        val sha = BlockDigest.sha256()
                        val buffer = ByteArray(XferLimits.BUFFER_BYTES)
                        var read = input.read(buffer)
                        while (read >= 0) {
                            sha.update(buffer, 0, read)
                            read = input.read(buffer)
                        }
                        sha.digest()
                    }
                }
            digest != null && MessageDigest.isEqual(digest, sha256) && unchanged(copy) != null
        } catch (e: IOException) {
            false
        } catch (e: RuntimeException) {
            false
        }

    private fun arm(
        a: Active,
        delayMs: Long,
    ) {
        a.stopTimer = after(delayMs) { idle(a) }
    }

    // The one pending check: fires after a quiet stretch, or sets itself again for what is left of one.
    private fun idle(a: Active) {
        synchronized(lock) {
            if (active !== a || a.saving) return
            if (a.hashing) {
                // Still reading the part held: not idle, the sender is waiting for READY.
                arm(a, XferLimits.IDLE_MS)
                return
            }
            if (a.heldSince >= 0) {
                // Held: no idle drop, only the cap, and that ends it as CANCELLED with the part kept.
                val over = XferLimits.PAUSE_CAP_MS - (now() - a.heldSince)
                if (over > 0) {
                    arm(a, over)
                    return
                }
                finish(deletePart = false)
                say(a.id, XferCode.CANCELLED, 0)
                failed(a.name, XferCode.CANCELLED)
                return
            }
            val left = XferLimits.IDLE_MS - (now() - a.lastChunkAt)
            if (left > 0) {
                arm(a, left)
                return
            }
            finish(deletePart = false)
            say(a.id, XferCode.CANCELLED, 0)
            failed(a.name, XferCode.CANCELLED)
        }
    }

    private fun finish(deletePart: Boolean) {
        val a = active ?: return
        active = null
        a.stopTimer()
        if (a.heldSince >= 0) pausedChanged(false)
        try {
            a.file.close()
        } catch (e: IOException) {
            // Closing a part that is being dropped has nothing left to lose.
        }
        // A part kept for a resume gets its sidecar sealed; a part deleted takes its sidecar with it.
        if (deletePart) {
            a.sidecar?.delete()
            a.part.delete()
        } else {
            a.sidecar?.seal()
        }
    }

    private fun say(
        id: Int,
        code: XferCode,
        offset: Long,
    ) = reply(Frame.XferStatus(id, code.value, offset.toULong()))

    // A folder file's part name: "folder-" and the first 32 hex digits of the SHA-256 of its path, as the laptops do.
    private fun partKey(relative: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(relative.toByteArray(Charsets.UTF_8))
        return "folder-" + hash.joinToString("") { "%02x".format(it) }.take(PART_KEY_HEX)
    }

    private class Active(
        val id: Int,
        val size: Long,
        val name: String,
        val part: File,
        val file: RandomAccessFile,
        val digest: MessageDigest,
        var held: Long,
        val blocks: BlockHasher?,
        val key: String,
        val folder: String?,
        val top: String?,
    ) {
        // [blocks] is the per-block digest that replaces [digest] while `bigfiles` is in force, null otherwise;
        // [sidecar] keeps the finished blocks' digests for a resume, null in the plain scheme or when not written.
        var sidecar: PartSidecar? = null

        var reported = held
        var saving = false

        // The saved file this one is answered as holding, null for a file taken as usual; and whether the laptop
        // cancelled.
        var copy: UnconfirmedSaves.Save? = null
        var cancelled = false
        var stoppedByLaptop = false

        // The part held is still being read into the digest: no chunk is taken, and READY has not gone.
        var hashing = false
        var lastChunkAt = 0L

        // This end holds the file, the laptop does, and since when either began (-1 when none does).
        var paused = false
        var peerPaused = false
        var heldSince = -1L
        var stopTimer: () -> Unit = {}
    }

    private companion object {
        const val PART_KEY_HEX = 32
    }
}
