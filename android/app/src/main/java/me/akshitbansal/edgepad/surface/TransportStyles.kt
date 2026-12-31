package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import me.akshitbansal.edgepad.ALPHA_SHIFT
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.protocol.ActionId
import kotlin.math.roundToInt

/**
 * The transport styles' geometry in design units, pure so layout, the widget and tests read it. Each style is set out
 * as a row around play, measured from the design's cards; Stacked turns the row a quarter clockwise, as the design
 * does, with the seek numbers, the play glyph and Two rows' chips kept upright.
 */
object TransportTiles {
    const val UNIT_DP = 1f
    const val BUTTONS = 5
    const val STYLES = 13

    /** The floats [hitRects] writes: left, top, right, bottom per button, in [centres]' order. */
    const val HIT_FLOATS = BUTTONS * 4

    /** The hidden-set bits of the four hideable buttons, in the order [Overlay.TRANSPORT] stores them. */
    internal const val BIT_SEEK_BACK = 1
    internal const val BIT_PREVIOUS = 2
    internal const val BIT_NEXT = 4
    internal const val BIT_SEEK_FORWARD = 8
    const val SEEK_BITS = BIT_SEEK_BACK or BIT_SEEK_FORWARD

    // The styles, by stored index.
    internal const val PLAIN = 0
    internal const val CIRCLES = 1
    internal const val PILL = 2
    internal const val SQUARES = 3
    internal const val OUTLINED = 5
    internal const val SEGMENTS = 6
    internal const val BLUE_ICONS = 8
    internal const val WHEEL = 9
    internal const val TWO_ROWS = 10
    internal const val JUST_THREE = 11
    internal const val SOFT_KEYS = 12

    /** Play's place in the button order. */
    internal const val PLAY = 2

    // Frame sizes shared with the drawing: Pill's and Segments' half height, the Wheel's radius, a Two rows chip.
    internal const val PILL_HALF_H = 28f
    internal const val SEG_HALF_H = 24f
    internal const val WHEEL_R = 66f
    internal const val CHIP_HALF_W = 27f
    internal const val CHIP_HALF_H = 12f

    // Two rows stacked: the chips stand beside play, past its half, a gap and their own half width.
    private const val CHIP_ACROSS = 67f

    private const val MASKS = 32
    private const val PAD = 4f
    private const val SEEK_TEXT = 13f
    private const val SEEK_TEXT3 = 9.5f
    private const val LAYOUTS = 2

    /** x, y per button from play's centre, in a row; seek back, previous, play, next, seek forward. */
    private val AT =
        arrayOf(
            row(100f, 52f),
            row(116f, 60f),
            row(104f, 56f),
            row(114f, 58f),
            row(116f, 66f),
            row(112f, 56f),
            row(109f, 55f),
            floatArrayOf(-106f, 34f, -54f, 12f, 0f, 0f, 54f, 12f, 106f, 34f),
            row(100f, 50f),
            floatArrayOf(0f, 49f, -49f, 0f, 0f, 0f, 49f, 0f, 0f, -49f),
            floatArrayOf(-31f, 52f, -66f, 0f, 0f, 0f, 66f, 0f, 31f, 52f),
            row(134f, 67f),
            row(113f, 59f),
        )

    /** Half width and half height per button as drawn, in a row, containers and strokes included. */
    private val HALF =
        arrayOf(
            halves(15f, 15f, 12f, 26f, 26f),
            halves(22f, 22f, 22f, 26f, 26f),
            halves(15f, 15f, 12f, 28f, 24f),
            halves(22f, 22f, 22f, 24f, 24f),
            halves(12f, 12f, 10f, 40f, 40f),
            halves(15f, 15f, 12f, 26f, 26f),
            halves(15f, 15f, 12f, 27f, 24f),
            halves(14f, 14f, 11f, 24f, 24f),
            halves(15f, 15f, 12f, 17f, 17f),
            halves(12f, 12f, 10f, 26f, 26f),
            halves(CHIP_HALF_W, CHIP_HALF_H, 14f, 30f, 30f),
            halves(13f, 13f, 13f, 28f, 28f),
            halves(23f, 23f, 23f, 28f, 28f),
        )

    // The play button's half height or radius: a rectangle's short half, the Blue icons' glyph half.
    private val PLAY_RADII = floatArrayOf(26f, 26f, 24f, 24f, 40f, 26f, 24f, 24f, 17f, 26f, 30f, 28f, 28f)

    // A frame's drawn edge from play with 0, 1 and 2 buttons on that side; null where the style has no such frame.
    private val EDGES =
        arrayOfNulls<FloatArray>(STYLES).apply {
            this[PILL] = floatArrayOf(32f, 88f, 136f)
            this[SEGMENTS] = floatArrayOf(27f, 82f, 136f)
        }

    // Button index by the hidden bit it carries, and each side's buttons from the one nearest play outward.
    private val BIT_OF = intArrayOf(BIT_SEEK_BACK, BIT_PREVIOUS, 0, BIT_NEXT, BIT_SEEK_FORWARD)
    private val BACK_ORDER = intArrayOf(1, 0)
    private val FORWARD_ORDER = intArrayOf(3, 4)

    // Worked out once for every style, layout and hidden set, so neither drawing nor hit-testing allocates.
    private val BOUNDS_T = arrayOfNulls<TileBounds>(LAYOUTS * STYLES * MASKS)
    private val CENTRES_T = arrayOfNulls<FloatArray>(LAYOUTS * STYLES * MASKS)

    init {
        for (style in 0 until STYLES) {
            for (mask in 0 until MASKS) {
                close(style, mask, false)
                close(style, mask, true)
            }
        }
    }

    /** Five buttons in a line, the seek pair [seek] from play and the skips [skip]. */
    private fun row(
        seek: Float,
        skip: Float,
    ): FloatArray = floatArrayOf(-seek, 0f, -skip, 0f, 0f, 0f, skip, 0f, seek, 0f)

    private fun halves(
        seekW: Float,
        seekH: Float,
        skip: Float,
        playW: Float,
        playH: Float,
    ): FloatArray = floatArrayOf(seekW, seekH, skip, skip, playW, playH, skip, skip, seekW, seekH)

    /** Closes [style] up around the buttons [hidden] leaves: each side's shown buttons take the slots nearest play. */
    private fun close(
        style: Int,
        hidden: Int,
        stacked: Boolean,
    ) {
        val gone = gone(style, hidden)
        val at = AT[style].copyOf()
        if (style != WHEEL && style != TWO_ROWS) {
            seat(gone, BACK_ORDER, AT[style], at)
            seat(gone, FORWARD_ORDER, AT[style], at)
        }
        if (stacked) {
            for (button in 0 until BUTTONS) {
                val x = at[button * 2]
                at[button * 2] = -at[button * 2 + 1]
                at[button * 2 + 1] = x
            }
            if (style == TWO_ROWS) {
                at[0] = -CHIP_ACROSS
                at[(BUTTONS - 1) * 2] = -CHIP_ACROSS
            }
        }
        val ext = floatArrayOf(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        for (button in 0 until BUTTONS) {
            if (gone and BIT_OF[button] != 0) continue
            val hw = half(style, button, stacked, false)
            val hh = half(style, button, stacked, true)
            grow(ext, at[button * 2] - hw, at[button * 2 + 1] - hh, at[button * 2] + hw, at[button * 2 + 1] + hh)
        }
        val before = frameEdge(style, backShown(gone))
        val after = frameEdge(style, forwardShown(gone))
        val across =
            when (style) {
                PILL -> PILL_HALF_H
                SEGMENTS -> SEG_HALF_H
                else -> 0f
            }
        if (across > 0f) {
            if (stacked) grow(ext, -across, -before, across, after) else grow(ext, -before, -across, after, across)
        }
        if (style == WHEEL) grow(ext, -WHEEL_R, -WHEEL_R, WHEEL_R, WHEEL_R)
        val tile = TileBounds(ext[0] - PAD, ext[1] - PAD, ext[2] + PAD, ext[3] + PAD)
        for (i in at.indices) at[i] -= if (i % 2 == 0) tile.centreX else tile.centreY
        BOUNDS_T[index(style, hidden, stacked)] = tile
        CENTRES_T[index(style, hidden, stacked)] = at
    }

    private fun grow(
        ext: FloatArray,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        ext[0] = minOf(ext[0], left)
        ext[1] = minOf(ext[1], top)
        ext[2] = maxOf(ext[2], right)
        ext[3] = maxOf(ext[3], bottom)
    }

    /** Seats one side's buttons [gone] leaves in its [order] of [slots]. */
    private fun seat(
        gone: Int,
        order: IntArray,
        slots: FloatArray,
        at: FloatArray,
    ) {
        var n = 0
        for (button in order) {
            if (gone and BIT_OF[button] != 0) continue
            val slot = order[n++]
            at[button * 2] = slots[slot * 2]
            at[button * 2 + 1] = slots[slot * 2 + 1]
        }
    }

    private fun index(
        style: Int,
        hidden: Int,
        stacked: Boolean,
    ): Int = ((if (stacked) STYLES else 0) + style) * MASKS + (hidden and (MASKS - 1))

    private fun stacked(look: OverlayLook): Boolean = look.layout == OverlayLayout.STACKED

    /** The buttons [style] leaves out with [hidden]: Just three never has the seek pair. */
    internal fun gone(
        style: Int,
        hidden: Int,
    ): Int = if (style == JUST_THREE) hidden or SEEK_BITS else hidden

    /** The size of the seconds inside a seek arrow: three digits are set smaller, to stay inside the ring. */
    internal fun seekTextSize(text: String): Float = if (text.length > 2) SEEK_TEXT3 else SEEK_TEXT

    /** Whether [style] has seek buttons at all. */
    fun hasSeek(style: Int): Boolean = style != JUST_THREE

    /** [button]'s half width, or half height when [vertical], as drawn in [style], [stacked] or in a row. */
    internal fun half(
        style: Int,
        button: Int,
        stacked: Boolean,
        vertical: Boolean,
    ): Float {
        val turns = stacked && !(style == TWO_ROWS && (button == 0 || button == BUTTONS - 1))
        return HALF[style][button * 2 + if (vertical != turns) 1 else 0]
    }

    /**
     * The tile bounds in a row with the parts [hidden] hides, closed up; null for Plain, which lays its buttons out
     * by the gap formula in a row.
     */
    fun bounds(
        style: Int,
        hidden: Int = 0,
    ): TileBounds? = if (style !in 1 until STYLES) null else BOUNDS_T[index(style, hidden, false)]

    /** [look]'s tile in design units: its measured extents in its layout, or the whole design tile out of range. */
    fun bounds(look: OverlayLook): TileBounds {
        if (look.style !in 0 until STYLES) return DESIGN_TILE
        return BOUNDS_T[index(look.style, look.hidden, stacked(look))] ?: DESIGN_TILE
    }

    /**
     * x, y per button in the order seek back, previous, play, next, seek forward, in tile units from the centre of
     * [bounds] in a row with the parts [hidden] hides, closed up (a hidden button's value is not meaningful); null for
     * Plain, whose buttons sit by the gap formula.
     */
    fun centres(
        style: Int,
        hidden: Int = 0,
    ): FloatArray? = if (style !in 1 until STYLES) null else CENTRES_T[index(style, hidden, false)]

    /** As [centres], in [look]'s layout, Plain included; null only for a style out of range. */
    fun centres(look: OverlayLook): FloatArray? =
        if (look.style !in 0 until STYLES) null else CENTRES_T[index(look.style, look.hidden, stacked(look))]

    /**
     * The five buttons' rects for a [w] by [h] bitmap of [look], its [bounds] centred and fitted at one scale, into
     * [out] as left, top, right, bottom per button in [centres]' order; a button [look] leaves out gets an empty rect.
     * Runs on a layout change, never while drawing.
     */
    fun hitRects(
        look: OverlayLook,
        w: Float,
        h: Float,
        out: FloatArray,
    ) {
        out.fill(0f)
        val centres = centres(look) ?: return
        val box = bounds(look)
        val unit = minOf(w / box.width, h / box.height)
        val stacked = stacked(look)
        val gone = gone(look.style, look.hidden)
        for (button in 0 until BUTTONS) {
            if (gone and BIT_OF[button] != 0) continue
            val x = w / 2 + centres[button * 2] * unit
            val y = h / 2 + centres[button * 2 + 1] * unit
            val hw = half(look.style, button, stacked, false) * unit
            val hh = half(look.style, button, stacked, true) * unit
            val at = button * 4
            out[at] = x - hw
            out[at + 1] = y - hh
            out[at + 2] = x + hw
            out[at + 3] = y + hh
        }
    }

    /** As [hitRects] into the five rects of [out]. */
    internal fun hitRects(
        look: OverlayLook,
        w: Float,
        h: Float,
        out: TransportRects,
    ) {
        val f = FloatArray(HIT_FLOATS)
        hitRects(look, w, h, f)
        out.seekBack.set(f[0], f[1], f[2], f[3])
        out.previous.set(f[4], f[5], f[6], f[7])
        out.play.set(f[8], f[9], f[10], f[11])
        out.next.set(f[12], f[13], f[14], f[15])
        out.seekForward.set(f[16], f[17], f[18], f[19])
    }

    /** The play button's radius in tile units, its hit and its press disc; 0 for a style out of range. */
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

/**
 * Draws the transport in each of its styles. Every button is drawn in tile units around the centre of the hit rect
 * the caller gave it, so a tap and its drawing always agree; a button the look hides draws nothing and the frame
 * closes up.
 */
internal class TransportStyles(
    private val kit: MediaKit,
) {
    // Filled and stroked at once, so the solid glyphs get their round corners.
    private val solidPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL_AND_STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
    private val skipTriangle = skipShape()
    private val seekRing = seekRingShape()
    private val seekHead = seekHeadShape()
    private val glyph = Path()
    private val corners = FloatArray(TransportMotion.POINTS)
    private var glyphAt = -1f
    private var seekBack = Seek.DEFAULT_BACK
    private var seekForward = Seek.DEFAULT_FORWARD
    private var seekBackText = ""
    private var seekForwardText = ""
    private var chipBackText = ""
    private var chipForwardText = ""

    // What the draw in hand is drawing with, set once at its start.
    private var style = TransportTiles.PLAIN
    private var unit = 1f
    private var stacked = false
    private var fontSize = 1f
    private var playColour = 0
    private var glyphColour = 0
    private var iconColour = 0
    private var textColour = 0
    private var frameColour = 0

    init {
        cut()
    }

    /** Seek back and forward's seconds, as the numbers drawn in their arrows; cut once, here, not while drawing. */
    fun setSeekSeconds(
        back: Int,
        forward: Int,
    ) {
        if (back == seekBack && forward == seekForward) return
        seekBack = back
        seekForward = forward
        cut()
    }

    private fun cut() {
        seekBackText = seekBack.toString()
        seekForwardText = seekForward.toString()
        chipBackText = "−$seekBack s"
        chipForwardText = "+$seekForward s"
    }

    /** The seek buttons draw only when [seeks]; with no [motion] the buttons stand still. */
    fun draw(
        canvas: Canvas,
        index: Int,
        look: OverlayLook,
        rects: TransportRects,
        playing: Boolean,
        seeks: Boolean,
        motion: TransportMotion?,
        now: Long,
    ) {
        style = if (index in 0 until TransportTiles.STYLES) index else TransportTiles.PLAIN
        unit = kit.transportPx(TransportTiles.UNIT_DP)
        stacked = look.layout == OverlayLayout.STACKED
        fontSize = look.fontSize
        playColour = part(look, PART_PLAY, kit.accent)
        glyphColour = part(look, PART_PLAY_ICON, kit.onAccent)
        textColour = part(look, PART_ICONS, kit.ink)
        iconColour = if (style == TransportTiles.BLUE_ICONS) playColour else textColour
        frameColour = part(look, PART_FRAMES, kit.faint)
        val gone = TransportTiles.gone(style, look.hidden or (if (seeks) 0 else TransportTiles.SEEK_BITS))
        val back = TransportTiles.backShown(gone)
        val forward = TransportTiles.forwardShown(gone)
        frame(canvas, rects.play, back, forward)
        if (gone and TransportTiles.BIT_SEEK_BACK == 0) side(canvas, rects.seekBack, SEEK_BACK, motion, now)
        if (gone and TransportTiles.BIT_PREVIOUS == 0) side(canvas, rects.previous, PREVIOUS, motion, now)
        if (gone and TransportTiles.BIT_NEXT == 0) side(canvas, rects.next, NEXT, motion, now)
        if (gone and TransportTiles.BIT_SEEK_FORWARD == 0) side(canvas, rects.seekForward, SEEK_FORWARD, motion, now)
        play(canvas, rects.play, playing, back, forward, motion, now)
    }

    /** [look]'s colour for part [index], else [fallback]; a picked colour keeps the part's own strength. */
    private fun part(
        look: OverlayLook,
        index: Int,
        fallback: Int,
    ): Int =
        when (val picked = look.colour(index)) {
            0 -> fallback
            ACCENT_TOKEN -> kit.accent
            else -> (picked and RGB_MASK) or (OverlayCatalogue.colours(look.overlay)[index].alpha shl ALPHA_SHIFT)
        }

    /** Moves to [hit]'s centre in tile units, turned a quarter when stacked. */
    private fun turnAt(
        canvas: Canvas,
        hit: RectF,
    ) {
        canvas.translate(hit.centerX(), hit.centerY())
        canvas.scale(unit, unit)
        if (stacked) canvas.rotate(QUARTER)
    }

    /** The style's frame behind the buttons around the play centre, [back] and [forward] deep. */
    private fun frame(
        canvas: Canvas,
        hit: RectF,
        back: Int,
        forward: Int,
    ) {
        if (style != TransportTiles.PILL && style != TransportTiles.SEGMENTS && style != TransportTiles.WHEEL) return
        canvas.save()
        turnAt(canvas, hit)
        val before = TransportTiles.frameEdge(style, back)
        val after = TransportTiles.frameEdge(style, forward)
        when (style) {
            TransportTiles.PILL -> {
                kit.tFill.color = frameColour
                val half = TransportTiles.PILL_HALF_H
                canvas.drawRoundRect(-before, -half, after, half, half, half, kit.tFill)
            }

            TransportTiles.SEGMENTS -> {
                stroke(frameColour, FRAME_STROKE, Paint.Cap.BUTT)
                val inset = FRAME_STROKE / 2
                val half = TransportTiles.SEG_HALF_H - inset
                val rx = SEG_RX - inset
                canvas.drawRoundRect(-before + inset, -half, after - inset, half, rx, rx, kit.tStroke)
                // A divider only where the frame runs on past it.
                if (SEG_DIVIDER < before) canvas.drawLine(-SEG_DIVIDER, -half, -SEG_DIVIDER, half, kit.tStroke)
                if (SEG_DIVIDER < after) canvas.drawLine(SEG_DIVIDER, -half, SEG_DIVIDER, half, kit.tStroke)
            }

            else -> {
                kit.tFill.color = soft(frameColour, SOFT_FRAME)
                canvas.drawCircle(0f, 0f, TransportTiles.WHEEL_R, kit.tFill)
            }
        }
        canvas.restore()
    }

    /** A side button: its container where the style has one, and its glyph. */
    private fun side(
        canvas: Canvas,
        hit: RectF,
        button: Int,
        motion: TransportMotion?,
        now: Long,
    ) {
        val cx = hit.centerX()
        val cy = hit.centerY()
        val seek = button == SEEK_BACK || button == SEEK_FORWARD
        // The icon alone takes the held fade, so the colours are put back for the next button.
        val icon = iconColour
        val text = textColour
        val opacity = motion?.opacity(button) ?: 1f
        iconColour = soft(icon, opacity)
        textColour = soft(text, opacity)
        canvas.save()
        canvas.translate(cx, cy)
        val size = unit * (motion?.dip(button, now) ?: 1f)
        canvas.scale(size, size)
        if (seek && style == TransportTiles.TWO_ROWS) {
            chip(canvas, button == SEEK_BACK)
        } else {
            container(canvas)
            val scale = GLYPH_SCALE[style]
            canvas.scale(scale, scale)
            if (seek) {
                seekGlyph(canvas, button, motion, now)
            } else {
                skipGlyph(canvas, button, motion, now)
            }
        }
        canvas.restore()
        iconColour = icon
        textColour = text
    }

    /** Circles' ring, Squares' outline and Soft keys' filled key behind a side glyph. */
    private fun container(canvas: Canvas) {
        when (style) {
            TransportTiles.CIRCLES -> {
                stroke(frameColour, FRAME_STROKE, Paint.Cap.BUTT)
                canvas.drawCircle(0f, 0f, OUTER_R - FRAME_STROKE / 2, kit.tStroke)
            }

            TransportTiles.SQUARES -> {
                stroke(frameColour, FRAME_STROKE, Paint.Cap.BUTT)
                val half = OUTER_R - FRAME_STROKE / 2
                canvas.drawRoundRect(-half, -half, half, half, SQUARE_RX, SQUARE_RX, kit.tStroke)
            }

            TransportTiles.SOFT_KEYS -> {
                kit.tFill.color = soft(frameColour, SOFT_FRAME)
                canvas.drawRoundRect(-KEY_HALF, -KEY_HALF, KEY_HALF, KEY_HALF, KEY_RX, KEY_RX, kit.tFill)
            }
        }
    }

    /** A seek button's open ring with its solid head, mirrored for forward, and its seconds upright in the middle. */
    private fun seekGlyph(
        canvas: Canvas,
        button: Int,
        motion: TransportMotion?,
        now: Long,
    ) {
        val back = button == SEEK_BACK
        val turned = TransportMotion.peak(motion?.move(button, now) ?: 0f, TURN_AT)
        canvas.save()
        if (!back) canvas.scale(-1f, 1f)
        canvas.rotate(-TURN_DEG * turned, 0f, SEEK_RING_Y)
        stroke(iconColour, SEEK_STROKE, Paint.Cap.ROUND)
        canvas.drawPath(seekRing, kit.tStroke)
        solid(iconColour, SEEK_HEAD_STROKE)
        canvas.drawPath(seekHead, solidPaint)
        canvas.restore()
        val text = if (back) seekBackText else seekForwardText
        kit.fitText(
            canvas,
            text,
            0f,
            SEEK_TEXT_DROP,
            TransportTiles.seekTextSize(text) * fontSize,
            SEEK_TEXT_ROOM,
            Type.black,
            textColour,
            Paint.Align.CENTER,
        )
    }

    /**
     * Previous or next: a filled triangle and its bar. Pressed, the triangle slides out while a new one follows it in,
     * clipped, and the bar gives.
     */
    private fun skipGlyph(
        canvas: Canvas,
        button: Int,
        motion: TransportMotion?,
        now: Long,
    ) {
        val moved = motion?.move(button, now) ?: 0f
        canvas.save()
        if (stacked) canvas.rotate(QUARTER)
        if (button == PREVIOUS) canvas.scale(-1f, 1f)
        solid(iconColour, SKIP_STROKE)
        if (moved > 0f) {
            canvas.save()
            canvas.clipRect(CLIP_LEFT, -CLIP_HALF_H, CLIP_RIGHT, CLIP_HALF_H)
            canvas.translate(SKIP_SLIDE * moved, 0f)
            canvas.drawPath(skipTriangle, solidPaint)
            canvas.translate(-SKIP_SLIDE, 0f)
            canvas.drawPath(skipTriangle, solidPaint)
            canvas.restore()
        } else {
            canvas.drawPath(skipTriangle, solidPaint)
        }
        val x = BAR_X + BAR_GIVE * TransportMotion.peak(moved, BAR_AT)
        stroke(iconColour, BAR_STROKE, Paint.Cap.ROUND)
        canvas.drawLine(x, -BAR_HALF_H, x, BAR_HALF_H, kit.tStroke)
        canvas.restore()
    }

    /** Two rows' seek: a soft chip with its signed seconds, upright in either layout. */
    private fun chip(
        canvas: Canvas,
        back: Boolean,
    ) {
        kit.tFill.color = soft(frameColour, SOFT_FRAME)
        val hw = TransportTiles.CHIP_HALF_W
        val hh = TransportTiles.CHIP_HALF_H
        canvas.drawRoundRect(-hw, -hh, hw, hh, hh, hh, kit.tFill)
        kit.fitText(
            canvas,
            if (back) chipBackText else chipForwardText,
            0f,
            CHIP_TEXT_DROP,
            CHIP_TEXT * fontSize,
            hw * 2 - CHIP_PAD * 2,
            Type.bold,
            textColour,
            Paint.Align.CENTER,
        )
    }

    /** The play button in the style's shape, with its pause or play glyph kept upright. */
    private fun play(
        canvas: Canvas,
        hit: RectF,
        playing: Boolean,
        back: Int,
        forward: Int,
        motion: TransportMotion?,
        now: Long,
    ) {
        val size = unit * (motion?.dip(TransportTiles.PLAY, now) ?: 1f)
        canvas.save()
        canvas.translate(hit.centerX(), hit.centerY())
        canvas.scale(size, size)
        canvas.save()
        if (stacked) canvas.rotate(QUARTER)
        body(canvas, back, forward)
        canvas.restore()
        val colour =
            when (style) {
                TransportTiles.OUTLINED, TransportTiles.BLUE_ICONS, TransportTiles.JUST_THREE -> playColour
                else -> glyphColour
            }
        val scale = PLAY_GLYPH_SCALE[style]
        canvas.scale(scale, scale)
        cutGlyph(motion?.shape(playing, now) ?: if (playing) 1f else 0f)
        solid(soft(colour, motion?.opacity(TransportTiles.PLAY) ?: 1f), PLAY_STROKE)
        canvas.drawPath(glyph, solidPaint)
        canvas.restore()
    }

    /** The glyph's path at [fraction] of the way from play to pause; cut again only when that changes. */
    private fun cutGlyph(fraction: Float) {
        if (fraction == glyphAt) return
        glyphAt = fraction
        TransportMotion.points(fraction, corners)
        glyph.rewind()
        for (half in 0 until TransportMotion.POINTS step HALF_POINTS) {
            glyph.moveTo(corners[half], corners[half + 1])
            for (i in half + 2 until half + HALF_POINTS step 2) glyph.lineTo(corners[i], corners[i + 1])
            glyph.close()
        }
    }

    /** Play's own shape, in a row's orientation: Plain's disc, and Blue icons has none. */
    private fun body(
        canvas: Canvas,
        back: Int,
        forward: Int,
    ) {
        val hw = TransportTiles.half(style, TransportTiles.PLAY, false, false)
        val hh = TransportTiles.half(style, TransportTiles.PLAY, false, true)
        if (style == TransportTiles.BLUE_ICONS) return
        kit.tFill.color = playColour
        when (style) {
            TransportTiles.OUTLINED -> {
                stroke(playColour, PLAY_RING_STROKE, Paint.Cap.ROUND)
                canvas.drawCircle(0f, 0f, hw - PLAY_RING_STROKE / 2, kit.tStroke)
            }

            TransportTiles.JUST_THREE -> {
                kit.tFill.color = soft(playColour, SOFT_PLAY)
                canvas.drawCircle(0f, 0f, hw, kit.tFill)
            }

            TransportTiles.PILL -> {
                canvas.drawRoundRect(-hw, -hh, hw, hh, PILL_PLAY_RX, PILL_PLAY_RX, kit.tFill)
            }

            TransportTiles.SQUARES -> {
                canvas.drawRoundRect(-hw, -hh, hw, hh, SQUARE_PLAY_RX, SQUARE_PLAY_RX, kit.tFill)
            }

            TransportTiles.SOFT_KEYS -> {
                canvas.drawRoundRect(-hw, -hh, hw, hh, KEY_PLAY_RX, KEY_PLAY_RX, kit.tFill)
            }

            TransportTiles.SEGMENTS -> {
                // Square where a neighbour sits, rounded with the frame where play is its end.
                if (back == 0 || forward == 0) canvas.drawRoundRect(-hw, -hh, hw, hh, SEG_RX, SEG_RX, kit.tFill)
                if (back > 0) canvas.drawRect(-hw, -hh, 0f, hh, kit.tFill)
                if (forward > 0) canvas.drawRect(0f, -hh, hw, hh, kit.tFill)
            }

            else -> {
                canvas.drawCircle(0f, 0f, hw, kit.tFill)
            }
        }
    }

    /** The solid glyph paint in [color], its outline [width] tile units. */
    private fun solid(
        color: Int,
        width: Float,
    ) {
        solidPaint.color = color
        solidPaint.strokeWidth = width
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

    companion object {
        // The colour parts, in [OverlayCatalogue.colours]' order for the transport.
        private const val PART_PLAY = 0
        private const val PART_PLAY_ICON = 1
        private const val PART_ICONS = 2
        private const val PART_FRAMES = 3

        // A filled frame at this share of the frame colour's strength; Just three's play at this share of its own.
        private const val SOFT_FRAME = 0.4f
        private const val SOFT_PLAY = 0.2f

        // The side buttons, by their place in [TransportTiles.centres]' order.
        private const val SEEK_BACK = 0
        private const val PREVIOUS = 1
        private const val NEXT = 3
        private const val SEEK_FORWARD = 4

        /** Each style's scale on its side glyphs, and on its play glyph. */
        private val GLYPH_SCALE =
            floatArrayOf(1f, 1f, 1f, 1f, 0.8f, 1f, 1f, 0.9f, 1f, 0.8f, 1.17f, 1.08f, 0.93f)
        private val PLAY_GLYPH_SCALE =
            floatArrayOf(1f, 1f, 1f, 1f, 1.5f, 1f, 1f, 1f, 1.4f, 1f, 1.17f, 1.17f, 1.08f)

        private const val QUARTER = 90f
        private const val OUTER_R = 22f
        private const val SQUARE_RX = 10f
        private const val KEY_HALF = 23f
        private const val KEY_RX = 14f
        private const val PILL_PLAY_RX = 24f
        private const val SQUARE_PLAY_RX = 12f
        private const val KEY_PLAY_RX = 16f
        private const val FRAME_STROKE = 2f
        private const val SKIP_STROKE = 2f
        private const val SKIP_BACK = -7f
        private const val SKIP_TIP = 5f
        private const val SKIP_HALF_H = 8f
        private const val SKIP_SLIDE = 16f
        private const val CLIP_LEFT = -9f
        private const val CLIP_RIGHT = 7.5f
        private const val CLIP_HALF_H = 12f
        private const val BAR_X = 8.5f
        private const val BAR_HALF_H = 8f
        private const val BAR_STROKE = 2.5f
        private const val BAR_GIVE = 2f
        private const val BAR_AT = 0.5f
        private const val SEEK_STROKE = 2.25f
        private const val SEEK_HEAD_STROKE = 2f
        private const val SEEK_RING_R = 13f
        private const val SEEK_RING_Y = 2f
        private const val RING_FROM_DEG = -90f
        private const val RING_SWEEP_DEG = 270f
        private const val HEAD_TIP_X = -7f
        private const val HEAD_TOP = -16.5f
        private const val HEAD_BOTTOM = -5.5f
        private const val SEEK_TEXT_DROP = 6.4f
        private const val SEEK_TEXT_ROOM = 20f
        private const val TURN_DEG = 50f
        private const val TURN_AT = 0.4f
        private const val PLAY_STROKE = 1.5f
        private const val HALF_POINTS = 8
        private const val PLAY_RING_STROKE = 3f
        private const val SEG_RX = 12f
        private const val SEG_DIVIDER = 82f
        private const val CHIP_TEXT = 12f
        private const val CHIP_TEXT_DROP = 4f
        private const val CHIP_PAD = 4f

        /** [color] with its strength cut to [fraction] of what it was. */
        private fun soft(
            color: Int,
            fraction: Float,
        ): Int = (color and RGB_MASK) or (((color ushr ALPHA_SHIFT) * fraction).roundToInt() shl ALPHA_SHIFT)

        /** The next button's triangle, its point to the right; previous is its mirror image. */
        private fun skipShape(): Path =
            Path().apply {
                moveTo(SKIP_BACK, -SKIP_HALF_H)
                lineTo(SKIP_TIP, 0f)
                lineTo(SKIP_BACK, SKIP_HALF_H)
                close()
            }

        /** Seek back's ring: three quarters round from the top, clockwise; forward is its mirror image. */
        private fun seekRingShape(): Path =
            Path().apply {
                val r = SEEK_RING_R
                arcTo(RectF(-r, SEEK_RING_Y - r, r, SEEK_RING_Y + r), RING_FROM_DEG, RING_SWEEP_DEG, true)
            }

        /** The solid arrowhead where seek back's ring starts. */
        private fun seekHeadShape(): Path =
            Path().apply {
                moveTo(HEAD_TIP_X, SEEK_RING_Y - SEEK_RING_R)
                lineTo(0f, HEAD_TOP)
                lineTo(0f, HEAD_BOTTOM)
                close()
            }
    }
}
