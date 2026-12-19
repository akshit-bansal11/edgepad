package me.akshitbansal.edgepad.link.xfer

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

/**
 * One file to send: its document and, for a file of a folder, the name the laptop gets (`Top/sub/file`). The files
 * of one folder share one [announce], the TEXT 50 XFER_FOLDER that goes just before whichever of them goes first: the
 * first in the list may be too big or unreadable.
 */
data class SendItem(
    val uri: Uri,
    val wireName: String? = null,
    val announce: FolderNotice? = null,
)

/** The TEXT 50 payload of one folder. [sent] once it has gone out: the laptop starts a new folder at each one. */
class FolderNotice(
    val text: String,
) {
    @Volatile var sent = false
}

/** What [FolderWalk.walk] found: the files, and how many entries were left out. [items] is empty when [tooMany]. */
data class FolderPlan(
    val items: List<SendItem>,
    val skipped: Int,
    val tooMany: Boolean,
)

/**
 * Lists the files of a folder the user picked with ACTION_OPEN_DOCUMENT_TREE, through its documents provider: names
 * and sizes only, never a byte of a file. Ordinal name order in each folder, so Try again sends the same order. An
 * empty folder sends nothing, and an entry whose path [WirePath] refuses (too deep, too long) is skipped. The provider
 * shows no symbolic links. Blocks on the provider: never the main thread.
 */
object FolderWalk {
    private val columns =
        arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
        )

    fun walk(
        resolver: ContentResolver,
        tree: Uri,
        maxFiles: Int = WirePath.MAX_FILES,
    ): FolderPlan {
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
        val top =
            SafeName.clean(
                resolver
                    .query(root, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null },
            ) ?: return FolderPlan(emptyList(), 1, false)
        val walk = Walk(resolver, tree, maxFiles)
        walk.visit(rootId, top)
        if (walk.tooMany) return FolderPlan(emptyList(), walk.skipped, true)
        val notice = FolderNotice(FolderAnnouncement(walk.items.size, walk.bytes, top).format())
        return FolderPlan(walk.items.map { it.copy(announce = notice) }, walk.skipped, false)
    }

    private class Entry(
        val id: String,
        val name: String,
        val folder: Boolean,
        val size: Long,
    )

    private class Walk(
        val resolver: ContentResolver,
        val tree: Uri,
        val maxFiles: Int,
    ) {
        val items = mutableListOf<SendItem>()
        var bytes = 0L
        var skipped = 0
        var tooMany = false

        fun visit(
            id: String,
            wire: String,
        ) {
            val entries =
                try {
                    children(id)
                } catch (e: RuntimeException) {
                    // A provider that fails, or takes back its grant, mid-walk: that folder is left out.
                    skipped++
                    return
                }
            for (entry in entries) {
                if (tooMany) return
                // Cleaned as the laptop cleans a single file's name: [WirePath] refuses a colon or a backslash whole.
                val child = SafeName.clean(entry.name)?.let { WirePath.clean("$wire/$it") }
                when {
                    child == null -> {
                        skipped++
                    }

                    entry.folder -> {
                        visit(entry.id, child)
                    }

                    items.size >= maxFiles -> {
                        tooMany = true
                    }

                    else -> {
                        bytes += entry.size
                        items += SendItem(DocumentsContract.buildDocumentUriUsingTree(tree, entry.id), child)
                    }
                }
            }
        }

        private fun children(id: String): List<Entry> {
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
            val found = mutableListOf<Entry>()
            resolver.query(uri, columns, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val childId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val folder = cursor.getString(2) == Document.MIME_TYPE_DIR
                    val size = if (cursor.isNull(SIZE_COLUMN)) 0L else cursor.getLong(SIZE_COLUMN)
                    found += Entry(childId, name, folder, size)
                }
            }
            return found.sortedBy { it.name }
        }
    }

    private const val SIZE_COLUMN = 3
}
