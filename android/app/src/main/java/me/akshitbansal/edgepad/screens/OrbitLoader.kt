package me.akshitbansal.edgepad.screens

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import kotlin.math.PI
import kotlin.math.cos

/** The reconnecting page's loader: still, its head turning, or with animations removed dimming and brightening. */
internal enum class LoaderMode { STILL, TURNING, BREATHING }

/** Only a page on screen that is trying moves at all; [motion] picks the turn or its reduced version. */
internal fun loaderMode(
    trying: Boolean,
    attached: Boolean,
    motion: Boolean,
): LoaderMode =
    when {
        !trying || !attached -> LoaderMode.STILL
        motion -> LoaderMode.TURNING
        else -> LoaderMode.BREATHING
    }

/** The reduced version's alpha [ms] after it began: full, [BREATH_LOW] halfway through [BREATH_MS], full again. */
internal fun breathAlpha(ms: Long): Float {
    val turn = 2 * PI * (ms % BREATH_MS) / BREATH_MS
    return (1 - (1 - BREATH_LOW) * (1 - cos(turn)) / 2).toFloat()
}

internal const val BREATH_MS = 2000L
internal const val BREATH_LOW = 0.45f

/**
 * One half of the asset library's `orbit` loader, on its 24 grid: the faint ring, or with [head] the tail and the dot
 * at its end. Two drawables, so that only the head's view is turned and nothing is drawn again for a frame.
 */
internal class OrbitDrawable(
    color: Int,
    private val head: Boolean,
) : Drawable() {
    private val stroke =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = STROKE
            strokeCap = Paint.Cap.ROUND
            this.color = color
            if (!head) alpha = RING_ALPHA
        }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val ring = RectF(CENTRE - RADIUS, CENTRE - RADIUS, CENTRE + RADIUS, CENTRE + RADIUS)

    override fun draw(canvas: Canvas) {
        val saved = canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / (GRID * ROOM), bounds.height() / (GRID * ROOM))
        canvas.translate(MARGIN, MARGIN)
        if (head) {
            canvas.drawArc(ring, TAIL_FROM, TAIL_SWEEP, false, stroke)
            canvas.drawCircle(CENTRE, CENTRE - RADIUS, DOT_RADIUS, fill)
        } else {
            canvas.drawOval(ring, stroke)
        }
        canvas.restoreToCount(saved)
    }

    // The two paints carry their own alpha.
    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) {
        stroke.colorFilter = colorFilter
        fill.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        private const val GRID = 24f

        /** Kept clear on every side, since the dot reaches past the grid and was cut flat there. */
        private const val MARGIN = 1f

        /** How much larger than the grid the drawing's view must be to hold it at the grid's size. */
        const val ROOM = (GRID + 2 * MARGIN) / GRID
        const val CENTRE = 12f
        const val RADIUS = 9.7f
        const val STROKE = 2.3f
        const val DOT_RADIUS = 2.6f
        const val TAIL_SWEEP = 115f

        /** Ends at the top, where the dot is. */
        const val TAIL_FROM = -90f - TAIL_SWEEP
        const val RING_ALPHA = 38
    }
}
