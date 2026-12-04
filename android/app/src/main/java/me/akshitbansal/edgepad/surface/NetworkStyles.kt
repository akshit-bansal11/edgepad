package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.StatsRing

/**
 * The network's styles' content boxes, in design-tile units (the tile is 300x160). Style 1 (index 0) is the classic
 * pair: null.
 */
object NetworkTiles {
    const val UNIT_DP = 1f

    private const val STYLES = 10
    private const val MASKS = 32

    // Every (style, hidden) pair, worked out once: index = style * 32 + hidden.
    private val BOUNDS =
        Array<TileBounds?>(STYLES * MASKS) { at ->
            val style = at / MASKS
            val hidden = at % MASKS
            val down = OverlayRules.shows(Overlay.NETWORK, hidden, OverlayPart.DOWNLOAD)
            val up = OverlayRules.shows(Overlay.NETWORK, hidden, OverlayPart.UPLOAD)
            if (style == 0) null else extent(style, down || !up, up || !down)
        }

    /** The padded tile bounds of [style] with the [hidden] parts closed up. */
    fun bounds(
        style: Int,
        hidden: Int = 0,
    ): TileBounds? = if (style in 0 until STYLES) BOUNDS[style * MASKS + (hidden and (MASKS - 1))] else null

    /** The extent of the shown parts: both, or one alone, which then sits centred. */
    private fun extent(
        style: Int,
        down: Boolean,
        up: Boolean,
    ): TileBounds {
        return when (style) {
            1 -> TileBounds(if (down) 48f else 168f, 65f, if (up) 252f else 136f, 94f)

            2 -> TileBounds(25f, if (down) 35f else 94f, 275f, if (up) 142f else 92f)

            3 -> TileBounds(91f, if (down) 29f else 83f, 212f, if (up) 127f else 73f)

            4 -> if (down) TileBounds(59f, 40f, 241f, if (up) 125f else 96f) else TileBounds(105f, 104f, 195f, 125f)

            5 -> TileBounds(if (down) 24f else 150f, 58f, if (up) 276f else 150f, 102f)

            6 -> TileBounds(25f, if (down) 50f else 84f, 274f, if (up) 114f else 80f)

            7 -> TileBounds(if (down) 67f else 167f, 38f, if (up) 234f else 133f, 123f)

            8 -> TileBounds(26f, if (down) 26f else 76f, 275f, if (up) 142f else 84f)

            else -> TileBounds(if (down) 64f else 156f, 63f, if (up) 237f else 144f, 100f)
        }
    }
}

/** Draws the network rates in their chosen style. The download is teal and the upload amber in every style. */
internal class NetworkStyles(
    private val kit: WidgetKit,
) {
    fun draw(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        style: Int,
        look: OverlayLook,
    ) {
        val bounds = NetworkTiles.bounds(style, look.hidden)
        if (bounds == null) {
            style1(canvas, box, slot, look)
            return
        }
        canvas.save()
        canvas.clipRect(box)
        kit.beginTile(canvas, box, bounds)
        val down = look.shows(OverlayPart.DOWNLOAD)
        val up = look.shows(OverlayPart.UPLOAD)
        when (style) {
            1 -> {
                if (down) row(canvas, slot.primary, 92f, 86f, 17f, Type.bold, false, Paint.Align.CENTER, 86f)
                if (up) row(canvas, slot.secondary, 208f, 86f, 17f, Type.bold, true, Paint.Align.CENTER, 86f)
            }

            2 -> {
                graph(canvas, slot, down, up)
            }

            3 -> {
                if (down) {
                    arrowBox(canvas, 96f, 34f, false)
                    text(canvas, slot.primary, 140f, 57f, 17f, Type.face, hue(false), Paint.Align.LEFT, 72f)
                }
                if (up) {
                    arrowBox(canvas, 96f, 88f, true)
                    text(canvas, slot.secondary, 140f, 111f, 17f, Type.face, hue(true), Paint.Align.LEFT, 72f)
                }
            }

            4 -> {
                if (down) text(canvas, slot.primary, 150f, 88f, 44f, Type.black, hue(false), Paint.Align.CENTER, 180f)
                if (up) row(canvas, slot.secondary, 150f, 118f, 14f, Type.bold, true, Paint.Align.CENTER, 180f)
            }

            5 -> {
                chips(canvas, slot, down, up)
            }

            6 -> {
                bars(canvas, slot, down, up)
            }

            7 -> {
                if (down) {
                    glyph(canvas, 100f, 68f, 28f, false, hue(false), 5f)
                    text(canvas, slot.primary, 100f, 116f, 15f, Type.bold, kit.primaryInk, Paint.Align.CENTER, 66f)
                }
                if (up) {
                    glyph(canvas, 200f, 68f, 28f, true, hue(true), 5f)
                    text(canvas, slot.secondary, 200f, 116f, 15f, Type.bold, kit.primaryInk, Paint.Align.CENTER, 66f)
                }
            }

            8 -> {
                mirror(canvas, slot, down, up)
            }

            else -> {
                // The design is 24 thin; Lato Light is not bundled, so the regular face stands in.
                if (down) row(canvas, slot.primary, 104f, 90f, 24f, Type.face, false, Paint.Align.CENTER, 78f)
                if (up) row(canvas, slot.secondary, 196f, 90f, 24f, Type.face, true, Paint.Align.CENTER, 78f)
            }
        }
        kit.endTile(canvas)
        canvas.restore()
    }

    /** The download and the upload that are shown, each an arrow in a small box with its speed, centred in the box. */
    private fun style1(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        val down = look.shows(OverlayPart.DOWNLOAD)
        val up = look.shows(OverlayPart.UPLOAD)
        val gap = if (down && up) kit.dp(Space.L) else 0f
        val first = if (down) kit.cards.rateWidth(slot.primary) else 0f
        val second = if (up) kit.cards.rateWidth(slot.secondary) else 0f
        val left = box.centerX() - (first + gap + second) / 2
        if (down) kit.cards.rate(canvas, left, box.centerY(), false, slot.primary, kit.cardAlpha, true)
        if (up) kit.cards.rate(canvas, left + first + gap, box.centerY(), true, slot.secondary, kit.cardAlpha, true)
    }

    private fun graph(
        canvas: Canvas,
        slot: WidgetSlot,
        down: Boolean,
        up: Boolean,
    ) {
        val ring = kit.stats
        val peak = peak(ring)
        if (down) {
            row(canvas, slot.primary, 30f, 52f, 13f, Type.bold, false, Paint.Align.LEFT, 240f)
            spark(canvas, ring, StatsRing.DOWN, peak, 30f, 58f, 240f, 30f, hue(false))
        }
        if (up) {
            row(canvas, slot.secondary, 30f, 110f, 13f, Type.bold, true, Paint.Align.LEFT, 240f)
            spark(canvas, ring, StatsRing.UP, peak, 30f, 116f, 240f, 22f, hue(true))
        }
    }

    private fun chips(
        canvas: Canvas,
        slot: WidgetSlot,
        down: Boolean,
        up: Boolean,
    ) {
        if (down) {
            kit.tFill.color = kit.faded(kit.downHue, CHIP_ALPHA)
            kit.rect.set(28f, 62f, 146f, 98f)
            canvas.drawRoundRect(kit.rect, 18f, 18f, kit.tFill)
            row(canvas, slot.primary, 87f, 86f, 15f, Type.bold, false, Paint.Align.CENTER, 100f)
        }
        if (up) {
            kit.tFill.color = kit.faded(kit.upHue, CHIP_ALPHA)
            kit.rect.set(154f, 62f, 272f, 98f)
            canvas.drawRoundRect(kit.rect, 18f, 18f, kit.tFill)
            row(canvas, slot.secondary, 213f, 86f, 15f, Type.bold, true, Paint.Align.CENTER, 100f)
        }
    }

    private fun bars(
        canvas: Canvas,
        slot: WidgetSlot,
        down: Boolean,
        up: Boolean,
    ) {
        val ring = kit.stats
        val peak = peak(ring)
        if (down) bar(canvas, ring, StatsRing.DOWN, peak, 66f, false, slot.primary)
        if (up) bar(canvas, ring, StatsRing.UP, peak, 100f, true, slot.secondary)
    }

    private fun bar(
        canvas: Canvas,
        ring: StatsRing?,
        series: Int,
        peak: Int,
        y: Float,
        up: Boolean,
        speed: String,
    ) {
        val hue = hue(up)
        glyph(canvas, 34f, y + 1f, 18f * ARROW_SHARE, up, hue, 2.4f)
        kit.tFill.color = kit.trackInk
        kit.rect.set(54f, y - 4f, 194f, y + 6f)
        canvas.drawRoundRect(kit.rect, 5f, 5f, kit.tFill)
        val latest = ring?.latest(series) ?: -1
        if (latest > 0) {
            kit.tFill.color = hue
            kit.rect.set(54f, y - 4f, 54f + maxOf(10f, 140f * latest / peak), y + 6f)
            canvas.drawRoundRect(kit.rect, 5f, 5f, kit.tFill)
        }
        text(canvas, speed, 270f, y + 6f, 14f, Type.bold, kit.primaryInk, Paint.Align.RIGHT, 70f)
    }

    private fun mirror(
        canvas: Canvas,
        slot: WidgetSlot,
        down: Boolean,
        up: Boolean,
    ) {
        val ring = kit.stats
        val peak = peak(ring)
        if (down) area(canvas, ring, StatsRing.DOWN, peak, 30f, 80f, 240f, 48f, false, hue(false))
        if (up) area(canvas, ring, StatsRing.UP, peak, 30f, 80f, 240f, 24f, true, hue(true))
        kit.tStroke.color = kit.outlineInk
        kit.tStroke.strokeWidth = 1f
        canvas.drawLine(30f, 80f, 270f, 80f, kit.tStroke)
        if (down) row(canvas, slot.primary, 270f, 42f, 12f, Type.bold, false, Paint.Align.RIGHT, 110f)
        if (up) row(canvas, slot.secondary, 270f, 136f, 12f, Type.bold, true, Paint.Align.RIGHT, 110f)
    }

    /** The larger of the two series' highest values, so a download and an upload share one scale. At least 1. */
    private fun peak(ring: StatsRing?): Int {
        var most = 1
        if (ring == null) return most
        for (i in 0 until ring.size) {
            most = maxOf(most, ring.value(StatsRing.DOWN, i), ring.value(StatsRing.UP, i))
        }
        return most
    }

    /** The series as a line over [left]..[left]+[width], newest on the right. */
    private fun spark(
        canvas: Canvas,
        ring: StatsRing?,
        series: Int,
        peak: Int,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        color: Int,
    ) {
        if (ring == null || ring.size < 2) return
        val step = width / (StatsRing.CAPACITY - 1)
        val right = left + width
        var started = false
        kit.path.reset()
        for (i in 0 until ring.size) {
            val v = ring.value(series, i)
            if (v < 0) continue
            val x = right - (ring.size - 1 - i) * step
            val y = top + height - height * v / peak
            if (started) {
                kit.path.lineTo(x, y)
            } else {
                kit.path.moveTo(x, y)
                started = true
            }
        }
        if (!started) return
        kit.tStroke.color = kit.faded(color, LINE_ALPHA)
        kit.tStroke.strokeWidth = 1.6f
        canvas.drawPath(kit.path, kit.tStroke)
    }

    /** The series as a filled shape off the [mid] line: up, or down when [below]. */
    private fun area(
        canvas: Canvas,
        ring: StatsRing?,
        series: Int,
        peak: Int,
        left: Float,
        mid: Float,
        width: Float,
        height: Float,
        below: Boolean,
        color: Int,
    ) {
        if (ring == null || ring.size < 2) return
        val step = width / (StatsRing.CAPACITY - 1)
        val right = left + width
        var firstX = right
        var lastX = right
        var started = false
        kit.path.reset()
        for (i in 0 until ring.size) {
            val v = ring.value(series, i)
            if (v < 0) continue
            val x = right - (ring.size - 1 - i) * step
            val y = if (below) mid + height * v / peak else mid - height * v / peak
            if (!started) {
                kit.path.moveTo(x, mid)
                firstX = x
                started = true
            }
            kit.path.lineTo(x, y)
            lastX = x
        }
        if (!started) return
        kit.path.lineTo(lastX, mid)
        kit.path.lineTo(firstX, mid)
        kit.path.close()
        kit.tFill.color = kit.faded(color, AREA_ALPHA)
        canvas.drawPath(kit.path, kit.tFill)
    }

    /** An arrow in a rounded square, [x], [y] its top left corner, 34 tile units wide. */
    private fun arrowBox(
        canvas: Canvas,
        x: Float,
        y: Float,
        up: Boolean,
    ) {
        val color = hue(up)
        kit.tStroke.color = color
        kit.tStroke.strokeWidth = 2f
        kit.rect.set(x, y, x + 34f, y + 34f)
        canvas.drawRoundRect(kit.rect, 9f, 9f, kit.tStroke)
        glyph(canvas, x + 17f, y + 17f, 16f, up, color, 2.2f)
    }

    /** A shaft with a two-stroke head, [size] tall, centred on [cx], [cy] and pointing up or down. */
    private fun glyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        up: Boolean,
        color: Int,
        width: Float,
    ) {
        val reach = size / 2
        val tip = if (up) cy - reach else cy + reach
        val tail = if (up) cy + reach else cy - reach
        val head = size * HEAD_SHARE
        val back = if (up) head else -head
        kit.path.reset()
        kit.path.moveTo(cx, tail)
        kit.path.lineTo(cx, tip)
        kit.path.moveTo(cx - head, tip + back)
        kit.path.lineTo(cx, tip)
        kit.path.lineTo(cx + head, tip + back)
        kit.tStroke.color = color
        kit.tStroke.strokeWidth = width
        canvas.drawPath(kit.path, kit.tStroke)
    }

    /**
     * An arrow glyph, a gap and [speed] in the direction's hue; [x] is the row's left, middle or right. The whole row
     * shrinks evenly to fit [room] tile units.
     */
    private fun row(
        canvas: Canvas,
        speed: String,
        x: Float,
        baseline: Float,
        size: Float,
        face: Typeface,
        up: Boolean,
        align: Paint.Align,
        room: Float,
    ) {
        kit.tText.typeface = face
        kit.tText.textSize = size
        val natural = size * (ARROW_SHARE + GAP_SHARE) + kit.tText.measureText(speed)
        val fit = size * minOf(1f, room / natural)
        kit.tText.textSize = fit
        val glyphWidth = fit * ARROW_SHARE
        val gap = fit * GAP_SHARE
        val total = glyphWidth + gap + kit.tText.measureText(speed)
        val start =
            when (align) {
                Paint.Align.CENTER -> x - total / 2
                Paint.Align.RIGHT -> x - total
                else -> x
            }
        glyph(canvas, start + glyphWidth / 2, baseline - fit * MID_SHARE, fit * ARROW_SHARE, up, hue(up), fit / 8f)
        text(canvas, speed, start + glyphWidth + gap, baseline, fit, face, hue(up), Paint.Align.LEFT, room)
    }

    private fun text(
        canvas: Canvas,
        value: String,
        x: Float,
        baseline: Float,
        size: Float,
        face: Typeface,
        color: Int,
        align: Paint.Align,
        maxWidth: Float,
    ) = kit.fitText(canvas, value, x, baseline, size, maxWidth, face, color, align)

    /** Download teal, upload amber, at the stat cards' strength. */
    private fun hue(up: Boolean): Int = kit.faded(if (up) kit.upHue else kit.downHue, kit.cardAlpha)

    private companion object {
        const val ARROW_SHARE = 0.7f
        const val HEAD_SHARE = 0.25f
        const val GAP_SHARE = 0.35f
        const val MID_SHARE = 0.32f
        const val CHIP_ALPHA = 46
        const val LINE_ALPHA = 204
        const val AREA_ALPHA = 115
    }
}
