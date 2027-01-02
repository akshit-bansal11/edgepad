package me.akshitbansal.edgepad

import android.content.Context
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import me.akshitbansal.edgepad.surface.GestureAction
import me.akshitbansal.edgepad.surface.TrackpadRecognizer

private const val MAX_POINTERS = 10

/** The remote panel's trackpad: the control surface's own recogniser over a plain view. */
internal class RemotePad(
    context: Context,
) : View(context) {
    var recognizer: TrackpadRecognizer? = null
    private val xs = FloatArray(MAX_POINTERS)
    private val ys = FloatArray(MAX_POINTERS)

    init {
        isClickable = true
        isFocusable = true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // The panel scrolls on a short screen; a finger that starts on the pad stays the pad's.
                parent.requestDisallowInterceptTouchEvent(true)
                feed(TrackpadRecognizer.Action.DOWN, event, -1)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                feed(TrackpadRecognizer.Action.DOWN, event, -1)
            }

            MotionEvent.ACTION_MOVE -> {
                feed(TrackpadRecognizer.Action.MOVE, event, -1)
            }

            MotionEvent.ACTION_POINTER_UP -> {
                feed(TrackpadRecognizer.Action.UP, event, event.actionIndex)
            }

            MotionEvent.ACTION_UP -> {
                recognizer?.handle(TrackpadRecognizer.Action.UP, xs, ys, event.eventTime, 0)
                performClick()
            }

            MotionEvent.ACTION_CANCEL -> {
                cancel(event.eventTime)
            }
        }
        return true
    }

    /** Lets go of whatever the pad holds, without a click. */
    fun cancel(time: Long) {
        recognizer?.handle(TrackpadRecognizer.Action.CANCEL, xs, ys, time, 0)
    }

    // [lifted] is the pointer going up, left out of what remains; -1 for none.
    private fun feed(
        action: TrackpadRecognizer.Action,
        event: MotionEvent,
        lifted: Int,
    ) {
        var count = 0
        for (i in 0 until minOf(event.pointerCount, MAX_POINTERS)) {
            if (i == lifted) continue
            xs[count] = event.getX(i)
            ys[count] = event.getY(i)
            count++
        }
        recognizer?.handle(action, xs, ys, event.eventTime, count)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    // A screen reader's double tap is a click on the laptop.
    override fun performAccessibilityAction(
        action: Int,
        arguments: Bundle?,
    ): Boolean {
        if (action != AccessibilityNodeInfo.ACTION_CLICK) return super.performAccessibilityAction(action, arguments)
        recognizer?.oneShot(GestureAction.LEFT_CLICK)
        return true
    }
}
