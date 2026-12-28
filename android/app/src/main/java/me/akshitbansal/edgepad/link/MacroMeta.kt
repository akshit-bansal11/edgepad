package me.akshitbansal.edgepad.link

/** What a macro does when run, from TEXT MACRO_INFO. A letter this build does not know reads as [OPEN]. */
enum class MacroKind(
    val letter: Char,
) {
    /** Opens an app, a file, a folder or a link. */
    OPEN('a'),

    /** Presses a key combination. */
    SHORTCUT('k'),

    /** Types saved text. The text itself never leaves the laptop. */
    TEXT('t'),

    /** Runs a command line. The line itself never leaves the laptop. */
    COMMAND('c'),
    ;

    companion object {
        fun of(letter: Char): MacroKind = entries.firstOrNull { it.letter == letter } ?: OPEN
    }
}

/** One macro slot's kind and folder: [folder] is 1..[MacroMeta.MAX_FOLDERS], or 0 for none. */
data class MacroInfo(
    val kind: MacroKind,
    val folder: Int,
)

/** One of the laptop's macro folders. A [scene] can launch all its macros at once. */
data class MacroFolder(
    val name: String,
    val scene: Boolean,
)

/** The macro and player frames of a laptop that named [me.akshitbansal.edgepad.protocol.Feature.MACRO_FOLDERS]. */
object MacroMeta {
    /** The most folders a laptop keeps. */
    const val MAX_FOLDERS = 12

    /** The most macro indexes one folder carries in TEXT 67. */
    const val PREVIEW_PER_FOLDER = 4

    /**
     * TEXT 44, "a0/k2/t12": per macro slot in TEXT 5 order, a kind letter then a folder number. A folder past
     * [MAX_FOLDERS] or unreadable reads as none, and the slot keeps its place so every later slot keeps its own.
     */
    fun info(text: String): List<MacroInfo> {
        if (text.isEmpty()) return emptyList()
        return text
            .split('/')
            .take(LaptopState.MACRO_SLOTS)
            .map { entry ->
                val kind = entry.firstOrNull()?.let(MacroKind::of) ?: MacroKind.OPEN
                val folder = entry.drop(1).toIntOrNull()?.takeIf { it in 1..MAX_FOLDERS } ?: 0
                MacroInfo(kind, folder)
            }
    }

    /**
     * TEXT 45: one line per folder, `f<name>` or `s<name>` for a scene, at most [MAX_FOLDERS]; empty for none. A
     * folder's number is its line's place from 1, so an odd line still holds its place rather than being dropped.
     */
    fun folders(text: String): List<MacroFolder> {
        if (text.isEmpty()) return emptyList()
        return text
            .split('\n')
            .take(MAX_FOLDERS)
            .map { line -> MacroFolder(line.drop(1).trim(), line.firstOrNull() == 's') }
    }

    /**
     * TEXT 67, "0,2,4,6//5": per folder in TEXT 45 order, up to [PREVIEW_PER_FOLDER] whole-list macro indexes joined by
     * `,`, folders joined by `/`, at most [MAX_FOLDERS]. Empty text gives an empty list; an empty field gives an empty
     * list for that folder. Bad or out-of-range indexes are ignored.
     */
    fun preview(text: String): List<List<Int>> {
        if (text.isEmpty()) return emptyList()
        return text
            .split('/')
            .take(MAX_FOLDERS)
            .map { field ->
                if (field.isEmpty()) {
                    emptyList()
                } else {
                    field
                        .split(',')
                        .mapNotNull { entry ->
                            entry.toIntOrNull()?.takeIf { it in 0 until LaptopState.MACRO_SLOTS_MAX }
                        }
                        .take(PREVIEW_PER_FOLDER)
                }
            }
    }

    /** TEXT 47, "index/count": the player shown among the open ones. Null for anything else. */
    fun players(text: String): Pair<Int, Int>? {
        val parts = text.split('/')
        if (parts.size != 2) return null
        val index = parts[0].toIntOrNull() ?: return null
        val count = parts[1].toIntOrNull() ?: return null
        return if (count >= 0 && index >= 0 && (count == 0 || index < count)) index to count else null
    }
}
