package me.akshitbansal.edgepad.video

import kotlin.math.ceil

/** The slowest and the fastest a screen is sent at. */
const val MIN_RATE = 24
const val MAX_RATE = 120

/** What a source uses until the sink has said otherwise. */
const val DEFAULT_RATE = 60

private val STEPS = listOf(MIN_RATE, 30, 45, DEFAULT_RATE, 90, MAX_RATE)

/** The highest rate that can be chosen on a screen that refreshes [hz] times a second. */
fun screenRate(hz: Float): Int = Math.round(hz).coerceIn(MIN_RATE, MAX_RATE)

/** The highest rate at most [wanted] that [can] does: [wanted] itself, or a step under it. */
fun supportedRate(
    wanted: Int,
    can: (Int) -> Boolean,
): Int = if (can(wanted)) wanted else STEPS.lastOrNull { it < wanted && can(it) } ?: MIN_RATE

/**
 * How many pictures a second to send, at what bit rate and how many should be unacknowledged at most, judged once a
 * second.
 * The same rules in every source. Not thread-safe: the share thread alone uses it.
 */
class FlexRate {
    var step = DEFAULT_RATE
        private set
    var bitsPerSecond = START_BITS
        private set
    var inFlight = MIN_IN_FLIGHT
        private set

    private var ceiling = DEFAULT_RATE
    private var fixed = false
    private var started = false

    private var due = 0
    private var missed = 0
    private var roundTrips = 0
    private var roundTripSum = 0L
    private var fastest = Int.MAX_VALUE
    private var works = 0
    private var workSum = 0L

    /** The fastest round trip of each of the last seconds that had one. */
    private val floors = ArrayDeque<Pair<Long, Int>>()
    private var lowSeconds = 0
    private var shrink = 0
    private var trip = 0
    private var calm = 0
    private var wait = UP_AFTER_S
    private var steppedUpAt: Long? = null

    /** The most that may be sent: [max] from both ends, whether it stays there, and whether the phone is [hot]. */
    fun limit(
        max: Int,
        fixed: Boolean,
        hot: Boolean,
    ) {
        ceiling = (if (hot) minOf(max, HOT_RATE) else max).coerceIn(MIN_RATE, MAX_RATE)
        this.fixed = fixed
        step =
            when {
                fixed -> ceiling
                !started -> minOf(DEFAULT_RATE, ceiling)
                else -> minOf(step, ceiling)
            }
        started = true
        bitsPerSecond = minOf(bitsPerSecond, most(step))
    }

    /** A picture was due: it had room, or found none under [inFlight]. */
    fun picture(left: Boolean) {
        due++
        if (!left) missed++
    }

    fun acknowledged(roundTripMs: Int) {
        roundTrips++
        roundTripSum += roundTripMs
        fastest = minOf(fastest, roundTripMs)
    }

    /** How long one picture took here. */
    fun worked(ms: Long) {
        works++
        workSum += ms
    }

    /** Once a second. A screen that drew nothing says nothing about the link, so it changes nothing. */
    fun tick(now: Long) {
        while (floors.isNotEmpty() && now - floors.first().first > FLOOR_MS) floors.removeFirst()
        val sparse = missed == 0 && due < SPARSE_PICTURES
        if (roundTrips > 0 && !sparse) floors.addLast(now to fastest)
        val floor = floors.minOfOrNull { it.second }
        if (due > 0 || roundTrips > 0) {
            judge(now, floor, sparse)
            if (!sparse) inFlight = room(floor)
        }
        due = 0
        missed = 0
        roundTrips = 0
        roundTripSum = 0
        fastest = Int.MAX_VALUE
        works = 0
        workSum = 0
    }

    private fun judge(
        now: Long,
        floor: Int?,
        sparse: Boolean,
    ) {
        if (roundTrips > 0) trip = (roundTripSum / roundTrips).toInt()
        val late = !sparse && floor != null && roundTrips > 0 && trip > floor + SLOW_MS
        val full = missed * MISSED_ONE_IN > due
        val busy = works > 0 && workSum * step * PERCENT > works * SECOND_MS * BUSY_PERCENT
        if (!late && !full && !busy) {
            if (!sparse) calmer(now)
            return
        }
        calm = 0
        if (late) shrink = minOf(shrink + 1, MAX_IN_FLIGHT - MIN_IN_FLIGHT)
        if (busy) stepDown(now)
        if (!late && !full) return
        // Counted on the bit rate this second ran at, before it is lowered for the next.
        lowSeconds = if (bitsPerSecond <= most(step) / LOW_PART) lowSeconds + 1 else 0
        bitsPerSecond = maxOf(MIN_BITS, bitsPerSecond / 4 * 3)
        if (lowSeconds >= BAD_S) stepDown(now)
    }

    /** The rate times the round trip, and one. A round trip far over the lowest is a queue, and a queue earns no room. */
    private fun room(floor: Int?): Int {
        if (floor == null) return MIN_IN_FLIGHT
        val used = if (shrink > 0 || trip == 0) floor else minOf(trip, floor + SLOW_MS)
        val fits = ceil(step * used / SECOND_MS.toDouble()).toInt() + 1
        return (minOf(fits, MAX_IN_FLIGHT) - shrink).coerceIn(MIN_IN_FLIGHT, MAX_IN_FLIGHT)
    }

    private fun stepDown(now: Long) {
        lowSeconds = 0
        if (fixed) return
        val below = STEPS.lastOrNull { it < step } ?: return
        // A step up that did not hold makes the next one wait longer, so that the rate does not swing.
        if (steppedUpAt?.let { now - it < PROVE_MS } == true) wait = minOf(wait * 2, MAX_WAIT_S)
        steppedUpAt = null
        step = below
        bitsPerSecond = minOf(bitsPerSecond, most(step))
    }

    private fun calmer(now: Long) {
        lowSeconds = 0
        shrink = 0
        if (steppedUpAt?.let { now - it >= PROVE_MS } == true) {
            steppedUpAt = null
            wait = UP_AFTER_S
        }
        calm++
        if (calm % UP_AFTER_S == 0) bitsPerSecond = minOf(most(step), bitsPerSecond / 4 * 5)
        if (!fixed && step < ceiling && calm >= wait) {
            step = STEPS.firstOrNull { it > step && it < ceiling } ?: ceiling
            steppedUpAt = now
            calm = 0
        }
    }

    companion object {
        private const val START_BITS = 10_000_000
        const val MIN_BITS = 2_000_000
        private const val HOT_RATE = 30
        private const val MIN_IN_FLIGHT = 3
        const val MAX_IN_FLIGHT = 12
        private const val MISSED_ONE_IN = 10
        private const val SLOW_MS = 40

        // Fewer sent and none missed: the gaps between them slow the round trips, which then say nothing of the link.
        private const val SPARSE_PICTURES = 10
        private const val BUSY_PERCENT = 85L
        private const val PERCENT = 100L
        private const val SECOND_MS = 1_000L
        private const val FLOOR_MS = 10_000L
        private const val PROVE_MS = 5_000L
        private const val UP_AFTER_S = 5
        private const val MAX_WAIT_S = 60
        private const val BAD_S = 2
        private const val LOW_PART = 4

        /** The highest bit rate at [rate] pictures a second. */
        fun most(rate: Int): Int =
            when {
                rate <= 30 -> 12_000_000
                rate <= DEFAULT_RATE -> 20_000_000
                else -> 30_000_000
            }
    }
}

/** What this end allows: at most [max] pictures a second, held there when [fixed], and less while [hot]. */
class RateLimit(
    val max: Int,
    val fixed: Boolean,
    val hot: Boolean = false,
)
