package me.akshitbansal.edgepad.surface

import kotlin.math.abs

/** Which dial a finger takes hold of. Pure, so it is tested on the JVM; the path is physical, so RTL changes nothing. */
object DialHit {
    /** The margin round a dial that still takes hold of it, as a share of its drawn thickness. */
    const val MARGIN_SHARE = 0.2f

    /** How far past its ruler's end a dial takes a touch of its own, in dp. */
    private const val SLACK_DP = 12f

    /** The least a dial's own strip is deep, in dp: a thumb's edge, whatever the marks' height. */
    private const val MIN_DEPTH_DP = 24f

    /** A strip a dial takes a touch in: how deep in from the edge and how far past its ruler's ends, in pixels. */
    data class Area(
        val depth: Float,
        val slack: Float,
    )

    /** What is the dial's own, for marks [thickness] pixels deep. */
    fun own(
        thickness: Float,
        density: Float,
    ): Area = Area(maxOf(MIN_DEPTH_DP * density, thickness), SLACK_DP * density)

    /** The same with the margin on every side. */
    fun wide(
        thickness: Float,
        density: Float,
    ): Area =
        Area(
            maxOf(MIN_DEPTH_DP * density, thickness * (1 + MARGIN_SHARE)),
            maxOf(SLACK_DP * density, thickness * MARGIN_SHARE),
        )

    /**
     * The dial for a finger [inward] pixels from the edge at path length [at], or -1. [reach] is how far a dial's
     * ruler runs from its centre, clockwise or not. A finger in [own] takes the dial whatever lies under it; one only
     * in [wide] does so unless it is [onControl], which keeps its own area. Of two, the ruler nearer the finger wins,
     * then the nearer centre.
     */
    fun pick(
        perimeter: Perimeter,
        at: Float,
        inward: Float,
        centres: FloatArray,
        own: Area,
        wide: Area,
        onControl: Boolean,
        reach: (Int, Boolean) -> Float,
    ): Int {
        val area = if (onControl) own else wide
        if (inward > area.depth) return -1
        var best = -1
        var bestOutside = Float.MAX_VALUE
        var bestGap = Float.MAX_VALUE
        for (i in centres.indices) {
            val delta = perimeter.delta(centres[i], at)
            val gap = abs(delta)
            val run = reach(i, delta >= 0)
            if (gap >= run + area.slack) continue
            val outside = maxOf(0f, gap - run)
            if (outside < bestOutside || (outside == bestOutside && gap < bestGap)) {
                best = i
                bestOutside = outside
                bestGap = gap
            }
        }
        return best
    }
}
