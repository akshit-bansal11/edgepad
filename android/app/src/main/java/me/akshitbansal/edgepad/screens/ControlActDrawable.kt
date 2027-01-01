package me.akshitbansal.edgepad.screens

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import me.akshitbansal.edgepad.Motion

/** How long an icon acts: owner decision 2026-12-28, longer than the 400 ms scene ceiling (UX-27), never blocks a tap. */
private const val ACT_MS = 500L

private const val GRID = 24f
private const val LINE = 1.75f
private const val PEN_LINE = 0.8f
private const val OPAQUE = 255
private const val INK_POINTS = 25

private const val SLIDE = "M12 3H20A2 2 0 0 1 22 5V19A2 2 0 0 1 20 21H12A2 2 0 0 1 10 19V5A2 2 0 0 1 12 3Z"
private const val SCREEN_FRAME =
    "M4.5 4H19.5A2.5 2.5 0 0 1 22 6.5V17.5A2.5 2.5 0 0 1 19.5 20H4.5A2.5 2.5 0 0 1 2 17.5V6.5A2.5 2.5 0 0 1 4.5 4Z"
private const val INK_STROKE = "M6 15C8 8 11 8 11 12C11 16 14 15 18 9"
private const val CLIP_INNER = "M16 6L7.6 14.6A2 2 0 0 0 10.4 17.4L18.8 8.8"
private const val CLIP_OUTER = "M18.8 8.8A4 4 0 1 0 13.2 3.2L4.8 11.8A6 6 0 1 0 13.3 20.2L21.6 11.7"
private const val PULSE = "M6 11H9L11 7.5L13.5 13.5L15 11H18"

/** A parsed path as an Android one. */
private fun path(data: String): Path {
    val out = Path()
    val oval = RectF()
    svgPath(
        data,
        object : PathSink {
            override fun move(
                x: Float,
                y: Float,
            ) = out.moveTo(x, y)

            override fun line(
                x: Float,
                y: Float,
            ) = out.lineTo(x, y)

            override fun cubic(
                x1: Float,
                y1: Float,
                x2: Float,
                y2: Float,
                x: Float,
                y: Float,
            ) = out.cubicTo(x1, y1, x2, y2, x, y)

            override fun arc(
                cx: Float,
                cy: Float,
                r: Float,
                start: Float,
                sweep: Float,
            ) {
                oval.set(cx - r, cy - r, cx + r, cy + r)
                out.arcTo(oval, start, sweep, false)
            }

            override fun close() = out.close()
        },
    )
    return out
}

/**
 * A piece of a moving icon: its own [shape], then its [children], all moved by [part] about ([pivotX], [pivotY]).
 * A colour of 0 is not painted.
 */
private class Node(
    val part: Part? = null,
    val shape: Path? = null,
    val line: Int = 0,
    val fill: Int = 0,
    val fillAlpha: Int = OPAQUE,
    val width: Float = LINE,
    val pivotX: Float = 0f,
    val pivotY: Float = 0f,
    val children: Array<Node> = emptyArray(),
) {
    val measure = if (part?.dash != null) PathMeasure(shape, false) else null
}

/** The pieces of [art]'s moving picture, in the order they are drawn. */
private class Scene(
    private val art: ControlArt,
    private val ink: Int,
    private val accent: Int,
) {
    private val parts: Map<String, Part>

    init {
        var share = 0f
        val inkX = FloatArray(INK_POINTS)
        val inkY = FloatArray(INK_POINTS)
        if (art == ControlArt.CLIPBOARD) {
            val inner = PathMeasure(path(CLIP_INNER), false).length
            share = inner / (inner + PathMeasure(path(CLIP_OUTER), false).length)
        }
        if (art == ControlArt.ANNOTATE) {
            val stroke = PathMeasure(path(INK_STROKE), false)
            val point = FloatArray(2)
            for (i in 0 until INK_POINTS) {
                stroke.getPosTan(inkShare(i.toFloat() / (INK_POINTS - 1)) * stroke.length, point, null)
                inkX[i] = point[0]
                inkY[i] = point[1]
            }
        }
        parts = controlMove(art, share, inkX, inkY)
    }

    val nodes: Array<Node> =
        when (art) {
            ControlArt.KEYBOARD -> keyboard()
            ControlArt.MACROS -> macros()
            ControlArt.GAMEPAD -> gamepad()
            ControlArt.PRESENTER -> presenter()
            ControlArt.CAPTURE -> capture()
            ControlArt.ANNOTATE -> annotate()
            ControlArt.CLIPBOARD -> clipboard()
            ControlArt.SEND -> send()
            ControlArt.DISPLAY -> displays()
            ControlArt.WEBCAM -> webcam()
            ControlArt.SECOND_SCREEN -> secondScreen()
            ControlArt.SYSTEM -> stats()
            ControlArt.DEVELOPER -> developer()
            ControlArt.POWER -> power()
        }

    private fun part(name: String) = parts.getValue(name)

    private fun line(
        data: String,
        name: String? = null,
        color: Int = ink,
        pivotX: Float = 0f,
        pivotY: Float = 0f,
    ) = Node(name?.let(::part), path(data), line = color, pivotX = pivotX, pivotY = pivotY)

    private fun tint(data: String) = Node(shape = path(data), fill = accent, fillAlpha = art.fillAlpha)

    private fun group(
        name: String?,
        vararg children: Node,
        pivotX: Float = 0f,
        pivotY: Float = 0f,
    ) = Node(name?.let(::part), pivotX = pivotX, pivotY = pivotY, children = arrayOf(*children))

    private fun keyboard(): Array<Node> {
        // ic_set_keyboard's shapes. Each square key is a round dot of the line's own width, about the same size.
        val board = "M5 4H19A3 3 0 0 1 22 7V17A3 3 0 0 1 19 20H5A3 3 0 0 1 2 17V7A3 3 0 0 1 5 4Z"

        fun dot(
            name: String,
            data: String,
        ) = group(name, line(data), line(data, "${name}b", accent))

        return arrayOf(
            group(
                "board",
                tint(board),
                line(board),
                dot("d1", "M5.625 8.625h0.01M9.375 8.625h0.01M7.125 12.375h0.01"),
                dot("d2", "M13.125 8.625h0.01M10.875 12.375h0.01M14.625 12.375h0.01"),
                dot("d3", "M16.875 8.625h0.01M18.375 12.375h0.01"),
                line("M9.75 16.125H14.25", "bar", accent, 12f, 16.125f),
            ),
        )
    }

    private fun macros(): Array<Node> {
        val play = "M15 12a1 1 0 0 1 1.52-.86l5 3a1 1 0 0 1 0 1.72l-5 3a1 1 0 0 1-1.52-.86Z"
        return arrayOf(
            line("M3 5H21", "l1"),
            line("M3 12H10", "l2"),
            line("M3 19H10", "l3"),
            group("tri", group("trif", tint(play)), line(play, color = accent)),
        )
    }

    private fun gamepad(): Array<Node> {
        val pad =
            "M7.5 6H16.5C19 6 20.4 7.6 20.9 10.2L21.9 15.8C22.3 18 21.2 19.5 19.6 19.5C18.4 19.5 17.6 18.8 16.8 17.6" +
                "L15.6 15.8H8.4L7.2 17.6C6.4 18.8 5.6 19.5 4.4 19.5C2.8 19.5 1.7 18 2.1 15.8L3.1 10.2C3.6 7.6 5 6 7.5 6Z"
        return arrayOf(
            group(
                "pad",
                tint(pad),
                line(pad),
                line("M8 8.75V12.25M6.25 10.5H9.75", "cross", pivotX = 8f, pivotY = 10.5f),
                line("M15 12H15.01", "b1", accent, 15f, 12f),
                line("M17.5 9.5H17.51", "b2", accent, 17.5f, 9.5f),
                pivotX = 12f,
                pivotY = 12.75f,
            ),
        )
    }

    private fun presenter(): Array<Node> {
        val middle = "M6 5V19"
        return arrayOf(
            line("M2 7V17", "far", accent),
            group("mid", line(middle), line(middle, "midb", accent), pivotX = 6f, pivotY = 12f),
            group("old", tint(SLIDE), line(SLIDE), pivotX = 16f, pivotY = 12f),
            line(middle, "newmid"),
            group("next", tint(SLIDE), line(SLIDE)),
        )
    }

    private fun capture(): Array<Node> {
        val body =
            "M4 7H7L8.5 4.5H15.5L17 7H20A1.5 1.5 0 0 1 21.5 8.5V18A1.5 1.5 0 0 1 20 19.5H4" +
                "A1.5 1.5 0 0 1 2.5 18V8.5A1.5 1.5 0 0 1 4 7Z"
        val lens = "M8.5 13a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0Z"
        return arrayOf(
            group("body", tint(body), line(body), line(lens, "lens", accent, 12f, 13f)),
            line("M19.5 5V2.5", "f1", accent),
            line("M21 6L23 4", "f2", accent),
            line("M22 8.5H24.5", "f3", accent),
        )
    }

    private fun annotate(): Array<Node> =
        arrayOf(
            tint(SCREEN_FRAME),
            line(SCREEN_FRAME),
            line(INK_STROKE, "ink", accent),
            Node(part("pen"), path("M0 0L.9 -2.9L5.6 -7.6L7.6 -5.6L2.9 -.9Z"), ink, ink, width = PEN_LINE),
        )

    private fun clipboard(): Array<Node> =
        arrayOf(
            group(
                "clip",
                line(CLIP_OUTER, "outer"),
                line(CLIP_INNER, "inner", accent),
                pivotX = 13f,
                pivotY = 2f,
            ),
        )

    private fun send(): Array<Node> {
        val dart = "M21 3L3 9.5L9.3 12.2L16.2 7.8Z"
        val wing = path("M21 3L16.2 7.8L11.8 14.7L14.5 21Z")
        return arrayOf(
            line("M4 15L8 11", "w1", accent),
            line("M8.5 20L11.5 17", "w2", accent),
            group(
                "plane",
                Node(shape = path(dart), fill = ink),
                line(dart),
                Node(shape = wing, line = accent, fill = accent),
                pivotX = 12f,
                pivotY = 12f,
            ),
        )
    }

    private fun displays(): Array<Node> {
        val front =
            "M10.45 9.8H20.25A1.75 1.75 0 0 1 22 11.55V16.95A1.75 1.75 0 0 1 20.25 18.7H10.45" +
                "A1.75 1.75 0 0 1 8.7 16.95V11.55A1.75 1.75 0 0 1 10.45 9.8Z"
        val back = "M15.5 7.1V7A1.75 1.75 0 0 0 13.75 5.25H3.75A1.75 1.75 0 0 0 2 7V12.5A1.75 1.75 0 0 0 3.75 14.25H5.9"
        return arrayOf(
            group("back", line(back), line("M15.5 7.1V12.5A1.75 1.75 0 0 1 13.75 14.25H5.9", "gap")),
            group(
                "front",
                group("fill", tint(front), pivotX = 15.35f, pivotY = 18.7f),
                line(front, color = accent),
            ),
        )
    }

    private fun webcam(): Array<Node> {
        val head = "M5 10a7 7 0 1 0 14 0a7 7 0 1 0 -14 0Z"
        return arrayOf(
            tint(head),
            line(head),
            line("M12 17V20M7.5 20.5H16.5"),
            line("M9 10a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z", "lens", accent, 12f, 10f),
        )
    }

    private fun secondScreen(): Array<Node> =
        arrayOf(
            tint(SCREEN_FRAME),
            line(SCREEN_FRAME),
            line("M12 17V21M8 21H16"),
            line("M12 7.5V13.5M9 10.5H15", "plus", accent, 12f, 10.5f),
        )

    private fun stats(): Array<Node> {
        val screen =
            "M4.5 4H19.5A2.5 2.5 0 0 1 22 6.5V14.5A2.5 2.5 0 0 1 19.5 17H4.5A2.5 2.5 0 0 1 2 14.5V6.5A2.5 2.5 0 0 1 4.5 4Z"
        val dot = path("M-.55 0a.55 .55 0 1 0 1.1 0a.55 .55 0 1 0 -1.1 0Z")
        return arrayOf(
            tint(screen),
            line(screen),
            line("M12 17V21M8 21H16"),
            line(PULSE, "old", accent),
            line(PULSE, "new", accent),
            Node(part("dot"), dot, line = accent, fill = accent),
        )
    }

    private fun developer(): Array<Node> =
        arrayOf(
            tint(SCREEN_FRAME),
            line(SCREEN_FRAME),
            line("M8.5 9L5.5 12L8.5 15", "left"),
            line("M15.5 9L18.5 12L15.5 15", "right"),
            line("M11 15.5L13 8.5", "slash", accent),
        )

    private fun power(): Array<Node> =
        arrayOf(
            line("M17.7 6.5A8.5 8.5 0 1 1 6.3 6.5", "ring"),
            line("M12 2.5V11.5", "stem", accent),
            line("M3 13a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z", "wave", accent, 12f, 13f),
        )
}

/**
 * A Controls icon that acts out its tool once on [play]. At rest it draws through [controlIcon], so the resting
 * picture is the same as any other tile's; the pieces are built to move and dropped at its end. An animator exists only
 * while it moves, leaving the window ends it, and with animations off nothing moves. Drawing allocates nothing.
 */
internal class ControlActDrawable(
    context: Context,
    private val art: ControlArt,
    ink: Int,
    accent: Int,
) : Drawable() {
    private val rest = controlIcon(context, art, ink, accent)
    private val colours = ink to accent
    private var nodes: Array<Node>? = null
    private val curves = Curve.entries.map { PathInterpolator(it.x1, it.y1, it.x2, it.y2) }.toTypedArray()
    private val ease = Ease { curve, fraction -> curves[curve.ordinal].getInterpolation(fraction) }
    private val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val segment = Path()

    // Send and Presenter leave the box, so they are cut at its edge.
    private val clipped = art == ControlArt.SEND || art == ControlArt.PRESENTER
    private var at = 1f
    private var animator: ValueAnimator? = null

    /** Acts once after [waitMs], holding its first picture until then. */
    fun play(waitMs: Long) {
        stop()
        if (!Motion.enabled()) return
        nodes = Scene(art, colours.first, colours.second).nodes
        at = 0f
        animator =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = ACT_MS
                startDelay = waitMs
                interpolator = LinearInterpolator()
                addUpdateListener {
                    at = it.animatedFraction
                    invalidateSelf()
                    // A closed popup takes its tiles out of the window.
                    if ((callback as? View)?.isAttachedToWindow == false) stop()
                }
                addListener(
                    object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) = settle()
                    },
                )
                start()
            }
    }

    private fun stop() {
        animator?.cancel()
        settle()
    }

    private fun settle() {
        at = 1f
        animator = null
        nodes = null
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        rest.bounds = bounds
    }

    override fun draw(canvas: Canvas) {
        val moving = nodes
        if (moving == null || at >= 1f) {
            rest.draw(canvas)
            return
        }
        val saved = canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / GRID, bounds.height() / GRID)
        if (clipped) canvas.clipRect(0f, 0f, GRID, GRID)
        val ms = at * ACT_LENGTH
        for (node in moving) draw(canvas, node, ms, 1f)
        canvas.restoreToCount(saved)
    }

    private fun draw(
        canvas: Canvas,
        node: Node,
        ms: Float,
        above: Float,
    ) {
        val part = node.part
        val alpha = above * value(part?.alpha, ms, 1f)
        if (alpha <= 0f) return
        val saved = canvas.save()
        if (part != null) {
            canvas.translate(value(part.dx, ms, 0f), value(part.dy, ms, 0f))
            canvas.rotate(value(part.turn, ms, 0f), node.pivotX, node.pivotY)
            canvas.scale(value(part.sx, ms, 1f), value(part.sy, ms, 1f), node.pivotX, node.pivotY)
        }
        val shape = node.shape
        if (shape != null) {
            if (node.fill != 0) {
                paint.style = Paint.Style.FILL
                paint.color = node.fill
                paint.alpha = (node.fillAlpha * alpha).toInt()
                canvas.drawPath(shape, paint)
            }
            if (node.line != 0) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = node.width
                paint.color = node.line
                paint.alpha = (OPAQUE * alpha).toInt()
                stroke(canvas, node, shape, ms)
            }
        }
        for (child in node.children) draw(canvas, child, ms, alpha)
        canvas.restoreToCount(saved)
    }

    /** The whole of [shape], or the stretch of it that is drawn so far. */
    private fun stroke(
        canvas: Canvas,
        node: Node,
        shape: Path,
        ms: Float,
    ) {
        val measure = node.measure
        val dash = value(node.part?.dash, ms, 0f)
        if (measure == null || dash == 0f) {
            canvas.drawPath(shape, paint)
            return
        }
        val from = (-dash).coerceAtLeast(0f)
        val to = (1f - dash).coerceAtMost(1f)
        if (to <= from) return
        segment.rewind()
        measure.getSegment(from * measure.length, to * measure.length, segment, true)
        canvas.drawPath(segment, paint)
    }

    private fun value(
        track: Track?,
        ms: Float,
        resting: Float,
    ): Float = if (track == null) resting else track.at(ms, ease)

    // The parts carry their own alpha, so the whole has none of its own to set.
    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) {
        rest.colorFilter = colorFilter
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun getIntrinsicWidth(): Int = rest.intrinsicWidth

    override fun getIntrinsicHeight(): Int = rest.intrinsicHeight
}
