package me.akshitbansal.edgepad.surface

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.util.DisplayMetrics
import android.util.TypedValue
import me.akshitbansal.edgepad.ALPHA_SHIFT
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.StatsRing
import me.akshitbansal.edgepad.readsOn
import me.akshitbansal.edgepad.withNight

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

private const val DESIGN_TILE_W = 300f
private const val DESIGN_TILE_H = 160f

/** The whole design tile, the bounds a style without measured ones of its own draws in. */
internal val DESIGN_TILE = TileBounds(0f, 0f, DESIGN_TILE_W, DESIGN_TILE_H)

/** The three weights a look's font comes in. */
internal enum class Weight { REGULAR, BOLD, BLACK }

/**
 * What every overlay kit shares: the look's fonts in three weights, its part colours, and the tile toolkit a style
 * past the first draws with, in its design tile's units between [beginTile] and [endTile]. Nothing here is allocated
 * while drawing.
 */
internal abstract class TileKit(
    protected val context: Context,
    val accent: Int,
) {
    protected val metrics: DisplayMetrics = context.resources.displayMetrics
    val density = metrics.density

    val tText = TextPaint(Paint.ANTI_ALIAS_FLAG)
    val tStroke =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    val tFill = Paint(Paint.ANTI_ALIAS_FLAG)
    val path = Path()
    val rect = RectF()

    // Each font's three faces, loaded by [resolve] when a look is set, so drawing never reads a resource.
    private val faces = arrayOfNulls<Typeface>(OverlayFont.entries.size * WEIGHTS)

    fun dp(value: Float): Float = value * density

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

    /** Loads [look]'s font in its three weights, once per font. Called when a look is set, never while drawing. */
    fun resolve(look: OverlayLook) {
        val at = look.font.ordinal * WEIGHTS
        if (faces[at] != null) return
        faces[at + Weight.REGULAR.ordinal] = LookFonts.regular(context, look.font)
        faces[at + Weight.BOLD.ordinal] = LookFonts.bold(context, look.font)
        faces[at + Weight.BLACK.ordinal] = LookFonts.black(context, look.font)
    }

    /** [look]'s font at [weight]; the app's own face until [resolve] has loaded it. */
    fun face(
        look: OverlayLook,
        weight: Weight,
    ): Typeface = faces[look.font.ordinal * WEIGHTS + weight.ordinal] ?: own(weight)

    /**
     * Part [index]'s colour in [look]: [fallback] (today's theme colour) when none is picked, the surface accent for
     * [ACCENT_TOKEN], else the picked colour at the part's own strength.
     */
    fun partColour(
        look: OverlayLook,
        index: Int,
        fallback: Int,
    ): Int =
        when (val picked = look.colour(index)) {
            0 -> {
                fallback
            }

            ACCENT_TOKEN -> {
                accent
            }

            else -> {
                val alpha = OverlayCatalogue.colours(look.overlay)[index].alpha
                // A panel or a frame is a faint backing, not a mark: any colour does there.
                if (alpha >= MARK_ALPHA && !reads(look.overlay.ordinal * PARTS + index, picked)) {
                    fallback
                } else {
                    picked and RGB_MASK or (alpha shl ALPHA_SHIFT)
                }
            }
        }

    /** What is behind the parts; a picked colour under 3:1 on it is not drawn. Empty lets every colour through. */
    var grounds = IntArray(0)
        set(value) {
            field = value
            judged.fill(0)
        }

    // Each part's last picked colour and how it fared, so a frame works no ratio out.
    private val judged = IntArray(Overlay.entries.size * PARTS)
    private val passed = BooleanArray(Overlay.entries.size * PARTS)

    private fun reads(
        at: Int,
        picked: Int,
    ): Boolean {
        if (judged[at] != picked) {
            judged[at] = picked
            passed[at] = readsOn(picked, grounds)
        }
        return passed[at]
    }

    private fun own(weight: Weight): Typeface =
        when (weight) {
            Weight.REGULAR -> Type.face
            Weight.BOLD -> Type.bold
            Weight.BLACK -> Type.black
        }

    private companion object {
        const val WEIGHTS = 3

        /** More colour parts than any overlay has. */
        const val PARTS = 16
        const val MARK_ALPHA = 0x80
    }
}

/**
 * The inks, paints and helpers every widget style draws with, made once from the surface's [ink] and [accent]. Nothing
 * here is allocated while drawing.
 */
internal class WidgetKit(
    context: Context,
    ink: Int,
    accent: Int,
    // Whether the ground under the widgets is dark. Light ink means a dark ground unless the caller knows better: a
    // control colour the user chose is the ink whatever the background (ControlSurface passes its backdrop).
    darkGround: Boolean = android.graphics.Color.luminance(ink) >= LIGHT_GROUND_INK,
) : TileKit(context, accent) {
    val fontScale = context.resources.configuration.fontScale

    /** The smallest type size, [Type.MICRO], in pixels on screen. */
    val microPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, Type.MICRO, metrics)
    val primaryInk = faded(ink, STRONG_ALPHA)
    val secondaryInk = faded(ink, SOFT_ALPHA)
    val lineInk = faded(accent, STRONG_ALPHA)
    val trackInk = faded(ink, TRACK_ALPHA)
    val outlineInk = faded(ink, OUTLINE_ALPHA)
    val cardInk = faded(ink, CARD_ALPHA)
    val softAccent = faded(accent, SOFT_ALPHA)

    // The stat and network hues come as a light-ground and a dark-ground set (values, values-night), picked here
    // by the ground they are drawn on ([darkGround]), not by the app's theme: a dark surface background
    // under the Light theme drew the light-ground hues, dim on near-black (5.4.3, Galaxy M42).
    private val hueContext = context.withNight(darkGround)

    // The theme's off track, 3:1 on its ground: the outline of a bar, whose faint empty part barely shows.
    private val barEdge = hueContext.getColor(R.color.track)
    val downHue = hueContext.getColor(R.color.stat_net)
    val upHue = hueContext.getColor(R.color.stat_up)

    /**
     * The stat cards' strength. At half strength their coloured text reads about 2.2:1 on the light ground, so on a
     * light theme (dark ink) they are drawn solid; the dark theme is a little stronger than [STRONG_ALPHA] too,
     * for readable text on its cards.
     */
    val cardAlpha = if (darkGround) DARK_CARD_ALPHA else LIGHT_CARD_ALPHA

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
    val cards = StatCards(hueContext)
    val metricNames = Array(StatMetric.entries.size) { context.getString(StatMetric.entries[it].label) }
    val cardGap = dp(WidgetPainter.CARD_GAP_DP)

    /** The stats history last taken from the laptop, read while drawing. */
    var stats: StatsRing? = null

    /** The outline of a bar's whole length, just inside [box], in the tile's units. Draws with [rect] untouched. */
    fun edgeBar(
        canvas: Canvas,
        box: RectF,
        radius: Float,
    ) {
        tStroke.color = barEdge
        tStroke.strokeWidth = EDGE_UNITS
        val inset = EDGE_UNITS / 2
        canvas.drawRoundRect(
            box.left + inset,
            box.top + inset,
            box.right - inset,
            box.bottom - inset,
            radius,
            radius,
            tStroke,
        )
    }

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

    /** A text size of [tileUnits] at [look]'s font size, before any fit-shrink. */
    fun size(
        look: OverlayLook,
        tileUnits: Float,
    ): Float = tileUnits * look.fontSize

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
        const val STRONG_ALPHA = 0xB4
        const val SOFT_ALPHA = 0x99
        const val TRACK_ALPHA = 0x30
        const val OUTLINE_ALPHA = 0x50
        const val EDGE_UNITS = 1f
        const val CARD_ALPHA = 0x1A
        const val DARK_CARD_ALPHA = 0xCC
        const val LIGHT_CARD_ALPHA = 0xFF
        const val LIGHT_GROUND_INK = 0.5f
        const val LINE_DP = 2f
    }
}
