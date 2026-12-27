package me.akshitbansal.edgepad.video

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent

/**
 * The laptop's wheel over Edgepad's own window, while Edgepad has the focus: handed to it as a mouse wheel, so that
 * nothing is touched. A touch would press what acts on the finger going down, and move the pointer from the pad.
 * False when [at] is not in such a window. [across] and [up] are notches, right and away counting up. Main thread only.
 */
internal fun wheelOwnWindow(
    at: Dot,
    across: Float,
    up: Float,
): Boolean {
    val window = ownWindow(at) ?: return false
    val inside = within(window, at)
    val pointer = MotionEvent.PointerProperties()
    pointer.toolType = MotionEvent.TOOL_TYPE_MOUSE
    val where = MotionEvent.PointerCoords()
    where.x = inside.x
    where.y = inside.y
    where.setAxisValue(MotionEvent.AXIS_HSCROLL, across)
    where.setAxisValue(MotionEvent.AXIS_VSCROLL, up)
    val now = SystemClock.uptimeMillis()
    val wheel =
        MotionEvent.obtain(
            now,
            now,
            MotionEvent.ACTION_SCROLL,
            1,
            arrayOf(pointer),
            arrayOf(where),
            0,
            0,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_MOUSE,
            0,
        )
    window.dispatchGenericMotionEvent(wheel)
    wheel.recycle()
    return true
}
