package me.akshitbansal.edgepad.link.xfer

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.MediaStore
import me.akshitbansal.edgepad.link.PublicFiles
import me.akshitbansal.edgepad.link.SaveAccess
import java.io.File
import java.io.IOException
import java.io.InputStream

/** A published file as it is now: its length, when it was last written, and its bytes. */
class SavedFile(
    val size: Long,
    val modified: Long,
    val open: () -> InputStream?,
)

/** Where a transfer's bytes wait and where they end up. A fake in the tests, [AndroidXferStore] on a phone. */
interface XferStore {
    /** Bytes a transfer may use, counting that the part and the published copy exist together for a moment. */
    fun freeBytes(): Long

    /** The part file for a file of this name and size: the same one for the same pair, so a resume finds it. */
    fun part(
        name: String,
        size: Long,
    ): File

    /** Deletes parts, and their sidecars, last written before [cutoffMs]. */
    fun purge(cutoffMs: Long)

    /**
     * Copies [part] under a name that clashes with nothing, then deletes it: into the [folder] path (`Top/sub`) under
     * the save location for a file of a folder, else into the save location itself. The name used, or null on failure.
     */
    fun publish(
        part: File,
        name: String,
        folder: String?,
    ): String?

    /** The file [publish] left as [name] in [folder], or null when it is not there. */
    fun saved(
        name: String,
        folder: String?,
    ): SavedFile? = null

    /** Whether a file or a folder called [name] is in the save location already, so a new folder is named around it. */
    fun folderTaken(name: String): Boolean
}

/**
 * Parts in the app-private `incoming` folder, one subfolder a laptop ([from]), so two laptops sending a file of one
 * name and size never write into one part; the file itself in Download/Edgepad through MediaStore, at the end.
 * Android 9 writes there itself ([PublicFiles]), asking for storage as the first file starts to arrive.
 */
class AndroidXferStore(
    private val context: Context,
    from: String,
) : XferStore {
    private val incoming = File(context.filesDir, "incoming")
    private val parts = File(incoming, from.filter { it.isLetterOrDigit() })

    override fun freeBytes(): Long = StatFs(context.filesDir.path).availableBytes / 2

    override fun part(
        name: String,
        size: Long,
    ): File {
        if (!parts.isDirectory && !parts.mkdirs()) throw IOException("No incoming folder")
        SaveAccess.ask(context, tapped = false)
        return File(parts, "$name.$size${XferLimits.PARTIAL_EXTENSION}")
    }

    override fun purge(cutoffMs: Long) {
        val sidecar = XferLimits.PARTIAL_EXTENSION + PartSidecar.EXTENSION
        // Every laptop's, and what an earlier version left beside them.
        incoming
            .walkTopDown()
            .maxDepth(2)
            .filter { it.isFile && (it.name.endsWith(XferLimits.PARTIAL_EXTENSION) || it.name.endsWith(sidecar)) }
            .filter { it.lastModified() < cutoffMs }
            .forEach { it.delete() }
    }

    override fun publish(
        part: File,
        name: String,
        folder: String?,
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return moveIn(part, name, folder)
        val resolver = context.contentResolver
        // MediaStore makes the folders of a relative path as it inserts, and only ever under Download.
        val path = pathOf(folder)
        val final = SafeName.unique(name) { taken(it, path) }
        val values =
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, final)
                put(MediaStore.MediaColumns.RELATIVE_PATH, path)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val out = resolver.openOutputStream(uri) ?: throw IOException("No output stream")
            out.use { sink -> part.inputStream().use { it.copyTo(sink, XferLimits.BUFFER_BYTES) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            part.delete()
            // MediaStore renames a clash `taken` cannot see (a file of an earlier install): report the name it kept.
            displayName(uri) ?: final
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            null
        } catch (e: RuntimeException) {
            resolver.delete(uri, null, null)
            null
        }
    }

    // On the thread that saves, so the answer to Android's question can be waited for.
    private fun moveIn(
        part: File,
        name: String,
        folder: String?,
    ): String? {
        if (!SaveAccess.await(context)) return null
        return try {
            PublicFiles.publish(context, part, pathOf(folder), name)
        } catch (e: IOException) {
            null
        }
    }

    private fun pathOf(folder: String?): String = if (folder == null) FOLDER else "$FOLDER/$folder"

    private fun displayName(uri: Uri): String? =
        context.contentResolver
            .query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }

    override fun saved(
        name: String,
        folder: String?,
    ): SavedFile? {
        val path = pathOf(folder)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val file = File(PublicFiles.folder(path), name).takeIf { it.isFile } ?: return null
            return SavedFile(file.length(), file.lastModified()) { file.inputStream() }
        }
        return context.contentResolver
            .query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                ),
                "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
                arrayOf(name, "$path/"),
                null,
            )?.use {
                if (!it.moveToFirst()) return null
                val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, it.getLong(0))
                SavedFile(it.getLong(1), it.getLong(2)) { context.contentResolver.openInputStream(uri) }
            }
    }

    override fun folderTaken(name: String): Boolean = taken(name, FOLDER) || anyUnder("$FOLDER/$name/")

    private fun taken(
        name: String,
        path: String,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return File(PublicFiles.folder(path), name).exists()
        return context.contentResolver
            .query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
                arrayOf(name, "$path/"),
                null,
            )?.use { it.count > 0 } ?: false
    }

    // Any file at or under [path]: a LIKE on the relative path, its own wildcards escaped (an underscore is common).
    private fun anyUnder(path: String): Boolean {
        // On Android 9 the folder itself is there to be seen, by [taken].
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val pattern = path.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%"
        return context.contentResolver
            .query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? ESCAPE '!'",
                arrayOf(pattern),
                null,
            )?.use { it.count > 0 } ?: false
    }

    private companion object {
        const val FOLDER = "Download/Edgepad"
    }
}
