package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Runs protocol/macro-list-vectors.txt, which the C# and Swift suites read too, and the paging only this side has. */
class MacroPagingTest {
    @Test
    fun everyVectorHoldsOnThisSide() {
        var ran = 0
        for (line in vectorFile().readLines(Charsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) continue
            val space = line.indexOf(' ')
            val cut = line.indexOf(ARROW)
            val codec = line.substring(0, space)
            val args = line.substring(space + 1, cut)
            val expected = line.substring(cut + ARROW.length)
            if (expected == NONE) continue
            when (codec) {
                "MACROPAGE" -> pageCase(line, args, unescape(expected))
                "MACROASK" -> askCase(line, unescape(args), unescape(expected))
                "MACRORUN" -> runCase(line, args, expected)
                "MACROICONS" -> iconsCase(line, args, expected)
                "MACROPREVIEW" -> previewCase(line, args, field(expected))
                else -> error("unknown codec in $line")
            }
            ran++
        }
        assertTrue("vectors ran: $ran", ran > 20)
    }

    @Test
    fun aKindOutlivesItsPageButNotItsList() {
        val pages = MacroPages()
        pages.ask(0..0)
        assertTrue(pages.take("0/1/k0/7\tCopy"))
        pages.choose(1)
        assertEquals(MacroKind.of('k'), pages.kindOf(7))
        pages.forget()
        assertNull(pages.kindOf(7))
    }

    /** The laptop's page, taken by the phone: every entry lands at its place with its index in the whole list. */
    private fun pageCase(
        line: String,
        args: String,
        payload: String,
    ) {
        val (startText, folderText, queryText, listText) = args.split(" :: ", limit = 4)
        val start = startText.toInt()
        val folder = if (folderText == "h") MacroPages.HOME else folderText.toInt()
        val query = field(queryText)
        val scenes = HashSet<Int>()
        val list =
            if (listText == EMPTY) {
                emptyList()
            } else {
                listText.split(" ;; ").mapIndexed { index, text -> macro(index, text, scenes) }
            }
        val matches =
            list.filter { entry ->
                val inFolder =
                    when (folder) {
                        0 -> true
                        MacroPages.HOME -> entry.folder == 0 || entry.folder in scenes
                        else -> entry.folder == folder
                    }
                inFolder && entry.name.lowercase().contains(query.lowercase())
            }
        val pages = MacroPages()
        pages.search(query)
        pages.choose(folder)

        assertEquals(line, MacroPages.askText(start, folder, query), pages.ask(start..start))
        assertTrue(line, pages.take(payload))
        assertEquals(line, matches.size, pages.total)
        val sent = payload.split('/', limit = 3)[2].let { if (it.isEmpty()) 0 else it.split('\n').size }
        (start until start + sent).forEach { place -> assertEquals(line, matches[place], pages.entry(place)) }
        assertNull(line, pages.entry(start + sent))
    }

    private fun askCase(
        line: String,
        payload: String,
        expected: String,
    ) {
        val (start, folder, query) = expected.split('|', limit = 3)
        val folderNumber = if (folder == "h") MacroPages.HOME else folder.toInt()
        // An empty folder and 0 both ask for all; the phone always sends the number, or h for home.
        val (startText, folderText, rest) = payload.split('/', limit = 3)
        val sent = "$startText/${folderText.ifEmpty { "0" }}/$rest"
        assertEquals(line, sent, MacroPages.askText(start.toInt(), folderNumber, MacroPages.capped(query)))
    }

    private fun runCase(
        line: String,
        payload: String,
        expected: String,
    ) {
        val (verb, index) = expected.split(' ')
        assertEquals(line, payload, MacroPages.runText(index.toInt(), verb == "close"))
    }

    private fun iconsCase(
        line: String,
        payload: String,
        expected: String,
    ) {
        val side = payload.substringBefore('/').toInt()
        val indexes = payload.substringAfter('/').split(',').map(String::toInt)
        assertEquals(line, expected.replace('|', '/'), MacroPages.iconsText(side, indexes))
    }

    private fun previewCase(
        line: String,
        args: String,
        payload: String,
    ) {
        val (countText, listText) = args.split(" :: ", limit = 2)
        val count = countText.toInt()
        val raw = field(listText)
        val wanted =
            if (payload.isEmpty()) {
                emptyList()
            } else {
                val lists = List(count) { ArrayList<Int>() }
                if (raw.isNotEmpty()) {
                    raw.split(',').forEachIndexed { index, numberText ->
                        val folder = numberText.toInt()
                        if (folder in 1..count && lists[folder - 1].size < MacroMeta.PREVIEW_PER_FOLDER) {
                            lists[folder - 1] += index
                        }
                    }
                }
                lists
            }
        assertEquals(line, wanted, MacroMeta.preview(payload))
    }

    @Test
    fun oneAskIsOutAtATime() {
        val pages = MacroPages()

        assertEquals("0/0/", pages.ask(0..14))
        assertNull("the first is still out", pages.ask(0..14))
        assertTrue(pages.take("0/20/a0/0\tMail\na0/1\tNotes"))

        assertEquals("the next missing place", "2/0/", pages.ask(0..14))
    }

    @Test
    fun nothingIsAskedPastTheEnd() {
        val pages = MacroPages()
        pages.ask(0..14)
        pages.take("0/2/a0/0\tMail\na0/1\tNotes")

        assertNull(pages.ask(0..29))
    }

    @Test
    fun aPageForTheOldSearchIsDropped() {
        val pages = MacroPages()
        pages.search("ma")
        assertEquals("0/0/ma", pages.ask(0..14))
        pages.search("mai")
        assertEquals("a new search asks at once", "0/0/mai", pages.ask(0..14))

        assertFalse(pages.take("0/2/a0/0\tMail\na0/3\tGmail"))
        assertTrue(pages.take("0/1/a0/0\tMail"))

        assertEquals(1, pages.total)
    }

    @Test
    fun aPageForTheOldFolderIsDropped() {
        val pages = MacroPages()
        pages.ask(0..14)
        assertTrue(pages.choose(2))
        assertFalse("the same folder again changes nothing", pages.choose(2))
        assertEquals("a new folder asks at once", "0/2/", pages.ask(0..14))

        assertFalse(pages.take("0/3/a0/0\tMail\na2/1\tSave\na0/2\tNotes"))
        assertTrue(pages.take("0/1/a2/1\tSave"))

        assertEquals(1, pages.total)
        assertEquals(MacroEntry(MacroKind.OPEN, 2, 1, "Save"), pages.entry(0))
    }

    @Test
    fun aPageWithOneBadEntryIsDroppedWhole() {
        val pages = MacroPages()
        pages.ask(0..14)

        assertFalse(pages.take("0/2/a0/0\tMail\nnot an entry"))
        assertNull(pages.entry(0))
        assertEquals(-1, pages.total)
    }

    @Test
    fun placesFarFromTheShownPagesAreLetGo() {
        val pages = MacroPages()
        pages.ask(0..14)
        pages.take("0/1000/a0/0\tMail")

        pages.ask(500..514)

        assertNull(pages.entry(0))
    }

    @Test
    fun aSearchIsCutToFortyCodePoints() {
        val game = "\uD83C\uDFAE"
        val long = game.repeat(41)

        assertEquals(game.repeat(40), MacroPages.capped(long))
    }

    @Test
    fun aReconnectAndANewListForgetThePlaces() {
        val state = LaptopState(clock = { 1_000L })
        state.macroPages.ask(0..14)
        assertTrue(state.take(Frame.Text(TextKind.MACRO_PAGE.id, "0/1/k2/0\tSave")))
        assertEquals(MacroEntry(MacroKind.SHORTCUT, 2, 0, "Save"), state.macroPages.entry(0))

        state.forgetFeatures()
        assertNull(state.macroPages.entry(0))

        state.macroPages.ask(0..14)
        state.take(Frame.Text(TextKind.MACRO_PAGE.id, "0/1/k2/0\tSave"))
        state.take(Frame.Text(TextKind.MACROS.id, "Save/Mail"))
        assertNull(state.macroPages.entry(0))
        assertEquals(-1, state.macroPages.total)
    }

    @Test
    fun fastTypingSendsOneSearch() {
        var pending: Runnable? = null
        val sent = ArrayList<String>()
        val debounce =
            SearchDebounce(
                post = { run, _ -> pending = run },
                cancel = { run -> if (pending === run) pending = null },
                fire = { sent += it },
            )

        listOf("m", "ma", "mai", "mail").forEach(debounce::typed)
        pending?.run()

        assertEquals(listOf("mail"), sent)
    }

    @Test
    fun aStoppedDebounceSendsNothing() {
        var pending: Runnable? = null
        val debounce =
            SearchDebounce(
                post = { run, _ -> pending = run },
                cancel = { run -> if (pending === run) pending = null },
                fire = {},
            )

        debounce.typed("mail")
        debounce.stop()

        assertNull(pending)
    }

    @Test
    fun thePhoneNamesBigFilesAndTheMacroList() {
        assertEquals(
            Frame.Text(TextKind.PHONE_FEATURES.id, "bigfiles/macrolist/folders/autolock/wake/xferstop"),
            PhoneFeatures.frame(),
        )
        assertTrue(PhoneFeatures.on(Feature.MACRO_LIST, setOf(Feature.MACRO_LIST)))
        assertFalse("a 5.4 laptop keeps the first-15 grid", PhoneFeatures.on(Feature.MACRO_LIST, emptySet()))
    }

    /** "kind folder name", the macro at [index] of the laptop's whole list. A trailing `s` marks a scene folder. */
    private fun macro(
        index: Int,
        text: String,
        scenes: MutableSet<Int>,
    ): MacroEntry {
        val (kind, folderToken, name) = text.split(' ', limit = 3)
        val isScene = folderToken.endsWith('s')
        val folder = (if (isScene) folderToken.dropLast(1) else folderToken).toInt()
        if (isScene && folder >= 1) scenes += folder
        return MacroEntry(KINDS.getValue(kind), folder, index, unescape(name))
    }

    private fun field(text: String): String = if (text == EMPTY) "" else unescape(text)

    private fun unescape(text: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c != '\\') {
                out.append(c)
                i++
                continue
            }
            if (text[i + 1] == 'u') {
                val end = text.indexOf('}', i)
                out.appendCodePoint(text.substring(i + 3, end).toInt(16))
                i = end + 1
                continue
            }
            out.append(
                when (text[i + 1]) {
                    't' -> '\t'
                    'n' -> '\n'
                    '\\' -> '\\'
                    else -> error("bad escape in $text")
                },
            )
            i += 2
        }
        return out.toString()
    }

    private fun vectorFile(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "protocol/macro-list-vectors.txt")
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("protocol/macro-list-vectors.txt was not found above ${File("").absolutePath}")
    }

    private companion object {
        const val ARROW = " => "
        const val NONE = "<none>"
        const val EMPTY = "<empty>"
        val KINDS =
            mapOf(
                "open" to MacroKind.OPEN,
                "shortcut" to MacroKind.SHORTCUT,
                "text" to MacroKind.TEXT,
                "command" to MacroKind.COMMAND,
            )
    }
}
