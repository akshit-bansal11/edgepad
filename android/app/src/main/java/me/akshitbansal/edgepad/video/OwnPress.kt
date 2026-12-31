package me.akshitbansal.edgepad.video

/** A place in Edgepad's own window that takes a press without Android's gestures. */
interface OwnTarget {
    /** Whether its window still has the focus and is shown. */
    fun there(): Boolean

    /** Hands [press] at [at] to the window. False when it did not reach what the press started on. */
    fun send(
        press: Press,
        at: Dot,
    ): Boolean
}

/**
 * The laptop's press on a corner dial of Edgepad's own screen, given to the window itself: at the bottom edge Android
 * takes an injected drag for its Home gesture. [find] says where such a press can start, and null leaves it to the
 * gesture way. Every press that starts here ends, without a click unless the laptop lifts it. Main thread only.
 */
class OwnPress(
    private val find: (Dot) -> OwnTarget?,
) {
    private var target: OwnTarget? = null
    private var last = Dot(0f, 0f)

    val down: Boolean get() = target != null

    /** Whether this took the record; [open] is asked before anything is handed over. */
    fun take(
        press: Press,
        at: Dot,
        open: () -> Boolean,
    ): Boolean {
        if (press == Press.DOWN) return start(at, open)
        val to = target ?: return false
        if (press == Press.CANCEL || !open() || !to.there()) {
            end()
        } else {
            last = at
            // Gone before the lift, which may open something that releases.
            if (press == Press.UP) target = null
            // Not reached: a real finger has taken over.
            if (!to.send(press, at)) end()
        }
        return true
    }

    /** Cancels what is down: no click. */
    fun end() {
        val to = target ?: return
        target = null
        to.send(Press.CANCEL, last)
    }

    private fun start(
        at: Dot,
        open: () -> Boolean,
    ): Boolean {
        // A down with one still held: its up was lost.
        end()
        if (!open()) return false
        val to = find(at) ?: return false
        target = to
        last = at
        if (to.send(Press.DOWN, at)) return true
        end()
        return false
    }
}
