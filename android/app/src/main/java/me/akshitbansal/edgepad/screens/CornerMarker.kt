package me.akshitbansal.edgepad.screens

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import me.akshitbansal.edgepad.surface.Dial

/**
 * A tiny phone outline matching the display's proportions and orientation, with the stretch of edge where one dial
 * sits drawn in the accent at twice the outline's width. [corner] is 0 to 3 clockwise from top left; [slot] is a slot
 * number from [me.akshitbansal.edgepad.surface.CornerSlots] or [Dial.WHOLE] for a dial running round its corner.
 *
 * The paints, scratch rect and path are kept across frames, and the path is rebuilt only in [onBoundsChange], so
 * [draw] allocates nothing.
 */
class CornerMarker(
    outline: Int,
    accent: Int,
    private val corner: Int,
    private val slot: Int,
    stroke: Float,
    private val landscape: Boolean,
    private val screenWidthDp: Float,
    private val screenHeightDp: Float,
    private val halfLengthDp: Float,
) : Drawable() {
    private val outlinePaint = strokePaint(outline, stroke)
    private val accentPaint =
        strokePaint(accent, stroke * ACCENT_WIDTH_FACTOR).apply { strokeJoin = Paint.Join.ROUND }
    private val accentHalf = stroke * ACCENT_WIDTH_FACTOR / 2f
    private val accentPath = Path()
    private val arcRect = RectF()
    private var left = 0f
    private var top = 0f
    private var right = 0f
    private var bottom = 0f
    private var radius = 0f
    private var hasGeometry = false

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        accentPath.rewind()
        if (bounds.isEmpty) {
            hasGeometry = false
            return
        }
        val geometry =
            CornerMarkerGeometry.compute(
                left = bounds.left.toFloat(),
                top = bounds.top.toFloat(),
                width = bounds.width().toFloat(),
                height = bounds.height().toFloat(),
                inset = accentHalf,
                landscape = landscape,
                screenWidthDp = screenWidthDp,
                screenHeightDp = screenHeightDp,
                halfLengthDp = halfLengthDp,
                corner = corner,
                slot = slot,
            )
        if (geometry == null) {
            hasGeometry = false
            return
        }
        val rect = geometry.rect
        left = rect.left
        top = rect.top
        right = rect.right
        bottom = rect.bottom
        radius = rect.radius
        hasGeometry = true
        buildPath(geometry.stretch, accentPath)
    }

    override fun draw(canvas: Canvas) {
        if (!hasGeometry) return
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, outlinePaint)
        canvas.drawPath(accentPath, accentPaint)
    }

    override fun setAlpha(alpha: Int) {
        outlinePaint.alpha = alpha
        accentPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        outlinePaint.colorFilter = colorFilter
        accentPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private fun buildPath(
        stretch: MarkerStretch,
        path: Path,
    ) {
        val first = stretch.lines.first()
        path.moveTo(first.x1, first.y1)
        path.lineTo(first.x2, first.y2)
        val arc = stretch.arc ?: return
        arcRect.set(arc.cx - arc.radius, arc.cy - arc.radius, arc.cx + arc.radius, arc.cy + arc.radius)
        path.arcTo(arcRect, arc.startAngleDeg, arc.sweepAngleDeg, false)
        val second = stretch.lines[1]
        path.lineTo(second.x2, second.y2)
    }

    private fun strokePaint(
        color: Int,
        width: Float,
    ): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = width
            strokeCap = Paint.Cap.ROUND
        }

    private companion object {
        const val ACCENT_WIDTH_FACTOR = 2f
    }
}

/** Rounded phone outline inside a marker drawable's bounds. */
data class MarkerRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val radius: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** One straight segment of a marker stretch, from ([x1], [y1]) to ([x2], [y2]). */
data class MarkerLine(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
)

/** Clockwise quarter-circle bend around ([cx], [cy]), using screen angles (0 right, 90 down). */
data class MarkerArc(
    val cx: Float,
    val cy: Float,
    val radius: Float,
    val startAngleDeg: Float,
    val sweepAngleDeg: Float,
)

/**
 * Accent stretch for one dial: a whole corner has two straight legs joined clockwise by its [arc]; a half slot has
 * one straight leg and no arc.
 */
data class MarkerStretch(
    val lines: List<MarkerLine>,
    val arc: MarkerArc?,
)

/** Pure outline and stretch geometry computed by [CornerMarkerGeometry.compute]. */
data class MarkerGeometry(
    val rect: MarkerRect,
    val stretch: MarkerStretch,
)

/** Pure geometry for [CornerMarker], kept free of Android classes so it is tested on the JVM. */
object CornerMarkerGeometry {
    const val MIN_ASPECT_RATIO = 0.45f
    const val MAX_ASPECT_RATIO = 0.75f
    const val DEFAULT_ASPECT_RATIO = 0.6f
    const val MIN_SHARE = 0.28f
    const val MAX_SHARE = 0.5f
    private const val RADIUS_RATIO = 0.18f
    private const val HALF_BEND_GAP_RATIO = 0.06f
    private const val HALF_RADIUS_GAP_RATIO = 0.25f

    // Keeps neighbouring corners strictly apart even when share clamps at MAX_SHARE.
    private const val MID_GAP_RATIO = 0.04f
    private const val QUARTER = 90f

    fun aspectRatio(
        shortSide: Float,
        longSide: Float,
    ): Float =
        if (shortSide <= 0f || longSide <= 0f) {
            DEFAULT_ASPECT_RATIO
        } else {
            (shortSide / longSide).coerceIn(MIN_ASPECT_RATIO, MAX_ASPECT_RATIO)
        }

    fun share(
        halfLengthDp: Float,
        edgeDp: Float,
    ): Float =
        if (edgeDp <= 0f) {
            MIN_SHARE
        } else {
            (halfLengthDp / edgeDp).coerceIn(MIN_SHARE, MAX_SHARE)
        }

    fun compute(
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        inset: Float,
        landscape: Boolean,
        screenWidthDp: Float,
        screenHeightDp: Float,
        halfLengthDp: Float,
        corner: Int,
        slot: Int,
    ): MarkerGeometry? {
        val availW = width - 2f * inset
        val availH = height - 2f * inset
        if (availW <= 0f || availH <= 0f) return null
        val shortDp = minOf(screenWidthDp, screenHeightDp)
        val longDp = maxOf(screenWidthDp, screenHeightDp)
        val ratio = aspectRatio(shortDp, longDp)
        val rectW: Float
        val rectH: Float
        if (landscape) {
            val long = minOf(availW, availH / ratio)
            rectW = long
            rectH = long * ratio
        } else {
            val long = minOf(availH, availW / ratio)
            rectW = long * ratio
            rectH = long
        }
        val cx = left + width / 2f
        val cy = top + height / 2f
        val rLeft = cx - rectW / 2f
        val rTop = cy - rectH / 2f
        val rRight = rLeft + rectW
        val rBottom = rTop + rectH
        val radius = minOf(rectW, rectH) * RADIUS_RATIO
        val rect = MarkerRect(rLeft, rTop, rRight, rBottom, radius)
        val edgeWidthDp = if (landscape) longDp else shortDp
        val edgeHeightDp = if (landscape) shortDp else longDp
        val flatH = rectW - 2f * radius
        val flatV = rectH - 2f * radius
        val runH = edgeRun(flatH, share(halfLengthDp, edgeWidthDp))
        val runV = edgeRun(flatV, share(halfLengthDp, edgeHeightDp))
        val gapH = bendGap(flatH, radius)
        val gapV = bendGap(flatV, radius)
        val stretch =
            if (slot == Dial.WHOLE) {
                wholeCorner(rect, runH, runV, corner)
            } else {
                MarkerStretch(listOf(halfLine(rect, runH, runV, gapH, gapV, slot)), null)
            }
        return MarkerGeometry(rect, stretch)
    }

    private fun edgeRun(
        flat: Float,
        share: Float,
    ): Float {
        if (flat <= 0f) return 0f
        val maxRun = flat * (1f - MID_GAP_RATIO) / 2f
        return minOf(flat * share, maxRun).coerceAtLeast(0f)
    }

    private fun bendGap(
        flat: Float,
        radius: Float,
    ): Float = minOf(radius * HALF_RADIUS_GAP_RATIO, flat * HALF_BEND_GAP_RATIO).coerceAtLeast(0f)

    private fun wholeCorner(
        rect: MarkerRect,
        runH: Float,
        runV: Float,
        corner: Int,
    ): MarkerStretch {
        val l = rect.left
        val t = rect.top
        val r = rect.right
        val b = rect.bottom
        val rad = rect.radius
        return when (corner) {
            0 -> {
                MarkerStretch(
                    listOf(
                        MarkerLine(l, t + rad + runV, l, t + rad),
                        MarkerLine(l + rad, t, l + rad + runH, t),
                    ),
                    MarkerArc(l + rad, t + rad, rad, 180f, QUARTER),
                )
            }

            1 -> {
                MarkerStretch(
                    listOf(
                        MarkerLine(r - rad - runH, t, r - rad, t),
                        MarkerLine(r, t + rad, r, t + rad + runV),
                    ),
                    MarkerArc(r - rad, t + rad, rad, 270f, QUARTER),
                )
            }

            2 -> {
                MarkerStretch(
                    listOf(
                        MarkerLine(r, b - rad - runV, r, b - rad),
                        MarkerLine(r - rad, b, r - rad - runH, b),
                    ),
                    MarkerArc(r - rad, b - rad, rad, 0f, QUARTER),
                )
            }

            else -> {
                MarkerStretch(
                    listOf(
                        MarkerLine(l + rad + runH, b, l + rad, b),
                        MarkerLine(l, b - rad, l, b - rad - runV),
                    ),
                    MarkerArc(l + rad, b - rad, rad, 90f, QUARTER),
                )
            }
        }
    }

    private fun halfLine(
        rect: MarkerRect,
        runH: Float,
        runV: Float,
        gapH: Float,
        gapV: Float,
        slot: Int,
    ): MarkerLine {
        val l = rect.left
        val t = rect.top
        val r = rect.right
        val b = rect.bottom
        val rad = rect.radius
        return when (slot) {
            0 -> MarkerLine(l, t + rad + gapV, l, t + rad + runV)
            1 -> MarkerLine(l + rad + gapH, t, l + rad + runH, t)
            2 -> MarkerLine(r - rad - runH, t, r - rad - gapH, t)
            3 -> MarkerLine(r, t + rad + gapV, r, t + rad + runV)
            4 -> MarkerLine(r, b - rad - runV, r, b - rad - gapV)
            5 -> MarkerLine(r - rad - runH, b, r - rad - gapH, b)
            6 -> MarkerLine(l + rad + gapH, b, l + rad + runH, b)
            else -> MarkerLine(l, b - rad - runV, l, b - rad - gapV)
        }
    }
}
