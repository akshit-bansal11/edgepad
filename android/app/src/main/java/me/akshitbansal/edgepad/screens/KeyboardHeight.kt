package me.akshitbansal.edgepad.screens

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** The board's padding above and below the keys, and beside them. */
internal const val BOARD_PAD_DP = 6f

/**
 * How tall the keyboard is, in dp. By default a key unit is as high as it is wide, as on a real keyboard, and never
 * higher than the room there is. The person's choice is a percent of that default, 0 in the middle of its slider.
 */
internal object KeyboardHeight {
    private const val LEAST_PERCENT = -40
    private const val LEAST_ROW_DP = 36f
    private const val PERCENT = 100f

    /** The slider's steps from 0 to either end. */
    private const val SIDE_STEPS = 20

    fun default(
        width: Float,
        room: Float,
        units: Float,
        rows: Int,
    ): Float = minOf(room, (width - 2 * BOARD_PAD_DP) / units * rows + 2 * BOARD_PAD_DP)

    /** The lowest and highest percent this screen has room for; either is 0 when there is nothing to that side. */
    fun limits(
        default: Float,
        room: Float,
        rows: Int,
    ): IntRange {
        if (default <= 0f) return 0..0
        val least = rows * LEAST_ROW_DP + 2 * BOARD_PAD_DP
        val low = ceil((least / default - 1f) * PERCENT).toInt().coerceIn(LEAST_PERCENT, 0)
        val high = floor((room / default - 1f) * PERCENT).toInt().coerceAtLeast(0)
        return low..high
    }

    fun height(
        width: Float,
        room: Float,
        units: Float,
        rows: Int,
        percent: Int,
    ): Float {
        val default = default(width, room, units, rows)
        val limits = limits(default, room, rows)
        return default * (1f + percent.coerceIn(limits.first, limits.last) / PERCENT)
    }

    private fun below(limits: IntRange): Int = if (limits.first < 0) SIDE_STEPS else 0

    /** The slider's last step: a side with nothing to reach has no steps. */
    fun steps(limits: IntRange): Int = below(limits) + if (limits.last > 0) SIDE_STEPS else 0

    fun percentAt(
        step: Int,
        limits: IntRange,
    ): Int {
        val from = step - below(limits)
        val end = if (from < 0) -limits.first else limits.last
        return (end * from / SIDE_STEPS.toFloat()).roundToInt()
    }

    fun stepOf(
        percent: Int,
        limits: IntRange,
    ): Int {
        val held = percent.coerceIn(limits.first, limits.last)
        val end = if (held < 0) -limits.first else limits.last
        val from = if (end == 0) 0 else (held * SIDE_STEPS / end.toFloat()).roundToInt()
        return below(limits) + from
    }
}
