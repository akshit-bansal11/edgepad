package me.akshitbansal.edgepad.screens

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator
import me.akshitbansal.edgepad.LogoMotion
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.ThemeColours
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The Edgepad logo in its dark colours, drawing itself as [LogoMotion] says: lines fly in from beyond its bounds (the
 * parents must not clip) and close round the shapes, the shapes fill, and the dial moves. One animator, started on the
 * first draw after the view joins a window and ended when it leaves; with animations off the finished logo is there at
 * once. Decorative.
 */
class LogoView(
    context: Context,
) : View(context) {
    private val tile = context.getDrawable(R.drawable.logo_tile)
    private val pen =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
    private val arcBox = circle(LogoMotion.PIVOT, LogoMotion.PIVOT, LogoMotion.ARC_RADIUS)
    private val tileClip = Path().apply { tileOutline(this) }

    // The marks in order, then the arc, then the tile.
    private val lines = lines()
    private val part = Path()
    private var ms = LogoMotion.TOTAL_MS
    private var animator: ValueAnimator? = null
    private var played = false

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        played = false
        animator =
            ValueAnimator.ofFloat(0f, LogoMotion.TOTAL_MS).apply {
                duration = LogoMotion.TOTAL_MS.toLong()
                interpolator = LinearInterpolator()
                addUpdateListener {
                    ms = it.animatedValue as Float
                    invalidate()
                }
                ms = 0f
            }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (!played) {
            played = true
            if (Motion.enabled()) animator?.start() else ms = LogoMotion.TOTAL_MS
        }
        val tileFill = LogoMotion.tileFill(ms)
        tile?.setBounds(0, 0, width, height)
        tile?.alpha = (tileFill * ALPHA_MAX).roundToInt()
        tile?.draw(canvas)
        val unit = min(width, height) / LogoMotion.CANVAS
        canvas.save()
        canvas.scale(unit, unit)
        drawMarks(canvas)
        pen.strokeWidth = LogoMotion.OUTLINE
        lines.forEachIndexed { index, line ->
            val filled = if (index == TILE_LINE) tileFill else LogoMotion.markFill(ms)
            val progress = LogoMotion.line(index, ms)
            if (filled >= 1f || progress <= 0f) return@forEachIndexed
            part.rewind()
            val from = LogoMotion.tail(progress, line.fly)
            val to = LogoMotion.head(progress, line.fly, line.measure.length - line.fly)
            line.measure.getSegment(from, to, part, true)
            paint(line.accent, 1f - filled)
            canvas.drawPath(part, pen)
        }
        canvas.restore()
    }

    /** The arc and the ticks in their own colours, still or on the move as the dial's ruler. */
    private fun drawMarks(canvas: Canvas) {
        val filled = LogoMotion.markFill(ms)
        if (filled <= 0f) return
        pen.strokeWidth = LogoMotion.STROKE
        paint(true, filled)
        canvas.drawArc(arcBox, ARC_START, ARC_SWEEP, false, pen)
        if (!LogoMotion.scrolling(ms)) {
            LogoMotion.marks.forEachIndexed { index, angle ->
                val needle = index == LogoMotion.NEEDLE
                paint(needle, filled)
                tick(canvas, angle, needle)
            }
            return
        }
        // The long blue tick reaches past the tile's rounded corner just outside the quarter.
        canvas.save()
        canvas.clipPath(tileClip)
        pen.strokeWidth = LogoMotion.width(ms)
        for (i in LogoMotion.RULER_FROM..LogoMotion.RULER_TO) {
            val angle = LogoMotion.rulerAngle(i, ms)
            val opacity = LogoMotion.rulerOpacity(angle)
            if (opacity <= 0f) continue
            val accent = LogoMotion.rulerAccent(i)
            paint(accent, opacity)
            tick(canvas, angle, accent)
        }
        canvas.restore()
    }

    private fun paint(
        accent: Boolean,
        opacity: Float,
    ) {
        pen.color = if (accent) ThemeColours.DARK_ACCENT else ThemeColours.DARK_INK
        pen.alpha = (opacity * ALPHA_MAX).roundToInt()
    }

    private fun tick(
        canvas: Canvas,
        angle: Float,
        long: Boolean,
    ) {
        val out = if (long) LogoMotion.NEEDLE_OUT else LogoMotion.TICK_OUT
        canvas.drawLine(
            x(angle, LogoMotion.TICK_IN),
            y(angle, LogoMotion.TICK_IN),
            x(angle, out),
            y(angle, out),
            pen,
        )
    }

    private companion object {
        const val ALPHA_MAX = 255f
        const val ARC_START = 180f
        const val ARC_SWEEP = 90f
        const val TILE_LINE = LogoMotion.LINES - 1
    }
}

/** One line: its path is the way in, [fly] long, and then the outline. */
private class FlyLine(
    val measure: PathMeasure,
    val fly: Float,
    val accent: Boolean,
)

private const val HALF = LogoMotion.STROKE / 2f
private const val QUARTER = 90f
private const val HALF_TURN = 180f

private fun x(
    angle: Float,
    radius: Float,
): Float = LogoMotion.PIVOT + radius * cos(Math.toRadians(angle.toDouble())).toFloat()

private fun y(
    angle: Float,
    radius: Float,
): Float = LogoMotion.PIVOT + radius * sin(Math.toRadians(angle.toDouble())).toFloat()

private fun circle(
    cx: Float,
    cy: Float,
    radius: Float,
) = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

/** The round end of the mark at [angle], [radius] out from the pivot. */
private fun cap(
    angle: Float,
    radius: Float,
) = circle(x(angle, radius), y(angle, radius), HALF)

/**
 * A line that flies from ([fromX], [fromY]) past ([viaX], [viaY]), both measured from where it lands, to ([landX],
 * [landY]), and from there follows [outline].
 */
private fun flyLine(
    landX: Float,
    landY: Float,
    fromX: Float,
    fromY: Float,
    viaX: Float,
    viaY: Float,
    accent: Boolean,
    outline: Path.() -> Unit,
): FlyLine {
    val path = Path()
    path.moveTo(landX + fromX, landY + fromY)
    path.quadTo(landX + viaX, landY + viaY, landX, landY)
    val fly = PathMeasure(path, false).length
    path.outline()
    return FlyLine(PathMeasure(path, false), fly, accent)
}

private fun lines(): List<FlyLine> {
    val marks = LogoMotion.marks
    val tip = { angle: Float, out: Float -> x(angle, out + HALF) to y(angle, out + HALF) }
    val first = marks[0]
    // From the left, a little below, onto the first tick's lower edge: anticlockwise.
    val left =
        flyLine(
            x(first, LogoMotion.TICK_OUT),
            y(first, LogoMotion.TICK_OUT) + HALF,
            -560f,
            70f,
            -260f,
            60f,
            false,
        ) {
            lineTo(x(first, LogoMotion.TICK_IN), y(first, LogoMotion.TICK_IN) + HALF)
            arcTo(cap(first, LogoMotion.TICK_IN), first - QUARTER, -HALF_TURN, false)
            arcTo(cap(first, LogoMotion.TICK_OUT), first + QUARTER, -HALF_TURN, false)
        }
    // From the upper left, onto the outer end: clockwise.
    val second = marks[1]
    val (secondX, secondY) = tip(second, LogoMotion.TICK_OUT)
    val upperLeft =
        flyLine(secondX, secondY, -480f, -320f, -200f, -230f, false) {
            arcTo(cap(second, LogoMotion.TICK_OUT), second, QUARTER, false)
            arcTo(cap(second, LogoMotion.TICK_IN), second + QUARTER, HALF_TURN, false)
            arcTo(cap(second, LogoMotion.TICK_OUT), second - QUARTER, QUARTER, false)
        }
    // The other three from above, onto the outer end: anticlockwise.
    val above = { index: Int, fromX: Float, fromY: Float, viaX: Float, viaY: Float ->
        val angle = marks[index]
        val needle = index == LogoMotion.NEEDLE
        val out = if (needle) LogoMotion.NEEDLE_OUT else LogoMotion.TICK_OUT
        val (landX, landY) = tip(angle, out)
        flyLine(landX, landY, fromX, fromY, viaX, viaY, needle) {
            arcTo(cap(angle, out), angle, -QUARTER, false)
            arcTo(cap(angle, LogoMotion.TICK_IN), angle - QUARTER, -HALF_TURN, false)
            arcTo(cap(angle, out), angle + QUARTER, -QUARTER, false)
        }
    }
    return listOf(
        left,
        upperLeft,
        above(LogoMotion.NEEDLE, 30f, -540f, -20f, -260f),
        above(3, 170f, -520f, 30f, -260f),
        above(4, 480f, -320f, 200f, -230f),
        arcLine(),
        tileLine(),
    )
}

/** From below onto the arc's lower end: up the inner edge, round the upper end, back along the outer one. */
private fun arcLine(): FlyLine {
    val start = LogoMotion.marks.first()
    val end = LogoMotion.marks.last()
    val inner = circle(LogoMotion.PIVOT, LogoMotion.PIVOT, LogoMotion.ARC_RADIUS - HALF)
    val outer = circle(LogoMotion.PIVOT, LogoMotion.PIVOT, LogoMotion.ARC_RADIUS + HALF)
    val landX = x(start, LogoMotion.ARC_RADIUS)
    val landY = y(start, LogoMotion.ARC_RADIUS) + HALF
    return flyLine(landX, landY, -40f, 470f, 40f, 230f, true) {
        arcTo(cap(start, LogoMotion.ARC_RADIUS), QUARTER, -QUARTER, false)
        arcTo(inner, start, QUARTER, false)
        arcTo(cap(end, LogoMotion.ARC_RADIUS), QUARTER, -HALF_TURN, false)
        arcTo(outer, end, -QUARTER, false)
        arcTo(cap(start, LogoMotion.ARC_RADIUS), HALF_TURN, -QUARTER, false)
    }
}

/** From the lower right onto the tile's right side: clockwise round it. */
private fun tileLine(): FlyLine =
    flyLine(LogoMotion.CANVAS, LogoMotion.CANVAS / 2f, 460f, 430f, 300f, 90f, false) { tileSides() }

private fun tileOutline(path: Path) {
    path.moveTo(LogoMotion.CANVAS, LogoMotion.CANVAS / 2f)
    path.tileSides()
    path.close()
}

/** The path of drawable/logo_tile.xml, begun and ended at the middle of its right side. */
private fun Path.tileSides() {
    lineTo(1024f, 669.35f)
    cubicTo(1024f, 771.47f, 1024f, 822.53f, 1008.8f, 868.58f)
    cubicTo(986.01f, 937.64f, 937.64f, 986.01f, 868.58f, 1008.8f)
    cubicTo(822.53f, 1024f, 771.47f, 1024f, 669.35f, 1024f)
    lineTo(354.65f, 1024f)
    cubicTo(252.53f, 1024f, 201.47f, 1024f, 155.42f, 1008.8f)
    cubicTo(86.36f, 986.01f, 37.99f, 937.64f, 15.2f, 868.58f)
    cubicTo(0f, 822.53f, 0f, 771.47f, 0f, 669.35f)
    lineTo(0f, 354.65f)
    cubicTo(0f, 252.53f, 0f, 201.47f, 15.2f, 155.42f)
    cubicTo(37.99f, 86.36f, 86.36f, 37.99f, 155.42f, 15.2f)
    cubicTo(201.47f, 0f, 252.53f, 0f, 354.65f, 0f)
    lineTo(669.35f, 0f)
    cubicTo(771.47f, 0f, 822.53f, 0f, 868.58f, 15.2f)
    cubicTo(937.64f, 37.99f, 986.01f, 86.36f, 1008.8f, 155.42f)
    cubicTo(1024f, 201.47f, 1024f, 252.53f, 1024f, 354.65f)
    lineTo(1024f, 512f)
}
