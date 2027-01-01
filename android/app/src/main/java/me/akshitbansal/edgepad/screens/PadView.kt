package me.akshitbansal.edgepad.screens

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import me.akshitbansal.edgepad.surface.TrackpadRecognizer

private const val MAX_POINTERS = 4

/** A plain touchpad: every finger goes to [trackpad]. */
internal fun padView(
    context: Context,
    trackpad: TrackpadRecognizer,
): View = Pad(context, trackpad)

/** The page's scrolling never takes a touch that began here. */
private class Pad(
    context: Context,
    private val trackpad: TrackpadRecognizer,
) : View(context) {
    /** For layout tools only (lint ViewConstructor); the app always passes its recogniser. */
    constructor(context: Context) : this(context, TrackpadRecognizer(context.resources.displayMetrics.density) {})

    private val xs = FloatArray(MAX_POINTERS)
    private val ys = FloatArray(MAX_POINTERS)

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action =
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> TrackpadRecognizer.Action.DOWN
                MotionEvent.ACTION_MOVE -> TrackpadRecognizer.Action.MOVE
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> TrackpadRecognizer.Action.UP
                MotionEvent.ACTION_CANCEL -> TrackpadRecognizer.Action.CANCEL
                else -> return super.onTouchEvent(event)
            }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        val lifted = if (action == TrackpadRecognizer.Action.UP) event.actionIndex else -1
        var n = 0
        for (i in 0 until event.pointerCount) {
            if (i == lifted || n == MAX_POINTERS) continue
            xs[n] = event.getX(i)
            ys[n] = event.getY(i)
            n++
        }
        trackpad.handle(action, xs, ys, event.eventTime, n)
        if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    // A screen leaving mid-drag never sends the lift, so the recogniser lets go of the button here.
    override fun onDetachedFromWindow() {
        trackpad.handle(TrackpadRecognizer.Action.CANCEL, xs, ys, SystemClock.uptimeMillis(), count = 0)
        super.onDetachedFromWindow()
    }
}
