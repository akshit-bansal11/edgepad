package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.Bitmap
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
import me.akshitbansal.edgepad.OPAQUE
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.excludeSystemGestures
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

    /** What a finger does on the pad. Only [INK] and [ERASER] change [Strokes]; the lasers leave no stroke. */
    enum class Mode {
        /** Draws with the current [PenTool]. */
        INK,

        /** Takes away every stroke the finger's path touches. */
        ERASER,

        /** The dot under the finger. */
        LASER,

        /** A glowing line that fades after the finger lifts. */
        LASER_PEN,
    }

    /** Set by the toolbar along with the tool it sends the laptop. */
    var mode = if (laser) Mode.LASER else Mode.INK
        set(value) {
            // A stroke still under a finger ends as the tool it began with, or its laser glow never fades.
            if (value != field) endStroke()
            field = value
            invalidate()
        }

    private val palette = Palette.of(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val penPath = Path()
    private val painter = LaserPainter()

    // The laptop's screen behind the ink, dimmed; one picture at a time, recycled when the next one comes.
    private var peek: Bitmap? = null
    private val peekPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = PEEK_ALPHA }
    private val peekBox = RectF()

    // Laser pen lines on screen: the one under the finger, and those still fading after their finger lifted.
    private class PenLine {
        val points = ArrayList<WirePoint>()
        var upAt = -1L
    }

    private val penLines = ArrayList<PenLine>()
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

    // The pointer the stroke began with: it alone draws and ends it.
    private var leader = 0

    // Where the laser dot is drawn, in view pixels, while a finger is down on a laser pad.
    private var dotX = 0f
    private var dotY = 0f

    /** The laser's size on the wire's PEN_WIDTH scale; [laserDotRadius] turns it into pixels. */
    var laserSize = LaserSizes.DEFAULT
        set(value) {
            field = value
            invalidate()
        }

    /** Resend the last point while a finger is held still: the dot laser, on the Presenter's pad and in Annotate. */
    private val heartbeat get() = mode == Mode.LASER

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

    // The trail in order, oldest first, for the painter.
    private val trailX = FloatArray(TRAIL_POINTS)
    private val trailY = FloatArray(TRAIL_POINTS)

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
            for (i in 0 until trailCount) {
                val at = (trailHead + i) % TRAIL_POINTS
                trailX[i] = trail[at * 2]
                trailY[i] = trail[at * 2 + 1]
            }
            painter.trail(canvas, trailX, trailY, trailCount, radius)
        }
        painter.dot(canvas, dotX, dotY, radius)
    }

    /** The laser pen lines, each at its fade; a line gone fully is dropped, and while any fades the pad redraws. */
    private fun drawPenLines(
        canvas: Canvas,
        box: Letterbox,
    ) {
        if (penLines.isEmpty()) return
        val now = SystemClock.uptimeMillis()
        penLines.removeAll { it.upAt >= 0 && LaserPainter.penAlpha(now - it.upAt) <= 0f }
        val r = LaserSizes.radius(box.height, laserSize)
        for (line in penLines) {
            penPath.rewind()
            line.points.forEachIndexed { i, point ->
                val (x, y) = box.toPixels(point.x, point.y)
                if (i == 0) penPath.moveTo(x, y)
                penPath.lineTo(x, y)
            }
            val alpha = if (line.upAt < 0) 1f else LaserPainter.penAlpha(now - line.upAt)
            painter.penLine(canvas, penPath, r, alpha)
        }
        if (penLines.any { it.upAt >= 0 }) postInvalidateOnAnimation()
    }

    /** One laser pen sample: a down starts a line, a move grows it, an up starts its fade. Nothing goes in [Strokes]. */
    private fun penSample(
        point: WirePoint,
        state: Int,
    ) {
        if (state == Strokes.STATE_DOWN) {
            penLines.add(PenLine().also { it.points.add(point) })
            return
        }
        val line = penLines.lastOrNull()?.takeIf { it.upAt < 0 } ?: return
        if (line.points.size < Strokes.MAX_POINTS) line.points.add(point)
        if (state == Strokes.STATE_UP) line.upAt = SystemClock.uptimeMillis()
    }

    /** Shows [picture] behind the ink, or none; the one shown before is recycled. */
    fun showPeek(picture: Bitmap?) {
        val old = peek
        peek = picture
        if (old != null && old !== picture) old.recycle()
        invalidate()
    }

    /** The laptop screen's width over its height, 1 until the laptop has said. */
    private fun aspect(): Float {
        val (w, h) = screenSize() ?: return 1f
        return if (h > 0) w.toFloat() / h else 1f
    }

    private fun box(): Letterbox? {
        val (w, h) = screenSize() ?: return null
        // The Presenter's pad fills the space it has: its edges are the laptop's edges, so pointing stays exact.
        if (laser) return Letterbox.of(0f, 0f, width.toFloat(), height.toFloat())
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
        // The Presenter's pad is rounded as the buttons beside it are.
        val round = if (laser) Space.CARD_RADIUS * resources.displayMetrics.density else 0f
        canvas.drawRoundRect(box.left, box.top, box.left + box.width, box.top + box.height, round, round, paint)
        // A frame, so the pad reads as the laptop's screen and not as an empty dark rectangle (UX-38).
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = resources.displayMetrics.density * 2f
        paint.color = palette.line
        canvas.drawRoundRect(box.left, box.top, box.left + box.width, box.top + box.height, round, round, paint)
        canvas.save()
        canvas.clipRect(box.left, box.top, box.left + box.width, box.top + box.height)
        peek?.let {
            peekBox.set(box.left, box.top, box.left + box.width, box.top + box.height)
            canvas.drawBitmap(it, null, peekBox, peekPaint)
        }
        // The ink stays under every mode; the lasers only draw over it and never add to it.
        for (stroke in strokes.strokes) drawStroke(canvas, box, stroke)
        strokes.active?.let { drawStroke(canvas, box, it) }
        drawPenLines(canvas, box)
        if (mode == Mode.LASER) {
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
        excludeSystemGestures(exclusions)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val box = box() ?: return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                requestUnbufferedDispatch(event)
                parent?.requestDisallowInterceptTouchEvent(true)
                fingerDown = true
                leader = event.getPointerId(0)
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

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                val index = event.actionIndex
                val lifted = event.actionMasked != MotionEvent.ACTION_POINTER_UP || event.getPointerId(index) == leader
                if (fingerDown && lifted) {
                    fingerDown = false
                    removeCallbacks(beat)
                    // The up is always sent, even on a cancel: a stroke the laptop never sees end stays open.
                    val at = box.toWire(event.getX(index), event.getY(index))
                    emit(at, Strokes.STATE_UP, force = true)
                    if (event.actionMasked != MotionEvent.ACTION_CANCEL) performClick()
                }
            }

            else -> {
                return super.onTouchEvent(event)
            }
        }
        return true
    }

    private fun endStroke() {
        if (!fingerDown) return
        fingerDown = false
        removeCallbacks(beat)
        lastSent?.let { emit(it.x to it.y, Strokes.STATE_UP, force = true) }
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
        when (mode) {
            Mode.INK -> strokes.pen(point, state)
            Mode.ERASER -> if (strokes.erase(point, state, aspect())) refresh()
            Mode.LASER_PEN -> penSample(point, state)
            Mode.LASER -> Unit
        }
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
        // A rotation under a finger sends no up: the laptop must not be left drawing.
        endStroke()
        removeCallbacks(beat)
        showPeek(null)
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

        /** The laptop's screen behind the ink is drawn at 0.55 of opaque, so the ink stands out on it. */
        const val PEEK_ALPHA = 140
        const val HINT_SP = 16f
        const val TRAIL_POINTS = 24
        const val MAX_CACHED = 2_000
        const val MAX_CACHED_POINTS = 200_000
    }
}
