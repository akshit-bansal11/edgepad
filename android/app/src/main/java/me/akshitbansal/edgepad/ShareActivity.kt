package me.akshitbansal.edgepad

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import me.akshitbansal.edgepad.link.AndroidClipboard
import me.akshitbansal.edgepad.link.LinkHooks
import me.akshitbansal.edgepad.link.ShareTarget
import me.akshitbansal.edgepad.link.SharedText
import me.akshitbansal.edgepad.link.preview
import me.akshitbansal.edgepad.link.sharedText
import me.akshitbansal.edgepad.link.xfer.Transfers
import me.akshitbansal.edgepad.link.xfer.XferPhase
import me.akshitbansal.edgepad.link.xfer.XferSnapshot
import me.akshitbansal.edgepad.protocol.BlobKind
import me.akshitbansal.edgepad.screens.CardTitle
import me.akshitbansal.edgepad.screens.Ui
import me.akshitbansal.edgepad.screens.XferCard
import me.akshitbansal.edgepad.screens.XferCardView
import me.akshitbansal.edgepad.screens.titleKind
import me.akshitbansal.edgepad.video.Consent
import me.akshitbansal.edgepad.video.Consents
import java.io.IOException
import kotlin.concurrent.thread

/**
 * Share > Edgepad, and Send to laptop in the text selection menu (ACTION_PROCESS_TEXT): one text or one image another
 * app hands over, sent to the connected laptop through the clipboard's own path, or any other file, sent as a file
 * transfer. Exported, so any app can start it, which is why it does nothing without a tap: it reads only EXTRA_TEXT or
 * EXTRA_STREAM of one ACTION_SEND or ACTION_SEND_MULTIPLE, or EXTRA_PROCESS_TEXT, never returning changed text, shows
 * what it would send and to whom, and sends only after Send. The image is read on a worker, through the content
 * resolver, under the clipboard's size cap; a file is streamed on a worker. No URI permission is kept past this screen.
 * Anything else finishes at once.
 */
class ShareActivity : Activity() {
    // This screen's own progress listener and the laptop's name, while its batch runs; only it is removed on destroy.
    private var watching: ((XferSnapshot) -> Unit)? = null
    private var watchedName: String? = null

    // The Theme and the language, where this Android cannot keep them for the app; see withAppLook.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withAppLook())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            // A rebuild the manifest does not absorb (a theme or language change). Mid-batch it keeps watching, since
            // finishing would revoke the sharing app's grants; otherwise nothing was sent and the share is over.
            val name = savedInstanceState.getString(KEY_TARGET)
            if (name != null && Transfers.progress.snapshot.phase != XferPhase.IDLE) watch(name) else finish()
            return
        }
        val action = intent?.action
        val many = action == Intent.ACTION_SEND_MULTIPLE
        val selected = action == Intent.ACTION_PROCESS_TEXT
        if (action != Intent.ACTION_SEND && !many && !selected) {
            finish()
            return
        }
        val type = intent.type.orEmpty()
        // Any app can start this. On API 31-32 the first extra read unparcels them all, so an extra of a class
        // Edgepad does not have throws (BadParcelableException) before anything is shown. That ends the share,
        // not the app.
        val text: CharSequence?
        val image: Uri?
        val file: Uri?
        val files: List<Uri>
        try {
            files = if (many) limitShared(streamsOf(intent)?.filter(::mayRead)) else emptyList()
            val textExtra = if (selected) Intent.EXTRA_PROCESS_TEXT else Intent.EXTRA_TEXT
            text = if (!many && type == TEXT_TYPE) intent.getCharSequenceExtra(textExtra) else null
            // A selection is text and nothing else: a stream slipped in beside it is never opened.
            val stream = !many && !selected
            image = if (stream && type.startsWith(IMAGE_PREFIX)) streamOf(intent) else null
            // Anything else with a stream: a document, a recording, a text file.
            file = if (stream && text == null && image == null) streamOf(intent) else null
        } catch (e: RuntimeException) {
            Log.w("Edgepad", "The share's extras could not be read", e)
            finish()
            return
        }
        val target = LinkHooks.shareTarget?.invoke()
        when {
            text == null && image == null && file == null && files.isEmpty() -> {
                notice(getString(R.string.share_nothing))
            }

            target == null -> {
                notice(getString(R.string.share_no_laptop))
            }

            files.isNotEmpty() -> {
                confirmFiles(files, target)
            }

            file != null -> {
                confirmFiles(listOf(file), target)
            }

            target.send == null -> {
                notice(getString(R.string.share_clipboard_off, target.name))
            }

            text != null -> {
                confirmText(text, target)
            }

            else -> {
                confirmImage(image, target)
            }
        }
    }

    private fun confirmText(
        text: CharSequence,
        target: ShareTarget,
    ) {
        when (val shared = sharedText(text)) {
            SharedText.Blank -> {
                notice(getString(R.string.share_nothing))
            }

            SharedText.TooLong -> {
                notice(getString(R.string.share_text_too_long))
            }

            is SharedText.Ok -> {
                val (shown, lines, notShown) = preview(text)
                // The line count always: whatever the preview cannot show, it says how much is really sent.
                val size = resources.getQuantityString(R.plurals.share_lines, lines, lines)
                val counted =
                    if (notShown == 0) {
                        size
                    } else {
                        getString(
                            R.string.sentences_joined,
                            size,
                            resources.getQuantityString(R.plurals.share_not_shown, notShown, notShown),
                        )
                    }
                confirm(shown + "\n\n" + counted, target) { deliver(target, BlobKind.CLIP_TEXT) { shared.bytes } }
            }
        }
    }

    private fun confirmImage(
        uri: Uri?,
        target: ShareTarget,
    ) {
        if (uri == null) return notice(getString(R.string.share_nothing))
        confirm(getString(R.string.share_image), target) {
            deliver(target, BlobKind.CLIP_IMAGE) {
                uri.takeIf(::oneItem)?.let { AndroidClipboard(applicationContext).readImage(it)?.data }
            }
        }
    }

    /**
     * The names are asked of the sharing app's provider on a worker, then the same question as for text: Send to whom.
     * Several files show their count and the first few names.
     */
    private fun confirmFiles(
        uris: List<Uri>,
        target: ShareTarget,
    ) {
        val sendFiles = target.sendFiles ?: return notice(getString(R.string.share_no_laptop))
        thread(name = "edgepad-share-name") {
            val names =
                try {
                    uris
                        .takeIf { all -> all.all(::oneItem) }
                        ?.take(NAMES_SHOWN)
                        ?.map { Transfers.displayName(applicationContext, it) }
                } catch (e: RuntimeException) {
                    // A revoked grant or a dead provider comes back across binder as any runtime exception.
                    Log.w("Edgepad", "Could not read the shared file's name", e)
                    null
                }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (names == null || names.any { it == null }) {
                    notice(getString(R.string.share_nothing))
                    return@runOnUiThread
                }
                val what =
                    if (uris.size == 1) {
                        names.first().orEmpty()
                    } else {
                        val count = resources.getQuantityString(R.plurals.xfer_share_count, uris.size, uris.size)
                        val more =
                            if (uris.size > NAMES_SHOWN) {
                                val extra = uris.size - NAMES_SHOWN
                                listOf(resources.getQuantityString(R.plurals.xfer_card_more, extra, extra))
                            } else {
                                emptyList()
                            }
                        (listOf(count) + names.filterNotNull() + more).joinToString("\n")
                    }
                confirm(what, target) { deliverFiles(target, uris, sendFiles) }
            }
        }
    }

    /**
     * Sends on a worker, counted as a share so the app leaving does not end the link under it. This activity stays
     * until the batch is over, since the sharing app's grants die with it, and shows the transfer card in a dialog.
     */
    private fun deliverFiles(
        target: ShareTarget,
        uris: List<Uri>,
        sendFiles: (List<Uri>) -> Boolean,
    ) {
        val progress = Transfers.progress
        // A finished card left by an earlier batch must not be taken for this one.
        if (progress.snapshot.phase == XferPhase.FINISHED) progress.dismiss()
        watch(target.name)
        sendOnWorker { sendFiles(uris) }
    }

    /** Shows the transfer card in a dialog, fed by this screen's own listener, until the batch is done with. */
    private fun watch(name: String) {
        val progress = Transfers.progress
        Type.load(this)
        val ui = Ui(this)
        val card =
            XferCardView(
                ui,
                onCancel = Transfers::cancel,
                onPause = { Transfers.pause() },
                onResume = { Transfers.resume() },
                onRetry = ::retry,
                onClose = progress::dismiss,
            )
        val autoDone = Runnable { progress.dismiss() }
        var dialog: AlertDialog? = null
        val heard: (XferSnapshot) -> Unit = { s ->
            when {
                isFinishing || isDestroyed -> {
                    Unit
                }

                s.phase == XferPhase.IDLE -> {
                    // Done, or auto-dismissed: the share is over.
                    dialog?.dismiss()
                    showingCard(false)
                    finish()
                }

                else -> {
                    card.bind(s)
                    if (dialog == null) {
                        dialog =
                            AlertDialog
                                .Builder(this)
                                .setView(card)
                                .setCancelable(false)
                                .show()
                    }
                    showingCard(true)
                    card.removeCallbacks(autoDone)
                    if (s.phase == XferPhase.FINISHED && titleKind(s) == CardTitle.DONE_ALL) {
                        card.postDelayed(autoDone, XferCard.DONE_MS)
                    }
                }
            }
        }
        watching = heard
        watchedName = name
        progress.addListener(heard)
    }

    // Try again on the link that ran the batch, which may no longer be the selected one.
    private fun retry() {
        if (!Transfers.retryLast()) Toast.makeText(this, R.string.xfer_no_laptop, Toast.LENGTH_SHORT).show()
    }

    override fun onStart() {
        super.onStart()
        // Back in front: listen again, and catch up on anything missed, the batch's end among it.
        val heard = watching ?: return
        Transfers.progress.addListener(heard)
        heard(Transfers.progress.snapshot)
    }

    override fun finish() {
        // Before the window goes, so the app's own card is there when this one leaves.
        showingCard(false)
        super.finish()
    }

    override fun onStop() {
        showingCard(false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        Consents.returned()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        watchedName?.let { outState.putString(KEY_TARGET, it) }
    }

    private fun sendOnWorker(work: () -> Boolean) {
        // Counted from before the thread starts, so a linger running out in between still sees it.
        LinkHooks.sharing.incrementAndGet()
        thread(name = "edgepad-share") {
            try {
                work()
            } catch (e: RuntimeException) {
                Log.w("Edgepad", "Could not send what was shared", e)
            } finally {
                LinkHooks.sharing.decrementAndGet()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        watching?.let(Transfers.progress::removeListener)
    }

    private fun confirm(
        what: String,
        target: ShareTarget,
        send: () -> Unit,
    ) {
        var tapped = false
        AlertDialog
            .Builder(this)
            .setTitle(getString(R.string.share_title, target.name))
            .setMessage(what)
            .setPositiveButton(R.string.share_send) { _, _ ->
                tapped = true
                send()
            }.setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { if (!tapped) finish() }
            .show()
            .also { Consents.guard(it, Consent.SHARE_SEND) }
    }

    /** Reads on a worker, sends there too (a transfer is paced), and answers on the main thread. */
    private fun deliver(
        target: ShareTarget,
        kind: BlobKind,
        read: () -> ByteArray?,
    ) {
        val send = target.send ?: return finish()
        // Counted from before the thread starts, so a linger running out in between still sees it.
        LinkHooks.sharing.incrementAndGet()
        thread(name = "edgepad-share") {
            val message =
                try {
                    val data = read()
                    when {
                        data == null -> getString(R.string.share_image_failed)
                        send(kind, data) -> getString(R.string.share_sent, target.name)
                        else -> getString(R.string.share_send_failed, target.name)
                    }
                } catch (e: IOException) {
                    Log.w("Edgepad", "Could not read what was shared", e)
                    getString(R.string.share_image_failed)
                } catch (e: RuntimeException) {
                    // The sharing app's provider runs across binder: a revoked grant (SecurityException), a deleted
                    // file or a bad image can come back as any runtime exception, and uncaught here it would end the
                    // whole process, every laptop link with it.
                    Log.w("Edgepad", "Could not read what was shared", e)
                    getString(R.string.share_image_failed)
                } finally {
                    LinkHooks.sharing.decrementAndGet()
                }
            runOnUiThread {
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    private fun notice(message: String) {
        AlertDialog
            .Builder(this)
            .setMessage(message)
            .setPositiveButton(R.string.editor_done, null)
            .setOnDismissListener { finish() }
            .show()
    }

    private fun streamsOf(intent: Intent): List<Uri>? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        }

    private fun streamOf(intent: Intent): Uri? = sentStream(intent)?.takeIf(::mayRead)

    private fun mayRead(uri: Uri): Boolean {
        // Explicit grants only: what Edgepad could read by rights of its own does not count.
        val granted =
            checkUriPermission(uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION) ==
                PackageManager.PERMISSION_GRANTED
        return isShareable(uri.scheme, uri.authority, packageName, granted)
    }

    // Asks the sharing app's provider: not the main thread for a file.
    private fun oneItem(uri: Uri): Boolean = isOneItem(uri.authority, uri.lastPathSegment, contentResolver.getType(uri))

    private fun sentStream(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

    /** Whether this screen's card is up, told to the app's own screen so that only one card shows. */
    private fun showingCard(up: Boolean) {
        if (showsCard == up) return
        showsCard = up
        onCardChange?.invoke()
    }

    internal companion object {
        /** True while a share screen shows the transfer card. */
        var showsCard = false
            private set

        /** Set by the app's screen while it is started; it holds that activity, so it is cleared on stop. */
        var onCardChange: (() -> Unit)? = null

        private const val TEXT_TYPE = "text/plain"
        private const val IMAGE_PREFIX = "image/"
        private const val NAMES_SHOWN = 3
        private const val KEY_TARGET = "watching"
    }
}

/**
 * BE-01: whether a stream another app sent may be opened. Only `content`: a `file` address would be read with
 * Edgepad's own rights, its private files included. Never one of Edgepad's own providers, and only one the sender
 * [granted] for this share: anything else would be read with Edgepad's rights for an app that may have none.
 */
internal fun isShareable(
    scheme: String?,
    authority: String?,
    own: String,
    granted: Boolean,
): Boolean {
    val host = authority?.substringAfterLast('@') ?: return false
    val ours = host == own || host.startsWith("$own.")
    return scheme == ContentResolver.SCHEME_CONTENT && !ours && granted
}

/**
 * A single item, never a collection or a folder: a grant on one of those opens whatever is in it. MediaStore's
 * items end in their number.
 */
internal fun isOneItem(
    authority: String?,
    lastSegment: String?,
    type: String?,
): Boolean {
    if (type != null && (type.startsWith("vnd.android.cursor.dir/") || type == "vnd.android.document/directory")) {
        return false
    }
    val media = authority?.substringAfterLast('@') == MediaStore.AUTHORITY
    return !media || lastSegment?.toLongOrNull() != null
}

/** The documents a multiple share carries: none for null, no repeats, at most [max], in the order given. */
internal fun <T> limitShared(
    items: List<T>?,
    max: Int = 100,
): List<T> = items.orEmpty().distinct().take(max)
