package me.akshitbansal.edgepad.screens

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.barsAndCutout
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.UnavailableReason

/** Which deck this is, to [Settings]: the order is kept per deck. It is the id the Controls screen used. */
private const val DECK = "controls"

/** The label's top size, in sp, and the gap under the picture, in dp. A smaller tile draws the label smaller. */
private const val TILE_LABEL_SP = 15f
private const val TILE_ICON_GAP_DP = 8f

/** A label is this share of the tile's shorter side, until it reaches [TILE_LABEL_SP]; a line is this tall. */
private const val LABEL_SHARE = 0.14f
private const val LINE_HEIGHT = 1.3f

/** The popup's sizes worked out apart from the views, so a JVM test holds them. */
object ControlsPlan {
    const val DEFAULT_PER_PAGE = 9
    val PER_PAGE = 2..12

    /**
     * Rows on a page: 0 lets the fit choose, 1 to 6 holds the page to at most that many
     * (more when tiles would be too narrow).
     */
    val ROWS = 0..6

    /** The narrowest a tile may be, in dp, when the owner holds the rows: one wide row is made taller instead. */
    const val MIN_TILE_DP = 56f

    /** The shortest tile a tablet puts every tile on one page with. */
    const val ROOMY_TILE_DP = 96f

    /**
     * Tiles a page holds: the [chosen] number once the owner has set it, and on a phone; else, on a tablet, all
     * [shown] ones where a page of them leaves each tile [roomy] (its height then is [allHeight]).
     */
    fun perPage(
        shown: Int,
        chosen: Int,
        own: Boolean,
        tablet: Boolean,
        allHeight: Int,
        roomy: Int,
    ): Int = if (!own && tablet && allHeight >= roomy) maxOf(shown, 1) else chosen

    /** How much of its tile a picture fills: 30 to 80 percent in steps of 5, 50 until the owner moves it. */
    val ICON_PERCENT = 30..80
    const val ICON_PERCENT_STEP = 5
    const val DEFAULT_ICON_PERCENT = 50

    /** The popup takes about this much of the screen's width and at most this much of its height. */
    private const val WIDTH_PERCENT = 92
    private const val HEIGHT_PERCENT = 70

    /** The grid for one page: [columns] across and [rows] down, every tile [tileWidth] by [tileHeight]. */
    class Fit(
        val columns: Int,
        val rows: Int,
        val tileWidth: Int,
        val tileHeight: Int,
    )

    /** The popup's width on a screen [screenWidth] wide. */
    fun width(screenWidth: Int): Int = screenWidth * WIDTH_PERCENT / 100

    /** The tallest the popup may be on a screen [screenHeight] tall. */
    fun maxHeight(screenHeight: Int): Int = screenHeight * HEIGHT_PERCENT / 100

    /**
     * The grid for [cells] tiles in [width] by [height] with [gap] between them. Unless [rows] holds the rows, every
     * column count is tried and the one that leaves the tiles tallest wins, so 4 tiles are big and 12 small; a tile
     * is never taller than wide. The rows always stand inside [height], so nothing scrolls, and the pager is given
     * a page of exactly this size.
     */
    fun fit(
        cells: Int,
        width: Int,
        height: Int,
        gap: Int,
        rows: Int = 0,
        minTile: Int = 0,
    ): Fit {
        if (cells <= 0) return Fit(1, 0, width.coerceAtLeast(1), 0)
        var best = Fit(1, cells, 1, 1)
        // Held rows: the columns follow from them. A row that would leave tiles under minTile gets another row.
        val tries =
            if (rows > 0) {
                val held = (minOf(rows, cells)..cells).map { (cells + it - 1) / it }.distinct()
                val roomy = held.filter { (width - (it - 1) * gap) / it >= minTile }
                listOf(roomy.firstOrNull() ?: held.last())
            } else {
                (1..cells).toList()
            }
        for (columns in tries) {
            val rowCount = (cells + columns - 1) / columns
            val tileWidth = ((width - (columns - 1) * gap) / columns).coerceAtLeast(1)
            val room = ((height - (rowCount - 1) * gap) / rowCount).coerceAtLeast(1)
            val tileHeight = minOf(room, tileWidth)
            if (tileHeight > best.tileHeight) best = Fit(columns, rowCount, tileWidth, tileHeight)
        }
        return best
    }

    /**
     * The side of a picture: [percent] of the tile's shorter side, but never more than [room] left in the tile's
     * height once the label's gap and line are taken off, so a name stays under its picture inside the tile.
     */
    fun icon(
        tileWidth: Int,
        tileHeight: Int,
        percent: Int,
        room: Int,
    ): Int = (minOf(tileWidth, tileHeight) * percent / 100).coerceAtMost(room).coerceAtLeast(1)
}

/** The header row, which is all of the popup's top: the heading at its start and the pencil at its end. */
private const val HEADER_DP = 48f
private const val HEADING_SP = 17f

/** The pencil: a 48 dp touch target with a 24 dp glyph in its centre, the gear's size. */
private const val PENCIL_DP = 24f

/** What a closing popup shrinks to, matching what [Carry.reveal] grows from. */
private const val CLOSE_SCALE = 0.85f

/** The gear while the tiles are being arranged. */
private const val GEAR_WAITING_ALPHA = 0.35f

/** The tag of the Send tile, past every [ControlsPopup.Target] ordinal. */
private const val SEND_TAG = 1000

/**
 * The string that says why a dimmed tile does nothing: the laptop's own reason when it gave one (TEXT 24), and the
 * older "needs a newer Edgepad" line when it said nothing, which is what a laptop that predates TEXT 24 does.
 */
internal fun reasonText(reason: UnavailableReason?): Int =
    when (reason) {
        UnavailableReason.UNSUPPORTED -> R.string.unavailable_unsupported
        UnavailableReason.OFF -> R.string.unavailable_off
        UnavailableReason.NO_TOOL -> R.string.unavailable_no_tool
        UnavailableReason.NO_PERMISSION -> R.string.unavailable_no_permission
        UnavailableReason.ASKING -> R.string.display_asking
        null -> R.string.controls_needs_newer
    }

/** Everything a Controls popup built ahead of its showing was drawn from. */
data class PopupKey(
    val width: Int,
    val height: Int,
    val orientation: Int,
    val uiMode: Int,
    val fontScale: Float,
    val language: String,
    val capture: Boolean,
    val annotate: Boolean,
    val features: Set<Feature>,
    val reasons: Map<String, UnavailableReason>,
    val developer: Boolean,
    val connected: Boolean,
    val bluetooth: Boolean,
    val returned: ControlsPopup.Target,
    val away: Boolean = false,
)

/** Whether a popup [built] ahead may be shown now: only when nothing it was drawn from has changed. */
internal fun mayReuse(
    built: PopupKey,
    now: PopupKey,
): Boolean = built == now

/**
 * What the phone can drive besides the surface itself, as a small modal centred on the screen: the keyboard, the
 * gamepad, the macros, Stats and, with Developer mode on, Developer, and, when the laptop says it can, a capture and
 * an annotation. A tile closes the popup and opens that control; a tap outside or Back closes it. It holds the tiles
 * and one header row, the heading Controls with the pencil at its end, nothing else (owner, 2026-11-20): the switches
 * that were chips here live on the Dials, Surface and System settings pages.
 *
 * The tiles are a [Deck], so they keep drag-to-reorder and the order stored under [DECK]. A tile carries a
 * [Target] in its tag and nothing about where it is drawn, so a reordered deck opens the same screens.
 *
 * Capture and Annotate are always drawn. Until the laptop names the feature (and, for Annotate, its screen size,
 * since the pen pad is shaped to that screen) the tile is dimmed and a tap says why instead of opening it.
 *
 * Edit (the pencil) draws every tile, hidden ones dimmed and named Hidden; a tap hides or shows one and a drag
 * moves it. Hidden keys are stored per deck beside the order, and a closed popup always opens out of edit mode.
 * Stored keys for the old AI and GitHub tiles are simply never matched by [DeckLayout.order] again.
 */
class ControlsPopup(
    private val ui: Ui,
    private val settings: Settings,
    /** TEXT 24: why the laptop cannot offer a feature right now, by [Feature.token]. Empty from an older laptop. */
    private val reasons: () -> Map<String, UnavailableReason> = { emptyMap() },
    /** The features the laptop named in TEXT 9: the Developer tile is dimmed without any of its pages. */
    private val features: () -> Set<Feature> = { emptySet() },
    /** Whether Developer mode is on: the Developer tile is drawn only then. */
    private val developer: () -> Boolean = { false },
    /** AU6: whether a laptop is connected now; without one the Send tile says so instead of opening. */
    private val laptopConnected: () -> Boolean = { true },
    /** The link in use is Bluetooth, which cannot carry the laptop's screen. */
    private val bluetooth: () -> Boolean = { false },
    /** The link in use goes through the laptop's remote access: the laptop's second screen is not offered there. */
    private val away: () -> Boolean = { false },
    /** AU6: Send was tapped on a connected laptop; the callback's owner asks what to send. */
    private val onSend: () -> Unit = {},
    /** The gear was tapped: the popup is closed and its settings page is the owner's to open. */
    private val onSettings: () -> Unit = {},
    private val onOpen: (Target) -> Unit,
) {
    /** The controls a tile can open. The order here is the order of a deck nobody has arranged. */
    enum class Target(
        val label: Int,
        val icon: ControlArt,
    ) {
        KEYBOARD(R.string.controls_keyboard, ControlArt.KEYBOARD),
        GAMEPAD(R.string.controls_gamepad, ControlArt.GAMEPAD),
        MACROS(R.string.controls_macros, ControlArt.MACROS),
        PRESENTER(R.string.controls_presenter, ControlArt.PRESENTER),
        CAPTURE(R.string.controls_capture, ControlArt.CAPTURE),
        ANNOTATE(R.string.controls_annotate, ControlArt.ANNOTATE),

        /** The laptop's screen on the phone. */
        MIRROR(R.string.controls_mirror, ControlArt.DISPLAY),

        /** The same page, straight on the laptop's camera. */
        CAMERA(R.string.controls_camera, ControlArt.WEBCAM),

        /** The phone as a monitor of the laptop: drawn only when the laptop offers it, on Wi-Fi or USB. */
        SECOND_SCREEN(R.string.controls_second, ControlArt.SECOND_SCREEN),
        CLIPBOARD(R.string.controls_clipboard, ControlArt.CLIPBOARD),

        /** Stats: the System and Network pages. Its key stays "system", so a stored place is kept. */
        SYSTEM(R.string.sys_title, ControlArt.SYSTEM),

        /** Developer: the AI page. Drawn only with Developer mode on. */
        DEVELOPER(R.string.dev_title, ControlArt.DEVELOPER),

        /** Power: lock, sleep, hibernate, restart and shut down. Always drawn, for the page names what it can do. */
        POWER(R.string.controls_power, ControlArt.POWER),
    }

    private var dialog: AlertDialog? = null

    /** The popup's views, built by [prepare] and not yet in a window. */
    private var content: View? = null

    /** The popup coming in under a screen shrinking into its tile, while it does. */
    private var fade: ValueAnimator? = null

    /** The decks drawn now: one, or one for each page. */
    private var decks: List<Deck> = emptyList()

    /**
     * The width the tiles have, in pixels, worked out by [fit] from [ControlsPlan]. Not left to a weight: the dialog
     * sizes its content to fit, so a weighted grid got no height at all and no tile was drawn.
     */
    private var across = 0
    private var popupWidth = 0

    /** The screen between the bars, and whether it is wider than tall. */
    private var screenWidth = 0
    private var screenHeight = 0
    private var sideways = false
    private lateinit var deck: Deck

    /** The tiles in the order they are drawn, as indexes into the tiles shown, and the stored-order key of each. */
    private var shown: List<Int> = emptyList()
    private var keys: List<String> = emptyList()
    private var tiles: List<DeckTile> = emptyList()

    /** Edit mode, and the keys of the tiles hidden from the deck. */
    private var editing = false
    private var hidden: Set<String> = emptySet()

    /** The entries of [shown] drawn now: all of them while [editing], the ones not [hidden] otherwise. */
    private var visible: List<Int> = emptyList()

    /** The popup's heading, at the start of the header row. */
    private val heading =
        ui.text(ui.string(R.string.controls_title), HEADING_SP, ui.palette.ink, face = Type.bold).apply {
            isAccessibilityHeading = true
        }

    /**
     * The popup's only control, at the end of the header row. A pencil turns edit mode on; in edit mode it is a check
     * in the accent. The touch target is 48 dp, the glyph 24 dp in its centre.
     */
    private val editButton =
        ImageView(ui.context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            val side = (ui.dp(Space.TOUCH) - ui.dp(PENCIL_DP)) / 2
            setPadding(side, side, side, side)
            ui.tappable(this, Space.TOUCH / 2) { setEditing(!editing) }
        }

    /** Leaves edit mode: a word in the accent, shown only while editing, where the pencil was. */
    private val doneButton =
        ui.text(ui.string(R.string.editor_done), Type.VALUE, ui.palette.accent, face = Type.bold).apply {
            gravity = Gravity.CENTER
            minHeight = ui.dp(Space.TOUCH)
            setPaddingRelative(ui.dp(Space.M), 0, ui.dp(Space.M), 0)
            visibility = View.GONE
            ui.tappable(this, Space.TOUCH / 2) { setEditing(false) }
        }

    /** The popup's settings, a gear on its own 48 dp touch target, left of the pencil. */
    private val gear =
        ui.icon(Glyph.Shape.GEAR, ui.string(R.string.settings_title), ui.palette.ink) {
            dismiss()
            onSettings()
        }

    /** Where to turn on what a tapped tile needs: too long for a toast's two lines, so it stands at the top. */
    private var asked: String? = null

    /** The page showing once the tiles fall on more than one. */
    private var page = 0

    /** At the top of the popup: the one place a note is shown. See [drawShown] for what it says and when. */
    private val tileNote = ui.secondary("", Type.SMALL, ui.palette.dim)

    /** The deck sees every touch before its tiles do, so a held tile keeps the finger once it leaves its cell. */
    private val holder =
        object : LinearLayout(ui.context) {
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                // A finger on a popup still arriving ends the move at once, as one on the page does.
                if (event.actionMasked == MotionEvent.ACTION_DOWN && arriving) {
                    fade?.end()
                    Carry.endGrow()
                }
                return deck.touch(event) || super.dispatchTouchEvent(event)
            }
        }

    val isOpen: Boolean get() = dialog?.isShowing == true

    /** Whether the popup is still coming in under a shrinking screen. */
    val arriving: Boolean get() = isOpen && fade != null

    /** The control the user has just come back from, else null. */
    private var returned: Target? = null

    /** That tile's icon, kept so that drawing the tiles again does not start its move over. */
    private var acting: ControlActDrawable? = null

    /**
     * Builds the popup's views, sized for [frame], without a window. [returned] is the control Back comes from: the
     * popup opens on that tile's page, for the leaving screen to land in it.
     */
    fun prepare(
        frame: View,
        capture: Boolean,
        annotate: Boolean,
        returned: Target? = null,
    ) {
        this.returned = returned
        acting = null
        val insets = frame.rootWindowInsets
        val bars = insets?.barsAndCutout()
        val left = bars?.left ?: 0
        val right = bars?.right ?: 0
        val barTop = bars?.top ?: 0
        val barBottom = bars?.bottom ?: 0
        sideways = frame.width > frame.height
        screenWidth = frame.width - left - right
        screenHeight = frame.height - barTop - barBottom
        val pad = ui.dp(Space.L)
        popupWidth = ControlsPlan.width(screenWidth)
        across = popupWidth - 2 * pad
        page = 0
        editing = false
        hidden = DeckLayout.splitDisplaysHidden(DeckLayout.mergedSendHidden(settings.deckHidden(DECK)))
        holder.orientation = LinearLayout.VERTICAL
        deck = Deck(ui, holder)
        tileNote.setPadding(0, 0, 0, ui.dp(Space.S))
        tileNote.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        // The views are reused from the last time the popup opened, so they are let go of before they are re-parented.
        val reused = listOf(tileNote, holder, gear, editButton, doneButton, heading)
        for (view in reused) (view.parent as? ViewGroup)?.removeView(view)
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        // One row: the heading at the start, the pencil at the end, with no padding above or beside the tiles' own.
        val header =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPaddingRelative(pad, 0, 0, 0)
                addView(heading, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
                addView(doneButton, LinearLayout.LayoutParams(wrap, ui.dp(Space.TOUCH)))
                addView(gear, LinearLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH)))
                addView(editButton, LinearLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH)))
            }
        val body =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = false
                clipToPadding = false
                setPadding(pad, 0, pad, pad)
                addView(tileNote)
                addView(holder, LinearLayout.LayoutParams(match, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        val root =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                addView(header, LinearLayout.LayoutParams(match, ui.dp(HEADER_DP)))
                addView(body)
            }
        draw(capture, annotate)
        showPageOfReturned()
        content = root
    }

    /**
     * Opens the popup over [owner], centred on the screen, which closes it if it leaves the window. It is built here
     * unless [prepare] already did, sized for [frame], a view as large as [owner] that is already laid out. With
     * [arrive] it comes in under a screen shrinking into the tile of [returned].
     */
    fun show(
        owner: View,
        capture: Boolean,
        annotate: Boolean,
        returned: Target? = null,
        frame: View = owner,
        arrive: Boolean = false,
    ) {
        dismiss()
        if (content == null) prepare(frame, capture, annotate, returned)
        val root = content ?: return
        content = null
        val shownDialog =
            AlertDialog
                .Builder(ui.context)
                .setView(root)
                .openOver(owner, grow = returned == null, reveal = !arrive)
        dialog = shownDialog
        shownDialog.window?.apply {
            // The window's own title is what a screen reader announces when it opens.
            setTitle(ui.string(R.string.controls_title))
            setBackgroundDrawable(ui.rounded(ui.palette.popover, Space.PANEL_RADIUS))
            setGravity(Gravity.CENTER)
            setLayout(popupWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        holder.requestFocus()
        // The width was taken from [frame]: an owner of another size has the popup laid out again.
        val width = frame.width
        val height = frame.height
        owner.addOnLayoutChangeListener(
            object : View.OnLayoutChangeListener {
                override fun onLayoutChange(
                    v: View,
                    left: Int,
                    top: Int,
                    right: Int,
                    bottom: Int,
                    oldLeft: Int,
                    oldTop: Int,
                    oldRight: Int,
                    oldBottom: Int,
                ) {
                    val current = dialog === shownDialog && shownDialog.isShowing
                    if (current && v.width == width && v.height == height) return
                    v.removeOnLayoutChangeListener(this)
                    if (current) v.post { if (isOpen) show(owner, capture, annotate, returned) }
                }
            },
        )
        // The returned icon moves once the popup is there.
        acting?.play(if (arrive) Motion.ms(Motion.SCENE) else Carry.POPUP_FADE_MS)
        val window = shownDialog.window
        if (arrive && window != null) arrive(window) else focusReturned()
    }

    /**
     * Brings [window] and the dimming behind it in while the screen over them shrinks: see [CarryMath.arriveAlpha].
     * It starts in the same frame as the shrink and takes as long.
     */
    private fun arrive(window: Window) {
        val decor = window.decorView
        val dim = window.attributes.dimAmount
        decor.alpha = 0f
        window.setDimAmount(0f)
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = Motion.ms(Motion.SCENE)
        animator.interpolator = LinearInterpolator()
        animator.addUpdateListener {
            val alpha = CarryMath.arriveAlpha(it.animatedFraction)
            if (alpha != decor.alpha) {
                decor.alpha = alpha
                window.setDimAmount(dim * alpha)
            }
        }
        animator.addListener(
            object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    fade = null
                    focusReturned()
                }
            },
        )
        decor.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) {
                    fade?.cancel()
                }
            },
        )
        fade = animator
        animator.start()
    }

    /** Gives the screen reader the tile Back came from. */
    private fun focusReturned() {
        val tag = returned?.ordinal ?: return
        holder.post { if (isOpen) decks.forEach { it.focus(tag) } }
    }

    /**
     * The grid for [cells] tiles in what the popup has left after its header, the note when there is one, the
     * pager's dots ([dots] pixels) and its bottom padding. Run before every draw of the tiles, since the note
     * comes and goes. The rows always fit, so the popup never scrolls.
     */
    private fun fit(
        cells: Int,
        dots: Int,
    ): ControlsPlan.Fit {
        val wide = View.MeasureSpec.makeMeasureSpec(across, View.MeasureSpec.EXACTLY)
        val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        val taken =
            if (tileNote.visibility == View.GONE) {
                0
            } else {
                tileNote.measure(wide, free)
                tileNote.measuredHeight
            }
        val room = ControlsPlan.maxHeight(screenHeight) - ui.dp(HEADER_DP) - ui.dp(Space.L) - taken - dots
        return ControlsPlan.fit(
            cells,
            across,
            room,
            ui.dp(Space.S),
            settings.controlsRows,
            ui.dp(ControlsPlan.MIN_TILE_DP),
        )
    }

    private fun perPage(): Int {
        val all = fit(visible.size, 0).tileHeight
        return ControlsPlan.perPage(
            visible.size,
            settings.controlsPerPage,
            settings.controlsPerPageSet,
            ui.context.topRowScale() > 1f,
            all,
            ui.dp(ControlsPlan.ROOMY_TILE_DP),
        )
    }

    /** The laptop named its features after the popup opened: the tiles are drawn again from them. */
    fun refresh(
        capture: Boolean,
        annotate: Boolean,
    ) {
        if (isOpen) draw(capture, annotate)
    }

    /** Turns the deck to the page that holds the tile of [returned]. */
    private fun showPageOfReturned() {
        val tag = returned?.ordinal ?: return
        val at = visible.indexOfFirst { tiles[it].tag == tag }
        if (at < 0) return
        val holding = at / perPage()
        if (holding == page) return
        page = holding
        drawShown()
    }

    /**
     * Closes the popup, shrinking it back toward the point it grew from unless animations are off. [toScreen], for a
     * tapped tile, only fades it out quickly, so that the screen growing from the tile is seen.
     */
    fun dismiss(toScreen: Boolean = false) {
        val closing = dialog ?: return
        dialog = null
        fade?.cancel()
        val window = closing.window
        if (window == null || !closing.isShowing || !Motion.enabled()) {
            closing.dismiss()
            return
        }
        // A tap during the shrink would open a second control.
        val untouchable = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        window.setFlags(untouchable, untouchable)
        val decor = window.decorView
        // The owner leaving the window closes the dialog under the animation: stop it rather than finish it.
        decor.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) = v.animate().cancel()
            },
        )
        decor
            .animate()
            .alpha(0f)
            .scaleX(if (toScreen) 1f else CLOSE_SCALE)
            .scaleY(if (toScreen) 1f else CLOSE_SCALE)
            .setDuration(Motion.ms(if (toScreen) Carry.POPUP_FADE_MS else Motion.REVEAL))
            .withEndAction { if (closing.isShowing && decor.isAttachedToWindow) closing.dismiss() }
            .start()
    }

    private fun draw(
        capture: Boolean,
        annotate: Boolean,
    ) {
        // Every tile shows; one the laptop cannot offer is dimmed with a reason. Send sits second, on page 1.
        tiles =
            buildList {
                // Drawn while the laptop has its screen switched off too, shut with the line.
                val named = Feature.DISPLAY in features() || reasons()[Feature.DISPLAY.token] == UnavailableReason.OFF
                val second = named && !away()
                for (target in Target.entries) {
                    if (!tileDrawn(target, developer(), second)) continue
                    if (target == Target.GAMEPAD) {
                        add(sendTile())
                    }
                    add(tile(target, available(target, capture, annotate)))
                }
            }
        keys = tiles.map { it.key }
        asked = null
        val stored = DeckLayout.splitDisplays(DeckLayout.mergedSend(settings.deckOrder(DECK)))
        shown = DeckLayout.order(stored, keys)
        drawShown()
    }

    private fun drawShown() {
        visible = if (editing) shown else shown.filter { keys[it] !in hidden }
        editButton.setImageResource(if (editing) R.drawable.ic_check else R.drawable.ic_tool_pen)
        editButton.imageTintList = ColorStateList.valueOf(if (editing) ui.palette.accent else ui.palette.ink)
        val label = ui.string(if (editing) R.string.editor_done else R.string.controls_edit)
        editButton.contentDescription = label
        editButton.tooltipText = label
        // Editing offers Done, not the pencil; the gear waits, so a tap meant for Done never leaves the popup.
        editButton.visibility = if (editing) View.GONE else View.VISIBLE
        doneButton.visibility = if (editing) View.VISIBLE else View.GONE
        gear.alpha = if (editing) GEAR_WAITING_ALPHA else 1f
        gear.isEnabled = !editing
        // The one place a note is shown: how to bring hidden tiles back.
        val note =
            when {
                visible.isEmpty() -> ui.string(R.string.controls_all_hidden)
                editing -> ui.string(R.string.controls_edit_hint)
                else -> asked
            }
        tileNote.visibility = if (note == null) View.GONE else View.VISIBLE
        if (note != null) tileNote.text = note
        val perPage = perPage()
        val pages = DeckLayout.pages(visible.size, perPage)
        val dots = if (pages.size > 1) ui.dp(Space.XL) else 0
        val plan = fit(minOf(visible.size, perPage), dots)
        if (visible.isEmpty() || plan.rows == 0) {
            deck.clear()
            decks = emptyList()
            return
        }
        val gap = ui.dp(Space.S)
        val grid = plan.rows * plan.tileHeight + (plan.rows - 1) * gap
        val labels = settings.controlsLabels
        val fixed = fixedCell(plan, labels)
        val drawnTiles = visible.map { drawn(tiles[it]) }
        if (pages.size <= 1) {
            decks = listOf(deck)
            deck.render(
                across,
                grid,
                drawnTiles,
                labels = labels,
                onMove = ::moved,
                onTap = ::tapped,
                opens = !editing,
                fixed = fixed,
            )
            return
        }
        // A tile moves within its own page, as on the macro screen; its place is offset by where the page starts.
        deck.clear()
        val drawnPages = mutableListOf<Deck>()
        decks = drawnPages
        page =
            drawPager(ui, holder, across, pages, page, { page = it }, grid) { pageHolder, range ->
                drawnPages.add(pageHolder.deck)
                pageHolder.deck.render(
                    across,
                    grid,
                    drawnTiles.slice(range),
                    labels = labels,
                    onMove = { from, to -> moved(range.first + from, range.first + to) },
                    onTap = ::tapped,
                    opens = !editing,
                    fixed = fixed,
                )
            }
    }

    /**
     * The tile's measures for [plan]: the label a share of the tile's shorter side, the picture the chosen percent of
     * it, held to what the tile has left under the label's gap and line so a name stays under its picture.
     */
    private fun fixedCell(
        plan: ControlsPlan.Fit,
        labels: Boolean,
    ): FixedCell {
        val metrics = ui.context.resources.displayMetrics
        val shorter = minOf(plan.tileWidth, plan.tileHeight)
        // On a tablet the names grow with the pictures.
        val most = TILE_LABEL_SP * ui.context.topRowScale()
        val labelSp = (shorter / metrics.density * LABEL_SHARE).coerceIn(Type.MICRO, most)
        val labelPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, labelSp, metrics)
        val gap = ui.dp(TILE_ICON_GAP_DP)
        val under = if (labels) gap + (labelPx * LINE_HEIGHT).toInt() else 0
        val room = plan.tileHeight - under - 2 * ui.dp(Space.XS)
        val icon = ControlsPlan.icon(plan.tileWidth, plan.tileHeight, settings.controlsIconPercent, room)
        return FixedCell(plan.columns, plan.tileHeight, icon, labelSp, gap, editing)
    }

    /** In edit mode a tile's state is whether it is hidden, not whether the laptop offers it. */
    private fun drawn(tile: DeckTile): DeckTile =
        if (!editing) {
            tile
        } else {
            tile.copy(
                note = if (tile.key in hidden) ui.string(R.string.controls_hidden) else null,
                spoken = R.string.controls_toggle_tile,
            )
        }

    private fun tapped(tile: DeckTile) {
        when {
            editing -> {
                hidden = if (tile.key in hidden) hidden - tile.key else hidden + tile.key
                settings.setDeckHidden(DECK, hidden)
                drawShown()
            }

            // AND-A-15: the tile is there, dimmed, and says why it does nothing.
            tile.note != null && tile.tag != SEND_TAG && turnOnNote(Target.entries[tile.tag]) != null -> {
                asked = tile.note
                drawShown()
            }

            tile.note != null -> {
                Toast.makeText(ui.context, tile.note, Toast.LENGTH_SHORT).show()
            }

            tile.tag == SEND_TAG -> {
                dismiss()
                onSend()
            }

            else -> {
                dismiss(toScreen = true)
                onOpen(Target.entries[tile.tag])
            }
        }
    }

    private fun setEditing(on: Boolean) {
        editing = on
        drawShown()
    }

    /**
     * The tile at display place [from] was dropped on [to]: places among the tiles drawn, so a hidden tile keeps its
     * place. Saved on every move, so leaving loses nothing.
     */
    private fun moved(
        from: Int,
        to: Int,
    ) {
        shown = DeckLayout.moveShown(shown, visible, from, to)
        settings.setDeckOrder(DECK, shown.map { keys[it] })
        drawShown()
    }

    private fun available(
        target: Target,
        capture: Boolean,
        annotate: Boolean,
    ): Boolean =
        when (target) {
            Target.CAPTURE -> capture

            Target.ANNOTATE -> annotate

            // Either direction; the laptop names them on a network link only.
            Target.MIRROR -> MIRROR_FEATURES.any { it in features() }

            Target.CAMERA -> Feature.LAPTOP_CAMERA in features()

            Target.SECOND_SCREEN -> secondScreenOffered(features(), bluetooth(), away())

            // Any of the developer integrations.
            Target.DEVELOPER -> features().any { it in DEVELOPER_PAGES }

            else -> true
        }

    private fun tile(
        target: Target,
        available: Boolean,
    ): DeckTile =
        DeckTile(
            key = target.name.lowercase(),
            label = ui.string(target.label),
            tag = target.ordinal,
            picture =
                if (target == returned) {
                    acting ?: ControlActDrawable(ui.context, target.icon, ui.palette.ink, ui.palette.accent)
                        .also { acting = it }
                } else {
                    controlIcon(ui.context, target.icon, ui.palette.ink, ui.palette.accent)
                },
            spoken = R.string.controls_open,
            note = if (available) null else turnOnNote(target) ?: ui.string(unavailableNote(target)),
        )

    // Not a [Target]: those open MainActivity's screens, and Send asks what and opens the system picker.
    private fun sendTile(): DeckTile =
        DeckTile(
            key = "send",
            label = ui.string(R.string.share_send),
            tag = SEND_TAG,
            picture = controlIcon(ui.context, ControlArt.SEND, ui.palette.ink, ui.palette.accent),
            spoken = R.string.controls_open,
            note = if (laptopConnected()) null else ui.string(R.string.xfer_no_laptop),
        )

    // A switch the laptop has off says where it is. Only Windows has these two.
    private fun turnOnNote(target: Target): String? {
        val (feature, path) =
            when (target) {
                Target.MIRROR -> Feature.SCREEN to R.string.path_screen
                Target.SECOND_SCREEN -> Feature.DISPLAY to R.string.path_screen
                Target.CAMERA -> Feature.LAPTOP_CAMERA to R.string.path_camera
                else -> return null
            }
        if (bluetooth() || reasons()[feature.token] != UnavailableReason.OFF) return null
        return ui.string(R.string.laptop_turn_on, ui.string(path))
    }

    // The laptop's own reason when it gave one; the dashboard tile says how to turn it on when it gave none.
    private fun unavailableNote(target: Target): Int {
        val reason = reasons()
        return when (target) {
            Target.CAPTURE -> reasonText(reason[Feature.CAPTURE.token])
            Target.ANNOTATE -> reasonText(reason[Feature.ANNOTATE.token])
            Target.MIRROR -> displayNote(reason[Feature.SCREEN.token])
            Target.CAMERA -> displayNote(reason[Feature.LAPTOP_CAMERA.token])
            Target.SECOND_SCREEN -> displayNote(reason[Feature.DISPLAY.token])
            Target.DEVELOPER -> dashNote(reason[Feature.CLAUDE.token])
            else -> reasonText(null)
        }
    }

    private fun displayNote(reason: UnavailableReason?): Int =
        if (bluetooth()) R.string.display_needs_network else reasonText(reason ?: UnavailableReason.UNSUPPORTED)

    private fun dashNote(reason: UnavailableReason?): Int =
        if (reason == null || reason == UnavailableReason.OFF) R.string.controls_dash_off else reasonText(reason)
}

/**
 * Whether a tile is drawn at all: every one is, except Developer, which needs Developer mode, and Act as display,
 * which needs a laptop that has it ([secondScreen]). Over Bluetooth it is drawn dimmed.
 */
internal fun tileDrawn(
    target: ControlsPopup.Target,
    developerMode: Boolean,
    secondScreen: Boolean = false,
): Boolean =
    when (target) {
        ControlsPopup.Target.DEVELOPER -> developerMode
        ControlsPopup.Target.SECOND_SCREEN -> secondScreen
        else -> true
    }

/** The laptop can make this phone its monitor, and the link is Wi-Fi or USB: never Bluetooth or remote access. */
internal fun secondScreenOffered(
    features: Set<Feature>,
    bluetooth: Boolean,
    away: Boolean,
): Boolean = !bluetooth && !away && Feature.DISPLAY in features

/** What the Mirror tile needs one of, either direction. */
private val MIRROR_FEATURES = setOf(Feature.SCREEN, Feature.PHONE_SCREEN)

/** What the Developer tile needs one of: a developer integration that is on and usable. */
private val DEVELOPER_PAGES = setOf(Feature.CLAUDE, Feature.CODEX)
