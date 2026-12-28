package me.akshitbansal.edgepad.link

/** One macro of a TEXT 54 page. [index] is its place in the laptop's whole list, which TEXT 55 and 56 name. */
data class MacroEntry(
    val kind: MacroKind,
    val folder: Int,
    val index: Int,
    val name: String,
)

/**
 * The paged macro list of a laptop that pages it (FEATURE macrolist on both ends): the places fetched so far of the
 * list as the laptop filtered it by [folder] and [query]. Places are fetched on demand, one TEXT 53 at a time, and only
 * those near the page showing are kept, so the phone holds a few pages of names however long the list is. Plain Kotlin,
 * touched on the UI thread only.
 */
class MacroPages {
    /** The search the places belong to; empty for the whole list. */
    var query = ""
        private set

    /** The folder the places belong to, its number as TEXT 45 lists it, 1 up; 0 for all, [HOME] for home. */
    var folder = 0
        private set

    /** How many macros match [folder] and [query], or -1 until the laptop has answered an ask for them. */
    var total = -1
        private set

    /** The folder or scene open on the macro screen, 1 up; 0 for none. Kept here so a redrawn screen keeps it. */
    var openFolder = 0

    /** The page of the macro screen, outside any folder or search, to return to. */
    var homePage = 0

    private val entries = HashMap<Int, MacroEntry>()

    // Every kind read from this list: a folder's members keep theirs after their page is let go.
    private val kinds = HashMap<Int, MacroKind>()

    /** The kind of macro [index], if a page holding it has been here. */
    fun kindOf(index: Int): MacroKind? = kinds[index]

    /** The indexes of the macros at the places held now. */
    fun indexes(): List<Int> = entries.values.map { it.index }

    // The folder and query of each ask not answered yet, oldest first. The laptop answers in order, so a page whose ask
    // was for another filter is told apart and dropped.
    private val waiting = ArrayDeque<String>()

    // The filter whose last page could not be read; nothing more is asked for it.
    private var unreadable: String? = null

    /** What tells one ask's filter from another's. */
    private val filter
        get() = "$folder/$query"

    fun entry(place: Int): MacroEntry? = entries[place]

    /** A new link, or a changed list: every place fetched is stale. The search and the folder stay. */
    fun forget() {
        kinds.clear()
        entries.clear()
        total = -1
        waiting.clear()
        unreadable = null
    }

    /** A new search, cut to what TEXT 53 carries. False when it is the one already shown. */
    fun search(text: String): Boolean {
        val cut = capped(text)
        if (cut == query) return false
        query = cut
        unreadable = null
        entries.clear()
        total = -1
        return true
    }

    /** A folder chip chosen, 0 for All. False when it is the one already shown. */
    fun choose(number: Int): Boolean {
        if (number == folder) return false
        folder = number
        unreadable = null
        entries.clear()
        total = -1
        return true
    }

    /**
     * The TEXT 53 payload that fetches the first place of [places] not here yet, or null when every one is here or past
     * the end, or an ask for this search is still out. Places far from [places] are let go first.
     */
    fun ask(places: IntRange): String? {
        if (filter in waiting || filter == unreadable) return null
        entries.keys.removeAll { it < places.first - KEEP_AROUND || it > places.last + KEEP_AROUND }
        val start = places.firstOrNull { it !in entries && (total < 0 || it < total) } ?: return null
        waiting.addLast(filter)
        return askText(start, folder, query)
    }

    /** TEXT 54. True when it was a page for the search shown, so the grid should redraw. */
    fun take(text: String): Boolean {
        val asked = waiting.removeFirstOrNull() ?: return false
        if (asked != filter) return false
        if (read(text)) return true
        // An unreadable page would be asked for again at once, for ever: this search is let be until it changes.
        unreadable = filter
        return false
    }

    private fun read(text: String): Boolean {
        val parts = text.split('/', limit = PAGE_FIELDS)
        if (parts.size != PAGE_FIELDS) return false
        val start = parts[0].toIntOrNull()?.takeIf { it in 0 until LaptopState.MACRO_SLOTS_MAX } ?: return false
        val count = parts[1].toIntOrNull()?.takeIf { it in 0..LaptopState.MACRO_SLOTS_MAX } ?: return false
        val lines = if (parts[2].isEmpty()) emptyList() else parts[2].split('\n')
        val read = lines.mapNotNull(::parseEntry)
        // One unreadable entry would shift every later one onto the wrong place, so the page goes whole or not at all.
        if (read.size != lines.size) return false
        total = count
        read.forEachIndexed { at, entry ->
            entries[start + at] = entry
            kinds[entry.index] = entry.kind
        }
        return true
    }

    companion object {
        /** Folder value meaning every macro not in a plain folder (no folder, or a scene folder); `h` on the wire. */
        const val HOME = -1

        /** The longest search TEXT 53 carries, in code points. */
        const val MAX_QUERY = 40

        /** The most indexes one TEXT 56 names. */
        const val MAX_ICON_ASK = 40

        /** Places kept either side of the pages showing: about 200 names at most. */
        private const val KEEP_AROUND = 100

        /** "start/total/entries". */
        private const val PAGE_FIELDS = 3

        /** TEXT 53: "start/folder/query", folder 0 for all, [HOME] (`h`) for home. */
        fun askText(
            start: Int,
            folder: Int,
            query: String,
        ): String = "$start/${if (folder == HOME) "h" else folder}/$query"

        /** TEXT 55: "i" runs macro i of the whole list, "xi" closes its windows. */
        fun runText(
            index: Int,
            close: Boolean,
        ): String = if (close) "x$index" else "$index"

        /** TEXT 56: "side/i,i,...", the first [MAX_ICON_ASK] of [indexes]. */
        fun iconsText(
            side: Int,
            indexes: List<Int>,
        ): String = "$side/" + indexes.take(MAX_ICON_ASK).joinToString(",")

        fun capped(text: String): String {
            if (text.codePointCount(0, text.length) <= MAX_QUERY) return text
            return text.substring(0, text.offsetByCodePoints(0, MAX_QUERY))
        }

        /** "k2/17", a tab, then the name. Null for anything else. */
        private fun parseEntry(line: String): MacroEntry? {
            val slash = line.indexOf('/')
            val tab = line.indexOf('\t')
            if (slash < 1 || tab < slash) return null
            val index = line.substring(slash + 1, tab).toIntOrNull() ?: return null
            if (index !in 0 until LaptopState.MACRO_SLOTS_MAX) return null
            val folder = line.substring(1, slash).toIntOrNull()?.takeIf { it in 1..MacroMeta.MAX_FOLDERS } ?: 0
            return MacroEntry(MacroKind.of(line[0]), folder, index, line.substring(tab + 1))
        }
    }
}

/**
 * Fast typing sends one search: each change restarts the wait, and only the text standing when it ends goes. [post]
 * and [cancel] are a Handler's in the app and a fake in tests; nothing is pending once [stop] has run.
 */
class SearchDebounce(
    private val post: (Runnable, Long) -> Unit,
    private val cancel: (Runnable) -> Unit,
    private val fire: (String) -> Unit,
) {
    private var latest = ""
    private val go = Runnable { fire(latest) }

    fun typed(text: String) {
        latest = text
        cancel(go)
        post(go, DELAY_MS)
    }

    fun stop() = cancel(go)

    companion object {
        const val DELAY_MS = 300L
    }
}
