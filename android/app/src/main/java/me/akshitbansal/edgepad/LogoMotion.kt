package me.akshitbansal.edgepad

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The opening's logo as numbers: seven lines fly in and each runs once round one shape, the shapes fill, and then the
 * dial moves. The dial is the one of scripts/logo-motion.ps1, which is its source. Geometry is on the 1024-unit logo
 * canvas; angles run clockwise from the right (0 = right, 90 = down). Pure.
 */
object LogoMotion {
    const val CANVAS = 1024f
    const val PIVOT = 881.8f
    const val STROKE = 88f
    const val OUTLINE = 14f
    const val ARC_RADIUS = 288f
    const val TICK_IN = 424f
    const val TICK_OUT = 656f
    const val NEEDLE_OUT = 720f

    /** The five marks' angles, from the left one up; [NEEDLE] is the middle one. */
    val marks = listOf(180f, 202.5f, 225f, 247.5f, 270f)
    const val NEEDLE = 2

    /** The five marks, the arc and the tile. */
    const val LINES = 7
    const val STAGGER_MS = 60f
    const val LINE_MS = 840f
    const val FILL_AT_MS = STAGGER_MS * (LINES - 1) + LINE_MS
    const val FILL_MS = 300f
    const val DIAL_AT_MS = FILL_AT_MS + FILL_MS

    // The dial's stretch of the script's own clock: from the press to the snap.
    private const val DIAL_FROM = 860f
    private const val DIAL_TO = 2630f
    const val TOTAL_MS = DIAL_AT_MS + DIAL_TO - DIAL_FROM

    // The shapes fill one after another: the tile first, then the arc and the ticks.
    private const val PART_FILL_MS = 200f
    private const val MARKS_LAG_MS = 100f

    /** How far line [line] has got at [ms], 0 to 1, eased at both ends. */
    fun line(
        line: Int,
        ms: Float,
    ): Float = inOut(segment(ms, line * STAGGER_MS, LINE_MS))

    /**
     * Where the tail of a line stands when its head is at [progress] of [fly] (the way in) plus [outline]: it follows
     * the head and stops where the outline begins, so the outline ends closed.
     */
    fun tail(
        progress: Float,
        fly: Float,
    ): Float = progress * fly

    fun head(
        progress: Float,
        fly: Float,
        outline: Float,
    ): Float = progress * (fly + outline)

    /** How filled the tile is at [ms], 0 to 1; its outline is as faded. */
    fun tileFill(ms: Float): Float = segment(ms, FILL_AT_MS, PART_FILL_MS)

    /** How filled the arc and the ticks are at [ms]. */
    fun markFill(ms: Float): Float = segment(ms, FILL_AT_MS + MARKS_LAG_MS, PART_FILL_MS)

    private fun clock(ms: Float): Float = DIAL_FROM + ms - DIAL_AT_MS

    /** Whether the marks are on the move as one ruler, in place of the five still ones. */
    fun scrolling(ms: Float): Boolean = clock(ms) >= DRAG_AT[0]

    /** How far, in degrees, the ruler has been turned at [ms]: forward, back, forward, then a snap onto the logo. */
    fun scroll(ms: Float): Float {
        val t = clock(ms)
        if (t <= DRAG_AT[0]) return 0f
        for (i in 1 until DRAG_AT.size) {
            if (t <= DRAG_AT[i]) {
                val x = inOut((t - DRAG_AT[i - 1]) / (DRAG_AT[i] - DRAG_AT[i - 1]))
                return DRAG_TO[i - 1] + (DRAG_TO[i] - DRAG_TO[i - 1]) * x
            }
        }
        val last = DRAG_TO.last()
        val snapped = (last / REPEAT).roundToInt() * REPEAT
        val out = 1f - (1f - segment(t, DRAG_AT.last(), SNAP_MS)).pow(3)
        return last + (snapped - last) * out
    }

    /** The ruler's stroke: wider while the dial is pressed. */
    fun width(ms: Float): Float {
        val t = clock(ms)
        val held = segment(t, DIAL_FROM, PRESS_MS) - segment(t, DRAG_AT.last(), RELEASE_MS)
        return STROKE + HELD_EXTRA * held.coerceIn(0f, 1f)
    }

    /** The first and last ruler tick that can be in sight. */
    const val RULER_FROM = -9
    const val RULER_TO = 6

    fun rulerAngle(
        tick: Int,
        ms: Float,
    ): Float = marks[0] + TICK_STEP * tick + scroll(ms)

    /** White, white, blue, repeating: the blue one of the first three is the needle. */
    fun rulerAccent(tick: Int): Boolean = tick.mod(3) == NEEDLE

    /** How opaque a ruler tick at [angle] is: it fades at both ends of the quarter. */
    fun rulerOpacity(angle: Float): Float =
        ((angle - RULER_LOW) / FADE_DEG).coerceIn(0f, 1f) * ((RULER_HIGH - angle) / FADE_DEG).coerceIn(0f, 1f)

    private const val TICK_STEP = 22.5f
    private const val REPEAT = 67.5f
    private const val RULER_LOW = 168.75f
    private const val RULER_HIGH = 281.25f
    private const val FADE_DEG = 11.25f
    private const val HELD_EXTRA = 8f
    private const val PRESS_MS = 80f
    private const val RELEASE_MS = 140f
    private const val SNAP_MS = 180f
    private val DRAG_AT = floatArrayOf(900f, 1750f, 2150f, 2450f)
    private val DRAG_TO = floatArrayOf(0f, 150f, 122f, 142f)

    private fun segment(
        ms: Float,
        start: Float,
        length: Float,
    ): Float = ((ms - start) / length).coerceIn(0f, 1f)

    private fun inOut(x: Float): Float = if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
}
