package me.akshitbansal.edgepad

import android.content.Context
import android.view.MotionEvent
import android.widget.LinearLayout

private const val DISMISS_DP = 64f

/** The remote panel's card: it takes its own touches, and a swipe down on any part that is not a control closes it. */
internal class RemoteSheet(
    context: Context,
) : LinearLayout(context) {
    var onSwipeDown: () -> Unit = {}
    private var from = 0f

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                from = event.rawY
            }

            MotionEvent.ACTION_UP -> {
                performClick()
                if (event.rawY - from > DISMISS_DP * resources.displayMetrics.density) onSwipeDown()
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
