package me.akshitbansal.edgepad.video

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

private const val TAP_MS = 10L
private const val MOVE_MS = 8L

/** How long a scroll holds still before it ends, so that more travel carries the same drag on. */
internal const val REST_MS = 120L

/**
 * The longest a scroll up or down that has not gone far stays down; past Android's long press it would pick up what is
 * under it.
 */
internal const val SCROLL_HOLD_MS = 300L

/** How long past a piece's own time its callback may take before the finger is given up on. */
internal const val CALLBACK_GRACE_MS = 500L

private const val HALF_PIXEL = 0.5f

/** The most presses that wait for the screen, and how many screens of scrolling. */
internal const val MAX_WAITING = 32
private const val MAX_SCROLL_SCREENS = 3f

/** The display a scroll stays on: [margin] keeps it clear of the edge gestures, [slop] is lost to Android's own. */
data class Area(
    val width: Int,
    val height: Int,
    val margin: Float,
    val slop: Float,
) {
    fun clamp(dot: Dot): Dot =
        Dot(
            dot.x.coerceIn(margin, maxOf(margin, width - margin)),
            dot.y.coerceIn(margin, maxOf(margin, height - margin)),
        )
}

// Android goes on with a stroke only from the very place the last piece ended, which it reads back from the path: that
// is exact for whole pixels alone, and a place a fraction off cancels the stroke.
private fun Dot.whole(): Dot = Dot(x.roundToInt().toFloat(), y.roundToInt().toFloat())

/** Puts one piece of a stroke on the screen. */
fun interface Hand {
    /**
     * From [from] to [to] in [ms]; [first] touches down, [last] lifts, anything else stays down. False when it cannot
     * be sent. [Finger.done] or [Finger.lost] follows a true.
     */
    fun stroke(
        from: Dot,
        to: Dot,
        ms: Long,
        first: Boolean,
        last: Boolean,
    ): Boolean
}

/**
 * The one finger the laptop moves: its pointer, and scrolling as short drags. Android takes one piece of a stroke at a
 * time, so what arrives meanwhile waits, moves and scrolls joined into the newest. Main thread only.
 *
 * [open] is asked right before every piece: closed lifts nothing into a click, and forgets what waits. [cancel] ends
 * the running stroke without one, as a finger moved or lifted in place would not; after a true, [done] or [lost]
 * follows it too, and nothing is sent until then. Every scroll ends that way, never with a lift, so it never clicks;
 * one up or down is down for [holdMs] at most, on the clock [now], unless it has by then gone twice [Area.margin]:
 * Android drops a long press once the finger leaves what it went down on, and anything smaller than that is left behind.
 * Such a drag goes on until the wheel rests, the area ends, the way turns or a person touches.
 *
 * A piece that goes on with a stroke always moves, or lifts: Android makes nothing of a still one, answers it as
 * cancelled and keeps the touch down. A rest is therefore waited out on [later], with the finger down and nothing sent.
 *
 * A piece that is not [clear] from its start to its end is not sent, and ends the stroke the same way; a scroll up or
 * down is not asked, unless [shut], which refuses every piece. A callback [later] does not see in time is given up on. [note] is told why, for the log.
 */
class Finger(
    private val cancel: () -> Boolean = { false },
    private val open: () -> Boolean = { true },
    private val holdMs: Long = SCROLL_HOLD_MS,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val clear: (from: Dot, to: Dot) -> Boolean = { _, _ -> true },
    private val shut: () -> Boolean = { false },
    private val later: (ms: Long, run: () -> Unit) -> Unit = { _, _ -> },
    private val note: (String) -> Unit = {},
    private val hand: Hand,
) {
    private val waiting = ArrayDeque<Pair<Press, Dot>>()
    private var at = Dot(0f, 0f)
    private var down = false
    private var flying = false
    private var cancelling = false

    private var scrolling = false
    private var sideways = false
    private var turned = false
    private var moved = false
    private var downAt = 0L
    private var downY = 0f

    /** This drag went far enough, soon enough, that nothing under it can still be long-pressed. */
    private var roamed = false
    private var sent = 0

    /** A rest is being waited out; it has run out; nothing has gone since it began. */
    private var resting = false
    private var rested = false
    private var stale = false
    private var leftX = 0f
    private var leftY = 0f
    private var from = Dot(0f, 0f)
    private var area = Area(0, 0, 0f, 0f)

    /** Whether a touch on this phone's screen now may be this one. */
    val touching: Boolean get() = down || flying

    fun pointer(
        press: Press,
        dot: Dot,
    ) {
        // A move or an up with no press held is nothing to the screen, and leaves a scroll alone.
        val held = waiting.lastOrNull { it.first != Press.MOVE }?.let { it.first == Press.DOWN } ?: (down && !scrolling)
        if ((press == Press.MOVE || press == Press.UP) && !held) return
        leftX = 0f
        leftY = 0f
        if (press == Press.CANCEL) {
            release()
            return
        }
        if (press == Press.MOVE && waiting.lastOrNull()?.first == Press.MOVE) waiting.removeLast()
        if (waiting.size >= MAX_WAITING) {
            // Moves go first and a lift never does; a press that does not fit takes its lift with it.
            val move = waiting.indexOfFirst { it.first == Press.MOVE }
            if (move >= 0) {
                waiting.removeAt(move)
            } else if (press != Press.UP) {
                return
            }
        }
        waiting.addLast(press to dot.whole())
        pump()
    }

    /** [dx] and [dy] are how far the finger should travel, in pixels. A held button scrolls nothing. */
    fun scroll(
        dot: Dot,
        dx: Float,
        dy: Float,
        on: Area,
    ) {
        if (waiting.isNotEmpty() || (down && !scrolling)) return
        if (dx != 0f || dy != 0f) {
            // The other way ends the drag first, and what was left of the old way goes.
            val was = if (scrolling && !turned) sideways else abs(leftX) > abs(leftY)
            if ((abs(dx) > abs(dy)) != was) {
                leftX = 0f
                leftY = 0f
                turned = scrolling
            }
        }
        val widest = on.width * MAX_SCROLL_SCREENS
        val highest = on.height * MAX_SCROLL_SCREENS
        leftX = (leftX + dx).coerceIn(-widest, widest)
        leftY = (leftY + dy).coerceIn(-highest, highest)
        from = dot
        area = on
        pump()
    }

    /** Ends what is running, without a click, and forgets what waits. */
    fun release() {
        val held = down
        val ending = cancelling
        lost()
        if (held) sendCancel() else cancelling = ending
    }

    /** The piece sent is on the screen. */
    fun done() {
        flying = false
        cancelling = false
        pump()
    }

    /** Android cancelled it, or would not take it: the finger is up, and nothing carries on. */
    fun lost() {
        waiting.clear()
        leftX = 0f
        leftY = 0f
        down = false
        flying = false
        cancelling = false
        scrolling = false
        resting = false
        stale = false
        // What a rest or a piece still has on the clock is of nothing now.
        sent++
    }

    private fun pump() {
        while (!flying && !cancelling) {
            val busy = down || waiting.isNotEmpty() || leftX != 0f || leftY != 0f
            if (busy && !open()) {
                release()
                return
            }
            if (!step()) return
        }
    }

    private fun step(): Boolean {
        if (scrolling) return drag()
        val next = waiting.removeFirstOrNull()
        if (next == null) return !down && (leftX != 0f || leftY != 0f) && startDrag()
        val (press, dot) = next
        when {
            // A down with the finger already down: the up was lost, so it lifts first.
            press == Press.DOWN && down -> {
                waiting.addFirst(next)
                send(at, TAP_MS, last = true)
            }

            press == Press.DOWN -> {
                at = dot
                send(dot, TAP_MS, first = true)
            }

            press == Press.MOVE && down && dot != at -> {
                send(dot, MOVE_MS)
            }

            press == Press.UP && down -> {
                send(dot, TAP_MS, last = true)
            }
        }
        return true
    }

    // Starts where the pointer is, or as far back from the edge as the travel needs.
    private fun startDrag(): Boolean {
        if (area.width <= 0 || area.height <= 0) {
            lost()
            return false
        }

        fun start(
            at: Float,
            left: Float,
            size: Int,
        ): Float {
            val need = minOf(abs(left) + area.slop, size / 2f)
            return when {
                left > 0 -> minOf(at, size - area.margin - need)
                left < 0 -> maxOf(at, area.margin + need)
                else -> at
            }
        }
        at = area.clamp(Dot(start(from.x, leftX, area.width), start(from.y, leftY, area.height))).whole()
        // The first stretch Android takes to tell a drag from a press is added, along the longer way.
        sideways = abs(leftX) > abs(leftY)
        if (sideways) leftX += sign(leftX) * area.slop else leftY += sign(leftY) * area.slop
        scrolling = true
        turned = false
        moved = false
        downAt = now()
        downY = at.y
        roamed = false
        rested = false
        // Down and on past the slop in one piece: nothing rests where it started.
        val slop = Dot(if (sideways) sign(leftX) * area.slop else 0f, if (sideways) 0f else sign(leftY) * area.slop)
        val to = area.clamp(Dot(at.x + slop.x, at.y + slop.y)).whole()
        leftX -= to.x - at.x
        leftY -= to.y - at.y
        send(to, TAP_MS, first = true)
        return true
    }

    private fun drag(): Boolean {
        // Less than half a pixel moves nothing, and would ask for another drag after this one.
        if (abs(leftX) < HALF_PIXEL) leftX = 0f
        if (abs(leftY) < HALF_PIXEL) leftY = 0f
        val to = area.clamp(Dot(at.x + leftX, at.y + leftY)).whole()
        // Time for one more piece, and the step that may follow it, is all that is left.
        // A drag moves once first, or a slow screen would never scroll.
        val late = !sideways && !roamed && now() - downAt >= holdMs - 2 * MOVE_MS && (moved || to == at)
        // The area ends here with travel still to go: a new drag takes it on at once.
        val out = to == at && (abs(leftX) >= 1f || abs(leftY) >= 1f)
        when {
            // The pointer has something to say, the scroll turned, or the finger has rested, run out of room or been
            // down long enough.
            waiting.isNotEmpty() || turned || late || out || rested -> {
                // After a rest a person may have taken the touch without a word, and a cancel would then end theirs.
                // A step of one pixel finds out first: Android refuses it, and nothing more is sent.
                val step = nudge()
                if (stale && step != at) send(step, MOVE_MS) else end()
            }

            to != at -> {
                leftX -= to.x - at.x
                leftY -= to.y - at.y
                moved = true
                send(to, MOVE_MS)
            }

            // At rest.
            else -> {
                rest()
                return false
            }
        }
        return true
    }

    // One pixel along the drag, or back where the area ends.
    private fun nudge(): Dot {
        val x = if (sideways) 1f else 0f
        val on = area.clamp(Dot(at.x + x, at.y + 1 - x)).whole()
        return if (on != at) on else area.clamp(Dot(at.x - x, at.y - 1 + x)).whole()
    }

    private fun rest() {
        if (resting) return
        resting = true
        stale = true
        val held = if (sideways || roamed) REST_MS else minOf(REST_MS, holdMs - 2 * MOVE_MS - (now() - downAt))
        val mine = ++sent
        later(maxOf(0L, held)) {
            if (mine == sent) {
                rested = true
                pump()
            }
        }
    }

    // Cancelled, never lifted: no click, no long press, no fling. A pager settles on its nearest page.
    private fun end() {
        down = false
        scrolling = false
        resting = false
        sent++
        sendCancel()
    }

    private fun sendCancel() {
        cancelling = cancel()
        if (cancelling) watch(TAP_MS)
    }

    // Without this a callback that never comes would leave the finger flying, and every press after it waiting.
    private fun watch(ms: Long) {
        val mine = ++sent
        later(ms + CALLBACK_GRACE_MS) {
            if (mine == sent && (flying || cancelling)) {
                note("no callback")
                // A cancel that never landed is not sent again.
                if (cancelling) lost() else release()
            }
        }
    }

    private fun send(
        to: Dot,
        ms: Long,
        first: Boolean = false,
        last: Boolean = false,
    ) {
        // Up or down never lifts and leaves a setting before it could be picked up, so it may pass over one.
        if (shut() || (!(scrolling && !sideways) && !clear(at, to))) {
            note("guarded setting")
            release()
            return
        }
        if (!hand.stroke(at, to, ms, first, last)) {
            note("stroke not taken")
            // Nothing reached Android, so what was down still is, and only this app put it there.
            if (first) lost() else release()
            return
        }
        resting = false
        stale = false
        flying = true
        if (scrolling && now() - downAt < holdMs && abs(to.y - downY) >= 2 * area.margin) roamed = true
        at = to
        down = !last
        if (last) scrolling = false
        watch(ms)
    }
}
