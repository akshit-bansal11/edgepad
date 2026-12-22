package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.util.DisplayMetrics
import android.util.TypedValue
import me.akshitbansal.edgepad.ALPHA_SHIFT
import me.akshitbansal.edgepad.FIT_FLOOR
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.drawFitted
import me.akshitbansal.edgepad.fitText
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Draws one corner ruler along a [Perimeter]: the notches, the fixed indicator, and the label and number
 * inside the bend. The control surface and the size preview in Settings share it, so what the preview
 * shows is what the surface draws. Allocation-free: the caller passes a scratch point array.
 *
 * Minor notches are dots and every fifth is a short rounded pill; the indicator is an accent pill over a
 * soft glow. On a level dial the notches between the indicator and the ruler's zero end, the amount the
 * user has, take the accent, so the dial reads as a bent progress bar. Both ends of the span feather out.
 */
class RulerPainter(
    private val metrics: DisplayMetrics,
    /** Half the ruler's length along the edge, in dp. */
    var halfLengthDp: Float,
    /** Mark length as a multiple of the base. */
    var height: Float,
) {
    // One paint for every mark: drawLine strokes it whatever its style, and drawCircle fills the dots.
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val labelPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.bold
            textAlign = Paint.Align.CENTER
            letterSpacing = LABEL_TRACKING
        }
    private val subPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.bold
            textAlign = Paint.Align.LEFT
        }
    private val split = FloatArray(3)
    private val keepOut = FloatArray(2)
    private val valuePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.black
            textAlign = Paint.Align.CENTER
            letterSpacing = Type.TRACKING_TIGHT
        }

    /**
     * Draws a ruler centred at path length [centre], reaching [after] pixels clockwise and [before]
     * anticlockwise. [rulerDp] is how far the ruler has slid clockwise; [rulerLengthDp] bounds a level's
     * ruler (null for a stepper, whose ruler has no ends). [mirror] flips the ruler end for end, for a dial that
     * raises the other way. Notches are [ink], the indicator and the lit notches [accent], the label [dim].
     */
    fun draw(
        canvas: Canvas,
        perimeter: Perimeter,
        centre: Float,
        after: Float,
        before: Float,
        rulerDp: Float,
        rulerLengthDp: Float?,
        armed: Boolean,
        ink: Int,
        accent: Int,
        dim: Int,
        label: String,
        number: String,
        pt: FloatArray,
        sub: String? = null,
        subIcon: Drawable? = null,
        mirror: Boolean = false,
    ) {
        val notch = dp(Dial.NOTCH_DP)
        val ruler = dp(rulerDp)
        // A dial that raises the other way draws its ruler flipped, so the marks still move with the finger.
        val way = if (mirror) -1f else 1f
        var first = ceil((-(if (mirror) after else before) - ruler) / notch).toInt()
        var last = floor(((if (mirror) before else after) - ruler) / notch).toInt()
        if (rulerLengthDp != null) {
            first = maxOf(first, RulerGeometry.lowestNotch(rulerLengthDp))
            last = minOf(last, 0)
        }
        val inset = dp(RulerGeometry.INSET_DP)
        val majorEnd = dp(RulerGeometry.majorEnd(height, armed))
        val dot = dp(RulerGeometry.dotDiameter(height))
        val feather = dp(FEATHER_DP)
        for (n in first..last) {
            val s = ruler + n * notch
            val at = s * way
            val room = if (at >= 0) after - at else before + at
            // Feathered at both ends, and ducked as it slides under the indicator so the two never read
            // as one doubled stroke.
            val duck = DUCK_FLOOR + (1 - DUCK_FLOOR) * smooth((abs(s) / metrics.density - DUCK_START_DP) / DUCK_SPAN_DP)
            val fade = smooth(room / feather) * duck
            if (fade <= MIN_FADE) continue
            val lit = rulerLengthDp != null && s > dp(LIT_FROM_DP)
            perimeter.point(centre + at, pt)
            if (n % Dial.MAJOR_EVERY == 0) {
                tint(if (lit) accent else ink, (if (lit) 1f else MAJOR_OPACITY) * fade)
                mark.strokeWidth = dp(if (armed) ARMED_MAJOR_WIDTH_DP else MAJOR_WIDTH_DP)
                val limit = RulerGeometry.limit(perimeter.radius, perimeter.fromBend(centre + at))
                line(canvas, inset, minOf(majorEnd, limit), pt)
            } else {
                val opacity =
                    when {
                        lit -> LIT_DOT_OPACITY
                        armed -> ARMED_DOT_OPACITY
                        else -> DOT_OPACITY
                    }
                tint(if (lit) accent else ink, opacity * fade)
                val depth = inset + dot / 2
                canvas.drawCircle(pt[0] + pt[2] * depth, pt[1] + pt[3] * depth, dot / 2, mark)
            }
        }

        perimeter.point(centre, pt)
        val start = dp(RulerGeometry.INSET_DP - INDICATOR_LEAD_DP)
        val end =
            minOf(
                dp(RulerGeometry.indicatorEnd(height, armed)),
                RulerGeometry.limit(perimeter.radius, perimeter.fromBend(centre)),
            )
        tint(accent, if (armed) ARMED_GLOW_OPACITY else GLOW_OPACITY)
        mark.strokeWidth = dp(GLOW_WIDTH_DP)
        line(canvas, start, end, pt)
        tint(accent, 1f)
        mark.strokeWidth = dp(INDICATOR_WIDTH_DP)
        line(canvas, start, end, pt)

        if (isSplit(perimeter, centre)) {
            drawSplitText(canvas, perimeter, centre, after, before, armed, ink, accent, dim, label, number, pt)
            return
        }
        // The label and the number sit inside the corner, on its normal, clear of the longest mark the
        // height allows, so they do not move when the dial arms and its marks grow.
        // A dial with no number (Scroll, Tabs, Apps) has nothing else to read, so its name is larger and heavier.
        val labelSize = sp(if (number.isEmpty()) LABEL_ALONE_SP else LABEL_SP)
        val valueSize = sp(if (armed) ARMED_VALUE_SP else VALUE_SP)
        val subSize = sp(SUB_SP)
        val hasSub = !sub.isNullOrEmpty()
        val base = if (number.isEmpty()) labelSize else labelSize + dp(GAP_DP) + valueSize
        val block = if (hasSub) base + dp(SUB_GAP_DP) + subSize else base
        // The block is centred on the normal, so a "Muted" line under the number grows it toward the corner's
        // longest mark as much as away from it: the block is pushed out by what the line adds, half each way.
        val subGrowth = if (hasSub) block - base else 0f
        val depth = dp(RulerGeometry.reach(height) + LABEL_GAP_DP) + subGrowth / 2
        val ax = pt[0] + pt[2] * depth
        val ay = pt[1] + pt[3] * depth
        labelPaint.textAlign = Paint.Align.CENTER
        valuePaint.textAlign = Paint.Align.CENTER
        val top = ay - block / 2
        labelPaint.textSize = labelSize
        labelPaint.typeface = if (number.isEmpty()) Type.black else Type.bold
        labelPaint.color = dim
        labelPaint.drawFitted(canvas, label, ax, top + labelSize * BASELINE, 2 * minOf(ax, perimeter.width - ax))
        if (number.isNotEmpty()) {
            valuePaint.textSize = valueSize
            valuePaint.color = if (armed) accent else ink
            canvas.drawText(number, ax, top + labelSize + dp(GAP_DP) + valueSize * BASELINE, valuePaint)
        }
        if (sub != null && hasSub) {
            // The output's short name under the number or "Mute", dim, behind a small accent icon of its kind.
            val y = top + base + dp(SUB_GAP_DP)
            subPaint.textSize = subSize
            subPaint.color = dim
            val icon = if (subIcon != null) subSize + dp(SUB_ICON_GAP_DP) else 0f
            val room = 2 * minOf(ax, perimeter.width - ax) - icon
            val fitted =
                fitText(sub, room, subSize, FIT_FLOOR) { s, size ->
                    subPaint.textSize = size
                    subPaint.measureText(s)
                }
            subPaint.textSize = fitted.size
            val left = ax - (icon + subPaint.measureText(fitted.text)) / 2
            if (subIcon != null) {
                val l = left.roundToInt()
                val t = y.roundToInt()
                val side = subSize.roundToInt()
                subIcon.setBounds(l, t, l + side, t + side)
                subIcon.draw(canvas)
            }
            canvas.drawText(fitted.text, left + icon, y + subSize * BASELINE, subPaint)
        }
    }

    /**
     * The left and right of the buttons' keep-out along the top edge in pixels, which a top or bottom edge's split
     * text stays out of ([SplitLabel]). The control surface sets it with the dials' own keep-out; the Settings
     * preview has no buttons.
     */
    fun clearOf(
        left: Float,
        right: Float,
    ) {
        keepOut[0] = left
        keepOut[1] = right
    }

    /**
     * One half of a split corner: a smaller label and number at the far end of its own ruler, where
     * [SplitLabel] puts it. Laid out for the held size and the widest number, so nothing moves.
     */
    private fun drawSplitText(
        canvas: Canvas,
        perimeter: Perimeter,
        centre: Float,
        after: Float,
        before: Float,
        armed: Boolean,
        ink: Int,
        accent: Int,
        dim: Int,
        label: String,
        number: String,
        pt: FloatArray,
    ) {
        val labelSize = sp(if (number.isEmpty()) SPLIT_LABEL_ALONE_SP else SPLIT_LABEL_SP)
        val held = sp(SPLIT_ARMED_VALUE_SP)
        val gap = dp(SPLIT_GAP_DP)
        SplitLabel.anchor(
            perimeter,
            centre,
            SplitLabel.farEnd(perimeter, centre, after, before),
            dp(RulerGeometry.reach(height) + SPLIT_INSET_DP),
            labelSize + gap + held,
            held * SPLIT_WIDE_EMS,
            dp(Space.S),
            keepOut,
            pt,
            split,
        )
        val align = if (split[2] > 0) Paint.Align.LEFT else Paint.Align.RIGHT
        val top = split[1]
        labelPaint.textAlign = align
        labelPaint.textSize = labelSize
        labelPaint.typeface = if (number.isEmpty()) Type.black else Type.bold
        labelPaint.color = dim
        labelPaint.drawFitted(canvas, label, split[0], top + labelSize * BASELINE, held * SPLIT_WIDE_EMS)
        if (number.isNotEmpty()) {
            val valueSize = if (armed) held else sp(SPLIT_VALUE_SP)
            valuePaint.textAlign = align
            valuePaint.textSize = valueSize
            valuePaint.color = if (armed) accent else ink
            canvas.drawText(number, split[0], top + labelSize + gap + valueSize * BASELINE, valuePaint)
        }
    }

    /**
     * Whether [centre] is one half of a split corner. The control surface puts a half exactly half the ruler
     * out from the bend along its edge, a place a whole dial never has (it sits mid-bend, or mid-edge, far out
     * of that). Read off the position so the painter's signature, which two screens share, stays as it is.
     */
    private fun isSplit(
        perimeter: Perimeter,
        centre: Float,
    ): Boolean = abs(perimeter.fromBend(centre) - dp(halfLengthDp) / 2f) < SPLIT_MATCH_PX

    /** [color] at [opacity] of its own alpha. */
    private fun tint(
        color: Int,
        opacity: Float,
    ) {
        mark.color = color
        mark.alpha = ((color ushr ALPHA_SHIFT) * opacity).roundToInt()
    }

    /** A mark along the inward normal at [pt], from [from] to [to] pixels in from the edge. */
    private fun line(
        canvas: Canvas,
        from: Float,
        to: Float,
        pt: FloatArray,
    ) = canvas.drawLine(pt[0] + pt[2] * from, pt[1] + pt[3] * from, pt[0] + pt[2] * to, pt[1] + pt[3] * to, mark)

    private fun dp(value: Float): Float = value * metrics.density

    private fun sp(value: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, metrics)

    private companion object {
        const val MAJOR_WIDTH_DP = 3.2f
        const val ARMED_MAJOR_WIDTH_DP = 3.6f
        const val MAJOR_OPACITY = 0.85f
        const val DOT_OPACITY = 0.42f
        const val ARMED_DOT_OPACITY = 0.6f
        const val LIT_DOT_OPACITY = 0.95f

        /** A notch counts as held once it is this far clockwise of the indicator. */
        const val LIT_FROM_DP = 0.5f

        /** How far the ends fade over, and below what a notch is not worth drawing. */
        const val FEATHER_DP = 36f
        const val MIN_FADE = 0.02f

        /** A notch under the indicator keeps this much, and is whole again [DUCK_SPAN_DP] past [DUCK_START_DP]. */
        const val DUCK_FLOOR = 0.15f
        const val DUCK_START_DP = 3f
        const val DUCK_SPAN_DP = 9f

        /** The indicator starts this much nearer the edge than the notches, so it reads as the one on top. */
        const val INDICATOR_LEAD_DP = 1f
        const val INDICATOR_WIDTH_DP = 5f
        const val GLOW_WIDTH_DP = 12f
        const val GLOW_OPACITY = 0.18f
        const val ARMED_GLOW_OPACITY = 0.28f

        const val LABEL_GAP_DP = 40f

        /**
         * Split mode's text, smaller so eight fit: a 10 sp label over an 18 sp number, 22 held, the same growth as
         * the whole dial's 26 to 32. It starts 5 dp past the longest mark, and each unit is reserved 3.2 em of
         * the held size, "240 Hz" in Lato Black (3.17 em) rounded up. See [SplitLabel].
         */
        const val SPLIT_LABEL_SP = 10f
        const val SPLIT_LABEL_ALONE_SP = 13f
        const val SPLIT_VALUE_SP = 18f
        const val SPLIT_ARMED_VALUE_SP = 22f
        const val SPLIT_GAP_DP = 2f
        const val SPLIT_INSET_DP = 5f
        const val SPLIT_WIDE_EMS = 3.2f
        const val SPLIT_MATCH_PX = 0.5f
        const val LABEL_SP = 11f
        const val LABEL_ALONE_SP = 15f

        /** The one place 2.0 spaces letters: a three-letter abbreviation in capitals reads better opened up. */
        const val LABEL_TRACKING = 0.06f
        const val VALUE_SP = 26f
        const val ARMED_VALUE_SP = 32f
        const val GAP_DP = 4f
        const val BASELINE = 0.8f

        /** The output name under a volume dial's number, and the gaps around it. */
        const val SUB_SP = 10f
        const val SUB_GAP_DP = 2f
        const val SUB_ICON_GAP_DP = 3f

        /** Smoothstep, clamped: 0 below 0, 1 above 1, an S between. */
        fun smooth(x: Float): Float {
            val t = x.coerceIn(0f, 1f)
            return t * t * (3 - 2 * t)
        }
    }
}

/**
 * How far each mark of a corner ruler reaches in from the edge, in dp, and how far any mark may reach at a
 * given place for no two to cross. Pure, and apart from the painter, so that promise is tested on the JVM.
 *
 * A mark is drawn along the path's inward normal, and on a bend of radius R every normal converges on the
 * bend's centre, so two marks cross exactly when one reaches past R. The path follows the display's own
 * rounding exactly, so the dials sit in the phone's real corners, and a tall dial's marks are what give way:
 * [limit] holds a mark in the bend short of its centre and lets it grow back one for one as it moves out
 * along a straight edge, so the marks shorten smoothly into a corner instead of folding over each other.
 * (3.1.0 widened the bend instead, which left a gap between a small display rounding and the dial.)
 */
object RulerGeometry {
    /** Every mark starts this far in from the edge. */
    const val INSET_DP = 5f

    private const val MAJOR_DP = 20f
    private const val INDICATOR_DP = 32f
    private const val ARMED_GROWTH = 1.2f
    private const val DOT_DP = 3f
    private const val DOT_PER_HEIGHT_DP = 0.8f

    /** The share of the bend's radius a mark in the bend may reach, short of the centre where normals meet. */
    private const val BEND_REACH = 0.85f

    /** Floor for the bend of a display with little or no rounding of its own. */
    private const val MIN_BEND_DP = 24f

    /**
     * The bend of the ruler path: the display's own corner radius, floored at [MIN_BEND_DP]. The path runs on
     * the screen edge and each mark starts [INSET_DP] in along its normal, so the marks' first arc is concentric
     * with the screen's corner, at [bend] less the inset, whatever the rounding.
     */
    fun bend(
        cornerPx: Float,
        density: Float,
    ): Float = maxOf(cornerPx, MIN_BEND_DP * density)

    private fun grow(armed: Boolean): Float = if (armed) ARMED_GROWTH else 1f

    /** Where every fifth notch, the pill, ends. */
    fun majorEnd(
        height: Float,
        armed: Boolean,
    ): Float = INSET_DP + MAJOR_DP * height * grow(armed)

    /** Where the indicator ends. */
    fun indicatorEnd(
        height: Float,
        armed: Boolean,
    ): Float = INSET_DP + INDICATOR_DP * height * grow(armed)

    /** A minor notch's dot, which sits just inside [INSET_DP]. */
    fun dotDiameter(height: Float): Float = DOT_DP + DOT_PER_HEIGHT_DP * height


    /** The lowest notch a level ruler of [rulerLengthDp] draws, counted from the indicator's own notch 0 downwards. */
    fun lowestNotch(rulerLengthDp: Float): Int = -floor(rulerLengthDp / Dial.NOTCH_DP).toInt()

    /**
     * How far, in dp along the edge, a level dial's drawn notches run on its clockwise side: its notches sit at
     * `rulerDp + n * NOTCH_DP` for n from [lowestNotch] to 0, flipped for a [mirror]ed dial. Never below 0. What the
     * painter draws and what takes a touch both come from here, so the two cannot drift apart.
     */
    fun runAfter(
        rulerDp: Float,
        rulerLengthDp: Float,
        mirror: Boolean,
    ): Float = maxOf(0f, if (mirror) -(rulerDp + lowestNotch(rulerLengthDp) * Dial.NOTCH_DP) else rulerDp)

    /** The same on the anticlockwise side. */
    fun runBefore(
        rulerDp: Float,
        rulerLengthDp: Float,
        mirror: Boolean,
    ): Float = maxOf(0f, if (mirror) -rulerDp else -(rulerDp + lowestNotch(rulerLengthDp) * Dial.NOTCH_DP))
    /** The furthest any mark reaches at [height]: the indicator, armed. */
    fun reach(height: Float): Float = indicatorEnd(height, armed = true)

    /**
     * The furthest in any mark may end, for a path bending at [radius] and a mark [fromBend] along a straight
     * edge from the nearest bend (0 in the bend), in the path's own units. On one edge the marks are parallel;
     * across a corner, a mark on each edge crosses only when each is longer than the other's distance from the
     * corner, which this rules out; in the bend, no mark reaches the centre every normal meets at.
     */
    fun limit(
        radius: Float,
        fromBend: Float,
    ): Float = BEND_REACH * radius + fromBend
}
