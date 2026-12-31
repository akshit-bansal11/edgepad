package me.akshitbansal.edgepad.screens

import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.link.MacroFolder
import me.akshitbansal.edgepad.link.MacroPages
import me.akshitbansal.edgepad.link.MacroPlaces
import me.akshitbansal.edgepad.link.SearchDebounce

/**
 * The macro grid of a laptop that pages its list (FEATURE macrolist on both ends), up to a thousand macros: scenes,
 * folders and single macros in one grid ([MacroPlaces]) over [DeckPage.showLazy]'s pages, with a search in the bar
 * ([MacroSearch]). The laptop filters by the search or the folder and sends a page at a time, so only the page showing
 * and the next are asked for, and only the pictures of the tiles showing. A macro tile's tag is its index in the
 * laptop's whole list, which is all a tap sends; a folder's or scene's is its number below zero. The order is the
 * laptop's.
 */
class MacroListScreen(
    private val ui: Ui,
    private val settings: Settings,
    /** The laptop's key, for what is kept per laptop. */
    private val laptop: String,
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
    /** TEXT 45: the laptop's folders; empty from a laptop without them. */
    private val folders: () -> List<MacroFolder>,
    /** TEXT 67: the first macros of each folder, in TEXT 45 order. */
    private val preview: () -> List<List<Int>>,
    /** Launch all on a scene: its folder number, 1 up. */
    private val onScene: (Int) -> Unit,
    /** Null unless the laptop can list its apps; the empty state then offers it, as the first-15 grid's does. */
    private val onAddFromLaptop: (() -> Unit)? = null,
    private val onBack: () -> Unit,
) {
    private val perPage = settings.macrosPerPage

    /** The name of the folder open, to close it when the laptop's folders no longer have it at that number. */
    private var openName = folders().getOrNull(pages.openFolder - 1)?.name

    /** The page showing. */
    private var current = 0

    /** How many groups and matches the pages were drawn for: a change draws them again, else they are only filled. */
    private var drawnFor: Pair<Int, Int>? = null

    /** The places of the page showing. */
    private var showing = IntRange.EMPTY

    /** The pictures already asked for, and the last of the latest ask, whose arrival asks for any left over. */
    private val asked = HashSet<Int>()
    private var lastAsked = -1

    private var sceneSheet: SceneSheet? = null

    /** The number and name of the scene [sceneSheet] is for. */
    private var sheetFor: Pair<Int, String>? = null

    private val handler = Handler(Looper.getMainLooper())
    private val debounce =
        SearchDebounce({ run, ms -> handler.postDelayed(run, ms) }, handler::removeCallbacks, ::searched)

    private val search =
        MacroSearch(ui, pages.query, debounce::typed) {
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
            onBack = ::leave,
            labels = labels,
            empty = ::emptyState,
            onSettings = onSettings,
            perPage = perPage,
            rows = settings.macroRows.takeIf { it != Settings.AUTO_MACRO_ROWS },
            fitsKeyboard = true,
            action = search.button,
            onIconSide = onIconSide,
            onPageShown = ::pageShown,
            onTap = { tile -> if (tile.group) tapped(-tile.tag) else onRun(tile.tag) },
            onClose = { tile -> onClose(tile.tag) },
        )

    val view = page.view

    init {
        search.attach(page.navBar)
        dropMissingFolder()
        choose()
        draw()
    }

    /** TEXT 45 and 67: the groups follow the laptop's folders; an open folder now gone is closed. */
    fun foldersChanged() {
        dropMissingFolder()
        // The sheet acts by number: once another folder has it, the sheet goes.
        sheetFor?.let { (number, name) ->
            val now = folders().getOrNull(number - 1)
            if (now?.name != name || !now.scene) sceneSheet?.dismiss()
        }
        if (choose()) asked.clear()
        draw()
    }

    /** TEXT 54 for the places shown arrived. */
    fun pageArrived() {
        if (groups().size to pages.total == drawnFor) return page.refreshLazy()
        draw()
        // What a search found is nowhere a screen reader would look by itself.
        if (pages.query.isEmpty()) return
        page.say(
            if (pages.total == 0) {
                ui.string(R.string.macros_no_match)
            } else {
                ui.string(R.string.macros_results, pages.total)
            },
        )
    }

    /** TEXT 5: the laptop's list changed, and its places were let go with it. */
    fun listChanged() {
        asked.clear()
        draw()
    }

    /** The laptop finished sending macro [index]'s picture. */
    fun iconArrived(index: Int) {
        // It is here: were it dropped from the cache later, it is asked for again.
        asked.remove(index)
        iconDrawable(ui, icon(index))?.let { page.setPicture(index, it) }
        groups().filter { index in members(it) }.forEach { page.setPicture(-it, picture(it)) }
        if (index == lastAsked) askMissing()
    }

    /** The laptop said which macros' apps are open: which tiles offer Close follows, with nothing drawn again. */
    fun openChanged() = page.setOpen(pages.indexes().filter(isOpen).toSet())

    /** The screen is going: a search still waiting is not sent. */
    fun stop() {
        debounce.stop()
        search.stop()
        sceneSheet?.dismiss()
    }

    /** System Back: closes an open search, then an open folder. False when there was neither. */
    fun goBack(): Boolean = search.close() || closeFolder()

    private fun leave() {
        if (!closeFolder()) onBack()
    }

    private fun groups(): List<Int> = MacroPlaces.shown(pages.folder, folders())

    private fun members(number: Int): List<Int> = preview().getOrNull(number - 1).orEmpty()

    /** Asks the laptop for what the search and the open folder now call for. False when that did not change. */
    private fun choose(): Boolean {
        val changed = pages.choose(MacroPlaces.folder(pages.query, pages.openFolder))
        current = if (pages.folder == MacroPages.HOME) pages.homePage else 0
        return changed
    }

    private fun dropMissingFolder() {
        if (pages.openFolder > 0 && folders().getOrNull(pages.openFolder - 1)?.name != openName) pages.openFolder = 0
    }

    private fun open(number: Int) {
        val folder = folders().getOrNull(number - 1) ?: return
        pages.openFolder = number
        openName = folder.name
        refilter()
        page.say(spoken(folder))
        page.focusBack()
    }

    private fun closeFolder(): Boolean {
        val number = pages.openFolder
        if (number == 0) return false
        pages.openFolder = 0
        refilter()
        page.focus(-number)
        return true
    }

    private fun spoken(folder: MacroFolder): String = ui.string(label(folder), folder.name)

    private fun label(folder: MacroFolder): Int =
        if (folder.scene) R.string.macros_scene_chip else R.string.macros_folder_tile

    private fun draw() {
        val open = folders().getOrNull(pages.openFolder - 1)
        page.setBar(
            open?.name ?: ui.string(R.string.macros_title),
            ui.string(if (open == null) R.string.back_to_surface else R.string.macros_title),
        )
        drawnFor = groups().size to pages.total
        val places = MacroPlaces.count(groups().size, pages.total)
        page.showLazy(places, ::tile, current, level = groups().isNotEmpty())
        // Nothing is drawn to say which places show until the first page is here.
        if (pages.total < 0) fetch(current * perPage until (current + 1) * perPage)
    }

    private fun searched(text: String) {
        if (pages.search(text)) refilter()
    }

    private fun refilter() {
        choose()
        asked.clear()
        draw()
    }

    /** The page now showing: its places and the next page's are fetched, and its missing pictures asked for. */
    private fun pageShown(places: IntRange) {
        showing = places
        // Before the first answer the grid holds only the groups, so the page it was drawn at says nothing yet.
        if (pages.total >= 0) {
            current = places.first / perPage
            if (pages.folder == MacroPages.HOME) pages.homePage = current
        }
        fetch(places.first..places.last + perPage)
        askMissing()
    }

    /** One TEXT 56 for the page's own pictures and then its groups' members', as many as one ask carries. */
    private fun askMissing() {
        val groups = groups()
        val own = showing.mapNotNull { pages.entry(it - groups.size)?.index }
        val inside = showing.mapNotNull(groups::getOrNull).flatMap(::members)
        val missing =
            (own + inside)
                .distinct()
                .filter { it !in asked && icon(it) == null }
                .take(MacroPages.MAX_ICON_ASK)
        if (missing.isEmpty()) return
        asked += missing
        lastAsked = missing.last()
        askIcons(missing)
    }

    private fun fetch(places: IntRange) {
        pages.ask(MacroPlaces.macros(places, groups().size))?.let(ask)
    }

    private fun tile(place: Int): DeckTile? {
        val groups = groups()
        if (place < groups.size) return group(groups[place])
        val entry = pages.entry(place - groups.size) ?: return null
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

    private fun group(number: Int): DeckTile? {
        val folder = folders().getOrNull(number - 1) ?: return null
        return DeckTile(
            key = "g$number",
            label = folder.name,
            tag = -number,
            picture = picture(number),
            spoken = label(folder),
            named = true,
            group = true,
            instant = !folder.scene,
            onHold = if (folder.scene) { owner -> hold(owner, number, folder.name) } else null,
        )
    }

    private fun picture(number: Int): GroupDrawable {
        val folder = folders().getOrNull(number - 1)
        val scene = folder?.scene == true
        return GroupDrawable(
            ui,
            scene,
            members(number).map { GroupMember(icon(it), pages.kindOf(it)) },
            if (scene) SceneIcon.of(settings.sceneIcons.of(laptop, folder?.name.orEmpty())) else null,
        )
    }

    /** A folder opens; a scene runs. */
    private fun tapped(number: Int) {
        val folder = folders().getOrNull(number - 1) ?: return
        if (folder.scene) onScene(number) else open(number)
    }

    /** A scene held: Launch all, Show macros, Change icon. */
    private fun hold(
        owner: View,
        number: Int,
        name: String,
    ) {
        sceneSheet?.dismiss()
        sheetFor = number to name
        sceneSheet =
            SceneSheet(
                ui,
                name,
                settings.sceneIcons.of(laptop, name),
                onLaunch = { onScene(number) },
                onShow = { open(number) },
                onIcon = {
                    settings.sceneIcons.set(laptop, name, it)
                    page.refreshLazy()
                },
            ).also { it.show(owner) }
    }

    private fun emptyState(holder: LinearLayout) {
        if (pages.total < 0) {
            // A quick answer replaces the placeholders before they show, so a search does not flash them.
            val tiles = page.skeleton(holder, ui.string(R.string.macros_loading)) ?: return
            tiles.alpha = 0f
            tiles.postDelayed({ tiles.alpha = 1f }, LOADING_AFTER_MS)
            return
        }
        val title =
            when {
                pages.query.isNotEmpty() || pages.folder > 0 -> R.string.macros_no_match
                else -> R.string.macros_empty_title
            }
        val column = macroEmpty(ui, holder, title)
        if (title != R.string.macros_empty_title) return
        onAddFromLaptop?.let { open ->
            column.add(ui.button(ui.string(R.string.apps_add_from_laptop), Ui.Style.FILLED, open), Space.XL)
        }
    }

    private companion object {
        const val LOADING_AFTER_MS = 300L
    }
}
