package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import me.akshitbansal.edgepad.LaserSizes
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.surface.Letterbox
import me.akshitbansal.edgepad.surface.PenTool
import me.akshitbansal.edgepad.surface.Stroke
import me.akshitbansal.edgepad.surface.Strokes
import me.akshitbansal.edgepad.surface.WirePoint

/**
 * The phone as an absolute pen: a panel in the laptop's shape where a touch at a point is a stroke at the
 * same point of the laptop's screen. The laptop draws the real ink; the preview here is only so the finger
 * has something to follow. [screenSize] is read on every layout and draw, since the laptop may change its
 * display mid-session.
 */
class AnnotateCanvas(
    context: Context,
    private val strokes: Strokes,
    private val screenSize: () -> Pair<Int, Int>?,
    private val send: (Frame) -> Unit,
    /** The Presenter's laser pad: a dot under the finger, as the laptop draws it, and no stroke (owner, 2026-11-18). */
    private val laser: Boolean = false,
) : View(context) {
    /** Android lint requires a (Context) constructor on every custom View; nothing inflates this one. */
    constructor(context: Context) : this(context, Strokes(), { null }, {})

    private val palette = Palette.of(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val oval = RectF()
    private val exclusion = Rect()
    private val exclusions = listOf(exclusion)

    // ANDU-5: one Path per finished PEN or HIGHLIGHTER stroke, keyed by identity (Stroke has no equals), valid for
    // one letterbox only: a new box (layout, laptop display) empties it. Undo and clear prune it in [refresh].
    // ponytail: 200 cached strokes, older ones are rebuilt each draw; raise if a drawing needs more.
    private val finished = LinkedHashMap<Stroke, Path>()

    // The samples held by the paths in [finished], so the cache is bounded by what it costs, not by a stroke count.
    private var cachedPoints = 0
    private var boxLeft = Float.NaN
    private var boxTop = Float.NaN
    private var boxWidth = Float.NaN
    private var boxHeight = Float.NaN

    // The stroke under the finger: its path grows by the new samples only; a new stroke or a new box rebuilds it.
    private var activePath = Path()
    private var activeStroke: Stroke? = null
    private var activePoints = 0

    // The last point sent, so a finger that moved less than one wire step sends nothing.
    private var lastSent: WirePoint? = null
    private var fingerDown = false

    // Where the laser dot is drawn, in view pixels, while a finger is down on a laser pad.
    private var dotX = 0f
    private var dotY = 0f

    /** The laser's size on the wire's PEN_WIDTH scale; [laserDotRadius] turns it into pixels. */
    var laserSize = LaserSizes.DEFAULT
        set(value) {
            field = value
            invalidate()
        }

    /** Resend the last point while a finger is held still: on for the Presenter's pad and Annotate's laser tool. */
    var heartbeat = laser

    private var sentAt = 0L
    private var beatFrame: Frame? = null

    /** A centred dim hint on a laser pad, shown only while no finger is down. */
    var hint: CharSequence? = null

    /** Draw a fading trail behind the laser dot. */
    var laserTrail = false

    // The last TRAIL_POINTS dot positions as x,y pairs in a ring, oldest at trailHead. No allocation per event.
    private val trail = FloatArray(TRAIL_POINTS * 2)
    private var trailCount = 0
    private var trailHead = 0

    private fun trailAdd(
        x: Float,
        y: Float,
    ) {
        val at = (trailHead + trailCount) % TRAIL_POINTS
        trail[at * 2] = x
        trail[at * 2 + 1] = y
        if (trailCount < TRAIL_POINTS) {
            trailCount++
        } else {
            trailHead = (trailHead + 1) % TRAIL_POINTS
        }
    }

    private fun drawLaser(
        canvas: Canvas,
        radius: Float,
    ) {
        if (laserTrail && trailCount > 1) {
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeWidth = radius * TRAIL_WIDTH
            paint.color = LASER_CORE
            for (i in 1 until trailCount) {
                val from = (trailHead + i - 1) % TRAIL_POINTS
                val to = (trailHead + i) % TRAIL_POINTS
                paint.alpha = OPAQUE_ALPHA * i / trailCount
                canvas.drawLine(trail[from * 2], trail[from * 2 + 1], trail[to * 2], trail[to * 2 + 1], paint)
            }
        }
        paint.style = Paint.Style.FILL
        paint.color = LASER_CORE
        paint.alpha = GLOW_OUTER_ALPHA
        canvas.drawCircle(dotX, dotY, radius * GLOW_OUTER, paint)
        paint.alpha = GLOW_INNER_ALPHA
        canvas.drawCircle(dotX, dotY, radius * GLOW_INNER, paint)
        paint.alpha = OPAQUE_ALPHA
        canvas.drawCircle(dotX, dotY, radius, paint)
    }

    private fun box(): Letterbox? {
        val (w, h) = screenSize() ?: return null
        return Letterbox.fit(width.toFloat(), height.toFloat(), w, h)
    }

    /** Redraws after the strokes changed from outside the canvas (undo, clear, a new colour). */
    fun refresh() {
        // Undo and clear only shrink the list, so a cache larger than it holds a stroke that is gone.
        if (finished.size > strokes.strokes.size) {
            finished.keys.retainAll(strokes.strokes.toSet())
            cachedPoints = finished.keys.sumOf { it.points.size }
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val box = box() ?: return
        keepCacheFor(box)
        paint.style = Paint.Style.FILL
        paint.color = palette.card
        canvas.drawRect(box.left, box.top, box.left + box.width, box.top + box.height, paint)
        // A frame, so the pad reads as the laptop's screen and not as an empty dark rectangle (UX-38).
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = resources.displayMetrics.density * 2f
        paint.color = palette.line
        canvas.drawRect(box.left, box.top, box.left + box.width, box.top + box.height, paint)
        canvas.save()
        canvas.clipRect(box.left, box.top, box.left + box.width, box.top + box.height)
        if (laser) {
            if (fingerDown) {
                drawLaser(canvas, laserDotRadius(box.height, laserSize))
            } else {
                hint?.let {
                    paint.style = Paint.Style.FILL
                    paint.textAlign = Paint.Align.CENTER
                    val metrics = resources.displayMetrics
                    paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, HINT_SP, metrics)
                    paint.color = palette.dim
                    canvas.drawText(it, 0, it.length, width / 2f, height / 2f, paint)
                }
            }
        } else {
            for (stroke in strokes.strokes) drawStroke(canvas, box, stroke)
            strokes.active?.let { drawStroke(canvas, box, it) }
        }
        canvas.restore()
    }

    private fun drawStroke(
        canvas: Canvas,
        box: Letterbox,
        stroke: Stroke,
    ) {
        val points = stroke.points
        if (points.isEmpty()) return
        val penWidth = maxOf(1f, Strokes.penShare(stroke.width) * box.height)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = maxOf(1f, Strokes.widthShare(stroke.tool, stroke.width) * box.height)
        // The stroke's own colour, width and opacity, as the laptop draws it. The whole path is one drawPath call, so
        // an overlapping stretch is not darker than the rest, at any opacity.
        paint.color = stroke.rgb or OPAQUE
        paint.alpha = Strokes.alpha(stroke.tool, stroke.opacity)
        val (x0, y0) = box.toPixels(points.first().x, points.first().y)
        val (x1, y1) = box.toPixels(points.last().x, points.last().y)
        when (stroke.tool) {
            PenTool.PEN, PenTool.HIGHLIGHTER -> {
                canvas.drawPath(pathOf(box, stroke), paint)
            }

            PenTool.LINE -> {
                canvas.drawLine(x0, y0, x1, y1, paint)
            }

            PenTool.ARROW -> {
                canvas.drawLine(x0, y0, x1, y1, paint)
                Strokes.arrowWings(x0, y0, x1, y1, penWidth)?.let {
                    canvas.drawLine(x1, y1, it[0], it[1], paint)
                    canvas.drawLine(x1, y1, it[2], it[3], paint)
                }
            }

            PenTool.RECTANGLE -> {
                canvas.drawRect(minOf(x0, x1), minOf(y0, y1), maxOf(x0, x1), maxOf(y0, y1), paint)
            }

            PenTool.ELLIPSE -> {
                oval.set(minOf(x0, x1), minOf(y0, y1), maxOf(x0, x1), maxOf(y0, y1))
                canvas.drawOval(oval, paint)
            }
        }
    }

    /** The caches hold pixels for one letterbox; any other box rebuilds every path once. */
    private fun keepCacheFor(box: Letterbox) {
        if (box.left == boxLeft && box.top == boxTop && box.width == boxWidth && box.height == boxHeight) return
        boxLeft = box.left
        boxTop = box.top
        boxWidth = box.width
        boxHeight = box.height
        finished.clear()
        cachedPoints = 0
        activeStroke = null
    }

    /** A PEN or HIGHLIGHTER stroke's path: cached once finished, grown by its new samples while drawn. */
    private fun pathOf(
        box: Letterbox,
        stroke: Stroke,
    ): Path {
        finished[stroke]?.let { return it }
        if (stroke === strokes.active) return grow(box, stroke)
        if (stroke === activeStroke) {
            // It just finished: the path grown under the finger becomes its cached one, not a copy.
            val grown = grow(box, stroke)
            if (canCache(stroke)) {
                keep(stroke, grown)
                activePath = Path()
                activeStroke = null
            }
            return grown
        }
        val built = if (canCache(stroke)) Path().also { keep(stroke, it) } else path
        built.rewind()
        extend(built, box, stroke, 0)
        return built
    }

    private fun canCache(stroke: Stroke) =
        finished.size < MAX_CACHED && cachedPoints + stroke.points.size <= MAX_CACHED_POINTS

    private fun keep(
        stroke: Stroke,
        built: Path,
    ) {
        finished[stroke] = built
        cachedPoints += stroke.points.size
    }

    private fun grow(
        box: Letterbox,
        stroke: Stroke,
    ): Path {
        if (stroke !== activeStroke || activePoints > stroke.points.size) {
            activePath.rewind()
            activeStroke = stroke
            activePoints = 0
        }
        activePoints = extend(activePath, box, stroke, activePoints)
        return activePath
    }

    /** Adds [stroke]'s points from [from] on to [target], which holds the ones before; returns the new count. */
    private fun extend(
        target: Path,
        box: Letterbox,
        stroke: Stroke,
        from: Int,
    ): Int {
        val points = stroke.points
        for (i in from until points.size) {
            val (x, y) = box.toPixels(points[i].x, points[i].y)
            if (i == 0) {
                target.moveTo(x, y)
                // A lone down point still shows as a dot, because a round cap draws a zero-length line.
                target.lineTo(x, y)
            } else {
                target.lineTo(x, y)
            }
        }
        return points.size
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    // AND-A-4: the pad is absolute, so a stroke near the screen edge must not become the system Back swipe,
    // which would leave Annotate and end the laptop session. Android keeps at most 200 dp of each edge.
    override fun onLayout(
        changed: Boolean,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) {
        super.onLayout(changed, left, top, right, bottom)
        exclusion.set(0, 0, right - left, bottom - top)
        systemGestureExclusionRects = exclusions
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val box = box() ?: return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                requestUnbufferedDispatch(event)
                parent?.requestDisallowInterceptTouchEvent(true)
                fingerDown = true
                dotX = event.x
                dotY = event.y
                trailCount = 0
                trailHead = 0
                trailAdd(dotX, dotY)
                lastSent = null
                emit(box.toWire(event.x, event.y), Strokes.STATE_DOWN)
                removeCallbacks(beat)
                if (heartbeat) postDelayed(beat, BEAT_MS)
            }

            MotionEvent.ACTION_MOVE -> {
                if (fingerDown) {
                    dotX = event.x
                    dotY = event.y
                    trailAdd(dotX, dotY)
                    // Every sample since the last event, not just the newest: a fast stroke is otherwise
                    // drawn as straight chords between the few points the frame rate allowed.
                    for (i in 0 until event.historySize) {
                        emit(box.toWire(event.getHistoricalX(i), event.getHistoricalY(i)), Strokes.STATE_MOVE)
                    }
                    emit(box.toWire(event.x, event.y), Strokes.STATE_MOVE)
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (fingerDown) {
                    fingerDown = false
                    removeCallbacks(beat)
                    // The up is always sent, even on a cancel: a stroke the laptop never sees end stays open.
                    emit(box.toWire(event.x, event.y), Strokes.STATE_UP, force = true)
                    if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
                }
            }

            else -> {
                return super.onTouchEvent(event)
            }
        }
        return true
    }

    private fun emit(
        wire: Pair<Int, Int>,
        state: Int,
        force: Boolean = false,
    ) {
        val point = WirePoint(wire.first, wire.second)
        // Down and up are edges and always go; only a move to the point already sent is redundant.
        if (state == Strokes.STATE_MOVE && !force && point == lastSent) return
        lastSent = point
        if (!laser) strokes.pen(point, state)
        val frame = Frame.Pen(point.x, point.y, state)
        send(frame)
        sentAt = SystemClock.uptimeMillis()
        // The beat repeats the last point as a move; built here so a beat itself allocates nothing.
        if (state == Strokes.STATE_MOVE) {
            beatFrame = frame
        } else if (state == Strokes.STATE_DOWN) {
            beatFrame = Frame.Pen(point.x, point.y, Strokes.STATE_MOVE)
        }
        invalidate()
    }

    /** While the laser is held still the laptop would drop it (400 ms watchdog), so the last point is resent. */
    private val beat =
        object : Runnable {
            override fun run() {
                if (!fingerDown || !heartbeat) return
                if (shouldResend(SystemClock.uptimeMillis(), sentAt)) beatFrame?.let(send)
                postDelayed(this, BEAT_MS)
            }
        }

    override fun onDetachedFromWindow() {
        removeCallbacks(beat)
        super.onDetachedFromWindow()
    }

    internal companion object {
        /** How often a held laser repeats its point, well inside the laptop's 400 ms watchdog. */
        const val BEAT_MS = 150L

        /** Whether a beat should resend now: nothing was sent for a whole [BEAT_MS]. */
        fun shouldResend(
            now: Long,
            lastSentAt: Long,
        ): Boolean = now - lastSentAt >= BEAT_MS

        const val OPAQUE = 0xFF000000.toInt()

        // The laptop's laser red, with a soft glow of two fainter rings round it.
        const val LASER_CORE = 0xFFFF1A1A.toInt()
        const val OPAQUE_ALPHA = 255
        const val GLOW_OUTER = 2.2f
        const val GLOW_INNER = 1.6f
        const val GLOW_OUTER_ALPHA = 40
        const val GLOW_INNER_ALPHA = 90
        const val HINT_SP = 16f
        const val TRAIL_POINTS = 24
        const val TRAIL_WIDTH = 1.2f
        const val MAX_CACHED = 2_000
        const val MAX_CACHED_POINTS = 200_000
    }
}
