package me.akshitbansal.edgepad.surface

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

    /**
     * Widens the card by [by] units for a long title: every right edge moves out, and an icon that stands over the
     * text moves half as far, so it stays in the middle. Call before [finish].
     */
    fun stretch(by: Float) {
        if (iconSize > 0f && iconTop + iconSize <= titleY - ASCENT * titleSize + 1f) iconLeft += by / 2
        titleRight += by
        if (lineSize > 0f) lineRight += by
        if (trackRight > trackLeft) trackRight += by
        if (timeSize > 0f) timeRight += by
        if (framed) frameRight += by
        maxX += by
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

    // The last stretched tile: the surface asks for the same one on every frame of a title.
    private var stretchedFrom: NowGeo? = null
    private var stretchedBy = 0f
    private var stretched: NowGeo? = null

    /** [look]'s tile widened by [extra] units, as [NowGeo.stretch] does; the designed one when there is none. */
    internal fun geometry(
        look: OverlayLook,
        extra: Float,
    ): NowGeo {
        val base = geometry(look)
        if (extra <= 0f) return base
        val last = stretched
        if (last != null && stretchedFrom === base && stretchedBy == extra) return last
        val g = NowGeo(base.icon, base.line, base.progress)
        val style = if (look.style in 0 until Overlay.NOW_PLAYING.styles) look.style else 0
        build(g, style, look.layout == OverlayLayout.ONE_LINE, OverlayRules.fontSize(look.fontSize))
        g.stretch(extra)
        g.finish(PAD, PAD + ARROW_SIDE)
        stretchedFrom = base
        stretchedBy = extra
        stretched = g
        return g
    }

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
