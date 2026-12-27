package me.akshitbansal.edgepad.screens

import kotlin.math.abs
import kotlin.math.sign

private const val PAGE_MS = 300L

/** Turns a sideways wheel into pages: one a notch, small touchpad steps added up, one in [PAGE_MS] at most. */
class WheelPages(
    private val now: () -> Long,
) {
    private var sum = 0f
    private var turned: Long? = null

    /** 1 for a page to the right, -1 for one to the left, or 0. */
    fun add(notches: Float): Int {
        val at = now()
        if (turned?.let { at - it < PAGE_MS } == true) return 0
        sum += notches
        if (abs(sum) < 1f) return 0
        val way = sign(sum).toInt()
        sum = 0f
        turned = at
        return way
    }
}
