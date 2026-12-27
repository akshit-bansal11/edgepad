package me.akshitbansal.edgepad.video

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.inspector.WindowInspector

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
    val windows = WindowInspector.getGlobalWindowViews().filter { it.isShown }
    if (windows.none(View::hasWindowFocus)) return false
    val place = IntArray(2)

    fun holds(window: View): Boolean {
        window.getLocationOnScreen(place)
        val x = at.x - place[0]
        val y = at.y - place[1]
        return x >= 0 && x < window.width && y >= 0 && y < window.height
    }
    // The newest window is the one on top. `holds` leaves where it starts in `place`.
    val window = windows.lastOrNull(::holds) ?: return false
    val pointer = MotionEvent.PointerProperties()
    pointer.toolType = MotionEvent.TOOL_TYPE_MOUSE
    val where = MotionEvent.PointerCoords()
    where.x = at.x - place[0]
    where.y = at.y - place[1]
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
