package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.barsAndCutout
import me.akshitbansal.edgepad.imeBottom
import me.akshitbansal.edgepad.legacyImeBottom
import me.akshitbansal.edgepad.stateDescriptionCompat
import kotlin.math.abs

/**
 * A page that is a [Deck] under a nav bar, with everything the macro grid and the Controls grid share:
 * tiles pressed and held, then dragged (or moved by a screen reader's actions) into the owner's order, an
 * optional settings button in the bar, and the measuring of the room the grid is drawn in. The order and
 * the grid ([MacroGrid]) are phone-side drawing choices kept per [deckId]. A tap hands back the
 * [DeckTile] it was given, never its place on screen, so a screen whose tiles stand for something on the
 * laptop (a macro slot) puts that in [DeckTile.tag] and can be arranged freely without running the wrong thing.
 *
 * An owner supplies tiles with [show], and only what differs between owners stays with them: what the tiles
 * are, what a tap does, what a tile's close cross does ([onClose], and [setOpen] says which tiles have one), and
 * [empty], the state drawn when there are no tiles.
 *
 * With [perPage] the tiles are split into pages of that many, which a finger slides between; every page is a
 * grid planned for [perPage] cells, so a tile keeps its size from page to page. Without it there is one page.
 * [rows] asks for that many rows in every grid; null lets each grid pick the columns that make the biggest tiles.
 */
class DeckPage(
    private val ui: Ui,
    private val settings: Settings,
    private val deckId: String,
    title: String,
    backLabel: String,
    onBack: () -> Unit,
    private val labels: Boolean,
    private val empty: ((LinearLayout) -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    private val perPage: Int? = null,
    private val rows: Int? = null,
    /** A row under the bar, such as the macro folders' chips; the grid's room is measured without it. */
    private val header: View? = null,
    private val onIconSide: (Int) -> Unit = {},
    /** [showLazy]'s: the places of the page now showing, each time it is drawn. */
    private val onPageShown: (IntRange) -> Unit = {},
    /** The grid is planned in the room over an open keyboard. */
    private val fitsKeyboard: Boolean = false,
    /** A button in the bar, just before the settings one. */
    action: View? = null,
    private val onClose: (DeckTile) -> Unit,
    private val onTap: (DeckTile) -> Unit,
) {
    private var tiles: List<DeckTile> = emptyList()

    /** The room the grid has, across and down, once the window has said how much of it the bars take. */
    private var room: Pair<Int, Int>? = null
    private var keyboardUp = false

    // The nav bar every sub-screen has, back with the name centred. It costs the grid no row: the title sits
    // in the bar's own height, which [measureRoom] takes off the page.
    private val gear = onSettings?.let { ui.icon(Glyph.Shape.GEAR, ui.string(R.string.settings_title), it) }
    private val bar = ui.bar(title, onBack, *listOfNotNull(action, gear).toTypedArray(), backLabel = backLabel)

    /** The bar, for a search that grows over it. */
    internal val navBar get() = bar as NavBar
    private lateinit var holder: LinearLayout

    /** The tiles in the order they are drawn, as indexes into [tiles], and the stored-order key of each tile. */
    private var shown: List<Int> = emptyList()
    private var keys: List<String> = emptyList()

    /** The page showing, and the deck of each page once there are two or more. */
    private var page = 0
    private val pageDecks = ArrayList<Deck>()

    val view: View =
        ui.page(bar) {
            header?.let { add(it) }
            // Takes the page's whole height, so an empty state can centre itself in it. The deck sees every
            // touch before its tiles do, which is how a held tile keeps the finger once it has left its cell.
            val grid =
                object : LinearLayout(ui.context) {
                    override fun dispatchTouchEvent(event: MotionEvent): Boolean =
                        deck.touch(event) || super.dispatchTouchEvent(event)
                }
            holder =
                add(grid.apply { orientation = LinearLayout.VERTICAL }, height = 0).apply {
                    (layoutParams as LinearLayout.LayoutParams).weight = 1f
                }
        }

    private val deck = Deck(ui, holder)

    init {
        // Where a moved tile landed is spoken from the bar, which outlives every rebuild of the grid; see [moved].
        bar.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        // The grid is sized from the room the page really has, which is known only once the window's insets
        // have reached it, rather than from the display's size less a guess at the system bars.
        view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val measured = measureRoom()
            if (measured != null && measured != room) {
                room = measured
                // Not inside the layout pass that reported it: views added there would wait a frame anyway.
                view.post {
                    render()
                }
            }
        }
    }

    /** A new set of tiles, in the owner's natural order; the stored order is applied here. Keys must be unique. */
    fun show(tiles: List<DeckTile>) {
        this.tiles = tiles
        render()
    }

    // showLazy's: how many places, the tile at each one (null while it has not arrived), the pages, and those drawn.
    private var lazyTile: ((Int) -> DeckTile?)? = null
    private var lazyCount = 0

    /** The list holds a folder or a scene, so every page is planned with a label line. */
    private var lazyLevel = false
    private var lazyPages: List<IntRange> = emptyList()
    private val filled = HashSet<Int>()

    /**
     * The paged macro list: [count] places, of which only the page showing and the one either side are drawn, each
     * tile from [tileAt], starting at page [at]. The order is the laptop's, so nothing is stored; a tile held and let
     * go only
     * offers its Close.
     */
    fun showLazy(
        count: Int,
        tileAt: (Int) -> DeckTile?,
        at: Int = 0,
        level: Boolean = false,
    ) {
        lazyLevel = level
        lazyTile = tileAt
        lazyCount = count
        page = at
        render()
    }

    /** Has a screen reader say [words] through the bar, which is a polite live region and outlives every rebuild. */
    fun say(words: String) {
        // Cleared first, so the same words twice running are still a change, and are read out again.
        bar.stateDescriptionCompat = null
        bar.stateDescriptionCompat = words
    }

    /** The bar's title and the name of where Back goes. */
    fun setBar(
        title: CharSequence,
        backLabel: CharSequence,
    ) {
        (navBar.centred as? TextView)?.text = title
        (navBar.label as? TextView)?.text = backLabel
        val back = navBar.label?.parent as? View
        back?.contentDescription = ui.string(R.string.back_to, backLabel)
    }

    /** Focus on the back link, once what was just drawn is laid out. */
    fun focusBack() {
        val back = navBar.label?.parent as? View ?: return
        back.post {
            back.requestFocus()
            back.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED)
        }
    }

    /** Focus on the tile tagged [tag], once what was just drawn is laid out. */
    fun focus(tag: Int) {
        view.post { pageDecks.forEach { it.focus(tag) } }
    }

    /** Draws the pages near the one showing again, from the same tiles: places that arrived since show up. */
    fun refreshLazy() = fillNear()

    /** The tags of the tiles to draw, or null for all of them. The hidden ones keep their places in the order. */
    private var only: Set<Int>? = null

    /** Draws only the tiles tagged in [tags], or all of them for null, from the first page. */
    fun filter(tags: Set<Int>?) {
        if (tags == only) return
        only = tags
        page = 0
        render()
    }

    /** The places in [shown] drawn now: all of them, or those [filter] lets through. */
    private fun drawn(): List<Int> = only?.let { tags -> shown.filter { tiles[it].tag in tags } } ?: shown

    /** One tile's picture arrived: that tile is dressed in it, without building the grid again. */
    fun setPicture(
        tag: Int,
        picture: Drawable?,
    ) {
        if (lazyTile == null && tiles.none { it.tag == tag }) return
        tiles = tiles.map { if (it.tag == tag) it.copy(picture = picture) else it }
        deck.setPicture(tag, picture)
        pageDecks.forEach { it.setPicture(tag, picture) }
    }

    /** The tiles tagged in [open] have a close cross and the rest do not, without building the grid again. */
    fun setOpen(open: Set<Int>) {
        tiles = tiles.map { it.copy(closable = it.tag in open) }
        deck.setOpen(open)
        pageDecks.forEach { it.setOpen(open) }
    }

    /**
     * The loading state: a page of still tiles where the grid will be, in [holder], read to a screen reader as [words].
     * Null until the room is measured, and for a deck with no page size.
     */
    fun skeleton(
        holder: LinearLayout,
        words: CharSequence,
    ): View? {
        val (across, down) = room ?: return null
        val slots = perPage ?: return null
        val chosen = rows.takeUnless { keyboardUp }
        val tiles = deck.placeholders(across, down, slots, chosen, labels, settings.macroIconZoom)
        tiles.contentDescription = words
        tiles.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        tiles.isFocusable = true
        holder.gravity = Gravity.NO_GRAVITY
        holder.addView(tiles, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        return tiles
    }

    private fun render() {
        deck.clear()
        val lazy = lazyTile != null
        val none = if (lazy) lazyCount == 0 else tiles.isEmpty()
        if (none) {
            holder.gravity = Gravity.CENTER
            empty?.invoke(holder)
            return
        }
        holder.gravity = Gravity.NO_GRAVITY
        val across = room?.first ?: return
        if (lazy) {
            drawLazy(across)
            return
        }
        keys = tiles.map { it.key }
        shown = DeckLayout.order(settings.deckOrder(deckId), keys)
        draw()
    }

    /** Draws the deck from [shown]. It survives a move. */
    private fun draw() {
        drawDecks()
        // 0 is a deck not drawn yet, which says nothing.
        val side = (pageDecks + deck).maxOf { it.iconSide }
        if (side > 0) onIconSide(side)
    }

    private fun drawDecks() {
        val (across, down) = room ?: return
        pageDecks.clear()
        val ordered = drawn().map { tiles[it] }
        // A folder with nothing in it draws nothing; its chip above still says where the owner is.
        if (ordered.isEmpty()) {
            deck.clear()
            return
        }
        val pages = perPage?.let { DeckLayout.pages(ordered.size, it) }.orEmpty()
        if (perPage != null && pages.size > 1) {
            drawPages(across, down, ordered, pages, perPage)
            return
        }
        // A tablet spreads a short list over the whole height, unless the owner chose the rows.
        val spread = rows == null && ui.context.topRowScale() > 1f
        val slots = perPage?.takeUnless { spread } ?: ordered.size
        deck.render(
            across,
            down,
            ordered,
            labels,
            onMove = ::moved,
            onTap = onTap,
            slots = slots,
            rows = rows,
            onClose = onClose,
            iconZoom = settings.macroIconZoom,
        )
    }

    /**
     * Two or more pages: a [Pager] of decks over a row of dots. Every deck is planned for [per] cells in the
     * room less the dots, and a tile moves within its own page only. A page's positions are offset by where
     * the page starts, so the stored order stays one list.
     */
    private fun drawPages(
        across: Int,
        down: Int,
        ordered: List<DeckTile>,
        pages: List<IntRange>,
        per: Int,
    ) {
        // ponytail: a tile cannot be dragged onto another page; edge-hover paging would need the pager to scroll
        // under a held tile. Within a page it moves as on a single one, and the pager is held still meanwhile.
        deck.clear()
        val level = ordered.any { it.named || it.group }
        page =
            drawPager(ui, holder, across, pages, page, { page = it }) { pageHolder, range ->
                pageDecks.add(pageHolder.deck)
                pageHolder.deck.render(
                    across,
                    down - ui.dp(Space.XL),
                    ordered.slice(range),
                    labels,
                    onMove = { from, to -> moved(range.first + from, range.first + to) },
                    onTap = onTap,
                    slots = per,
                    rows = rows,
                    onClose = onClose,
                    iconZoom = settings.macroIconZoom,
                    level = level,
                )
            }
    }

    /**
     * [showLazy]'s pager: a holder for every page, which is cheap, and decks drawn only near the page showing, so a
     * thousand places never become a thousand tiles. One page is still drawn as a pager, with no dot.
     */
    private fun drawLazy(across: Int) {
        pageDecks.clear()
        filled.clear()
        lazyPages = DeckLayout.pages(lazyCount, perPage ?: lazyCount)
        page =
            drawPager(ui, holder, across, lazyPages, page, ::lazyPage) { pageHolder, _ ->
                pageDecks.add(pageHolder.deck)
            }
        fillNear()
    }

    private fun lazyPage(at: Int) {
        page = at
        fillNear()
    }

    /** Draws the decks of the page showing and its neighbours, clears the rest, and says which places show. */
    private fun fillNear() {
        val tileAt = lazyTile ?: return
        val (across, down) = room ?: return
        val dots = if (DeckLayout.hasDots(lazyPages.size)) ui.dp(Space.XL) else 0
        for ((at, range) in lazyPages.withIndex()) {
            val pageDeck = pageDecks.getOrNull(at) ?: continue
            if (abs(at - page) > 1) {
                if (filled.remove(at)) pageDeck.clear()
                continue
            }
            filled += at
            pageDeck.render(
                across,
                down - dots,
                range.mapNotNull(tileAt),
                labels,
                // The paged list is in the laptop's order: no drag and no Move here.
                onMove = null,
                onTap = onTap,
                slots = perPage ?: lazyCount,
                rows = rows.takeUnless { keyboardUp },
                onClose = onClose,
                iconZoom = settings.macroIconZoom,
                level = lazyLevel,
            )
        }
        val side = pageDecks.maxOfOrNull { it.iconSide } ?: 0
        if (side > 0) onIconSide(side)
        lazyPages.getOrNull(page)?.let(onPageShown)
    }

    /** The tile at display place [from] was dropped on [to]. Saved on every move, so leaving loses nothing. */
    private fun moved(
        from: Int,
        to: Int,
    ) {
        val places = drawn()
        shown = DeckLayout.moveShown(shown, places, from, to)
        settings.setDeckOrder(deckId, shown.map { keys[it] })
        draw()
        // The rebuilt grid took the screen reader's place with it, and taking its focus back is not the app's
        // to do. It is told where the tile went instead, through the bar that outlives every rebuild. Cleared
        // first, so the same place twice running is still a change, and is read out again.
        bar.stateDescriptionCompat = null
        bar.stateDescriptionCompat = ui.string(R.string.macros_moved, to + 1, places.size)
    }

    /**
     * The page's room for the grid: the window less the system bars and cutout the page pads itself clear
     * of, less the nav bar and the page's side and bottom margins. Null until the window has said.
     */
    private fun measureRoom(): Pair<Int, Int>? {
        val insets = view.rootWindowInsets ?: return null
        val bars = insets.barsAndCutout()
        val across = view.width - bars.left - bars.right - 2 * ui.dp(Space.PAGE)
        val above = header?.takeIf { it.visibility == View.VISIBLE }?.height ?: 0
        val ime = if (fitsKeyboard) maxOf(insets.imeBottom(), view.legacyImeBottom()) - bars.bottom else 0
        keyboardUp = ime > 0
        val down = view.height - bars.top - bars.bottom - bar.height - above - ui.dp(Space.XL) - ime.coerceAtLeast(0)
        return if (across > 0 && down > 0) across to down else null
    }
}

/** One page of a pager: a deck of its own, which sees every touch before its tiles do. */
internal class DeckPageHolder(
    ui: Ui,
) : LinearLayout(ui.context) {
    /** Android lint requires a (Context) constructor on every custom View; nothing inflates this one. */
    constructor(context: Context) : this(Ui(context))

    val deck = Deck(ui, this)

    init {
        orientation = VERTICAL
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean = deck.touch(event) || super.dispatchTouchEvent(event)
}

/**
 * A [Pager] of [DeckPageHolder]s, each [across] wide and filled by [fill] for its range of
 * positions, over a row of dots when there are two or more, added to [holder]. The pager is [pagerHeight] tall, or
 * takes what is left of
 * [holder] when that is 0. Returns the page now showing: [page], kept within the pages. [onPage] is told each page a
 * slide lands on.
 */
internal fun drawPager(
    ui: Ui,
    holder: LinearLayout,
    across: Int,
    pages: List<IntRange>,
    page: Int,
    onPage: (Int) -> Unit,
    pagerHeight: Int = 0,
    fill: (DeckPageHolder, IntRange) -> Unit,
): Int {
    val dots = PageDots(ui, pages.size, across)
    val pager =
        Pager(ui.context) { at ->
            onPage(at)
            dots.select(at)
        }.apply {
            // The holder above lets a held tile draw past its edges, which would also show the next page's edge.
            outlineProvider = ViewOutlineProvider.BOUNDS
            clipToOutline = true
        }
    pages.forEach { range ->
        val pageHolder = DeckPageHolder(ui)
        pager.row.addView(pageHolder, LinearLayout.LayoutParams(across, ViewGroup.LayoutParams.MATCH_PARENT))
        fill(pageHolder, range)
    }
    val pagerParams =
        if (pagerHeight > 0) {
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, pagerHeight)
        } else {
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
    holder.addView(pager, pagerParams)
    if (DeckLayout.hasDots(pages.size)) {
        holder.addView(dots, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(Space.XL)))
    }
    val shown = page.coerceAtMost(pages.lastIndex)
    dots.select(shown)
    pager.jumpTo(shown)
    return shown
}
