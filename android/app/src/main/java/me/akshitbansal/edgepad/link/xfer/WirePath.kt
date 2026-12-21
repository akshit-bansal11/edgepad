package me.akshitbansal.edgepad.link.xfer

import java.util.concurrent.ConcurrentHashMap

/**
 * The relative path of a file inside a folder the other device sends: `Top/sub/file.txt` in the XFER_BEGIN name. It
 * comes from the other device, so it is untrusted; this is the one place it is made safe. The WIREPATH cases of
 * protocol/transfer-vectors.txt pin it, and the C# and Swift versions read the same file.
 */
object WirePath {
    /** The most segments, the file's own name included. */
    const val MAX_SEGMENTS = 16

    /** The most UTF-8 bytes of the whole path: the XFER_BEGIN name the wire itself allows. */
    const val MAX_BYTES = 247

    /** The most files one folder may hold, on the sending and the receiving side alike. */
    const val MAX_FILES = 20_000

    /**
     * The path with every segment made a safe file name ([SafeName.clean]), or null when it is refused: empty, over
     * [MAX_BYTES] or [MAX_SEGMENTS], a segment that is empty, `.` or `..` (so a leading, trailing or doubled `/`
     * too), a segment with a colon (a drive letter), a backslash or a control character, or one that is a Windows
     * device name or nothing once cleaned.
     */
    fun clean(wire: String?): String? {
        if (wire.isNullOrEmpty() || wire.toByteArray(Charsets.UTF_8).size > MAX_BYTES) return null
        val segments = wire.split('/')
        if (segments.size > MAX_SEGMENTS) return null
        val cleaned = mutableListOf<String>()
        for (raw in segments) {
            if (raw == "" || raw == "." || raw == "..") return null
            if (raw.any { it == ':' || it == '\\' || Character.isISOControl(it) }) return null
            cleaned += SafeName.clean(raw) ?: return null
        }
        return cleaned.joinToString("/")
    }
}

/**
 * Where the folders arriving from one laptop go. Kept past the link: the laptop's Try again after a lost link does not
 * announce a folder a second time, and its files belong in the folder already made here. Every folder is kept, not only
 * the last: Try again can send a file of an earlier one after a later one was announced.
 */
class FolderPlaces {
    /**
     * By the name on the wire (the first segment). A folder announced over a cap is kept as full, so refused. The files
     * are counted when saved, so one tried again is not counted twice.
     */
    internal val tops = ConcurrentHashMap<String, Top>()

    /** The name a folder was given here, and the files taken. */
    internal class Top(
        val local: String,
        val files: Int,
    )
}

/**
 * TEXT 50 XFER_FOLDER, `files/bytes/name`: what a sender promises about the folder whose files follow. The counts are
 * a promise; the receiver enforces its own caps. [name] is the top folder's name, a safe single segment.
 */
data class FolderAnnouncement(
    val files: Int,
    val bytes: Long,
    val name: String,
) {
    /** The payload of the TEXT frame. */
    fun format(): String = "$files/$bytes/$name"

    companion object {
        /** Null for anything but two plain decimal numbers and one safe folder name without a `/`. */
        fun parse(value: String?): FolderAnnouncement? {
            val parts = value?.split('/', limit = 3)
            if (parts == null || parts.size != 3 || '/' in parts[2]) return null
            val files = parts[0].takeIf(::digits)?.toIntOrNull() ?: return null
            val bytes = parts[1].takeIf(::digits)?.toLongOrNull() ?: return null
            val name = WirePath.clean(parts[2]) ?: return null
            return FolderAnnouncement(files, bytes, name)
        }

        private fun digits(text: String): Boolean = text.isNotEmpty() && text.all { it in '0'..'9' }
    }
}
