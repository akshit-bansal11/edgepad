package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Frame
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * One ruler on the screen's edge. The finger slides the ruler along the edge under a fixed indicator:
 * clockwise raises the value, like turning a knob. A tap without a slide runs [tap]. A [control] dial holds
 * a level between 0 and [maxLevel] and sends SET frames; a dial with none is a stepper that calls [step] with
 * +1 or -1 once per step of travel, with [onArm] and [onRelease] bracketing the slide (the app switcher holds
 * Alt that way). A tap may also run [tapRun], for what is not a frame: the Devices dial opens its list that way.
 *
 * Distances are in dp, and [unitsPerDp] is the sensitivity: how many value units one dp of slide is worth.
 * Pure state, tested on the JVM; the View measures the finger along the edge and draws the ruler.
 */
class Dial(
    val kind: DialKind,
    /** 0 top-left, clockwise. */
    val corner: Int,
    val label: String,
    private val unitsPerDp: Float,
    val control: ControlId? = null,
    private val tap: ActionId? = null,
    private val tapRun: (() -> Unit)? = null,
    private val step: ((Int) -> Unit)? = null,
    private val onArm: (() -> Unit)? = null,
    private val onRelease: (() -> Unit)? = null,
    /** A stepper that keeps its count across slides until a tap resets it (zoom); others count one slide. */
    private val keepsSteps: Boolean = false,
    /** Round the level to a multiple of this when the finger lifts; 0 leaves it where it is. */
    private val snapTo: Int = 0,
    private val sink: (Frame) -> Unit,
    private val haptic: () -> Unit,
    /** The half of the corner this dial sits on while corners are split ([CornerSlots]), or [WHOLE]. */
    val slot: Int = WHOLE,
) {
    /** The level under the indicator, 0 to [maxLevel], fractional while sliding. */
    var level: Float = 0f
        private set

    /**
     * The top of the level range. Every control is a percentage except the refresh rate, whose level is an
     * index into a list the laptop only names after it connects, so this is settable rather than fixed at
     * construction: the dial exists from the first frame drawn, the list may not.
     */
    var maxLevel: Float = MAX_LEVEL
        set(value) {
            field = value.coerceAtLeast(0f)
            level = level.coerceIn(0f, field)
        }

    /** Muted for audio controls, playing for media: the STATE frame's flag bit. */
    var flag: Boolean = false
        private set

    /** True once a slide has started; a touch that never gets here was a tap. */
    var armed: Boolean = false
        private set

    var pressed: Boolean = false
        private set

    /** A stepper's net steps: zoom notches since the last reset, or app-switcher moves in this slide. */
    var steps: Int = 0
        private set

    /** True once the laptop has reported this level; until then there is no number to show and a slide sends nothing. */
    var known: Boolean = false
        private set

    /** +1 raises the dial when the finger goes clockwise, -1 when it goes the other way. Set per touch by the surface. */
    var sign: Int = 1

    private var travel = 0f
    private var moved = 0f
    private var stepRemainder = 0f
    private var lastSent = -1

    val value: Int get() = level.roundToInt()

    /** How far the ruler has slid, in dp, clockwise: tied to the level for a control, accumulated for a stepper. */
    val rulerDp: Float get() = if (control != null) level / unitsPerDp else travel

    /** The ruler's length for a control, from level 0 to [maxLevel]; a stepper's ruler has no ends. */
    val rulerLengthDp: Float get() = maxLevel / unitsPerDp

    /** What the laptop reports. Ignored mid-slide so the finger, not a late STATE, owns the value. */
    fun fromLaptop(
        value: Int,
        flag: Boolean,
    ) {
        this.flag = flag
        if (!armed) level = value.toFloat().coerceIn(0f, maxLevel)
        known = true
    }

    fun down() {
        pressed = true
        armed = false
        moved = 0f
        stepRemainder = 0f
        lastSent = -1
    }

    /** The finger moved [dp] along the edge, clockwise positive. */
    fun slide(
        dp: Float,
        slop: Float,
    ) {
        if (!pressed) return
        if (!armed) {
            moved += dp
            if (abs(moved) < slop) return
            arm()
            return
        }
        val notch = floor(rulerDp / NOTCH_DP)
        val turn = dp * sign
        if (control != null) turnLevel(turn * unitsPerDp) else turnStepper(turn)
        if (floor(rulerDp / NOTCH_DP) != notch) haptic()
    }

    /** Finger lifted. Returns true when this was a tap, which has already been sent. */
    fun up(): Boolean {
        val wasTap = pressed && !armed
        val wasArmed = armed
        pressed = false
        armed = false
        if (wasTap) {
            tap?.let { sink(it.frame()) }
            tapRun?.invoke()
            if (keepsSteps) steps = 0
        }
        if (wasArmed) {
            if (snapTo > 0) snap()
            onRelease?.invoke()
        }
        return wasTap
    }

    fun cancel() {
        val wasArmed = armed
        pressed = false
        armed = false
        if (wasArmed) onRelease?.invoke()
    }

    private fun arm() {
        armed = true
        if (!keepsSteps) steps = 0
        haptic()
        onArm?.invoke()
    }

    private fun turnLevel(units: Float) {
        // AND-A-3: with no report there is no baseline to add the slide to, so nothing is set.
        if (!known) return
        level = (level + units).coerceIn(0f, maxLevel)
        send()
    }

    private fun snap() {
        if (!known) return
        level = ((level / snapTo).roundToInt() * snapTo).toFloat().coerceIn(0f, maxLevel)
        send()
    }

    private fun send() {
        if (value != lastSent) {
            lastSent = value
            control?.let { sink(it.set(value)) }
        }
    }

    private fun turnStepper(dp: Float) {
        travel += dp
        stepRemainder += dp * unitsPerDp / UNITS_PER_STEP
        val n = stepRemainder.toInt()
        stepRemainder -= n
        if (n == 0) return
        steps += n
        val fire = step ?: return
        // A step may end the slide under us (the Devices dial swaps the laptop, which cancels the touch), and the
        // notches left over in this move belong to a slide that is gone.
        repeat(abs(n)) { if (armed) fire(if (n > 0) 1 else -1) }
    }

    companion object {
        /** Whether a finger [dx], [dy] from where it went down has left its place, so its hold is off. */
        fun leftItsPlace(
            dx: Float,
            dy: Float,
            slop: Float,
        ): Boolean = hypot(dx, dy) > slop

        /** [slot] of a dial that takes its whole corner. */
        const val WHOLE = -1

        /** The default top of the level range: every control but the refresh rate is a percentage. */
        const val MAX_LEVEL = 100f

        /** Value units per dp at sensitivity ×1: the full 0-100 range is 400 dp of slide. */
        const val BASE_UNITS_PER_DP = 0.25f

        /** A stepper fires once per this many units of slide. */
        const val UNITS_PER_STEP = 10f

        /** Ruler notch spacing, in dp; one haptic tick per notch that passes the indicator. */
        const val NOTCH_DP = 11f

        /** Every this many notches is a long one. */
        const val MAJOR_EVERY = 5
    }
}

/**
 * Which way the finger has to go to raise a dial of [kind] centred at path length [centre]: clockwise (the default, as
 * a knob turns), or by the plain rule where right on the top or bottom and up on the left or right raise it, and
 * flipped again when the dial is reversed. Taken from the dial's own centre, so every touch on it agrees.
 */
fun dialSign(
    settings: Settings,
    perimeter: Perimeter,
    kind: DialKind,
    centre: Float,
): Int {
    var sign = 1
    if (settings.simpleDials) {
        // Clockwise is rightwards on top, downwards on the right, leftwards at the bottom, upwards on the left.
        // A whole-corner dial is centred exactly on the split between two edges, where float rounding in wrap() would
        // pick either; a pixel clockwise settles it on the edge the path leaves on.
        val edge = perimeter.edgeAt(perimeter.wrap(centre + 1f))
        sign = if (edge == 1 || edge == 2) -1 else 1
    }
    return if (settings.reversedDial(kind)) -sign else sign
}
