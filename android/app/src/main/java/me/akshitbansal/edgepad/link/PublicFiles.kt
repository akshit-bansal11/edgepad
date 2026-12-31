package me.akshitbansal.edgepad.link

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import me.akshitbansal.edgepad.link.xfer.SafeName
import java.io.File
import java.io.IOException

private const val STAGING = "saving"
private const val PART = ".edgepad-"
private const val STALE_MS = 24L * 60 * 60 * 1000

/**
 * Saving into Downloads, Pictures and Movies on Android 9, which has no scoped storage: a file is written whole where
 * only Edgepad sees it, then moved into place and told to the media scan, so that no half file is ever shown. Needs
 * [SaveAccess]. Android 10 and later go through MediaStore instead and never come here.
 */
object PublicFiles {
    /** [path] from the top of shared storage, as `Download/Edgepad`. */
    @Suppress("DEPRECATION")
    fun folder(path: String): File = File(Environment.getExternalStorageDirectory(), path)

    /** An empty file to write into before [publish]; on shared storage where there is one, so the move is a rename. */
    fun stage(context: Context): File {
        val staging = File(context.getExternalFilesDir(null) ?: context.cacheDir, STAGING)
        if (!staging.isDirectory && !staging.mkdirs()) throw IOException("No staging folder")
        // What a process that died left half-written.
        val old = System.currentTimeMillis() - STALE_MS
        staging.listFiles()?.filter { it.lastModified() < old }?.forEach { it.delete() }
        return File.createTempFile("save", ".tmp", staging)
    }

    /**
     * Moves [source] into [path] under [name], or a name beside it that clashes with nothing, and returns that name.
     * [source] is gone on success and left as it was on failure.
     */
    @Synchronized
    fun publish(
        context: Context,
        source: File,
        path: String,
        name: String,
    ): String {
        val into = folder(path)
        if (!into.isDirectory && !into.mkdirs()) throw IOException("No folder $path")
        into.listFiles()?.filter { it.name.startsWith(PART) }?.forEach { it.delete() }
        val kept = SafeName.unique(name) { File(into, it).exists() }
        val target = File(into, kept)
        if (!source.renameTo(target)) {
            // Another volume: copied under a hidden name, which the gallery does not show, then renamed.
            val part = File.createTempFile(PART, ".part", into)
            try {
                source.copyTo(part, overwrite = true)
                if (!part.renameTo(target)) throw IOException("Could not name $kept")
            } finally {
                part.delete()
            }
            source.delete()
        }
        MediaScannerConnection.scanFile(context.applicationContext, arrayOf(target.path), null, null)
        return kept
    }
}
