package me.akshitbansal.edgepad.surface

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.util.TypedValue
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.StatsRing

/**
 * Draws [s] with [paint] at [size], shrunk evenly to [maxWidth] when it is wider. The one text fit the overlay styles
 * share; it measures but allocates nothing.
 */
internal fun fitDraw(
    canvas: Canvas,
    paint: TextPaint,
    s: String,
    x: Float,
    y: Float,
    size: Float,
    maxWidth: Float,
    face: Typeface,
    color: Int,
    align: Paint.Align,
) {
    paint.typeface = face
    paint.textSize = size
    paint.color = color
    paint.textAlign = align
    val w = paint.measureText(s)
    if (w > maxWidth && w > 0f) paint.textSize = size * maxWidth / w
    canvas.drawText(s, x, y, paint)
}

/** A style's tight content box in its design tile's units. The sizes are worked out once, here. */
class TileBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width = right - left
    val height = bottom - top
    val centreX = (left + right) / 2
    val centreY = (top + bottom) / 2
}

/**
 * The inks, paints and helpers every widget style draws with, made once from the surface's [ink] and [accent]. Nothing
 * here is allocated while drawing.
 */
internal class WidgetKit(
    context: Context,
    ink: Int,
    accent: Int,
) {
    private val metrics = context.resources.displayMetrics
    val density = metrics.density
    val fontScale = context.resources.configuration.fontScale
    val primaryInk = faded(ink, STRONG_ALPHA)
    val secondaryInk = faded(ink, SOFT_ALPHA)
    val lineInk = faded(accent, STRONG_ALPHA)
    val trackInk = faded(ink, TRACK_ALPHA)
    val outlineInk = faded(ink, OUTLINE_ALPHA)
    val cardInk = faded(ink, CARD_ALPHA)
    val softAccent = faded(accent, SOFT_ALPHA)
    val downHue = context.getColor(R.color.stat_net)
    val upHue = context.getColor(R.color.stat_up)

    /**
     * The stat cards' strength. At half strength their coloured text reads about 2.2:1 on the light ground, so on a
     * light theme (dark ink) they are drawn nearly solid; the dark theme is a little stronger than [STRONG_ALPHA] too,
     * for readable text on its cards.
     */
    val cardAlpha =
        if (android.graphics.Color.luminance(ink) < LIGHT_GROUND_INK) LIGHT_CARD_ALPHA else DARK_CARD_ALPHA

    val bigPaint = text(Type.black, Type.LARGE_TITLE, primaryInk)
    val titlePaint = text(Type.black, Type.TITLE, primaryInk)
    val valuePaint = text(Type.bold, Type.VALUE, primaryInk)
    val smallPaint = text(Type.face, Type.SMALL, secondaryInk)
    val bigMetrics: Paint.FontMetrics = bigPaint.fontMetrics
    val titleMetrics: Paint.FontMetrics = titlePaint.fontMetrics
    val valueMetrics: Paint.FontMetrics = valuePaint.fontMetrics
    val smallMetrics: Paint.FontMetrics = smallPaint.fontMetrics
    val stroke =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = dp(LINE_DP)
        }
    val cards = StatCards(context)
    val metricNames = Array(StatMetric.entries.size) { context.getString(StatMetric.entries[it].label) }
    val cardGap = dp(WidgetPainter.CARD_GAP_DP)

    /** A box shorter than this draws its one-line form. */
    val compactBelow = dp(COMPACT_BELOW_DP)

    /** The stats history last taken from the laptop, read while drawing. */
    var stats: StatsRing? = null

    // The tile toolkit: sizes inside a tile are in tile units.
    val tText = TextPaint(Paint.ANTI_ALIAS_FLAG)
    val tStroke =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    val tFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val path = Path()
    val rect = RectF()

    /**
     * Saves [canvas] and maps the tile's [bounds] onto [box]: their centres meet and the tile is scaled evenly to the
     * box's width. Returns that scale. Pair with [endTile].
     */
    fun beginTile(
        canvas: Canvas,
        box: RectF,
        bounds: TileBounds,
    ): Float {
        val s = box.width() / bounds.width
        canvas.save()
        canvas.translate(box.centerX(), box.centerY())
        canvas.scale(s, s)
        canvas.translate(-bounds.centreX, -bounds.centreY)
        return s
    }

    fun endTile(canvas: Canvas) {
        canvas.restore()
    }

    /**
     * Draws [s] with [tText] at [size] tile units, shrunk evenly when it is wider than [maxWidth] tile units, so live
     * text (a longer day, a bigger rate) stays inside the style's bounds instead of being cut by them.
     */
    fun fitText(
        canvas: Canvas,
        s: String,
        x: Float,
        y: Float,
        size: Float,
        maxWidth: Float,
        face: Typeface,
        color: Int,
        align: Paint.Align,
    ) = fitDraw(canvas, tText, s, x, y, size, maxWidth, face, color, align)

    /** [color] at [alpha] (0..255). */
    fun faded(
        color: Int,
        alpha: Int,
    ): Int = color and RGB_MASK or (alpha.coerceIn(0, OPAQUE) shl ALPHA_SHIFT)

    /** A line of [text] with its vertical middle at [cy]. */
    fun centred(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        cx: Float,
        cy: Float,
    ) {
        val m = metricsOf(paint)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(text, cx, cy - (m.ascent + m.descent) / 2, paint)
    }

    fun metricsOf(paint: TextPaint): Paint.FontMetrics =
        when (paint) {
            bigPaint -> bigMetrics
            titlePaint -> titleMetrics
            valuePaint -> valueMetrics
            else -> smallMetrics
        }

    fun dp(value: Float): Float = value * density

    private fun text(
        face: Typeface,
        size: Float,
        color: Int,
    ): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, metrics)
            this.color = color
        }

    private companion object {
        const val OPAQUE = 255
        const val ALPHA_SHIFT = 24
        const val STRONG_ALPHA = 0xB4
        const val SOFT_ALPHA = 0x99
        const val TRACK_ALPHA = 0x30
        const val OUTLINE_ALPHA = 0x50
        const val CARD_ALPHA = 0x1A
        const val DARK_CARD_ALPHA = 0xCC
        const val LIGHT_CARD_ALPHA = 0xF2
        const val LIGHT_GROUND_INK = 0.5f
        const val LINE_DP = 2f
        const val COMPACT_BELOW_DP = 56f
    }
}
