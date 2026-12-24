package me.akshitbansal.edgepad.screens

import android.os.Handler
import android.os.Looper
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.link.MacroFolder
import me.akshitbansal.edgepad.link.MacroPages
import me.akshitbansal.edgepad.link.SearchDebounce

/**
 * The macro grid of a laptop that pages its list (FEATURE macrolist on both ends), up to a thousand macros: a search
 * button beside the folder chips ([MacroSearch]) over [DeckPage.showLazy]'s pages. The laptop filters by the search
 * and sends a page at a time, so only the page showing and the next are asked for, and only the pictures of the tiles
 * showing. A tile's tag is the macro's index in
 * the laptop's whole list, which is all a tap sends. The folder chips are the first-15 grid's ([FolderChips]), but here
 * the laptop filters by the folder chosen too. The stored order is the first-15 grid's; here the order is the laptop's.
 */
class MacroListScreen(
    private val ui: Ui,
    settings: Settings,
    /** The laptop's key, for what is kept per laptop. */
    laptop: String,
    private val pages: MacroPages,
    private val icon: (Int) -> ByteArray?,
    private val isOpen: (Int) -> Boolean,
    labels: Boolean,
    /** Sends a TEXT 53 payload. */
    private val ask: (String) -> Unit,
    /** Asks for the pictures of these macro indexes (TEXT 56). */
    private val askIcons: (List<Int>) -> Unit,
    onRun: (index: Int) -> Unit,
    onClose: (index: Int) -> Unit,
    onSettings: () -> Unit,
    onIconSide: (Int) -> Unit,
    /** TEXT 45: the laptop's folders; empty from a laptop without them, which shows no chips. */
    private val folders: () -> List<MacroFolder>,
    /** Launch all on a scene: its folder number, 1 up. */
    onScene: (Int) -> Unit,
    /** Null unless the laptop can list its apps; the empty state then offers it, as the first-15 grid's does. */
    private val onAddFromLaptop: (() -> Unit)? = null,
    onBack: () -> Unit,
) {
    private val perPage = settings.macrosPerPage

    /** The count the pages were drawn for: a page that changes it draws them again, any other only fills them. */
    private var drawnCount = -1

    /** The last pictures asked for, so a redraw of the same page does not ask again. */
    private var iconsAsked: List<Int> = emptyList()

    private val handler = Handler(Looper.getMainLooper())
    private val debounce =
        SearchDebounce({ run, ms -> handler.postDelayed(run, ms) }, handler::removeCallbacks, ::searched)

    private val chips = FolderChips(ui, ::chosen, onScene, settings.sceneIcons, laptop, pages.folder)

    private val search =
        MacroSearch(ui, chips.view, pages.query, debounce::typed) {
            debounce.stop()
            searched("")
        }

    private val page =
        DeckPage(
            ui,
            settings,
            MACRO_DECK,
            title = ui.string(R.string.macros_title),
            backLabel = ui.string(R.string.back_to_surface),
            onBack = onBack,
            labels = labels,
            empty = ::emptyState,
            onSettings = onSettings,
            perPage = perPage,
            rows = settings.macroRows.takeIf { it != Settings.AUTO_MACRO_ROWS },
            header = search.view,
            fitsKeyboard = true,
            onIconSide = onIconSide,
            onPageShown = ::pageShown,
            onTap = { tile -> onRun(tile.tag) },
            onClose = { tile -> onClose(tile.tag) },
        )

    val view = page.view

    init {
        chips.show(folders())
        pages.choose(chips.selected)
        draw()
    }

    /** TEXT 45: the chips follow the laptop's folders; a chosen folder now gone falls back to All. */
    fun foldersChanged() {
        chips.show(folders())
        chosen(chips.selected)
    }

    /** TEXT 54 for the search shown arrived. */
    fun pageArrived() {
        if (pages.total == drawnCount) return page.refreshLazy()
        draw()
        // What a search or a folder found is nowhere a screen reader would look by itself.
        if (pages.query.isNotEmpty() || pages.folder != 0) {
            page.say(
                if (pages.total == 0) {
                    ui.string(R.string.macros_no_match)
                } else {
                    ui.string(R.string.macros_results, pages.total)
                },
            )
        }
    }

    /** TEXT 5: the laptop's list changed, and its places were let go with it. */
    fun listChanged() {
        iconsAsked = emptyList()
        draw()
    }

    /** The laptop finished sending macro [index]'s picture. */
    fun iconArrived(index: Int) {
        page.setPicture(index, iconDrawable(ui, icon(index)) ?: return)
    }

    /** The laptop said which macros' apps are open: the tiles showing take their crosses. */
    fun openChanged() = page.refreshLazy()

    /** The screen is going: a search still waiting is not sent. */
    fun stop() {
        debounce.stop()
        search.stop()
    }

    /** System Back: closes an open search first. False when there was none. */
    fun closeSearch(): Boolean = search.close()

    private fun draw() {
        drawnCount = pages.total
        page.showLazy(pages.total.coerceAtLeast(0), ::tile)
        // Nothing is drawn to say which places show until the first page is here.
        if (pages.total < 0) fetch(0 until perPage)
    }

    private fun searched(text: String) {
        if (pages.search(text)) refilter()
    }

    /** A folder chip chosen, 0 for All: the laptop filters by it. */
    private fun chosen(number: Int) {
        if (pages.choose(number)) refilter()
    }

    private fun refilter() {
        iconsAsked = emptyList()
        draw()
    }

    /** The page now showing: its places and the next page's are fetched, and its missing pictures asked for. */
    private fun pageShown(places: IntRange) {
        fetch(places.first..places.last + perPage)
        val missing = places.mapNotNull { pages.entry(it)?.index }.filter { icon(it) == null }
        if (missing.isEmpty() || missing == iconsAsked) return
        iconsAsked = missing
        askIcons(missing)
    }

    private fun fetch(places: IntRange) {
        pages.ask(places)?.let(ask)
    }

    private fun tile(place: Int): DeckTile? {
        val entry = pages.entry(place) ?: return null
        val decoded = iconDrawable(ui, icon(entry.index))
        val glyph = if (decoded == null) macroGlyph(ui, entry.kind) else null
        return DeckTile(
            key = entry.index.toString(),
            label = entry.name,
            tag = entry.index,
            picture = decoded ?: glyph,
            closable = isOpen(entry.index),
            named = glyph != null,
        )
    }

    private fun emptyState(holder: LinearLayout) {
        val title =
            when {
                pages.total < 0 -> R.string.macros_loading
                pages.query.isNotEmpty() || pages.folder != 0 -> R.string.macros_no_match
                else -> R.string.macros_empty_title
            }
        val column = macroEmpty(ui, holder, title)
        // A quick answer replaces "Loading" before it shows, so a search does not flash it on every keystroke.
        if (title == R.string.macros_loading) {
            for (at in 0 until holder.childCount) {
                val part = holder.getChildAt(at)
                part.alpha = 0f
                part.postDelayed({ part.alpha = 1f }, LOADING_AFTER_MS)
            }
        }
        if (title != R.string.macros_empty_title) return
        onAddFromLaptop?.let { open ->
            column.add(ui.button(ui.string(R.string.apps_add_from_laptop), Ui.Style.FILLED, open), Space.XL)
        }
    }

    private companion object {
        const val LOADING_AFTER_MS = 300L
    }
}
