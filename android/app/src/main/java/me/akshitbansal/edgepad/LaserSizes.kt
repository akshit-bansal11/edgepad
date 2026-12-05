package me.akshitbansal.edgepad

import kotlin.math.abs

/**
 * The laser's five sizes, slider steps 1 to 5, on the wire's PEN_WIDTH scale. The laptop draws a dot of [SHARE] x the
 * size x its screen height, so the phone's pads and the settings preview use the same formula. The same five numbers
 * are in the laptops' code.
 */
object LaserSizes {
    /** Steps 1 to 5. 10, 15 and 20 were Small, Medium and Large before 5.4.0. */
    val STEPS = intArrayOf(6, 10, 15, 20, 26)

    /** Step 3. */
    const val DEFAULT = 15

    /** The dot radius as a share of the screen height, per wire unit. */
    const val SHARE = 0.0005f

    /** The settings preview shows 1/PREVIEW_ZOOM of the laptop's screen height, so the dot is this much larger. */
    const val PREVIEW_ZOOM = 6f

    /** A saved size mapped to the nearest step's value: the old Small, Medium and Large keep theirs (steps 2, 3, 4). */
    fun nearest(saved: Int): Int = STEPS.minBy { abs(it - saved) }

    /** The slider position, 0 to 4, of a saved size. */
    fun step(size: Int): Int = STEPS.indexOf(nearest(size))

    /** The wire value of slider position [step], 0 to 4. */
    fun at(step: Int): Int = STEPS[step.coerceIn(STEPS.indices)]

    /** The laptop's dot radius for [size] on a screen [height] tall, in the same unit as [height]. */
    fun radius(
        height: Float,
        size: Int,
    ): Float = height * SHARE * size
}
