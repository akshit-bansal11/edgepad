package me.akshitbansal.edgepad.screens

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import me.akshitbansal.edgepad.Motion

/** A mutated copy of the drawable [res] in [color], so tinting it leaves the shared one alone. */
internal fun Context.tinted(
    res: Int,
    color: Int,
): Drawable = checkNotNull(getDrawable(res)).mutate().apply { setTint(color) }

// An icon's move is a picture to be read, not a change of place, so it does not follow Motion's faster lengths.
private const val SWING_MS = 400L
private const val DRAW_MS = 300L

/** How an icon's moving part moves, once, and for how long. */
internal enum class Move(
    val ms: Long,
) {
    /** Something being received: the arrow comes down into the tray. */
    DROP(SWING_MS),

    /** Done: the tick is drawn from left to right. */
    DRAW(DRAW_MS),

    /** The bell swings from its top. */
    RING(SWING_MS),

    /** The trash can's lid lifts and closes. */
    LID(SWING_MS),
}

/** The turns of the moving icons, free of Android types so a JVM test can run them. */
internal object IconTurns {
    private val SWINGS = floatArrayOf(0f, 14f, -11f, 7f, -4f, 0f)
    private const val LID_OPEN = -24f
    private const val LIFTED = 0.35f
    private const val LOWERING = 0.6f

    /** The bell's angle [at] a fraction of its swing. */
    fun bell(at: Float): Float {
        val place = at.coerceIn(0f, 1f) * (SWINGS.size - 1)
        val from = place.toInt().coerceAtMost(SWINGS.size - 2)
        return SWINGS[from] + (SWINGS[from + 1] - SWINGS[from]) * (place - from)
    }

    /** The lid's angle [at] a fraction of its move: up, a short stay, down. */
    fun lid(at: Float): Float {
        val t = at.coerceIn(0f, 1f)
        return when {
            t < LIFTED -> LID_OPEN * t / LIFTED
            t < LOWERING -> LID_OPEN
            else -> LID_OPEN * (1f - t) / (1f - LOWERING)
        }
    }
}

private const val GRID = 24f
private const val DROP_FROM = 6f
private const val DROP_SHOWN = 0.6f
private const val BELL_X = 12f
private const val BELL_Y = 4f
private const val LID_X = 4f
private const val LID_Y = 7f
private const val OPAQUE = 255

/**
 * An icon with a part that moves: [still] stays, [moving] is drawn over it and moves once on [play], in the [accent]
 * while it moves and in [rest] after. An animator exists only while it moves; with animations off nothing does.
 * Drawing allocates nothing.
 */
internal class MovingIcon(
    private val still: Drawable?,
    private val moving: Drawable,
    private val move: Move,
    private var rest: Int,
    private val accent: Int,
) : Drawable() {
    private var at = 1f
    private var animator: ValueAnimator? = null

    init {
        still?.setTint(rest)
        moving.setTint(rest)
    }

    fun play() {
        animator?.cancel()
        if (!Motion.enabled()) {
            settle()
            return
        }
        at = 0f
        moving.setTint(accent)
        animator =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = move.ms
                interpolator = controlEase
                addUpdateListener {
                    at = it.animatedFraction
                    invalidateSelf()
                }
                addListener(
                    object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) = settle()
                    },
                )
                start()
            }
    }

    /** Gives both parts a new resting [color]. */
    fun recolour(color: Int) {
        rest = color
        still?.setTint(color)
        moving.setTint(color)
        invalidateSelf()
    }

    private fun settle() {
        at = 1f
        animator = null
        moving.setTint(rest)
        if (move == Move.DROP) moving.alpha = OPAQUE
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        still?.bounds = bounds
        moving.bounds = bounds
    }

    override fun draw(canvas: Canvas) {
        still?.draw(canvas)
        if (at >= 1f) {
            moving.draw(canvas)
            return
        }
        val box = bounds
        val unit = box.width() / GRID
        val saved = canvas.save()
        when (move) {
            Move.DROP -> {
                canvas.translate(0f, -(1f - at) * DROP_FROM * unit)
                moving.alpha = (OPAQUE * (at / DROP_SHOWN).coerceIn(0f, 1f)).toInt()
            }

            Move.DRAW -> {
                val drawn = box.left + box.width() * at
                canvas.clipRect(box.left.toFloat(), box.top.toFloat(), drawn, box.bottom.toFloat())
            }

            Move.RING -> {
                canvas.rotate(IconTurns.bell(at), box.left + BELL_X * unit, box.top + BELL_Y * unit)
            }

            Move.LID -> {
                canvas.rotate(IconTurns.lid(at), box.left + LID_X * unit, box.top + LID_Y * unit)
            }
        }
        moving.draw(canvas)
        canvas.restoreToCount(saved)
    }

    // The parts carry their own alpha (a two-tone fill is light), so the whole has none of its own to set.
    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) {
        still?.colorFilter = colorFilter
        moving.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun getIntrinsicWidth(): Int = moving.intrinsicWidth

    override fun getIntrinsicHeight(): Int = moving.intrinsicHeight
}
