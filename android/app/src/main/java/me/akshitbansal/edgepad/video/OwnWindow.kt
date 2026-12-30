package me.akshitbansal.edgepad.video

import android.os.Build
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.inspector.WindowInspector
import me.akshitbansal.edgepad.surface.ControlSurface
import me.akshitbansal.edgepad.surface.dialAt
import java.lang.ref.WeakReference

/**
 * The page's own window, kept for Android 9, which cannot list an app's windows: a wheel or a press over one of
 * Edgepad's dialogs is a finger's there, as over another app.
 */
internal var pageWindow: WeakReference<View>? = null

private fun appWindows(): List<View> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        WindowInspector.getGlobalWindowViews()
    } else {
        listOfNotNull(pageWindow?.get())
    }

/** Edgepad's topmost window under [at], while Edgepad has the focus. */
internal fun ownWindow(at: Dot): View? {
    val windows = appWindows().filter { it.isShown }
    if (windows.none(View::hasWindowFocus)) return null
    val place = IntArray(2)
    // The newest window is the one on top.
    return windows.lastOrNull { window ->
        window.getLocationOnScreen(place)
        val x = at.x - place[0]
        val y = at.y - place[1]
        x >= 0 && x < window.width && y >= 0 && y < window.height
    }
}

/** [at], a place on the display, in [view]'s own pixels. */
internal fun within(
    view: View,
    at: Dot,
): Dot {
    val place = IntArray(2)
    view.getLocationOnScreen(place)
    return Dot(at.x - place[0], at.y - place[1])
}

private fun surfaceIn(view: View): ControlSurface? {
    if (!view.isShown) return null
    if (view is ControlSurface) return view
    val group = view as? ViewGroup ?: return null
    for (i in group.childCount - 1 downTo 0) {
        surfaceIn(group.getChildAt(i))?.let { return it }
    }
    return null
}

/**
 * The dial of Edgepad's focused window under [at], to be pressed there, or null. [lost] is run when the window loses
 * the focus or goes, so that a press held still does not stay down.
 */
internal fun ownDial(
    at: Dot,
    lost: () -> Unit,
): OwnTarget? {
    val window = ownWindow(at)?.takeIf(View::hasWindowFocus) ?: return null
    val surface = surfaceIn(window)?.takeUnless { it.fingerDown } ?: return null
    val on = within(surface, at)
    return if (surface.dialAt(on.x, on.y) < 0) null else DialPress(window, surface, lost)
}

/** One press, as a finger's events through the window's own dispatch. */
private class DialPress(
    private val window: View,
    private val surface: ControlSurface,
    private val lost: () -> Unit,
) : OwnTarget {
    private var downTime = 0L
    private var reached = false

    private val focus = ViewTreeObserver.OnWindowFocusChangeListener { has -> if (!has) lost() }
    private val attached =
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit

            override fun onViewDetachedFromWindow(v: View) = lost()
        }

    override fun there(): Boolean = window.hasWindowFocus() && surface.isShown

    override fun send(
        press: Press,
        at: Dot,
    ): Boolean {
        val now = SystemClock.uptimeMillis()
        val action =
            when (press) {
                Press.DOWN -> {
                    downTime = now
                    window.viewTreeObserver.addOnWindowFocusChangeListener(focus)
                    window.addOnAttachStateChangeListener(attached)
                    MotionEvent.ACTION_DOWN
                }

                Press.MOVE -> {
                    MotionEvent.ACTION_MOVE
                }

                Press.UP -> {
                    MotionEvent.ACTION_UP
                }

                Press.CANCEL -> {
                    MotionEvent.ACTION_CANCEL
                }
            }
        if (press == Press.UP || press == Press.CANCEL) {
            window.viewTreeObserver.removeOnWindowFocusChangeListener(focus)
            window.removeOnAttachStateChangeListener(attached)
        }
        // A real finger has since started a touch of its own, which these events would become part of.
        // A press that never reached the surface is still cancelled, wherever it went.
        if (reached && surface.touchDownTime != downTime) return false
        dispatch(action, within(window, at), now)
        val ours = surface.touchDownTime == downTime
        if (press == Press.DOWN) reached = ours
        return ours
    }

    private fun dispatch(
        action: Int,
        at: Dot,
        now: Long,
    ) {
        val pointer = MotionEvent.PointerProperties()
        pointer.toolType = MotionEvent.TOOL_TYPE_FINGER
        val where = MotionEvent.PointerCoords()
        where.x = at.x
        where.y = at.y
        where.pressure = 1f
        where.size = 1f
        val event =
            MotionEvent.obtain(
                downTime,
                now,
                action,
                1,
                arrayOf(pointer),
                arrayOf(where),
                0,
                0,
                1f,
                1f,
                0,
                0,
                InputDevice.SOURCE_TOUCHSCREEN,
                0,
            )
        window.dispatchTouchEvent(event)
        event.recycle()
    }
}
