package me.akshitbansal.edgepad.screens

import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Layout
import android.text.TextPaint
import android.text.TextUtils
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.fitText
import me.akshitbansal.edgepad.hapticConfirm
import me.akshitbansal.edgepad.stateDescriptionCompat
import me.akshitbansal.edgepad.useDelegate

/** The smallest side a picture is drawn at: under this a cell is too small to be showing a picture at all. */
private const val ICON_MIN_DP = 16f

/** The dashed outline of a tile in edit mode: how thick, and how long each dash is. */
private const val EDIT_STROKE_DP = 2f
private const val EDIT_DASH_DP = 8f

/**
 * The label's size as a fraction of the cell's shorter side. It is held between [Type.LABEL], the size every
 * macro button used to be drawn at, and [LABEL_MAX_SP]: a grid of three has room for text the size of a
 * headline, and a headline on a button reads as a mistake rather than as a size. The ceiling is a bound on a
 * computed size rather than a size of its own, so it sits between two steps of the type scale on purpose.
 */
private const val LABEL_SCALE = 0.08f
private const val LABEL_MAX_SP = 18f

/** The side of a picture on a tablet, before it grows with the screen: one size for all of a grid. */
private const val TABLET_ICON_DP = 64f

/**
 * A held tile, the way a launcher lifts an icon: a little larger than its cell, on a card with a shadow
 * under it, so it reads as picked up off the page rather than as pressed into it.
 */
private const val LIFT_SCALE = 1.1f

/**
 * How long a tapped Close waits for the laptop to answer before it can be asked again, so a second tap sends no
 * second close.
 */
private const val CLOSE_WAIT_MS = 3000L

/** AND-A-13: how dim a tile is, and for how long, after a tap while the laptop opens the app. */
private const val LAUNCH_ALPHA = 0.6f
private const val LAUNCH_WAIT_MS = 2_500L

/** How dim a tile is that the laptop cannot use yet. */
private const val DIMMED_ALPHA = 0.45f

/**
 * One tile of a [Deck]. [key] names it across renames of its position, [tag] is what a tap hands back and
 * is the owner's to give meaning to, and [picture] is drawn over the label when there is one. [spoken] is the
 * string a screen reader says for a tap, given the label: "Run Chrome" for a macro, "Open Keyboard" for a control.
 * [closable] lets a held tile offer "Close" (AND-A-22: there is no cross on the grid; a tap only launches).
 */
data class DeckTile(
    val key: String,
    val label: String,
    val tag: Int,
    val picture: Drawable?,
    val spoken: Int = R.string.macros_run,
    val closable: Boolean = false,
    /** Why the tile cannot be used right now; a tile with a note is drawn dimmed and the note is its state. */
    val note: String? = null,
    /** The picture is a glyph standing in for one (a Shortcut or Text macro): its name shows even with labels off. */
    val named: Boolean = false,
    /** A folder or a scene: every picture in its deck stands level with it, whether or not it shows a name. */
    val group: Boolean = false,
    /** A tap changes what is drawn rather than opening something: it acts at once, with no "Opening" wait. */
    val instant: Boolean = false,
    /** A hold offers more: it is taken instead of the drag, and a screen reader lists it. */
    val onHold: ((View) -> Unit)? = null,
)

/**
 * Opt-in sizing for a grid of tiles that are the same size whatever the room: [columns] across, each [height] tall
 * with a [icon]-pixel picture, [gap] pixels above the label, which is [labelSp] big, on a filled rounded tile.
 */
class FixedCell(
    val columns: Int,
    val height: Int,
    val icon: Int,
    val labelSp: Float,
    val gap: Int,
    /** Edit mode: every tile wears a dashed accent outline, so it reads as something to hold and move. */
    val editing: Boolean = false,
)

/**
 * A grid of tiles spread over the whole room it is given: three tiles are drawn as large as the room
 * allows and fifteen as small as they have to be, because a grid of three huddled at the top of an empty
 * page wastes the one thing a wall-mounted phone has plenty of. The tiles sit on the page's ground with
 * no fill of their own; a tap, or the focus ring, is the only thing that draws a shape around one.
 *
 * It draws into [holder] and keeps what it was last asked to draw, so that one picture arriving later
 * ([setPicture]) dresses one tile instead of building the grid again.
 */
class Deck(
    private val ui: Ui,
    private val holder: LinearLayout,
) {
    /**
     * Everything the grid decided before it drew anything: how many tiles stand across a row, how tall
     * each one is, and how the label and the picture inside it are sized to match.
     */
    private class Grid(
        val columns: Int,
        val height: Int,
        val labelSp: Float,
        val line: Int,
        val icon: Int,
        /** The width of one cell, which a label has to fit in. */
        val cell: Int,
        /** No label row anywhere: the labels are off and every tile has its picture. */
        val bare: Boolean,
        /** How many lines a name may take, [line] being the height of them all. */
        val rows: Int = 1,
    )

    private var tiles: List<DeckTile> = emptyList()
    private var labels = true
    private var planFor = 0
    private var wantedRows: Int? = null
    private var iconZoom = 1f
    private var opens = true
    private var level = false
    private var fixed: FixedCell? = null

    /** The side, in pixels, a picture is planned at once the grid is drawn; 0 before that. */
    val iconSide: Int get() = grid?.icon ?: 0
    private var across = 0
    private var down = 0
    private var onMove: ((from: Int, to: Int) -> Unit)? = null
    private var onTap: (DeckTile) -> Unit = {}
    private var onClose: (DeckTile) -> Unit = {}
    private var grid: Grid? = null
    private val buttons = HashMap<Int, TextView>()

    /** The tags of the tiles whose Close was tapped and is waiting on the laptop. */
    private val closing = HashSet<Int>()
    private val launching = HashSet<Int>()

    /** Every tile's cell, by its display position: the views a drag slides about. */
    private val cells = ArrayList<View>()

    /**
     * A tile pressed and held. [home] is the place it was drawn at, [lefts] and [tops] where every cell of
     * the grid stands in the holder, [startX] and [startY] where the finger was when it lifted, and
     * [target] the place the tile would land if it were let go now.
     */
    private class Lift(
        val view: View,
        val home: Int,
        val lefts: IntArray,
        val tops: IntArray,
        val startX: Float,
        val startY: Float,
    ) {
        var target = home
    }

    private var lift: Lift? = null

    /**
     * AND-A-22: a tile let go where it was picked up stays lifted and wears [bar], "Close NAME", across its foot, until
     * anything else is touched. Only a tile whose app is running is offered it.
     */
    private class Armed(
        val lift: Lift,
        val bar: View,
        val tag: Int,
    )

    private var armed: Armed? = null

    /** The latest finger position over the holder, which is where a long press lifts its tile from. */
    private var lastX = 0f
    private var lastY = 0f

    private val easeOut = DecelerateInterpolator()

    init {
        // A held tile is drawn over its neighbours and its row's edges, and is scaled past its own cell.
        holder.clipChildren = false
    }

    /**
     * Draws [tiles] into the room, [across] by [down] pixels. [labels] off draws a tile that has a picture without its name.
     *
     * A tap runs the tile through [onTap], which is how the owner reaches its [DeckTile.tag]. Pressing and holding
     * one starts a drag (or a TalkBack action moves it) to another tile's place, reporting the two display
     * positions through [onMove]; null offers neither, for a list whose order is not this phone's. [slots] is how many cells the grid is planned for when that is more than
     * the tiles it holds, so that a short last page of a pager keeps the tile size of the full ones. [rows] asks
     * for that many rows; null, a count the grid cannot be split into, or one that does not fit in [down], leaves
     * the choice to [plan]. A tap on the Close of a held, closable tile goes to [onClose], never to [onTap]. [opens]
     * off is for a tap that changes the tile rather than opening something: no "Opening" state and no wait before
     * the same tile can be tapped again.
     */
    fun render(
        across: Int,
        down: Int,
        tiles: List<DeckTile>,
        labels: Boolean,
        onMove: ((from: Int, to: Int) -> Unit)?,
        onTap: (DeckTile) -> Unit,
        slots: Int = tiles.size,
        rows: Int? = null,
        onClose: (DeckTile) -> Unit = {},
        iconZoom: Float = 1f,
        opens: Boolean = true,
        fixed: FixedCell? = null,
        level: Boolean = false,
    ) {
        this.level = level
        this.fixed = fixed
        this.iconZoom = iconZoom
        this.opens = opens
        this.planFor = slots
        this.wantedRows = rows
        this.across = across
        this.down = down
        this.tiles = tiles
        this.labels = labels
        this.onMove = onMove
        this.onTap = onTap
        this.onClose = onClose
        clear()
        // Controls tiles keep one size on every page, and a short page starts at the top left like a full one.
        holder.gravity = Gravity.NO_GRAVITY
        if (tiles.isEmpty()) return
        val planned = plan(bare())
        grid = planned
        tiles.chunked(planned.columns).forEachIndexed { at, line ->
            holder.addView(
                row(line, planned, first = at * planned.columns),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, planned.height).apply {
                    // The first row sits straight under the bar. A gap above it as well would be one gap more
                    // than the height was worked out from, and the last row would fall off the bottom.
                    if (at > 0) topMargin = ui.dp(Space.S)
                },
            )
        }
    }

    /** [slots] still tiles planned as [render] would plan that many, for a list that has not arrived. */
    fun placeholders(
        across: Int,
        down: Int,
        slots: Int,
        rows: Int?,
        labels: Boolean,
        iconZoom: Float,
    ): View {
        clear()
        tiles = emptyList()
        fixed = null
        planFor = slots
        wantedRows = rows
        this.across = across
        this.down = down
        this.iconZoom = iconZoom
        val planned = plan(bare = !labels)
        return ui.skeletonTiles(slots, planned.columns, planned.height, planned.icon, planned.line)
    }

    /** Gives [tag]'s tile the screen reader's and the keyboard's focus, if it is drawn here. */
    fun focus(tag: Int) {
        val button = buttons[tag] ?: return
        button.requestFocus()
        button.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED)
    }

    /** Takes every tile away, for an owner that has an empty state to put in the holder instead. */
    fun clear() {
        holder.removeAllViews()
        buttons.clear()
        cells.clear()
        // A rebuild under a held tile drops the hold: the view it held is gone, and the finger's next move
        // goes to the new grid as an ordinary touch.
        lift = null
        armed = null
        grid = null
    }

    /** The picture for [tag]'s tile arrived: that one tile is dressed in it, unless that changes the whole grid. */
    fun setPicture(
        tag: Int,
        picture: Drawable?,
    ) {
        val current = grid ?: return
        tiles = tiles.map { if (it.tag == tag) it.copy(picture = picture) else it }
        // The last picture arriving with the labels off takes the label row away from every tile, and
        // that is a new grid rather than one new picture.
        if (bare() != current.bare) {
            render(
                across,
                down,
                tiles,
                labels,
                onMove,
                onTap,
                planFor,
                wantedRows,
                onClose,
                iconZoom = iconZoom,
                opens = opens,
                fixed = fixed,
                level = level,
            )
            return
        }
        val button = buttons[tag] ?: return
        dress(button, tiles.first { it.tag == tag }, current)
    }

    /**
     * The tiles tagged in [open] are running and can be closed from their held state. Nothing is drawn for it until a
     * tile is held, so the grid is not built again; what the laptop said ends the wait of any Close that was
     * tapped, and a Close shown for an app that has since quit goes.
     */
    fun setOpen(open: Set<Int>) {
        tiles = tiles.map { it.copy(closable = it.tag in open) }
        closing.clear()
        armed?.let { if (!isClosable(it.tag)) release(it) }
    }

    /**
     * Pictures and nothing else: the labels are turned off and every tile answered with one. That is the
     * one case where no row is kept for a label and the card belongs entirely to the picture. A tile whose
     * picture never arrived still has to fall back to its name, so one missing picture keeps the label row
     * for the lot.
     */
    private fun bare(): Boolean = !labels && !level && tiles.all { it.picture != null && !it.named }

    /**
     * Works the grid out from the room it has and the number of tiles in it.
     *
     * The arithmetic happens here, once the room is known, rather than in a layout that measures its own
     * children, which would have to allocate inside onLayout, and this project's lint rejects that outright.
     */
    private fun plan(bare: Boolean): Grid {
        val metrics = ui.context.resources.displayMetrics
        val count = maxOf(planFor, tiles.size)
        val gap = ui.dp(Space.S)
        fixed?.let {
            val cell = ((across - (it.columns - 1) * gap) / it.columns).coerceAtLeast(1)
            return Grid(it.columns, it.height, it.labelSp, lineHeight(metrics, it.labelSp), it.icon, cell, bare)
        }
        val pad = 2 * ui.dp(Space.S)
        // The column count that leaves the cell's shorter side longest, which is the largest a button can be
        // drawn without one of its sides being wasted on the other. Counted up to the number of tiles rather
        // than to what fits: three tiles are then three big ones, not three small ones in a wide row.
        var chosen = 1
        var width = 1
        var height = ui.dp(Space.TOUCH)
        // A row count the owner chose fixes the columns, as long as both sides stay a touch target: else Auto.
        val forced =
            wantedRows
                ?.takeIf { DeckLayout.gridFits(count, it, across, down, ui.dp(Space.TOUCH), gap) }
                ?.let { DeckLayout.columnsFor(count, it) }
        val candidates = if (forced != null) forced..forced else 1..count
        for (candidate in candidates) {
            val rows = (count + candidate - 1) / candidate
            val cellWidth = ((across - (candidate - 1) * gap) / candidate).coerceAtLeast(1)
            // Never under a touch target, however many tiles there are: below that the page scrolls instead.
            val cellHeight = ((down - (rows - 1) * gap) / rows).coerceAtLeast(ui.dp(Space.TOUCH))
            if (minOf(cellWidth, cellHeight) > minOf(width, height)) {
                chosen = candidate
                width = cellWidth
                height = cellHeight
            }
        }
        // On a tablet the name and the picture grow, as far as the top row does.
        val grow = ui.context.topRowScale()
        val most = LABEL_MAX_SP * grow
        val labelSp = (minOf(width, height) / metrics.density * LABEL_SCALE).coerceIn(Type.LABEL, most)
        // One line of label, reserved for every button in the grid or for none of them, so that a row
        // holding one picture and one name does not stand at two heights.
        val one = if (bare) 0 else lineHeight(metrics, labelSp)
        // Upright, a name may take two lines where the cell still leaves its picture room.
        val rows =
            if (!ui.landscape && one > 0 && height - pad - 2 * one - ui.dp(Space.XS) >= ui.dp(ICON_MIN_DP)) 2 else 1
        val line = one * rows
        // No ceiling: the picture takes whatever the cell has left, so a short list draws large pictures and
        // a full one draws small. There was a 64 dp cap while the laptop sent 48px squares, because past
        // that the blur was what the eye read rather than the icon. The laptop sends 128 from 3.0.1, which
        // is sharp at the sizes this grid produces, so the cap became the thing making a big button look
        // empty rather than the thing keeping it honest.
        val box = minOf(width - pad, height - pad - line - ui.dp(Space.XS))
        val room = if (grow > 1f) minOf(box, ui.dp(TABLET_ICON_DP * grow)) else box
        val icon = DeckLayout.iconSide(room, iconZoom, ui.dp(ICON_MIN_DP))
        return Grid(chosen, height, labelSp, line, icon, width, bare, rows)
    }

    /** How tall one line of label stands at [sp], measured in the face and size the button draws it in. */
    private fun lineHeight(
        metrics: DisplayMetrics,
        sp: Float,
    ): Int {
        val paint =
            TextPaint().apply {
                typeface = Type.bold
                textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
            }
        return paint.fontMetricsInt.run { descent - ascent }
    }

    /**
     * One line of the grid. A short last row keeps the others' tile width and is centred under them: the
     * missing columns are two spacers of half their width each, rather than whole empty cells heaped on
     * one side, so a last row of two under rows of three sits exactly under the middle of them. The gaps a
     * full row would have between its tiles that this row lacks are shared between the two ends for the
     * same reason, which keeps every tile in the grid the same width. [first] is the display position of
     * the row's first tile.
     */
    private fun row(
        line: List<DeckTile>,
        grid: Grid,
        first: Int,
    ): LinearLayout =
        LinearLayout(ui.context).apply {
            // A tile on its way to another row, or held, is drawn outside this one.
            clipChildren = false
            val missing = grid.columns - line.size
            // A fixed grid (Controls) starts every row at the left, so a short page keeps the places of a full one.
            val atStart = fixed != null
            val half = if (atStart) missing.toFloat() else missing / 2f
            val gap = ui.dp(Space.S)
            val edge = if (atStart) 0 else (missing * gap / 2f).toInt()

            fun spacer(start: Int) =
                addView(
                    View(ui.context),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, half).apply {
                        marginStart = start
                    },
                )
            if (missing > 0 && !atStart) spacer(0)
            line.forEachIndexed { column, tile ->
                addView(
                    cell(tile, grid, first + column),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        marginStart = if (column == 0) edge else gap
                    },
                )
            }
            if (missing > 0) spacer(if (atStart) missing * gap else edge)
        }

    /**
     * What a drag moves: the tile's button, in a cell of its own. The cell rather than the button is what is lifted
     * and slid, so a Close shown on a held tile (see [arm]) goes with it.
     */
    private fun cell(
        tile: DeckTile,
        grid: Grid,
        position: Int,
    ): FrameLayout {
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val cell = FrameLayout(ui.context)
        cell.addView(button(tile, grid, position), FrameLayout.LayoutParams(match, match))
        cells.add(cell)
        return cell
    }

    private fun isClosable(tag: Int): Boolean = tiles.any { it.tag == tag && it.closable }

    /** [tile]'s Close was tapped, or its TalkBack action run: once, until the laptop answers or the wait runs out. */
    private fun close(tile: DeckTile) {
        val tag = tile.tag
        if (tag in closing || !isClosable(tag)) return
        closing.add(tag)
        val view = buttons[tag]
        view?.alpha = LAUNCH_ALPHA
        view?.stateDescriptionCompat = ui.string(R.string.macro_closing)
        holder.postDelayed(
            {
                closing.remove(tag)
                settle(tag, view)
            },
            CLOSE_WAIT_MS,
        )
        onClose(tile)
    }

    /** The wait after a tap or a Close is over: the tile looks and reads as it now stands, if it is still there. */
    private fun settle(
        tag: Int,
        view: View?,
    ) {
        val now = tiles.firstOrNull { it.tag == tag } ?: return
        view?.alpha = if (now.note == null) 1f else DIMMED_ALPHA
        view?.stateDescriptionCompat = now.note
    }

    /**
     * AND-A-13: a tap ticks, dims the tile and says "Opening" for a moment, and a second tap in that moment is
     * ignored, so a laptop that is slow to open the app is not asked twice.
     */
    private fun launch(
        tile: DeckTile,
        view: View,
    ) {
        // A tile with a note says why it does nothing, at once, and is never "Opening".
        if (!opens || tile.instant || tile.note != null) {
            view.buzz(hapticConfirm)
            onTap(tile)
            return
        }
        if (!launching.add(tile.tag)) return
        view.buzz(hapticConfirm)
        view.alpha = LAUNCH_ALPHA
        view.stateDescriptionCompat = ui.string(R.string.macro_opening)
        onTap(tile)
        holder.postDelayed(
            {
                launching.remove(tile.tag)
                settle(tile.tag, view)
            },
            LAUNCH_WAIT_MS,
        )
    }

    /**
     * A tile on the ground, the picture over a bold ink label. It has no fill: the picture and the name
     * are the tile, and a card behind each of them was a second shape around a shape. Built from plain
     * text, not from [Ui.button]: that set up a press and a click of its own, which this then replaced with
     * a second one rounded to the tile's corners.
     */
    private fun button(
        tile: DeckTile,
        grid: Grid,
        position: Int,
    ): TextView =
        ui.text("", grid.labelSp, ui.palette.ink, face = Type.bold).apply {
            gravity = Gravity.CENTER
            minHeight = ui.dp(Space.BUTTON)
            fixed?.let { background = tileBackground(it.editing) }
            pressScales(this)
            ui.tappable(this, if (fixed != null) Space.CARD_RADIUS else Space.PANEL_RADIUS) { launch(tile, this) }
            reorderable(this, tile, position)
            // [dress] says how many lines a name may take, the same for the whole grid; past them it is cut.
            ellipsize = TextUtils.TruncateAt.END
            // Spoken as the laptop spells it, and named the same way when the label is not drawn at all.
            contentDescription = ui.string(tile.spoken, tile.label)
            alpha = if (tile.note == null) 1f else DIMMED_ALPHA
            stateDescriptionCompat = tile.note
            buttons[tile.tag] = this
            dress(this, tile, grid)
        }

    /** A Controls tile: a fill, an outline in the light theme where the fill is faint, a dashed one while editing. */
    private fun tileBackground(editing: Boolean): GradientDrawable =
        ui.rounded(ui.palette.faint, Space.CARD_RADIUS).apply {
            when {
                editing -> {
                    val dash = ui.dp(EDIT_DASH_DP).toFloat()
                    setStroke(ui.dp(EDIT_STROKE_DP), ui.palette.accent, dash, dash / 2)
                }

                !ui.palette.dark -> {
                    setStroke(ui.dp(Space.HAIR), ui.palette.line)
                }
            }
        }

    /**
     * Moving one tile: pressed and held, it lifts and follows the finger while the others slide out of its
     * way, the way a phone's home screen reflows; and the same move as two TalkBack actions, since a drag
     * cannot be made without sight. The long press is the system's own, so it comes with the system's
     * haptic and with its timeout, and a press that lifts a tile never runs it. A closable tile also offers
     * Close as a TalkBack action: the platform's dismiss, with the same words on it.
     */
    private fun reorderable(
        button: TextView,
        tile: DeckTile,
        position: Int,
    ) {
        // With nothing to move or close, the long press is not taken and the release runs the tile.
        button.setOnLongClickListener {
            val hold = tile.onHold
            if (hold != null) {
                hold(it)
                true
            } else {
                (onMove != null || isClosable(tile.tag)) && pickUp(it, position)
            }
        }
        val options =
            AccessibilityNodeInfo.AccessibilityAction(
                AccessibilityNodeInfo.ACTION_LONG_CLICK,
                ui.string(R.string.editor_options),
            )
        val earlier =
            AccessibilityNodeInfo.AccessibilityAction(
                R.id.action_move_earlier,
                ui.string(R.string.macros_move_earlier),
            )
        val later =
            AccessibilityNodeInfo.AccessibilityAction(
                R.id.action_move_later,
                ui.string(R.string.macros_move_later),
            )
        val dismiss =
            AccessibilityNodeInfo.AccessibilityAction(
                AccessibilityNodeInfo.ACTION_DISMISS,
                ui.string(R.string.macros_close, tile.label),
            )
        button.useDelegate(
            object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(
                    host: View,
                    info: AccessibilityNodeInfo,
                ) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                    if (onMove != null && position > 0) info.addAction(earlier)
                    if (onMove != null && position < tiles.size - 1) info.addAction(later)
                    if (isClosable(tile.tag)) info.addAction(dismiss)
                    if (tile.onHold != null) info.addAction(options)
                }

                override fun performAccessibilityAction(
                    host: View,
                    action: Int,
                    args: Bundle?,
                ): Boolean {
                    if (action == AccessibilityNodeInfo.ACTION_DISMISS) {
                        close(tile)
                        return true
                    }
                    val to =
                        when (action) {
                            R.id.action_move_earlier -> position - 1
                            R.id.action_move_later -> position + 1
                            else -> return super.performAccessibilityAction(host, action, args)
                        }
                    if (to in tiles.indices) onMove?.invoke(position, to)
                    return true
                }
            },
        )
    }

    /**
     * Every touch over the holder, before its tiles see it, from the holder's own dispatch. While no tile is
     * held it only notes where the finger is and lets the touch through; once one is held it takes the rest
     * of the gesture, so the tile under the finger never sees its release and never runs. True when taken.
     */
    fun touch(event: MotionEvent): Boolean {
        lastX = event.x
        lastY = event.y
        armed?.let {
            if (event.actionMasked != MotionEvent.ACTION_DOWN) return false
            if (onBar(it.bar, event)) return false
            release(it)
            return true
        }
        val held = lift ?: return false
        // A cancel from above (a call coming in, the window losing focus) sends everything back home.
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (onMove != null) follow(held, event.x, event.y)
            }

            MotionEvent.ACTION_UP -> {
                val tile = tiles.getOrNull(held.home)
                if (held.target == held.home && tile?.closable == true) arm(held, tile) else drop(held, held.target)
            }

            MotionEvent.ACTION_CANCEL -> {
                drop(held, held.home)
            }
        }
        return true
    }

    /**
     * Lifts the tile at [position], whose [button] was held: larger, on a card with a shadow, over the rows
     * around it. The cells' places are read once here, from the laid-out grid, so nothing is measured while
     * the finger moves.
     */
    private fun pickUp(
        button: View,
        position: Int,
    ): Boolean {
        if (lift != null || cells.size != tiles.size) return false
        val lefts = IntArray(cells.size) { (cells[it].parent as View).left + cells[it].left }
        val tops = IntArray(cells.size) { (cells[it].parent as View).top + cells[it].top }
        val view = cells[position]
        lift = Lift(view, position, lefts, tops, lastX, lastY)
        // The press shading goes: the tile is held now, not pressed, and it never sees the touch end.
        button.isPressed = false
        view.background = ui.rounded(ui.palette.card, Space.PANEL_RADIUS)
        val raised = ui.dp(Space.S).toFloat()
        // Rows are drawn in order, so the held tile's row is raised above the others or a later row hides it.
        (view.parent as View).translationZ = raised
        view
            .animate()
            .scaleX(LIFT_SCALE)
            .scaleY(LIFT_SCALE)
            .translationZ(raised)
            .setDuration(Motion.ms(Motion.PRESS))
            .setInterpolator(easeOut)
        // The page scrolls; a held tile dragged up or down must move the tile, not the page.
        holder.parent?.requestDisallowInterceptTouchEvent(true)
        return true
    }

    /** The held [tile] stays up, and offers to close its app. */
    private fun arm(
        held: Lift,
        tile: DeckTile,
    ) {
        lift = null
        val name = ui.string(R.string.macros_close, tile.label)
        val barRadius = Space.inner(Space.PANEL_RADIUS, Space.XS)
        val bar =
            ui.text(name, Type.BODY, ui.palette.onAccent, face = Type.bold).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                background = ui.rounded(ui.palette.accent, barRadius)
                ui.tappable(this, barRadius) {
                    armed?.let { release(it) }
                    close(tile)
                }
            }
        val inset = ui.dp(Space.XS)
        (held.view as FrameLayout).addView(
            bar,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(Space.TOUCH), Gravity.BOTTOM).apply {
                setMargins(inset, inset, inset, inset)
            },
        )
        armed = Armed(held, bar, tile.tag)
    }

    /** Whether the touch landed on the Close bar, in the screen's coordinates since the cell is scaled and moved. */
    private fun onBar(
        bar: View,
        event: MotionEvent,
    ): Boolean {
        val at = IntArray(2)
        bar.getLocationOnScreen(at)
        val scale = (bar.parent as View).scaleX
        return event.rawX >= at[0] && event.rawX <= at[0] + bar.width * scale &&
            event.rawY >= at[1] && event.rawY <= at[1] + bar.height * scale
    }

    /** Puts a lifted tile back down without moving it, and takes its Close away. */
    private fun release(held: Armed) {
        armed = null
        val view = held.lift.view
        (view as FrameLayout).removeView(held.bar)
        view
            .animate()
            .scaleX(1f)
            .scaleY(1f)
            .translationZ(0f)
            .setDuration(Motion.ms(Motion.PRESS))
            .setInterpolator(easeOut)
            .withEndAction {
                view.background = null
                (view.parent as? View)?.translationZ = 0f
            }
    }

    /**
     * The held tile under the finger, and the cell the finger is over as the place it would land. A gap
     * between cells keeps the last place, so a tile crossing one does not flicker; off the deck altogether
     * is no place, and everything slides back home until the finger returns.
     */
    private fun follow(
        held: Lift,
        x: Float,
        y: Float,
    ) {
        held.view.translationX = x - held.startX
        held.view.translationY = y - held.startY
        val inside = x >= 0 && y >= 0 && x < holder.width && y < holder.height
        val over = DeckLayout.slotAt(x, y, held.lefts, held.tops, held.view.width, held.view.height)
        val target =
            when {
                !inside -> held.home
                over >= 0 -> over
                else -> held.target
            }
        if (target == held.target) return
        held.target = target
        held.view.buzz(HapticFeedbackConstants.CLOCK_TICK)
        reflow(held)
    }

    /** Slides every tile but the held one to where it stands with the held one over [Lift.target]. */
    private fun reflow(held: Lift) {
        val places = DeckLayout.places(cells.size, held.home, held.target)
        cells.forEachIndexed { at, cell ->
            if (at == held.home) return@forEachIndexed
            cell
                .animate()
                .translationX((held.lefts[places[at]] - held.lefts[at]).toFloat())
                .translationY((held.tops[places[at]] - held.tops[at]).toFloat())
                .setDuration(Motion.ms(Motion.PRESS))
                .setInterpolator(easeOut)
        }
    }

    /**
     * Lets the held tile go at place [to]: it settles into that cell, and only then is the order changed,
     * because that rebuilds the grid and the rebuilt grid draws every tile exactly where the slide left it.
     * [to] at home is a cancel, or a press that never moved, and moves nothing.
     */
    private fun drop(
        held: Lift,
        to: Int,
    ) {
        lift = null
        held.target = to
        reflow(held)
        val view = held.view
        view
            .animate()
            .translationX((held.lefts[to] - held.lefts[held.home]).toFloat())
            .translationY((held.tops[to] - held.tops[held.home]).toFloat())
            .scaleX(1f)
            .scaleY(1f)
            .translationZ(0f)
            .setDuration(Motion.ms(Motion.PRESS))
            .setInterpolator(easeOut)
            .withEndAction {
                view.background = null
                (view.parent as? View)?.translationZ = 0f
                if (to != held.home) onMove?.invoke(held.home, to)
            }
    }

    /**
     * What a button shows: its name, or nothing at all when it has a picture and the labels are turned off,
     * and its picture when there is one. A button showing its picture only still answers to its name — the
     * label is what is dropped, not what the tile is called, so TalkBack reads the same thing either way.
     */
    private fun dress(
        button: TextView,
        tile: DeckTile,
        grid: Grid,
    ) {
        // On a tablet every tile of a grid with pictures keeps a picture's room, so the names stand on one line.
        val tablet = fixed == null && ui.context.topRowScale() > 1f
        val blank = tablet && tiles.any { it.picture != null }
        val picture = tile.picture ?: if (blank) ColorDrawable(Color.TRANSPARENT) else null
        val shown = if (tile.picture != null && !labels && !tile.named) "" else tile.label
        val side = ui.dp(Space.S)
        // A list with a folder or scene keeps the line under every picture, on every page, so pictures stand level.
        val level = this.level || tiles.any { it.group }
        // A button with nothing to read reserves neither the gap under the picture nor the line under that,
        // whether it is alone in a grid of pictures or the one tile in a named grid whose picture arrived.
        val gap = if (shown.isEmpty() && !level) 0 else fixed?.gap ?: ui.dp(Space.XS)
        val reserved = if (shown.isEmpty() && !level) 0 else grid.line
        button.text = shown
        // A long name in a narrow cell shrinks toward a floor before the end of it is cut with an ellipsis.
        val paint = TextPaint().apply { typeface = Type.bold }
        val metrics = ui.context.resources.displayMetrics
        val labelPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, grid.labelSp, metrics)
        val floor = DeckLayout.labelFloor(grid.labelSp)
        val room = (grid.cell - 2 * side).toFloat()
        paint.textSize = labelPx
        // On two lines it is the longest word that has to fit one, so a name wraps at its spaces.
        val measured = if (grid.rows == 1) shown else shown.split(' ').maxBy { paint.measureText(it) }
        var size =
            fitText(measured, room, labelPx, floor) { s, at ->
                paint.textSize = at
                paint.measureText(s)
            }.size
        paint.textSize = labelPx * floor
        // Never split or hyphenate a word; if the longest word still overflows at the floor, ellipsize on one line.
        val wordTooWide = grid.rows > 1 && paint.measureText(measured) > room
        paint.textSize = size
        if (grid.rows > 1 && paint.measureText(shown) > grid.rows * room) size = labelPx * floor
        button.hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
        button.maxLines = if (wordTooWide) 1 else grid.rows
        button.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        // A vector is drawn at the cell's full size and stays sharp at any of them. A laptop's picture is a
        // bitmap of a fixed size, and stretched past a little over that it reads as a blur rather than as
        // an icon, so on a big tile it is never drawn larger than its own pixels, centred.
        val icon =
            if (picture is BitmapDrawable && !tablet) {
                minOf(grid.icon, picture.bitmap.width)
            } else {
                grid.icon
            }
        // TextView draws a top compound drawable at its own top padding and centres the text in what is
        // left under it, so the two are only centred together when the padding above and below is the
        // room left over. In a cell this tall, leaving it even would pin the picture to the ceiling.
        val slack = if (picture == null) side else ((grid.height - icon - gap - reserved) / 2).coerceAtLeast(0)
        button.setPadding(side, slack, side, slack)
        picture?.setBounds(0, 0, icon, icon)
        button.setCompoundDrawables(null, picture, null, null)
        button.compoundDrawablePadding = gap
    }
}
