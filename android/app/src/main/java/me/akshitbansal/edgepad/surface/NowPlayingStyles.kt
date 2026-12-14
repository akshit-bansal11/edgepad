package me.akshitbansal.edgepad.surface

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import me.akshitbansal.edgepad.ALPHA_SHIFT
import kotlin.math.roundToInt

/** A text line's height over its size, and its baseline's depth below the line's top (Lato's metrics, as CSS). */
private const val LINE = 1.2f
private const val ASCENT = 0.99f

/** How far the progress line's dot reaches above and below the line, in tile units. */
private const val THUMB_REACH = 4f

/**
 * Where one now-playing style puts its parts for one layout, set of hidden parts and font size, in tile units (dp
 * at size 100 %), measured from the design board. Each setter also grows the content box, so hidden parts close up:
 * they are never set. Built once per combination by [NowPlayingTiles]; drawing only reads it.
 */
internal class NowGeo(
    val icon: Boolean,
    val line: Boolean,
    val progress: Boolean,
) {
    var iconLeft = 0f
        private set
    var iconTop = 0f
        private set
    var iconSize = 0f
        private set
    var titleLeft = 0f
        private set
    var titleRight = 0f
        private set
    var titleY = 0f
        private set
    var titleSize = 0f
        private set
    var lineLeft = 0f
        private set
    var lineRight = 0f
        private set
    var lineY = 0f
        private set
    var lineSize = 0f
        private set
    var trackLeft = 0f
        private set
    var trackRight = 0f
        private set
    var trackY = 0f
        private set

    /** The time played and the length at the ends of the timeline, when the style has one. */
    var timeLeft = 0f
        private set
    var timeRight = 0f
        private set
    var timeY = 0f
        private set
    var timeSize = 0f
        private set

    /** Whether the progress is a ring round the icon. */
    var ringed = false
        private set

    /** A card's frame, from (0, 0) to its right and bottom, and its corners. */
    var framed = false
        private set
    var frameRight = 0f
        private set
    var frameBottom = 0f
        private set
    var radius = 0f
        private set

    /** The padded tile, the progress line as a zero-height box (null when none is drawn), the arrows' y. */
    var bounds = DESIGN_TILE
        private set
    var track: TileBounds? = null
        private set
    var arrowsY = 0f
        private set

    val iconX: Float
        get() = iconLeft + iconSize / 2
    val iconY: Float
        get() = iconTop + iconSize / 2

    private var minX = Float.MAX_VALUE
    private var minY = Float.MAX_VALUE
    private var maxX = -Float.MAX_VALUE
    private var maxY = -Float.MAX_VALUE

    fun include(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        minX = minOf(minX, left)
        minY = minOf(minY, top)
        maxX = maxOf(maxX, right)
        maxY = maxOf(maxY, bottom)
    }

    fun setIcon(
        left: Float,
        top: Float,
        size: Float,
    ) {
        iconLeft = left
        iconTop = top
        iconSize = size
        include(left, top, left + size, top + size)
    }

    /** The ring round the icon, [reach] from its centre. */
    fun setRing(reach: Float) {
        ringed = true
        include(iconX - reach, iconY - reach, iconX + reach, iconY + reach)
    }

    /** The title from [left] to [right] in a line box at [top], [lineHeight] times [size] tall; returns its bottom. */
    fun setTitle(
        left: Float,
        right: Float,
        top: Float,
        size: Float,
        lineHeight: Float = LINE,
    ): Float {
        titleLeft = left
        titleRight = right
        titleSize = size
        titleY = baseline(top, size, lineHeight)
        include(left, top, right, top + size * lineHeight)
        return top + size * lineHeight
    }

    /** The app line, as [setTitle]. */
    fun setLine(
        left: Float,
        right: Float,
        top: Float,
        size: Float,
    ): Float {
        lineLeft = left
        lineRight = right
        lineSize = size
        lineY = baseline(top, size, LINE)
        include(left, top, right, top + size * LINE)
        return top + size * LINE
    }

    /** The title and, when shown, the app line [gap] under it; returns the bottom of the last. */
    fun setTexts(
        left: Float,
        right: Float,
        top: Float,
        title: Float,
        sub: Float,
        gap: Float,
    ): Float {
        val below = setTitle(left, right, top, title)
        return if (line) setLine(left, right, below + gap, sub) else below
    }

    fun setTrack(
        left: Float,
        right: Float,
        y: Float,
    ) {
        trackLeft = left
        trackRight = right
        trackY = y
        include(left, y - THUMB_REACH, right, y + THUMB_REACH)
    }

    /** The two times, from [left] to [right], their line centred on [y]. */
    fun setTimes(
        left: Float,
        right: Float,
        y: Float,
        size: Float,
    ) {
        timeLeft = left
        timeRight = right
        timeSize = size
        timeY = baseline(y - size * LINE / 2, size, LINE)
        include(left, y - size * LINE / 2, right, y + size * LINE / 2)
    }

    fun setFrame(
        right: Float,
        bottom: Float,
        corner: Float,
    ) {
        framed = true
        frameRight = right
        frameBottom = bottom
        radius = minOf(corner, bottom / 2, right / 2)
        include(0f, 0f, right, bottom)
    }

    /** Pads the content box by [pad] above and below and [side] at each side, where the arrows go. */
    fun finish(
        pad: Float,
        side: Float,
    ) {
        bounds = TileBounds(minX - side, minY - pad, maxX + side, maxY + pad)
        arrowsY = (minY + maxY) / 2
        if (trackRight > trackLeft) track = TileBounds(trackLeft, trackY, trackRight, trackY)
    }

    private fun baseline(
        top: Float,
        size: Float,
        lineHeight: Float,
    ): Float = top + (lineHeight - LINE) * size / 2 + ASCENT * size
}

/**
 * The now-playing styles' design tiles, pure so geometry and tests read them. Each style is laid out for both
 * layouts as the board's card is: One line puts the parts side by side, Stacked puts them one under another. A
 * hidden part is never placed, so the rest close up and the box shrinks to what shows; text grows with the font
 * size and the box with it. Worked out once per (style, layout, hidden, font size) and kept.
 */
object NowPlayingTiles {
    const val UNIT_DP = 1f

    /** The room at each side of the card for the arrow to the player before or after, in tile units. */
    const val ARROW_SIDE = 16f
    private const val PAD = 4f
    private const val SLOTS = 8
    private const val LAYOUTS = 2
    private const val SIZE_STEP = 0.05f
    private val STEPS = ((OverlayRules.MAX_FONT_SIZE - OverlayRules.MIN_FONT_SIZE) / SIZE_STEP).roundToInt() + 1
    private val CACHE = arrayOfNulls<NowGeo>(Overlay.NOW_PLAYING.styles * LAYOUTS * SLOTS * STEPS)

    /** [look]'s padded tile in design units. */
    fun bounds(look: OverlayLook): TileBounds = geometry(look).bounds

    /** As [bounds] for [style] with [hidden] parts in [layout] at [fontSize]. */
    fun bounds(
        style: Int,
        hidden: Int,
        layout: OverlayLayout,
        fontSize: Float,
    ): TileBounds = geometry(style, hidden, layout, fontSize).bounds

    /** The progress line's x1..x2 at its y, a zero-height box, or null when [look] draws none to drag. */
    fun progressLine(look: OverlayLook): TileBounds? = geometry(look).track

    internal fun geometry(look: OverlayLook): NowGeo = geometry(look.style, look.hidden, look.layout, look.fontSize)

    private fun geometry(
        style: Int,
        hidden: Int,
        layout: OverlayLayout,
        fontSize: Float,
    ): NowGeo {
        val s = if (style in 0 until Overlay.NOW_PLAYING.styles) style else 0
        val icon = OverlayRules.shows(Overlay.NOW_PLAYING, hidden, OverlayPart.APP_ICON)
        val line = OverlayRules.shows(Overlay.NOW_PLAYING, hidden, OverlayPart.APP_LINE)
        val progress = OverlayRules.shows(Overlay.NOW_PLAYING, hidden, OverlayPart.PROGRESS)
        val slot = (if (icon) 0 else 1) or (if (line) 0 else 2) or (if (progress) 0 else 4)
        val step =
            ((OverlayRules.fontSize(fontSize) - OverlayRules.MIN_FONT_SIZE) / SIZE_STEP)
                .roundToInt()
                .coerceIn(0, STEPS - 1)
        val i = ((s * LAYOUTS + layout.ordinal) * SLOTS + slot) * STEPS + step
        CACHE[i]?.let { return it }
        val g = NowGeo(icon, line, progress)
        build(g, s, layout == OverlayLayout.ONE_LINE, OverlayRules.MIN_FONT_SIZE + step * SIZE_STEP)
        g.finish(PAD, PAD + ARROW_SIDE)
        CACHE[i] = g
        return g
    }

    private fun build(
        g: NowGeo,
        style: Int,
        ln: Boolean,
        fs: Float,
    ) {
        when (style) {
            0 -> full(g, ln, fs)
            1 -> card(g, ln, fs)
            2 -> centred(g, ln, fs)
            3 -> bigTitle(g, ln, fs)
            4 -> ring(g, ln, fs)
            5 -> strip(g, ln, fs)
            6 -> filling(g, ln, fs)
            7 -> words(g, ln, fs)
            8 -> roundArt(g, ln, fs)
            9 -> miniPill(g, ln, fs)
            else -> timeline(g, ln, fs)
        }
    }

    /** p1: a 40 logo, 12 to the text, 260 wide; the progress 10 under it all, as wide as the card. */
    private fun full(
        g: NowGeo,
        ln: Boolean,
        fs: Float,
    ) {
        val t = 15f * fs
        val a = 12f * fs
        val w = 260f
        val left = if (g.icon) 52f else 0f
        val textH = if (ln) maxOf(t, a) * LINE else t * LINE + if (g.line) 3f + a * LINE else 0f
        val rowH = maxOf(if (g.icon) 40f else 0f, textH)
        if (g.icon) g.setIcon(0f, (rowH - 40f) / 2, 40f)
        if (ln) {
            g.setTitle(left, w, (rowH - t * LINE) / 2, t)
            if (g.line) g.setLine(left, w, (rowH - a * LINE) / 2, a)
        } else {
            g.setTexts(left, w, (rowH - textH) / 2, t, a, 3f)
        }
        if (g.progress) g.setTrack(0f, w, rowH + 10f + 1.5f)
    }

    /** p2: a card padded 12, a 68 cover and a 150 column of text and progress, beside it or under it. */
    private fun card(
        g: NowGeo,
        ln: Boolean,
        fs: Float,
    ) {
        val t = 15f * fs
        val a = 13f * fs
        val pad = 12f
        val art = 68f
        val col = 150f
        val colH = t * LINE + (if (g.line) 4f + a * LINE else 0f) + if (g.progress) 15f else 0f
        val left: Float
        val top: Float
        if (ln) {
            val inner = maxOf(if (g.icon) art else 0f, colH)
            if (g.icon) g.setIcon(pad, pad + (inner - art) / 2, art)
            left = pad + if (g.icon) art + 12f else 0f
            top = pad + (inner - colH) / 2
            g.setFrame(left + col + pad, inner + 2 * pad, 16f)
        } else {
            if (g.icon) g.setIcon(pad + (col - art) / 2, pad, art)
            left = pad
            top = pad + if (g.icon) art + 12f else 0f
            g.setFrame(pad + col + pad, top + colH + pad, 16f)
        }
        val below = g.setTexts(left, left + col, top, t, a, 4f)
        if (g.progress) g.setTrack(left, left + col, below + 12f + 1.5f)
    }

    /** p3: a 40 logo, then the lines centred on each other with the progress under them, 200 of room. */
    private fun centred(
        g: NowGeo,
        ln: Boolean,
        fs: Float,
    ) {
        val t = 15f * fs
        val a = 13f * fs
        val room = 200f
        val blockH = t * LINE + (if (g.line) 4f + a * LINE else 0f) + if (g.progress) 15f else 0f
        val left: Float
        val top: Float
        if (ln) {
            val rowH = maxOf(if (g.icon) 40f else 0f, blockH)
            if (g.icon) g.setIcon(0f, (rowH - 40f) / 2, 40f)
            left = if (g.icon) 54f else 0f
            top = (rowH - blockH) / 2
        } else {
            if (g.icon) g.setIcon((room - 40f) / 2, 0f, 40f)
            left = 0f
            top = if (g.icon) 48f else 0f
        }
        val below = g.setTexts(left, left + room, top, t, a, 4f)
        if (g.progress) g.setTrack(left, left + room, below + 12f + 1.5f)
    }

    /** p4: a 26 black title on a 1.1 line, 250 wide, the progress 10 under it. */
    private fun bigTitle(
        g: NowGeo,
        ln: Boolean,
        fs: Float,
    ) {
        val t = 26f * fs
        val a = 15f * fs
        val w = 250f
        val tall = 1.1f
        val bottom: Float
        if (ln) {
            bottom = maxOf(t * tall, a * LINE)
            g.setTitle(0f, w, (bottom - t * tall) / 2, t, tall)
            if (g.line) g.setLine(0f, w, (bottom - a * LINE) / 2, a)
        } else {
            val below = g.setTitle(0f, w, 0f, t, tall)
            bottom = if (g.line) g.setLine(0f, w, below + 4f, a) else below
        }
        if (g.progress) g.setTrack(0f, w, bottom + 10f + 1.5f)
    }

    /** p5: a 40 logo in a 64 ring that is the progress; the ring goes with the logo. */
    private fun ring(
        g: NowGeo,
        ln: Boolean,
        fs: Float,
    ) {
        val t = 16f * fs
        val a = 13f * fs
        val room = 170f
        val ringed = g.icon && g.progress
        val art =
            when {
                ringed -> 64f
                g.icon -> 40f
                else -> 0f
            }
        val textH = t * LINE + if (g.line) 5f + a * LINE else 0f
        val left: Float
        val top: Float
        val cx: Float
        val cy: Float
        if (ln) {
            val rowH = maxOf(art, textH)
            cx = art / 2
            cy = rowH / 2
            left = if (g.icon) art + 14f else 0f
            top = (rowH - textH) / 2
        } else {
            cx = room / 2
            cy = art / 2
            left = 0f
            top = if (g.icon) art + 10f else 0f
        }
        if (g.icon) g.setIcon(cx - 20f, cy - 20f, 40f)
        if (ringed) g.setRing(32f)
        g.setTexts(left, left + room, top, t, a, 5f)
    }

    /** p6: a 270 strip, at least 40 tall, padded 9 12 9 20, its accent edge 6 wide. */
    private fun strip(
        g: NowGeo,
        ln: Boolean,
        fs: Float,
    ) {
        val t = 14f * fs
        val a = 12f * fs
        val textH = if (ln) maxOf(t, a) * LINE else t * LINE + if (g.line) 2f + a * LINE else 0f
        val h = maxOf(40f, 18f + textH)
        g.setFrame(270f, h, 8f)
        if (ln) {
            g.setTitle(20f, 258f, (h - t * LINE) / 2, t)
            if (g.line) g.setLine(20f, 258f, (h - a * LINE) / 2, a)
        } else {
            g.setTexts(20f, 258f, (h - textH) / 2, t, a, 2f)
        }
    }

    /** p7: a 256 card padded 14 all round, a 32 logo, the text centred on it; it fills as the track plays. */
    private fun filling(
        g: NowGeo,
        ln: Boolean,
        fs: Float,
    ) {
        val t = 15f * fs
        val a = 13f * fs
        val w = 256f
        val pad = 14f
        val textH = t * LINE + if (g.line) 5f + a * LINE else 0f
        val left: Float
        val top: Float
        if (ln) {
            val inner = maxOf(if (g.icon) 32f else 0f, textH)
            if (g.icon) g.setIcon(pad, pad + (inner - 32f) / 2, 32f)
            left = pad + if (g.icon) 46f else 0f
            top = pad + (inner - textH) / 2
            g.setFrame(w, inner + 2 * pad, 14f)
        } else {
            if (g.icon) g.setIcon((w - 32f) / 2, pad, 32f)
            left = pad
            top = pad + if (g.icon) 42f else 0f
            g.setFrame(w, top + textH + pad, 14f)
        }
        g.setTexts(left, w - pad, top, t, a, 5f)
    }

    /** p8: a 20 black title and the app line, 260 of room. */
    private fun words(
        g: NowGeo,
        ln: Boolean,
        fs: Float,
    ) {
        val t = 20f * fs
        val a = 15f * fs
        val room = 260f
        if (ln) {
            val rowH = maxOf(t, a) * LINE
            g.setTitle(0f, room, (rowH - t * LINE) / 2, t)
            if (g.line) g.setLine(0f, room, (rowH - a * LINE) / 2, a)
        } else {
            g.setTexts(0f, room, 0f, t, a, 6f)
        }
    }

    /** x1: the cover in a 60 circle like a record, the two lines centred on each other, 180 of room. */
    private fun roundArt(
        g: NowGeo,
        ln: Boolean,
        fs: Float,
    ) {
        val t = 15f * fs
        val a = 13f * fs
        val room = 180f
        val textH = t * LINE + if (g.line) 4f + a * LINE else 0f
        val left: Float
        val top: Float
        if (ln) {
            val rowH = maxOf(if (g.icon) 60f else 0f, textH)
            if (g.icon) g.setIcon(0f, (rowH - 60f) / 2, 60f)
            left = if (g.icon) 74f else 0f
            top = (rowH - textH) / 2
        } else {
            if (g.icon) g.setIcon((room - 60f) / 2, 0f, 60f)
            left = 0f
            top = if (g.icon) 70f else 0f
        }
        g.setTexts(left, left + room, top, t, a, 4f)
    }

    /** x2: a pill padded 6 16 6 6, a 30 round cover, a 150 column of the title and a hairline of progress. */
    private fun miniPill(
        g: NowGeo,
        ln: Boolean,
        fs: Float,
    ) {
        val t = 13f * fs
        val col = 150f
        val colH = t * LINE + if (g.progress) 6f else 0f
        val left: Float
        val top: Float
        if (ln) {
            val inner = maxOf(if (g.icon) 30f else 0f, colH)
            if (g.icon) g.setIcon(6f, 6f + (inner - 30f) / 2, 30f)
            left = 6f + if (g.icon) 40f else 0f
            top = 6f + (inner - colH) / 2
            g.setFrame(left + col + 16f, inner + 12f, 22f)
        } else {
            if (g.icon) g.setIcon(6f + (col - 30f) / 2, 6f, 30f)
            left = 6f
            top = 6f + if (g.icon) 38f else 0f
            g.setFrame(6f + col + 16f, top + colH + 6f, 22f)
        }
        val below = g.setTitle(left, left + col, top, t)
        if (g.progress) g.setTrack(left, left + col, below + 5f)
    }

    /** x3: the title and app, then a 200 timeline: the time played, the line, the length. */
    private fun timeline(
        g: NowGeo,
        ln: Boolean,
        fs: Float,
    ) {
        val t = 15f * fs
        val a = 12f * fs
        val time = 11f * fs
        val w = 200f
        val textH = t * LINE + if (g.line) 2f + a * LINE else 0f
        if (!g.progress) {
            g.setTexts(0f, w, 0f, t, a, 2f)
            return
        }
        val left: Float
        val y: Float
        if (ln) {
            val rowH = maxOf(textH, time * LINE)
            g.setTexts(0f, 150f, (rowH - textH) / 2, t, a, 2f)
            left = 164f
            y = rowH / 2
        } else {
            left = 0f
            y = g.setTexts(0f, w, 0f, t, a, 2f) + 8f + time * LINE / 2
        }
        // Each time has room for "1:02:03" at this size; the line runs between them, 8 clear of each.
        val label = 34f * fs
        g.setTimes(left, left + w, y, time)
        g.setTrack(left + label + 8f, left + w - label - 8f, y)
    }
}

/** What one now-playing draw shows; one holder, overwritten before each draw, so drawing allocates nothing. */
internal class NowPlayingData {
    var app = ""
    var titleLine = ""
    var subLine = ""
    var titleSize = 0f
    var fraction = 0f
    var scrubbing = false
    var noProgress = false

    /** The time played and the track's length, for the timeline's ends; empty draws nothing there. */
    var played = ""
    var length = ""

    /** The track's cover, drawn with no tile behind it, and the laptop's icon for the app, under its logo. */
    var art: Bitmap? = null
    var appIcon: Bitmap? = null

    /** How far, in px, the content follows a swipe; the card's frame and the arrows stay put. */
    var shift = 0f

    /** Whether an open player sits before or after this one: an arrow points each way there is one. */
    var hasPrevious = false
    var hasNext = false

    /**
     * The player beside this one, drawn a card's width away on the side [shift] uncovers, so a swipe or a switch
     * slides one card out as the other comes in. Null draws nothing there.
     */
    var beside: NowPlayingData? = null
}

/**
 * What one open player's card showed when it was last on the card, so it can slide in beside the one playing now:
 * its words as they were laid out, the laptop's icon for it, and the key its cover is filed under.
 */
class CardFace(
    val app: String,
    val titleLine: String,
    val subLine: String,
    val titleSize: Float,
    val appIcon: Bitmap?,
    val artKey: String,
)

/** Draws the now-playing piece in each of its styles, in its design tile's units. */
internal class NowPlayingStyles(
    private val kit: MediaKit,
) {
    // The look whose font is loaded, and this draw's colours and faces, set at the top of each draw.
    private var resolved: OverlayLook? = null
    private var titleInk = 0
    private var subInk = 0
    private var accentInk = 0
    private var panelInk = 0
    private lateinit var titleFace: Typeface
    private lateinit var subFace: Typeface

    // A measured block of lines: its left edge and width, kept here so drawing allocates nothing.
    private var blockLeft = 0f
    private var blockWidth = 0f

    fun draw(
        canvas: Canvas,
        box: RectF,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        // Fonts load when the look changes, never per frame.
        if (look !== resolved) {
            kit.resolve(look)
            resolved = look
        }
        val style = look.style
        val g = NowPlayingTiles.geometry(look)
        // Words only draws its title in the accent, as it always has.
        titleInk =
            if (style == WORDS) kit.partColour(look, ACCENT, kit.accent) else kit.partColour(look, TITLE, kit.ink)
        subInk = kit.partColour(look, APP, kit.readable)
        accentInk = kit.partColour(look, ACCENT, kit.accent)
        panelInk = kit.partColour(look, PANEL, kit.faint)
        titleFace = kit.face(look, if (style == BIG_TITLE || style == WORDS) Weight.BLACK else Weight.BOLD)
        subFace = kit.face(look, Weight.REGULAR)
        val bounds = g.bounds
        val scale = kit.beginTile(canvas, box, bounds)
        canvas.clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
        backdrop(canvas, style, g, data)
        val mid = NowPlayingTiles.ARROW_SIDE / 2
        arrows(canvas, bounds.left + mid, bounds.right - mid, g.arrowsY, data)
        // A swipe slides what plays inside the card, cut at the card's edge; the card itself does not move.
        canvas.save()
        clipToCard(canvas, style, g, bounds)
        canvas.translate(data.shift / scale, 0f)
        val ln = look.layout == OverlayLayout.ONE_LINE
        content(canvas, style, ln, g, data)
        val beside = data.beside
        if (beside != null && data.shift != 0f) {
            canvas.translate(if (data.shift < 0f) bounds.width else -bounds.width, 0f)
            content(canvas, style, ln, g, beside)
        }
        canvas.restore()
        kit.endTile(canvas)
    }

    private fun content(
        canvas: Canvas,
        style: Int,
        ln: Boolean,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        when (style) {
            0 -> full(canvas, ln, g, data)
            1 -> card(canvas, g, data)
            2 -> centred(canvas, ln, g, data)
            3 -> bigTitle(canvas, ln, g, data)
            4 -> ringIcon(canvas, ln, g, data)
            STRIP -> strip(canvas, ln, g, data)
            FILLING -> fillingCard(canvas, ln, g, data)
            WORDS -> wordsOnly(canvas, ln, g, data)
            ROUND_ART -> roundArt(canvas, ln, g, data)
            MINI_PILL -> miniPill(canvas, g, data)
            else -> timeline(canvas, g, data)
        }
    }

    /** What stays still under a swipe: a card's frame, the strip's edge, the filling card's fill. */
    private fun backdrop(
        canvas: Canvas,
        style: Int,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        if (!g.framed) return
        val panel =
            if (style == MINI_PILL) {
                SurfacePainter.withAlpha(panelInk, (panelInk ushr ALPHA_SHIFT) * PILL_PANEL / OPAQUE)
            } else {
                panelInk
            }
        round(canvas, g.frameRight, g.frameBottom, g.radius, panel)
        val fill =
            when {
                style == STRIP -> EDGE
                style == FILLING && g.progress && !data.noProgress -> g.frameRight * data.fraction
                else -> 0f
            }
        if (fill <= 0f) return
        // The edge and the fill follow the card's rounded corners.
        canvas.save()
        roundClip(canvas, g.frameRight, g.frameBottom, g.radius)
        kit.tFill.color = if (style == STRIP) accentInk else SurfacePainter.withAlpha(accentInk, FILL_ALPHA)
        canvas.drawRect(0f, 0f, fill, g.frameBottom, kit.tFill)
        canvas.restore()
    }

    /** Cuts the sliding content at a card's frame (past the strip's edge), else clear of the arrows. */
    private fun clipToCard(
        canvas: Canvas,
        style: Int,
        g: NowGeo,
        bounds: TileBounds,
    ) {
        if (g.framed) {
            roundClip(canvas, g.frameRight, g.frameBottom, g.radius)
            if (style == STRIP) canvas.clipRect(EDGE, 0f, g.frameRight, g.frameBottom)
        } else {
            val side = NowPlayingTiles.ARROW_SIDE
            canvas.clipRect(bounds.left + side, bounds.top, bounds.right - side, bounds.bottom)
        }
    }

    private fun roundClip(
        canvas: Canvas,
        right: Float,
        bottom: Float,
        radius: Float,
    ) {
        kit.rect.set(0f, 0f, right, bottom)
        kit.path.reset()
        kit.path.addRoundRect(kit.rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(kit.path)
    }

    private fun round(
        canvas: Canvas,
        right: Float,
        bottom: Float,
        radius: Float,
        color: Int,
    ) {
        kit.rect.set(0f, 0f, right, bottom)
        kit.tFill.color = color
        canvas.drawRoundRect(kit.rect, radius, radius, kit.tFill)
    }

    /** A chevron at [left], pointing back, when a player sits before this one, and at [right] when one follows. */
    private fun arrows(
        canvas: Canvas,
        left: Float,
        right: Float,
        y: Float,
        data: NowPlayingData,
    ) {
        val paint = kit.tStroke
        paint.color = kit.ink
        paint.strokeWidth = ARROW_SIZE / ARROW_STROKE
        val half = ARROW_SIZE / 2
        val reach = ARROW_SIZE / 4
        if (data.hasPrevious) {
            canvas.drawLine(left + reach, y - half, left - reach, y, paint)
            canvas.drawLine(left - reach, y, left + reach, y + half, paint)
        }
        if (data.hasNext) {
            canvas.drawLine(right - reach, y - half, right + reach, y, paint)
            canvas.drawLine(right + reach, y, right - reach, y + half, paint)
        }
    }

    private fun full(
        canvas: Canvas,
        ln: Boolean,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        if (g.icon) logo(canvas, data, g, g.iconSize * LOGO_ROUNDING)
        if (ln) row(canvas, g, data, ROW_GAP, Row.RIGHT) else lines(canvas, g, data)
        progress(canvas, g, data, g.trackLeft, g.trackRight, TRACK, true)
    }

    private fun card(
        canvas: Canvas,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        if (g.icon) tiledLogo(canvas, data, g)
        lines(canvas, g, data)
        progress(canvas, g, data, g.trackLeft, g.trackRight, TRACK, true)
    }

    /** The progress is as wide as the text above it. */
    private fun centred(
        canvas: Canvas,
        ln: Boolean,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        if (g.icon) logo(canvas, data, g, g.iconSize * LOGO_ROUNDING)
        block(canvas, g, data, ln, true)
        progress(canvas, g, data, blockLeft, blockLeft + blockWidth, TRACK, true)
    }

    private fun bigTitle(
        canvas: Canvas,
        ln: Boolean,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        if (ln) row(canvas, g, data, BIG_GAP, Row.AFTER) else lines(canvas, g, data)
        progress(canvas, g, data, g.trackLeft, g.trackRight, TRACK, true)
    }

    /** The icon sits in a ring that is the progress; hiding the icon or the progress hides the ring. */
    private fun ringIcon(
        canvas: Canvas,
        ln: Boolean,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        if (g.ringed && !data.noProgress) {
            val stroke = kit.tStroke
            stroke.strokeWidth = RING_STROKE
            stroke.color = kit.faint
            canvas.drawCircle(g.iconX, g.iconY, RING_RADIUS, stroke)
            stroke.color = accentInk
            kit.rect.set(g.iconX - RING_RADIUS, g.iconY - RING_RADIUS, g.iconX + RING_RADIUS, g.iconY + RING_RADIUS)
            canvas.drawArc(kit.rect, -QUARTER, FULL_TURN * data.fraction, false, stroke)
        }
        if (g.icon) logo(canvas, data, g, g.iconSize * LOGO_ROUNDING)
        if (ln) lines(canvas, g, data) else block(canvas, g, data, false, false)
    }

    /** One line: the title, then the app line at the strip's far end. */
    private fun strip(
        canvas: Canvas,
        ln: Boolean,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        if (ln) row(canvas, g, data, ROW_GAP, Row.RIGHT) else lines(canvas, g, data)
    }

    /** The card fills with the accent as the track plays, behind; this is the logo and the lines on it. */
    private fun fillingCard(
        canvas: Canvas,
        ln: Boolean,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        if (g.icon) logo(canvas, data, g, g.iconSize * LOGO_ROUNDING)
        if (ln) lines(canvas, g, data) else block(canvas, g, data, false, false)
    }

    private fun wordsOnly(
        canvas: Canvas,
        ln: Boolean,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        if (ln) row(canvas, g, data, WORDS_GAP, Row.CENTRE) else block(canvas, g, data, false, true)
    }

    /** The cover as a record: round, with a ring at its middle. */
    private fun roundArt(
        canvas: Canvas,
        ln: Boolean,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        if (g.icon) {
            logo(canvas, data, g, g.iconSize / 2)
            val stroke = kit.tStroke
            stroke.strokeWidth = SPINDLE_STROKE
            stroke.color = panelInk
            canvas.drawCircle(g.iconX, g.iconY, SPINDLE, stroke)
        }
        block(canvas, g, data, ln, true)
    }

    /** A hairline of progress; its dot shows only while it is dragged. */
    private fun miniPill(
        canvas: Canvas,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        if (g.icon) logo(canvas, data, g, g.iconSize / 2)
        text(canvas, data.titleLine, g.titleLeft, g.titleY, g.titleSize, titleFace, titleInk, Paint.Align.LEFT, g, true)
        progress(canvas, g, data, g.trackLeft, g.trackRight, HAIRLINE, false)
    }

    private fun timeline(
        canvas: Canvas,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        lines(canvas, g, data)
        if (g.track == null) return
        val paint = kit.tText
        paint.typeface = subFace
        paint.textSize = g.timeSize
        paint.color = subInk
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(data.played, g.timeLeft, g.timeY, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(data.length, g.timeRight, g.timeY, paint)
        progress(canvas, g, data, g.trackLeft, g.trackRight, TRACK, false)
    }

    /** The title and the app line, each from its left in its own room. */
    private fun lines(
        canvas: Canvas,
        g: NowGeo,
        data: NowPlayingData,
    ) {
        text(canvas, data.titleLine, g.titleLeft, g.titleY, g.titleSize, titleFace, titleInk, Paint.Align.LEFT, g, true)
        if (g.line) {
            text(canvas, data.subLine, g.lineLeft, g.lineY, g.lineSize, subFace, subInk, Paint.Align.LEFT, g, false)
        }
    }

    /**
     * The two lines as one block as wide as the wider of them: at the room's left when [anchorLeft], else centred in
     * it; each line centred in the block when [centreLines], else at its left. Leaves the block in [blockLeft] and
     * [blockWidth].
     */
    private fun block(
        canvas: Canvas,
        g: NowGeo,
        data: NowPlayingData,
        anchorLeft: Boolean,
        centreLines: Boolean,
    ) {
        val room = g.titleRight - g.titleLeft
        val title = width(data.titleLine, g.titleSize, titleFace, room)
        val sub = if (g.line) width(data.subLine, g.lineSize, subFace, room) else 0f
        blockWidth = maxOf(title, sub)
        blockLeft = if (anchorLeft) g.titleLeft else g.titleLeft + (room - blockWidth) / 2
        val right = blockLeft + blockWidth
        val align = if (centreLines) Paint.Align.CENTER else Paint.Align.LEFT
        val x = if (centreLines) blockLeft + blockWidth / 2 else blockLeft
        val y = g.titleY
        draw(canvas, data.titleLine, x, y, g.titleSize, titleFace, titleInk, align, blockLeft, right, TITLE_FLOOR)
        if (g.line) {
            draw(canvas, data.subLine, x, g.lineY, g.lineSize, subFace, subInk, align, blockLeft, right, SUB_FLOOR)
        }
    }

    /**
     * Title and app line on one row: the app line keeps its width (up to half the row) and the title takes the rest,
     * ending with an ellipsis when it must. The app line sits at the row's end ([Row.RIGHT]) or [gap] after the title,
     * and [Row.CENTRE] centres the pair.
     */
    private fun row(
        canvas: Canvas,
        g: NowGeo,
        data: NowPlayingData,
        gap: Float,
        mode: Row,
    ) {
        val room = g.titleRight - g.titleLeft
        val sub = if (g.line) minOf(width(data.subLine, g.lineSize, subFace, room), room * SUB_SHARE) else 0f
        val titleRoom = if (g.line) room - sub - gap else room
        val title = width(data.titleLine, g.titleSize, titleFace, titleRoom)
        val used = if (g.line) title + gap + sub else title
        val left = if (mode == Row.CENTRE) g.titleLeft + (room - used) / 2 else g.titleLeft
        val end = left + title
        val y = g.titleY
        draw(
            canvas,
            data.titleLine,
            left,
            y,
            g.titleSize,
            titleFace,
            titleInk,
            Paint.Align.LEFT,
            left,
            end,
            TITLE_FLOOR,
        )
        if (!g.line) return
        val x = if (mode == Row.RIGHT) g.titleRight - sub else left + title + gap
        draw(canvas, data.subLine, x, g.lineY, g.lineSize, subFace, subInk, Paint.Align.LEFT, x, x + sub, SUB_FLOOR)
    }

    /** [s] as [draw] would lay it out in [room]: its width, never more than the room. */
    private fun width(
        s: String,
        size: Float,
        face: Typeface,
        room: Float,
    ): Float {
        val paint = kit.tText
        paint.typeface = face
        paint.textSize = size
        return minOf(paint.measureText(s), room)
    }

    /** [s] in the title's or the app line's own room. */
    private fun text(
        canvas: Canvas,
        s: String,
        x: Float,
        y: Float,
        size: Float,
        face: Typeface,
        color: Int,
        align: Paint.Align,
        g: NowGeo,
        isTitle: Boolean,
    ) {
        val left = if (isTitle) g.titleLeft else g.lineLeft
        val right = if (isTitle) g.titleRight else g.lineRight
        draw(canvas, s, x, y, size, face, color, align, left, right, if (isTitle) TITLE_FLOOR else SUB_FLOOR)
    }

    /**
     * [s] at ([x], [y]) in tile units, shrunk to the room [left]..[right] leaves it (down to [floor] of [size]), and
     * what still does not fit ends with an ellipsis. Cut at the room so nothing leaks.
     */
    private fun draw(
        canvas: Canvas,
        s: String,
        x: Float,
        y: Float,
        size: Float,
        face: Typeface,
        color: Int,
        align: Paint.Align,
        left: Float,
        right: Float,
        floor: Float,
    ) {
        val paint = kit.tText
        paint.typeface = face
        paint.textSize = size
        paint.color = color
        paint.textAlign = Paint.Align.LEFT
        val room = right - left
        var w = paint.measureText(s)
        if (w > room && w > 0f) {
            paint.textSize = size * maxOf(floor, room / w)
            w = paint.measureText(s)
        }
        canvas.save()
        canvas.clipRect(left, y - size, right, y + size * DESCENT)
        if (w <= room) {
            canvas.drawText(s, start(x, w, align), y, paint)
        } else {
            val dots = paint.measureText(ELLIPSIS)
            val n = paint.breakText(s, true, maxOf(0f, room - dots), null)
            val part = paint.measureText(s, 0, n)
            val from = start(x, part + dots, align)
            canvas.drawText(s, 0, n, from, y, paint)
            canvas.drawText(ELLIPSIS, from + part, y, paint)
        }
        canvas.restore()
    }

    private fun start(
        x: Float,
        w: Float,
        align: Paint.Align,
    ): Float =
        when (align) {
            Paint.Align.LEFT -> x
            Paint.Align.RIGHT -> x - w
            else -> x - w / 2
        }

    /** The app's logo (or the cover) in the icon's box with [corner], or an empty frame when nothing plays. */
    private fun logo(
        canvas: Canvas,
        data: NowPlayingData,
        g: NowGeo,
        corner: Float,
    ) {
        val size = g.iconSize
        if (data.app.isEmpty()) {
            val stroke = kit.tStroke
            stroke.color = kit.faint
            stroke.strokeWidth = EMPTY_STROKE
            kit.rect.set(g.iconLeft, g.iconTop, g.iconLeft + size, g.iconTop + size)
            canvas.drawRoundRect(kit.rect, corner, corner, stroke)
        } else {
            kit.drawLogo(canvas, data.app, g.iconX, g.iconY, size, data.appIcon, data.art, corner)
        }
    }

    /**
     * The card's cover filling the icon's box with its rounding, or, with no cover, the logo on a tile there: the
     * tile is only a backing for logos.
     */
    private fun tiledLogo(
        canvas: Canvas,
        data: NowPlayingData,
        g: NowGeo,
    ) {
        val size = g.iconSize
        if (data.art != null && data.app.isNotEmpty()) {
            kit.drawLogo(canvas, data.app, g.iconX, g.iconY, size, data.appIcon, data.art, CARD_ART_CORNER)
            return
        }
        kit.rect.set(g.iconLeft, g.iconTop, g.iconLeft + size, g.iconTop + size)
        kit.tFill.color = kit.faint
        canvas.drawRoundRect(kit.rect, CARD_ART_CORNER, CARD_ART_CORNER, kit.tFill)
        val logo = size * CARD_LOGO
        if (data.app.isEmpty()) {
            val stroke = kit.tStroke
            stroke.color = kit.faint
            stroke.strokeWidth = EMPTY_STROKE
            val half = logo / 2
            kit.rect.set(g.iconX - half, g.iconY - half, g.iconX + half, g.iconY + half)
            canvas.drawRoundRect(kit.rect, logo * LOGO_ROUNDING, logo * LOGO_ROUNDING, stroke)
        } else {
            kit.drawLogo(canvas, data.app, g.iconX, g.iconY, logo, data.appIcon, null, logo * LOGO_ROUNDING)
        }
    }

    /**
     * The progress line from [x1] to [x2] at the track's y, [width] thick, the played part in the accent, and the
     * dot a finger drags to seek ([thumb], or always while held); none when hidden or a dial scrubs.
     */
    private fun progress(
        canvas: Canvas,
        g: NowGeo,
        data: NowPlayingData,
        x1: Float,
        x2: Float,
        width: Float,
        thumb: Boolean,
    ) {
        if (data.noProgress || g.track == null) return
        val stroke = kit.tStroke
        stroke.strokeWidth = width
        stroke.color = kit.faint
        canvas.drawLine(x1, g.trackY, x2, g.trackY, stroke)
        stroke.color = accentInk
        val played = x1 + (x2 - x1) * data.fraction
        canvas.drawLine(x1, g.trackY, played, g.trackY, stroke)
        if (!thumb && !data.scrubbing) return
        kit.tFill.color = accentInk
        canvas.drawCircle(played, g.trackY, if (data.scrubbing) TILE_THUMB_HELD else TILE_THUMB, kit.tFill)
    }

    /** Where a one-line row puts its app line. */
    private enum class Row { RIGHT, AFTER, CENTRE }

    private companion object {
        // Styles drawn by index, and the colour parts in OverlayCatalogue's order.
        const val BIG_TITLE = 3
        const val STRIP = 5
        const val FILLING = 6
        const val WORDS = 7
        const val ROUND_ART = 8
        const val MINI_PILL = 9
        const val TITLE = 0
        const val APP = 1
        const val ACCENT = 2
        const val PANEL = 3

        const val FILL_ALPHA = 0.22f
        const val TITLE_FLOOR = 0.7f
        const val SUB_FLOOR = 0.5f
        const val ELLIPSIS = "…"

        /** The app line's most of a shared row. */
        const val SUB_SHARE = 0.5f

        /** Gaps between title and app line on one row: Full and Strip, Big title, Words only. */
        const val ROW_GAP = 8f
        const val BIG_GAP = 10f
        const val WORDS_GAP = 12f

        /** The mini pill's panel, as a share of the panel colour's own strength. */
        const val PILL_PANEL = 0.4f
        const val OPAQUE = 255f

        /** The strip's accent edge. */
        const val EDGE = 6f

        /** Room under the baseline for descenders when a text is clipped, as a fraction of its size. */
        const val DESCENT = 0.35f

        /** An app icon's rounding, as a fraction of its size; Card's cover corners and logo share of its tile. */
        const val LOGO_ROUNDING = 0.22f
        const val CARD_ART_CORNER = 10f
        const val CARD_LOGO = 0.53f
        const val EMPTY_STROKE = 1.5f

        /** The ring round the icon: radius and stroke; a turn and its quarter, in degrees. */
        const val RING_RADIUS = 30f
        const val RING_STROKE = 4f
        const val QUARTER = 90f
        const val FULL_TURN = 360f

        /** The round cover's middle ring. */
        const val SPINDLE = 6f
        const val SPINDLE_STROKE = 2f

        /** The progress line's thickness, the mini pill's hairline, and its dot at rest and held. */
        const val TRACK = 3f
        const val HAIRLINE = 2f
        const val TILE_THUMB = 4f
        const val TILE_THUMB_HELD = 6f

        /** How tall the arrows to the other players are, and their height over their stroke's width. */
        const val ARROW_SIZE = 14f
        const val ARROW_STROKE = 7f
    }
}
