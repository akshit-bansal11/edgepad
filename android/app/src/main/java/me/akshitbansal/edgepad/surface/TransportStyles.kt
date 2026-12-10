package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.protocol.ActionId

/** The transport styles' design tiles, pure so geometry and tests read them. Null keeps the first style's maths. */
object TransportTiles {
    const val UNIT_DP = 1f
    const val BUTTONS = 5

    // Five buttons in a row, the seek pair on the outside, as Circles, Squares and Outlined play lay them.
    private val ROW_WIDE = floatArrayOf(-112f, 0f, -56f, 0f, 0f, 0f, 56f, 0f, 112f, 0f)

    // Measured from the design's SVG with strokes, padded by 4 and clamped to the tile; CENTRES count from the middle.
    private val BOUNDS =
        arrayOf(
            null,
            TileBounds(11f, 52f, 289f, 112f),
            TileBounds(10f, 50f, 290f, 114f),
            TileBounds(122f, 0f, 178f, 160f),
            TileBounds(11f, 54f, 289f, 110f),
            TileBounds(19f, 36f, 281f, 124f),
            TileBounds(20f, 50f, 280f, 114f),
            TileBounds(9f, 53f, 291f, 111f),
            TileBounds(27f, 48f, 273f, 127f),
            TileBounds(32f, 62f, 268f, 102f),
        )
    private val CENTRES =
        arrayOf(
            null,
            ROW_WIDE,
            floatArrayOf(-104f, 0f, -56f, 0f, 0f, 0f, 56f, 0f, 104f, 0f),
            floatArrayOf(0f, -60f, 0f, -30f, 0f, 0f, 0f, 30f, 0f, 60f),
            ROW_WIDE,
            floatArrayOf(-116f, 0f, -66f, 0f, 0f, 0f, 66f, 0f, 116f, 0f),
            ROW_WIDE,
            floatArrayOf(-109f, 0f, -55f, 0f, 0f, 0f, 55f, 0f, 109f, 0f),
            floatArrayOf(-106f, 22.5f, -54f, 0.5f, 0f, -11.5f, 54f, 0.5f, 106f, 22.5f),
            floatArrayOf(-100f, 0f, -50f, 0f, 0f, 0f, 50f, 0f, 100f, 0f),
        )

    // The play button's half height or radius: a rectangle's short half, the Blue icons' glyph half.
    private val PLAY_RADII = floatArrayOf(0f, 26f, 24f, 15f, 24f, 40f, 26f, 23f, 24f, 14f)

    /** The hidden-set bits of the four hideable buttons, in the order [Overlay.TRANSPORT] stores them. */
    private const val BIT_SEEK_BACK = 1
    private const val BIT_PREVIOUS = 2
    private const val BIT_NEXT = 4
    private const val BIT_SEEK_FORWARD = 8
    const val SEEK_BITS = BIT_SEEK_BACK or BIT_SEEK_FORWARD

    // Frame sizes shared with the drawing: the half height of Pill and Segments, the half width of Upright.
    internal const val PILL_HALF_H = 28f
    internal const val SEG_HALF_H = 24f
    internal const val UPRIGHT_HALF_W = 24f

    private const val MASKS = 32
    private const val PAD = 4f
    private const val TILE_W = 300f
    private const val TILE_H = 160f
    private const val PLAY = 2
    private const val UPRIGHT = 3
    private const val SEGMENTS = 7

    // Button index by the hidden bit it carries, and each side's buttons from the one nearest play outward.
    private val BIT_OF = intArrayOf(BIT_SEEK_BACK, BIT_PREVIOUS, 0, BIT_NEXT, BIT_SEEK_FORWARD)
    private val BACK_ORDER = intArrayOf(1, 0)
    private val FORWARD_ORDER = intArrayOf(3, 4)

    // A side button's half size, and play's half width and height, with strokes: what each style's bounds hold.
    private val SIDE_HALF = floatArrayOf(0f, 23f, 24f, 13f, 23f, 11f, 14f, 14f, 13f, 14f)
    private val PLAY_HALF_W = floatArrayOf(0f, 26f, 28f, 15f, 24f, 40f, 28f, 27f, 24f, 14f)
    private val PLAY_HALF_H = floatArrayOf(0f, 26f, 24f, 15f, 24f, 40f, 28f, 24f, 24f, 16f)

    // A frame's drawn edge from play with 0, 1 and 2 buttons on that side; null where the style has no frame.
    private val EDGES =
        arrayOf<FloatArray?>(
            null,
            null,
            floatArrayOf(32f, 88f, 136f),
            floatArrayOf(24f, 46f, 76f),
            null,
            null,
            null,
            floatArrayOf(27f, 82f, 136f),
            null,
            null,
        )

    // Worked out once for every style and hidden set, so neither drawing nor hit-testing allocates.
    private val BOUNDS_T = arrayOfNulls<TileBounds>(BOUNDS.size * MASKS)
    private val CENTRES_T = arrayOfNulls<FloatArray>(BOUNDS.size * MASKS)

    init {
        for (style in 1 until BOUNDS.size) {
            for (mask in 0 until MASKS) close(style, mask)
        }
    }

    /** Closes [style] up around the buttons [hidden] leaves: each side's shown buttons take the slots nearest play. */
    private fun close(
        style: Int,
        hidden: Int,
    ) {
        val full = BOUNDS[style] ?: return
        val base = CENTRES[style] ?: return
        val at = FloatArray(BUTTONS * 2) { (if (it % 2 == 0) full.centreX else full.centreY) + base[it] }
        val slots = at.copyOf()
        val px = at[PLAY * 2]
        val py = at[PLAY * 2 + 1]
        val ext = floatArrayOf(px - PLAY_HALF_W[style], py - PLAY_HALF_H[style], px + PLAY_HALF_W[style], 0f)
        ext[3] = py + PLAY_HALF_H[style]
        val back = seat(style, hidden, BACK_ORDER, slots, at, ext)
        val forward = seat(style, hidden, FORWARD_ORDER, slots, at, ext)
        val edges = EDGES[style]
        if (edges != null) {
            val pad = if (style == SEGMENTS) FRAME_PAD else 0f
            if (style == UPRIGHT) {
                ext[0] = minOf(ext[0], px - UPRIGHT_HALF_W - pad)
                ext[1] = minOf(ext[1], py - edges[back] - pad)
                ext[2] = maxOf(ext[2], px + UPRIGHT_HALF_W + pad)
                ext[3] = maxOf(ext[3], py + edges[forward] + pad)
            } else {
                val half = if (style == SEGMENTS) SEG_HALF_H else PILL_HALF_H
                ext[0] = minOf(ext[0], px - edges[back] - pad)
                ext[1] = minOf(ext[1], py - half - pad)
                ext[2] = maxOf(ext[2], px + edges[forward] + pad)
                ext[3] = maxOf(ext[3], py + half + pad)
            }
        }
        val tile =
            TileBounds(
                maxOf(0f, ext[0] - PAD),
                maxOf(0f, ext[1] - PAD),
                minOf(TILE_W, ext[2] + PAD),
                minOf(TILE_H, ext[3] + PAD),
            )
        for (i in at.indices) at[i] -= if (i % 2 == 0) tile.centreX else tile.centreY
        BOUNDS_T[style * MASKS + hidden] = tile
        CENTRES_T[style * MASKS + hidden] = at
    }

    /** Seats one side's shown buttons in its [order] of [slots], grows [ext] over them; returns how many. */
    private fun seat(
        style: Int,
        hidden: Int,
        order: IntArray,
        slots: FloatArray,
        at: FloatArray,
        ext: FloatArray,
    ): Int {
        var n = 0
        val half = SIDE_HALF[style]
        for (button in order) {
            if (hidden and BIT_OF[button] != 0) continue
            val slot = order[n++]
            val x = slots[slot * 2]
            val y = slots[slot * 2 + 1]
            at[button * 2] = x
            at[button * 2 + 1] = y
            ext[0] = minOf(ext[0], x - half)
            ext[1] = minOf(ext[1], y - half)
            ext[2] = maxOf(ext[2], x + half)
            ext[3] = maxOf(ext[3], y + half)
        }
        return n
    }

    /** A frame's half stroke beyond its drawn edge, in Segments. */
    private const val FRAME_PAD = 1f

    /** The tile bounds with the parts [hidden] hides, closed up; null for the first style. */
    fun bounds(
        style: Int,
        hidden: Int = 0,
    ): TileBounds? = BOUNDS_T.getOrNull(style * MASKS + (hidden and (MASKS - 1)))

    /** [look]'s tile in design units: its measured extents, or the whole design tile where it has none. */
    fun bounds(look: OverlayLook): TileBounds = bounds(look.style, look.hidden) ?: DESIGN_TILE

    /**
     * x, y per button in the order seek back, previous, play, next, seek forward, in tile units from the centre of
     * [bounds] with the parts [hidden] hides, closed up (a hidden button's value is not meaningful); null for the
     * first style, whose buttons sit by the gap formula.
     */
    fun centres(
        style: Int,
        hidden: Int = 0,
    ): FloatArray? = CENTRES_T.getOrNull(style * MASKS + (hidden and (MASKS - 1)))

    /** The play disc's radius in tile units; 0 where the style has no tile. */
    fun playRadius(style: Int): Float = PLAY_RADII.getOrElse(style) { 0f }

    /** How many of seek back and previous [hidden] leaves shown: the buttons on play's back side. */
    fun backShown(hidden: Int): Int =
        (if (hidden and BIT_SEEK_BACK == 0) 1 else 0) + (if (hidden and BIT_PREVIOUS == 0) 1 else 0)

    /** How many of next and seek forward [hidden] leaves shown. */
    fun forwardShown(hidden: Int): Int =
        (if (hidden and BIT_NEXT == 0) 1 else 0) + (if (hidden and BIT_SEEK_FORWARD == 0) 1 else 0)

    /** A frame's drawn edge from the play centre with [shown] buttons on that side; 0 where [style] has no frame. */
    fun frameEdge(
        style: Int,
        shown: Int,
    ): Float = EDGES.getOrNull(style)?.get(shown) ?: 0f
}

/** The transport's five hit rects, owned by the caller and reused every draw. */
internal class TransportRects {
    val play = RectF()
    val previous = RectF()
    val next = RectF()
    val seekBack = RectF()
    val seekForward = RectF()
}

/** Draws the transport in each of its styles. */
internal class TransportStyles(
    private val kit: MediaKit,
) {
    // The play disc casts a soft accent glow downward, the one control on the surface that is lifted.
    private val playPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = kit.accent }
    private val seekPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.bold
            color = kit.ink
            textAlign = Paint.Align.CENTER
        }
    private val prevShape = skipShape(-1f)
    private val nextShape = skipShape(1f)
    private val seekBackShape = seekShape(true)
    private val seekForwardShape = seekShape(false)
    private val playShape =
        Path().apply {
            moveTo(-PLAY_TRI_BACK, -PAUSE_HALF_H)
            lineTo(-PLAY_TRI_BACK, PAUSE_HALF_H)
            lineTo(PLAY_TRI_TIP, 0f)
            close()
        }
    private var seekBack = Seek.DEFAULT_BACK
    private var seekBackText = seekBack.toString()
    private var seekForward = Seek.DEFAULT_FORWARD
    private var seekForwardText = seekForward.toString()

    init {
        rescale()
    }

    /** Follows the transport's size into the glow; called when the size changes, never while drawing. */
    fun rescale() {
        playPaint.setShadowLayer(
            kit.transportPx(PLAY_GLOW_DP),
            0f,
            kit.transportPx(PLAY_GLOW_DROP_DP),
            SurfacePainter.withAlpha(kit.accent, PLAY_GLOW_ALPHA),
        )
    }

    /** Seek back and forward's seconds, as the numbers drawn in their arrows; cut once, here, not while drawing. */
    fun setSeekSeconds(
        back: Int,
        forward: Int,
    ) {
        if (back != seekBack) {
            seekBack = back
            seekBackText = back.toString()
        }
        if (forward != seekForward) {
            seekForward = forward
            seekForwardText = forward.toString()
        }
    }

    /** [seekPressed] is -1 for back, 1 for forward, else 0; the seek buttons draw only when [seeks]. */
    fun draw(
        canvas: Canvas,
        style: Int,
        look: OverlayLook,
        rects: TransportRects,
        playing: Boolean,
        pressed: ActionId?,
        seekPressed: Int,
        seeks: Boolean,
    ) {
        when (style) {
            in 1 until PLAY_KIND.size -> tiled(canvas, style, look, rects, playing, pressed, seekPressed, seeks)
            else -> style1(canvas, look, rects, playing, pressed, seekPressed, seeks)
        }
    }

    /**
     * A tile style: every button is drawn in tile units around the centre of the hit rect the caller gave it, so a
     * tap and its drawing always agree. A button [look] hides draws no glyph and no container, and the frame closes up.
     */
    private fun tiled(
        canvas: Canvas,
        style: Int,
        look: OverlayLook,
        rects: TransportRects,
        playing: Boolean,
        pressed: ActionId?,
        seekPressed: Int,
        seeks: Boolean,
    ) {
        val unit = kit.transportPx(TransportTiles.UNIT_DP)
        val scale = unit * GLYPH_SCALE[style]
        val ink = if (style == BLUE_ICONS) kit.accent else kit.ink
        val hidden = look.hidden or (if (seeks) 0 else TransportTiles.SEEK_BITS)
        val back = TransportTiles.backShown(hidden)
        val forward = TransportTiles.forwardShown(hidden)
        frame(canvas, style, rects.play, unit, back, forward)
        if (seeks && look.shows(OverlayPart.SEEK_BACK)) {
            button(canvas, style, rects.seekBack, unit, seekPressed < 0)
            seek(canvas, rects.seekBack, scale, true, ink)
        }
        if (look.shows(OverlayPart.PREVIOUS)) {
            button(canvas, style, rects.previous, unit, pressed == ActionId.PREVIOUS_TRACK)
            skip(canvas, rects.previous, scale, true, ink)
        }
        if (look.shows(OverlayPart.NEXT)) {
            button(canvas, style, rects.next, unit, pressed == ActionId.NEXT_TRACK)
            skip(canvas, rects.next, scale, false, ink)
        }
        if (seeks && look.shows(OverlayPart.SEEK_FORWARD)) {
            button(canvas, style, rects.seekForward, unit, seekPressed > 0)
            seek(canvas, rects.seekForward, scale, false, ink)
        }
        play(canvas, style, rects.play, unit, playing, pressed == ActionId.PLAY_PAUSE)
        if (style == SEGMENTS) dividers(canvas, rects.play, unit, back, forward)
    }

    /** The style's frame behind the buttons, in tile units around the play centre, [back] and [forward] deep. */
    private fun frame(
        canvas: Canvas,
        style: Int,
        hit: RectF,
        unit: Float,
        back: Int,
        forward: Int,
    ) {
        if (style != PILL && style != UPRIGHT && style != SEGMENTS) return
        canvas.save()
        canvas.translate(hit.centerX(), hit.centerY())
        canvas.scale(unit, unit)
        val before = TransportTiles.frameEdge(style, back)
        val after = TransportTiles.frameEdge(style, forward)
        when (style) {
            PILL -> {
                kit.tFill.color = kit.faint
                val half = TransportTiles.PILL_HALF_H
                canvas.drawRoundRect(-before, -half, after, half, half, half, kit.tFill)
            }

            UPRIGHT -> {
                kit.tFill.color = kit.faint
                val half = TransportTiles.UPRIGHT_HALF_W
                canvas.drawRoundRect(-half, -before, half, after, half, half, kit.tFill)
            }

            else -> {
                stroke(kit.faint, FRAME_STROKE, Paint.Cap.BUTT)
                val half = TransportTiles.SEG_HALF_H
                canvas.drawRoundRect(-before, -half, after, half, SEG_RX, SEG_RX, kit.tStroke)
            }
        }
        canvas.restore()
    }

    /** Segments' dividers that still fall inside its frame, over the play cell's fill. */
    private fun dividers(
        canvas: Canvas,
        hit: RectF,
        unit: Float,
        back: Int,
        forward: Int,
    ) {
        canvas.save()
        canvas.translate(hit.centerX(), hit.centerY())
        canvas.scale(unit, unit)
        stroke(kit.faint, FRAME_STROKE, Paint.Cap.BUTT)
        val before = TransportTiles.frameEdge(SEGMENTS, back)
        val after = TransportTiles.frameEdge(SEGMENTS, forward)
        val half = TransportTiles.SEG_HALF_H
        for (x in SEG_DIVIDERS) {
            if (if (x < 0f) -x < before else x < after) canvas.drawLine(x, -half, x, half, kit.tStroke)
        }
        canvas.restore()
    }

    /** A side button's press disc and, in Circles and Squares, its outline. */
    private fun button(
        canvas: Canvas,
        style: Int,
        hit: RectF,
        unit: Float,
        held: Boolean,
    ) {
        val cx = hit.centerX()
        val cy = hit.centerY()
        if (held) kit.pressDisc(canvas, cx, cy, minOf(kit.dp(Space.TOUCH) / 2, OUTER_R * unit))
        if (style != CIRCLES && style != SQUARES) return
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(unit, unit)
        stroke(kit.faint, FRAME_STROKE, Paint.Cap.BUTT)
        if (style == CIRCLES) {
            canvas.drawCircle(0f, 0f, OUTER_R, kit.tStroke)
        } else {
            centredRect(canvas, OUTER_R, OUTER_R, SQUARE_RX, kit.tStroke)
        }
        canvas.restore()
    }

    /** Previous or next: a bar and a triangle, stroked. */
    private fun skip(
        canvas: Canvas,
        hit: RectF,
        scale: Float,
        back: Boolean,
        ink: Int,
    ) {
        canvas.save()
        canvas.translate(hit.centerX(), hit.centerY())
        canvas.scale(scale, scale)
        stroke(ink, SKIP_STROKE, Paint.Cap.BUTT)
        canvas.drawPath(if (back) prevShape else nextShape, kit.tStroke)
        canvas.restore()
    }

    /** A seek button's open ring with its head, and its seconds in the middle. */
    private fun seek(
        canvas: Canvas,
        hit: RectF,
        scale: Float,
        back: Boolean,
        ink: Int,
    ) {
        canvas.save()
        canvas.translate(hit.centerX(), hit.centerY())
        canvas.scale(scale, scale)
        stroke(ink, SEEK_STROKE, Paint.Cap.ROUND)
        canvas.drawPath(if (back) seekBackShape else seekForwardShape, kit.tStroke)
        val text = if (back) seekBackText else seekForwardText
        val paint = kit.tText
        paint.typeface = Type.black
        paint.color = ink
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = if (text.length > 2) SEEK_TILE_TEXT3 else SEEK_TILE_TEXT
        canvas.drawText(text, 0f, SEEK_TEXT_DROP, paint)
        canvas.restore()
    }

    /** The play button in the style's shape, with its pause or play glyph; Blue icons has the glyph alone. */
    private fun play(
        canvas: Canvas,
        style: Int,
        hit: RectF,
        unit: Float,
        playing: Boolean,
        held: Boolean,
    ) {
        val kind = PLAY_KIND[style]
        val radius = TransportTiles.playRadius(style)
        canvas.save()
        canvas.translate(hit.centerX(), hit.centerY())
        canvas.scale(unit, unit)
        when (kind) {
            KIND_DISC -> {
                kit.tFill.color = kit.accent
                canvas.drawCircle(0f, 0f, radius, kit.tFill)
            }

            KIND_RING -> {
                stroke(kit.accent, PLAY_RING_STROKE, Paint.Cap.BUTT)
                canvas.drawCircle(0f, 0f, radius, kit.tStroke)
            }

            KIND_RECT -> {
                kit.tFill.color = kit.accent
                centredRect(canvas, PLAY_HALF_W[style], radius, PLAY_RX[style], kit.tFill)
            }
        }
        if (held) kit.pressDisc(canvas, 0f, 0f, radius)
        val glyph = if (kind == KIND_DISC || kind == KIND_RECT) kit.onAccent else kit.accent
        if (style == BLUE_ICONS) canvas.scale(BLUE_PLAY_SCALE, BLUE_PLAY_SCALE)
        kit.tFill.color = glyph
        if (playing) {
            bar(canvas, PAUSE_LEFT)
            bar(canvas, PAUSE_RIGHT)
        } else {
            canvas.drawPath(playShape, kit.tFill)
        }
        canvas.restore()
    }

    /** One bar of the pause glyph, from [left] in tile units. */
    private fun bar(
        canvas: Canvas,
        left: Float,
    ) {
        canvas.drawRoundRect(left, -PAUSE_HALF_H, left + PAUSE_W, PAUSE_HALF_H, PAUSE_RX, PAUSE_RX, kit.tFill)
    }

    /** A rounded rectangle [halfW] by [halfH] tile units either side of the origin. */
    private fun centredRect(
        canvas: Canvas,
        halfW: Float,
        halfH: Float,
        radius: Float,
        paint: Paint,
    ) {
        canvas.drawRoundRect(-halfW, -halfH, halfW, halfH, radius, radius, paint)
    }

    /** The tile stroke paint set to [color], [width] tile units and [cap]; the join stays round. */
    private fun stroke(
        color: Int,
        width: Float,
        cap: Paint.Cap,
    ) {
        kit.tStroke.color = color
        kit.tStroke.strokeWidth = width
        kit.tStroke.strokeCap = cap
    }

    private fun style1(
        canvas: Canvas,
        look: OverlayLook,
        rects: TransportRects,
        playing: Boolean,
        pressed: ActionId?,
        seekPressed: Int,
        seeks: Boolean,
    ) {
        if (seeks && look.shows(OverlayPart.SEEK_BACK)) drawSeek(canvas, rects.seekBack, true, seekPressed < 0)
        if (seeks && look.shows(OverlayPart.SEEK_FORWARD)) {
            drawSeek(canvas, rects.seekForward, false, seekPressed > 0)
        }
        val skipRadius = kit.dp(Space.TOUCH) / 2
        val prev = rects.previous
        if (look.shows(OverlayPart.PREVIOUS)) {
            if (pressed == ActionId.PREVIOUS_TRACK) kit.pressDisc(canvas, prev.centerX(), prev.centerY(), skipRadius)
            kit.drawIcon(canvas, kit.skipBackIcon, prev.centerX(), prev.centerY(), kit.transportPx(SKIP_DP))
        }
        val next = rects.next
        if (look.shows(OverlayPart.NEXT)) {
            if (pressed == ActionId.NEXT_TRACK) kit.pressDisc(canvas, next.centerX(), next.centerY(), skipRadius)
            kit.drawIcon(canvas, kit.skipForwardIcon, next.centerX(), next.centerY(), kit.transportPx(SKIP_DP))
        }
        val cx = rects.play.centerX()
        val cy = rects.play.centerY()
        val radius = kit.transportPx(ControlSurface.PLAY_DP) / 2
        canvas.drawCircle(cx, cy, radius, playPaint)
        if (pressed == ActionId.PLAY_PAUSE) kit.pressDisc(canvas, cx, cy, radius)
        // On the accent disc in its own on-accent colour: a pause while playing, else a play.
        kit.drawIcon(canvas, if (playing) kit.pauseIcon else kit.playIcon, cx, cy, kit.transportPx(PLAY_ICON_DP))
    }

    /** One seek button: the refresh arrow (turned anticlockwise when [back]) with its seconds inside the circle. */
    private fun drawSeek(
        canvas: Canvas,
        hit: RectF,
        back: Boolean,
        pressed: Boolean,
    ) {
        val cx = hit.centerX()
        val cy = hit.centerY()
        if (pressed) kit.pressDisc(canvas, cx, cy, kit.dp(Space.TOUCH) / 2)
        val text = if (back) seekBackText else seekForwardText
        if (back) {
            canvas.save()
            canvas.scale(-1f, 1f, cx, cy)
            kit.drawIcon(canvas, kit.seekIcon, cx, cy, kit.transportPx(SEEK_DP))
            canvas.restore()
        } else {
            kit.drawIcon(canvas, kit.seekIcon, cx, cy, kit.transportPx(SEEK_DP))
        }
        // Three digits take a smaller size, so the number stays inside the circle.
        seekPaint.textSize = kit.transportPx(if (text.length > 2) SEEK_TEXT3_DP else SEEK_TEXT_DP)
        canvas.drawText(text, cx, cy - (seekPaint.ascent() + seekPaint.descent()) / 2, seekPaint)
    }

    companion object {
        /** The play disc's glow: how soft, how far down it falls, and how strong. */
        private const val PLAY_GLOW_DP = 14f
        private const val PLAY_GLOW_DROP_DP = 6f
        private const val PLAY_GLOW_ALPHA = 0.35f

        /** A skip arrow, and a seek button's arrow; [PieceGeometry.transportBox] reads both. */
        const val SKIP_DP = 24f
        const val SEEK_DP = 34f

        /** A seek button's number's size inside it, for two digits and for three. */
        private const val SEEK_TEXT_DP = 10f
        private const val SEEK_TEXT3_DP = 7.5f
        private const val PLAY_ICON_DP = 24f

        // The tile styles, by index; index 0 is the gap-formula style above and has no tile.
        private const val CIRCLES = 1
        private const val PILL = 2
        private const val UPRIGHT = 3
        private const val SQUARES = 4
        private const val SEGMENTS = 7
        private const val BLUE_ICONS = 9
        private const val KIND_DISC = 0
        private const val KIND_RING = 1
        private const val KIND_RECT = 2
        private const val KIND_NONE = 3

        /** How each style shapes its play button, and a rectangle's half width and corner radius. */
        private val PLAY_KIND =
            intArrayOf(
                KIND_DISC,
                KIND_DISC,
                KIND_RECT,
                KIND_DISC,
                KIND_RECT,
                KIND_DISC,
                KIND_RING,
                KIND_RECT,
                KIND_DISC,
                KIND_NONE,
            )
        private val PLAY_HALF_W = floatArrayOf(0f, 0f, 28f, 0f, 24f, 0f, 0f, 27f, 0f, 0f)
        private val PLAY_RX = floatArrayOf(0f, 0f, 24f, 0f, 12f, 0f, 0f, 0f, 0f, 0f)

        /** Each style's scale on its side glyphs. */
        private val GLYPH_SCALE = floatArrayOf(1f, 1f, 1f, 0.7f, 1f, 0.8f, 1f, 1f, 0.9f, 1f)
        private const val BLUE_PLAY_SCALE = 1.4f
        private const val OUTER_R = 22f
        private const val SQUARE_RX = 10f
        private const val FRAME_STROKE = 2f
        private const val SKIP_STROKE = 2.4f
        private const val SEEK_STROKE = 2.2f
        private const val PLAY_RING_STROKE = 3f
        private const val SEG_RX = 12f
        private val SEG_DIVIDERS = floatArrayOf(-82f, -27f, 27f, 82f)
        private const val PAUSE_LEFT = -6f
        private const val PAUSE_RIGHT = 1.5f
        private const val PAUSE_W = 4.5f
        private const val PAUSE_HALF_H = 9f
        private const val PAUSE_RX = 1.5f
        private const val PLAY_TRI_BACK = 5f
        private const val PLAY_TRI_TIP = 8f
        private const val SEEK_RING_R = 13f
        private const val SEEK_HEAD = 6f
        private const val SEEK_TILE_TEXT = 10f
        private const val SEEK_TILE_TEXT3 = 8f
        private const val SEEK_TEXT_DROP = 4f
        private const val RING_SHOULDER = 0.7f
        private const val SKIP_BAR = 8f
        private const val SKIP_TIP = 4f

        /** Previous ([side] -1) or next (1): a bar on the [side] edge and a triangle pointing away from it. */
        private fun skipShape(side: Float): Path =
            Path().apply {
                moveTo(side * SKIP_BAR, -PAUSE_HALF_H)
                lineTo(side * SKIP_BAR, PAUSE_HALF_H)
                moveTo(-side * SKIP_BAR, -PAUSE_HALF_H)
                lineTo(side * SKIP_TIP, 0f)
                lineTo(-side * SKIP_BAR, PAUSE_HALF_H)
                close()
            }

        /** A seek button's ring, open at the top, with its arrow head at the cut, around the origin. */
        private fun seekShape(back: Boolean): Path {
            val side = if (back) -1f else 1f
            val r = SEEK_RING_R
            val shoulderX = side * r * RING_SHOULDER
            val shoulderY = -r * RING_SHOULDER
            return Path().apply {
                moveTo(shoulderX, shoulderY)
                arcTo(RectF(-r, -r, r, r), if (back) -135f else -45f, if (back) -315f else 315f)
                moveTo(shoulderX, shoulderY - SEEK_HEAD)
                lineTo(shoulderX, shoulderY)
                lineTo(shoulderX - side * SEEK_HEAD, shoulderY)
            }
        }
    }
}
