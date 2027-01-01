package me.akshitbansal.edgepad.link.xfer

import android.app.Activity
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.DocumentsContract
import me.akshitbansal.edgepad.withAppLook

/**
 * The document id of the received folder [top] under Download/Edgepad, "" being that folder itself; a name that is not
 * one plain folder name opens the save folder.
 */
internal fun receivedDocumentId(top: String): String {
    val plain = top.isNotEmpty() && top != "." && top != ".." && '/' !in top
    return "primary:Download/Edgepad" + if (plain) "/$top" else ""
}

/** Opens the received folder in the system Files app, or the Downloads view where that cannot be done. */
internal fun openReceivedFolder(
    context: Context,
    top: String,
) {
    val folder =
        DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", receivedDocumentId(top))
    val view =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(folder, DocumentsContract.Document.MIME_TYPE_DIR)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (!started(context, view)) {
        started(context, Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

// No app for it, or one that will not take the Uri from this app: never a crash.
private fun started(
    context: Context,
    intent: Intent,
): Boolean =
    try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

/**
 * What the finished notification's "Open folder" starts, so a missing Files app can be caught: a PendingIntent straight
 * to it could not be. Shows nothing. Not exported: only this app's own PendingIntents reach it.
 */
class OpenFolderActivity : Activity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withAppLook())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openReceivedFolder(this, intent.getStringExtra(TOP).orEmpty())
        finish()
    }

    companion object {
        const val TOP = "top"
    }
}
