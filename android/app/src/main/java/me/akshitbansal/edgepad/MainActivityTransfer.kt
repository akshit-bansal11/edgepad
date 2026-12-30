package me.akshitbansal.edgepad

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Toast
import me.akshitbansal.edgepad.MainActivity.Companion.BYTES_PER_MB
import me.akshitbansal.edgepad.MainActivity.Companion.MAX_FILES
import me.akshitbansal.edgepad.MainActivity.Companion.MAX_IMAGE_MB
import me.akshitbansal.edgepad.MainActivity.Companion.PART_SUFFIX
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_DISCOVERABLE
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_FILE
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_FOLDER
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_IMAGE
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_SPEECH
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.link.xfer.FolderPlan
import me.akshitbansal.edgepad.link.xfer.FolderWalk
import me.akshitbansal.edgepad.link.xfer.SendItem
import me.akshitbansal.edgepad.link.xfer.Transfers
import me.akshitbansal.edgepad.link.xfer.WirePath
import me.akshitbansal.edgepad.link.xfer.XferSnapshot
import me.akshitbansal.edgepad.protocol.AppAddStatus
import me.akshitbansal.edgepad.protocol.SignStatus
import me.akshitbansal.edgepad.screens.Dictation
import me.akshitbansal.edgepad.screens.XferCard
import me.akshitbansal.edgepad.surface.BackgroundImage
import me.akshitbansal.edgepad.video.Consents
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.concurrent.thread

// The pickers, the files and images they hand back, and the toasts for the laptop's answers, as extensions on the
// activity.

private const val READING_AFTER_MS = 500L
private const val READING_AGAIN_MS = 2_500L

/** Asks the system's picker for an image; the copy lands in app storage so the surface can read it any time. */
internal fun MainActivity.pickImage() {
    val intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
    startForResult(intent, REQUEST_IMAGE)
}

internal fun MainActivity.askPermissions(
    permissions: Array<String>,
    requestCode: Int,
) {
    requestPermissions(permissions, requestCode)
    Consents.systemAsked(requestCode)
}

internal fun MainActivity.startForResult(
    intent: Intent,
    requestCode: Int,
) {
    @Suppress("DEPRECATION")
    startActivityForResult(intent, requestCode)
}

/** Asks the system's picker for any file to send to the laptop. Nothing is read until the user has chosen one. */
internal fun MainActivity.pickFile() {
    val intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
    @Suppress("DEPRECATION")
    startActivityForResult(intent, REQUEST_FILE)
}

/**
 * Asks the system's picker for a folder to send. The pick grants reading that folder alone, for this run only: no
 * storage permission, and nothing is kept.
 */
internal fun MainActivity.pickFolder() {
    @Suppress("DEPRECATION")
    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQUEST_FOLDER)
}

/** Opens the phone's speech recogniser; [Dictation] takes the answer from [activityResult]. */
internal fun MainActivity.startSpeech(intent: Intent) {
    @Suppress("DEPRECATION")
    startActivityForResult(intent, REQUEST_SPEECH)
}

/** The documents the picker returned: every item of a multiple pick, else the single one. */
internal fun pickedFiles(data: Intent?): List<Uri>? {
    val clip = data?.clipData
    if (clip != null && clip.itemCount > 0) return List(clip.itemCount) { clip.getItemAt(it).uri }
    return data?.data?.let(::listOf)
}

/**
 * Queues the documents the user chose for the selected laptop; a batch already going out takes them on its end.
 * The user's pick in the system picker is the confirmation. Counted as a share while they go (by the queue), so the
 * app leaving does not end the link under it; the progress and the outcome are the card's and the notification's.
 */
internal fun MainActivity.sendPicked(picked: List<Uri>) {
    val link = selected?.takeIf { it.connected }?.let(Transfers::link)
    if (link == null) {
        Toast.makeText(this, R.string.xfer_no_laptop, Toast.LENGTH_SHORT).show()
        return
    }
    if (picked.size > MAX_FILES) {
        val tooMany = resources.getQuantityString(R.plurals.xfer_too_many, MAX_FILES, MAX_FILES)
        Toast.makeText(this, tooMany, Toast.LENGTH_SHORT).show()
    }
    link.enqueue(picked.take(MAX_FILES).map { SendItem(it) })
}

/**
 * Lists the folder the user picked, off the main thread (a provider may be slow), and queues its files for the selected
 * laptop under their `Top/sub/file` names, the first one announcing the folder. Only names and sizes are held, never
 * a file's bytes. Without `folders` in force with the laptop nothing is read, and the reason is shown.
 */
internal fun MainActivity.sendFolder(tree: Uri) {
    val link = selected?.takeIf { it.connected }?.let(Transfers::link)
    if (link == null) {
        Toast.makeText(this, R.string.xfer_no_laptop, Toast.LENGTH_SHORT).show()
        return
    }
    if (!link.foldersOn) {
        Toast.makeText(this, R.string.xfer_folders_need_both, Toast.LENGTH_LONG).show()
        return
    }
    val app = applicationContext
    // A large folder takes a while to list: said again for as long as it does, as a toast goes by itself.
    val main = Handler(Looper.getMainLooper())
    val reading =
        object : Runnable {
            override fun run() {
                Toast.makeText(app, R.string.xfer_reading_folder, Toast.LENGTH_SHORT).show()
                main.postDelayed(this, READING_AGAIN_MS)
            }
        }
    // A small folder is listed before anything needs saying.
    main.postDelayed(reading, READING_AFTER_MS)
    thread(name = "edgepad-folder-walk") {
        val plan =
            try {
                FolderWalk.walk(app.contentResolver, tree, nameTop = link::folderName)
            } catch (e: RuntimeException) {
                // Not a tree after all, or a provider that failed or took back its grant: nothing could be listed.
                FolderPlan(emptyList(), 1, false)
            }
        runOnUiThread {
            main.removeCallbacks(reading)
            when {
                plan.tooMany -> {
                    val most = WirePath.MAX_FILES
                    val text = app.resources.getQuantityString(R.plurals.xfer_folder_over, most, most)
                    Toast.makeText(app, text, Toast.LENGTH_LONG).show()
                }

                plan.items.isEmpty() -> {
                    Toast.makeText(app, R.string.xfer_folder_empty, Toast.LENGTH_LONG).show()
                }

                else -> {
                    link.enqueue(plan.items)
                }
            }
            if (!plan.tooMany && plan.items.isNotEmpty() && plan.skipped > 0) {
                Toast.makeText(app, getString(R.string.xfer_folder_skipped, plan.skipped), Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** What the system's pickers answered; [MainActivity.onActivityResult] hands it here after the platform's own part. */
internal fun MainActivity.activityResult(
    requestCode: Int,
    resultCode: Int,
    data: Intent?,
) {
    // Its result code is the seconds Android made the phone discoverable for, or cancelled when the user said no.
    if (requestCode == REQUEST_DISCOVERABLE) {
        if (resultCode > 0) hidPage?.discoverable(resultCode)
        return
    }
    if (requestCode == REQUEST_SPEECH) {
        // Cancelled, or heard nothing: the box stays as it was.
        if (resultCode == Activity.RESULT_OK) Dictation.finish(this, data) else Dictation.cancel()
        return
    }
    // A cancelled picker is the user changing their mind, and needs no answer.
    if (resultCode != Activity.RESULT_OK) {
        // Back from the file or folder picker returns to the Controls popup it was opened from, as Capture and
        // Keyboard do.
        val picker = requestCode == REQUEST_FILE || requestCode == REQUEST_FOLDER
        if (picker && screen == Screen.SURFACE) handler.post { openControls() }
        return
    }
    if (requestCode == REQUEST_FILE) {
        pickedFiles(data)?.let(this::sendPicked)
        return
    }
    if (requestCode == REQUEST_FOLDER) {
        // Only a tree the system's folder picker vouches for; anything else is a folder with nothing to send.
        val tree = data?.data?.takeIf { DocumentsContract.isTreeUri(it) }
        if (tree == null) {
            Toast.makeText(this, R.string.xfer_folder_empty, Toast.LENGTH_LONG).show()
        } else {
            sendFolder(tree)
        }
        return
    }
    if (requestCode != REQUEST_IMAGE) return
    val uri = data?.data
    // Only a document the system picker vouches for: a file:// or this app's own provider would let whatever
    // answered the intent point the copy at Edgepad's private files.
    if (uri == null || !DocumentsContract.isDocumentUri(this, uri)) {
        // The picker said yes and handed back nothing, which some providers do. Silence would read as success.
        imageRefused(R.string.image_unreadable)
        return
    }
    thread(name = "edgepad-image") {
        val refusal = importImage(uri)
        runOnUiThread {
            // A rotation mid-copy rebuilt the activity; the setting is saved, and the new one reads it.
            if (isDestroyed) return@runOnUiThread
            if (refusal != 0) {
                imageRefused(refusal)
            } else if (screen == Screen.SETTINGS_APPEARANCE || screen == Screen.SETTINGS) {
                goTo(screen)
            }
        }
    }
}

/** Shows the transfer card for [s] over the whole screen, making it on first use. */
internal fun MainActivity.showCard(s: XferSnapshot) {
    val card =
        xferCard
            ?: XferCard(
                ui,
                stage,
                onCancel = Transfers::cancel,
                onPause = { Transfers.pause() },
                onResume = { Transfers.resume() },
                onRetry = {
                    if (!Transfers.retryLast()) {
                        Toast.makeText(this, R.string.xfer_no_laptop, Toast.LENGTH_SHORT).show()
                    }
                },
                onDone = { Transfers.progress.dismiss() },
            ).also { xferCard = it }
    // One card at a time: the share screen's own, over this one, stands for both.
    if (ShareActivity.showsCard) card.cover() else card.show(s)
}

/**
 * Copies a picked image into app storage, on the caller's thread, which is never the UI's: a photo is
 * megabytes, and the provider behind the Uri may be a cloud drive. Returns 0, or the message saying why
 * nothing changed.
 *
 * The copy goes to a file beside the real one and is renamed over it only once it is whole and decodes,
 * so a copy that fails half way, or a file that is no picture at all, leaves the previous image exactly
 * as it was. Until 3.2 the old file was emptied before the copy began and deleted when it failed, while
 * the setting went on saying IMAGE. Decoding here also leaves [BackgroundImage] holding the picture, so
 * the screen that shows it next finds it ready.
 */
internal fun MainActivity.importImage(uri: Uri): Int {
    val target = settings.backgroundImage
    val part = File(target.path + PART_SUFFIX)
    val refusal =
        try {
            val copied =
                contentResolver.openInputStream(uri)?.use { from ->
                    part.outputStream().use { to -> copyCapped(from, to) }
                }
            when {
                copied == null -> R.string.image_unreadable
                !copied -> R.string.image_too_large
                BackgroundImage.load(part) == null -> R.string.image_unreadable
                !part.renameTo(target) -> R.string.image_unreadable
                else -> 0
            }
        } catch (e: IOException) {
            Log.w("Edgepad", "Could not copy the picked image", e)
            R.string.image_unreadable
        } catch (e: SecurityException) {
            // The provider took back its grant between the pick and the copy.
            Log.w("Edgepad", "Could not read the picked image", e)
            R.string.image_unreadable
        } catch (e: RuntimeException) {
            // A provider may throw anything mid-copy; on this worker thread an escape would end the process.
            Log.w("Edgepad", "The image provider failed", e)
            R.string.image_unreadable
        }
    if (refusal == 0) {
        settings.backgroundImageDark = BackgroundImage.peek()?.dark ?: false
        settings.background = Settings.Background.IMAGE
    } else {
        part.delete()
    }
    return refusal
}

/** Copies at most [MAX_IMAGE_MB] and says whether that was all of it. */
private fun copyCapped(
    from: InputStream,
    to: OutputStream,
): Boolean {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0L
    while (true) {
        val read = from.read(buffer)
        if (read < 0) return true
        total += read
        if (total > MAX_IMAGE_MB * BYTES_PER_MB) return false
        to.write(buffer, 0, read)
    }
}

internal fun MainActivity.imageRefused(message: Int) {
    val text =
        when (message) {
            R.string.image_too_large -> getString(R.string.image_too_large, MAX_IMAGE_MB)
            else -> getString(message)
        }
    Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}

/** The laptop's answer to SIGN_SAVE, as the toast the person is waiting for. */
internal fun MainActivity.signed(status: SignStatus?) {
    val text =
        when (status) {
            SignStatus.SAVED -> R.string.sign_saved
            SignStatus.EMPTY -> R.string.sign_empty
            else -> R.string.sign_failed
        }
    Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}

/** The laptop's answer to APP_ADD, as the toast the person is waiting for. */
internal fun MainActivity.added(status: AppAddStatus?) {
    val text =
        when (status) {
            AppAddStatus.ADDED -> R.string.apps_added
            AppAddStatus.FULL -> R.string.apps_full
            AppAddStatus.DUPLICATE -> R.string.apps_duplicate
            AppAddStatus.STALE -> R.string.apps_stale
            else -> R.string.apps_failed
        }
    if (status == AppAddStatus.ADDED) appList?.markAdded()
    Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
