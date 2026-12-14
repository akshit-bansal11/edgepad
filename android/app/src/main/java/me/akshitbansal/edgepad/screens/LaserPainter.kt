package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import me.akshitbansal.edgepad.LaserSizes
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.Space
import kotlin.math.hypot

/**
 * The laser as every laptop draws it, with the numbers the laptops share: one radial glow [GLOW] x the dot radius r
 * across, a tapered trail behind it, and the laser pen's three-layer line. One per view: it keeps its paint, path,
 * matrix and glow, so a frame allocates only the trail's gradient.
 */
class LaserPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val matrix = Matrix()
    private val path = Path()

    // The glow at radius 1 round the origin; each dot moves and scales it with the local matrix.
    private val glow = RadialGradient(0f, 0f, 1f, GLOW_COLOURS, GLOW_STOPS, Shader.TileMode.CLAMP)
    private var blur: BlurMaskFilter? = null
    private var blurRadius = 0f

    // The trail's two edges, left oldest to newest then right newest to oldest.
    private val edgeX = FloatArray(MAX_TRAIL * 2)
    private val edgeY = FloatArray(MAX_TRAIL * 2)

    /** The dot: white-hot centre, bright red, soft red haze, fading to nothing at [GLOW] x [r]. */
    fun dot(
        canvas: Canvas,
        x: Float,
        y: Float,
        r: Float,
    ) {
        val reach = r * GLOW
        matrix.setScale(reach, reach)
        matrix.postTranslate(x, y)
        glow.setLocalMatrix(matrix)
        paint.reset()
        paint.isAntiAlias = true
        paint.shader = glow
        canvas.drawCircle(x, y, reach, paint)
        paint.shader = null
    }

    /**
     * The trail through [count] points, oldest first: one tapered shape from nothing at the oldest to 1.2 r wide at
     * the newest, over a soft halo 2.5 r wide.
     */
    fun trail(
        canvas: Canvas,
        xs: FloatArray,
        ys: FloatArray,
        count: Int,
        r: Float,
    ) {
        val n = minOf(count, MAX_TRAIL)
        if (n < 2) return
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.shader =
            LinearGradient(xs[0], ys[0], xs[n - 1], ys[n - 1], TRAIL_FADED, TRAIL_RED, Shader.TileMode.CLAMP)
        paint.alpha = HALO_ALPHA
        canvas.drawPath(taper(xs, ys, n, r * TRAIL_HALO / 2), paint)
        paint.alpha = OPAQUE
        canvas.drawPath(taper(xs, ys, n, r * TRAIL_CORE / 2), paint)
        paint.shader = null
    }

    /** The laser pen's line along [line]: a blurred red halo, a red core and a white centre, all at [alpha]. */
    fun penLine(
        canvas: Canvas,
        line: Path,
        r: Float,
        alpha: Float,
    ) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = r * PEN_HALO_WIDTH
        paint.color = PEN_HALO
        paint.alpha = (PEN_HALO_ALPHA * alpha).toInt()
        paint.maskFilter = blurOf(r)
        canvas.drawPath(line, paint)
        paint.maskFilter = null
        paint.strokeWidth = r * PEN_CORE_WIDTH
        paint.color = PEN_CORE
        paint.alpha = (OPAQUE * alpha).toInt()
        canvas.drawPath(line, paint)
        paint.strokeWidth = r * PEN_CENTRE_WIDTH
        paint.color = PEN_CENTRE
        paint.alpha = (PEN_CENTRE_ALPHA * alpha).toInt()
        canvas.drawPath(line, paint)
    }

    private fun blurOf(r: Float): BlurMaskFilter? {
        if (r <= 0f) return null
        if (r != blurRadius) {
            blurRadius = r
            blur = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL)
        }
        return blur
    }

    /** A closed shape round the points, [half] wide each side at the newest and narrowing to 0 at the oldest. */
    private fun taper(
        xs: FloatArray,
        ys: FloatArray,
        n: Int,
        half: Float,
    ): Path {
        val last = 2 * n - 1
        for (i in 0 until n) {
            val dx = xs[minOf(i + 1, n - 1)] - xs[maxOf(i - 1, 0)]
            val dy = ys[minOf(i + 1, n - 1)] - ys[maxOf(i - 1, 0)]
            val length = hypot(dx, dy)
            val w = if (length == 0f) 0f else half * i / (n - 1) / length
            edgeX[i] = xs[i] - dy * w
            edgeY[i] = ys[i] + dx * w
            edgeX[last - i] = xs[i] + dy * w
            edgeY[last - i] = ys[i] - dx * w
        }
        // Through the midpoints, so the edges curve instead of breaking at each sample.
        path.rewind()
        path.moveTo(edgeX[0], edgeY[0])
        for (k in 1 until last) {
            path.quadTo(edgeX[k], edgeY[k], (edgeX[k] + edgeX[k + 1]) / 2, (edgeY[k] + edgeY[k + 1]) / 2)
        }
        path.lineTo(edgeX[last], edgeY[last])
        path.close()
        return path
    }

    companion object {
        /** The glow reaches this many dot radii. */
        const val GLOW = 2.5f

        /** How long a laser pen line stays whole after its finger lifts. */
        const val PEN_HOLD_MS = 600L

        /** How long it then takes to fade to nothing, after which it is gone. */
        const val PEN_FADE_MS = 400L

        /** The trail holds at most this many points. */
        const val MAX_TRAIL = 64

        /** The laser pen line's opacity [sinceUp] ms after its finger lifted: 1, then linear to 0. */
        fun penAlpha(sinceUp: Long): Float =
            when {
                sinceUp <= PEN_HOLD_MS -> 1f
                sinceUp >= PEN_HOLD_MS + PEN_FADE_MS -> 0f
                else -> 1f - (sinceUp - PEN_HOLD_MS).toFloat() / PEN_FADE_MS
            }

        val GLOW_STOPS = floatArrayOf(0f, 0.09f, 0.13f, 0.24f, 0.34f, 0.50f, 0.66f, 0.80f, 1f)
        val GLOW_COLOURS =
            intArrayOf(
                Color.WHITE,
                Color.WHITE,
                0xFFFFE3E3.toInt(),
                0xFFFF4A4A.toInt(),
                0xC7FF2828.toInt(),
                0x5CFF1E1E,
                0x1FFF1414,
                0x00FF0000,
                0x00FF0000,
            )

        const val TRAIL_RED = 0xFFFF3A3A.toInt()
        const val TRAIL_FADED = 0x00FF3A3A
        const val TRAIL_CORE = 1.2f
        const val TRAIL_HALO = 2.5f

        /** 0.35 of opaque. */
        const val HALO_ALPHA = 89

        const val PEN_HALO = 0x73FF2020
        const val PEN_CORE = TRAIL_RED
        const val PEN_CENTRE = 0xE6FFFFFF.toInt()
        const val PEN_HALO_WIDTH = 2.6f
        const val PEN_CORE_WIDTH = 0.8f
        const val PEN_CENTRE_WIDTH = 0.3f
        private const val PEN_HALO_ALPHA = 0x73
        private const val PEN_CENTRE_ALPHA = 0xE6
        private const val OPAQUE = 255
    }
}

/**
 * A small window on the laptop's screen with the laser dot in it at [size], for the settings beside a size slider. It
 * shows 1/[LaserSizes.PREVIEW_ZOOM] of the screen's height, so the dot is drawn that much larger than on the laptop.
 */
class LaserPreview(
    context: Context,
) : View(context) {
    private val palette = Palette.of(context)
    private val painter = LaserPainter()
    private val back = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bounds = RectF()

    /** The laser size on the wire's PEN_WIDTH scale. */
    var size = LaserSizes.DEFAULT
        set(value) {
            field = value
            invalidate()
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val corner = Space.TILE_RADIUS * resources.displayMetrics.density
        bounds.set(0f, 0f, width.toFloat(), height.toFloat())
        back.color = palette.background
        canvas.drawRoundRect(bounds, corner, corner, back)
        val r = LaserSizes.radius(height * LaserSizes.PREVIEW_ZOOM, size)
        painter.dot(canvas, width / 2f, height / 2f, r)
    }
}
