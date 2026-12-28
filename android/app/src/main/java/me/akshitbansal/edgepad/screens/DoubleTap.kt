package me.akshitbansal.edgepad.screens

import android.content.Context
import android.view.ViewConfiguration
import kotlin.math.abs

/** Whether a finger [dx], [dy] px from where it went down has moved far enough to be a drag rather than a tap. */
internal fun movedPast(
    dx: Float,
    dy: Float,
    slop: Float,
): Boolean = abs(dx) > slop || abs(dy) > slop

/**
 * Whether a tap is the second of a double tap: on the [same] thing as the first, going down [gapMs] after that one
 * lifted, no later than [timeoutMs], and [dx], [dy] px from where that one went down, within [slop].
 */
internal fun isDoubleTap(
    same: Boolean,
    gapMs: Long,
    timeoutMs: Int,
    dx: Float,
    dy: Float,
    slop: Int,
): Boolean = same && gapMs in 0..timeoutMs && dx * dx + dy * dy <= slop * slop

/**
 * The layout editors' double tap, with the system's own time and distance. It keeps the last tap and compares, so
 * nothing runs while it waits for a second one.
 */
internal class DoubleTap(
    context: Context,
) {
    private val slop = ViewConfiguration.get(context).scaledDoubleTapSlop
    private var tapped: Any? = null
    private var tappedAt = 0L
    private var tappedX = 0f
    private var tappedY = 0f

    /** A finger went down on [target], or on nothing: a touch anywhere else ends the wait for a second tap. */
    fun touched(target: Any?) {
        if (target != tapped) tapped = null
    }

    /** A drag or a cancelled touch: the next tap is a first one. */
    fun reset() {
        tapped = null
    }

    /**
     * A finger that went down at [x], [y] at [downTime] lifted off [target] at [upTime] without having moved. True when
     * this is the second tap.
     */
    fun tap(
        target: Any,
        x: Float,
        y: Float,
        downTime: Long,
        upTime: Long,
    ): Boolean {
        val twice =
            isDoubleTap(
                same = target == tapped,
                gapMs = downTime - tappedAt,
                timeoutMs = ViewConfiguration.getDoubleTapTimeout(),
                dx = x - tappedX,
                dy = y - tappedY,
                slop = slop,
            )
        tapped = if (twice) null else target
        tappedAt = upTime
        tappedX = x
        tappedY = y
        return twice
    }
}
