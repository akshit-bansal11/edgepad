package me.akshitbansal.edgepad.screens

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.barsAndCutout
import me.akshitbansal.edgepad.link.xfer.XferPhase
import me.akshitbansal.edgepad.link.xfer.XferSnapshot

/**
 * Holds [XferCardView] in a floating window at the bottom of [owner], above the navigation bar: it never takes focus
 * or the touches outside it, so the app stays usable while a long file moves. A batch that all arrived closes itself
 * after 4 s, or 8 s with "Open folder" on it; one with failures stays until closed. It sits at the end edge. Close on
 * a batch still moving hides the card alone: the transfer goes on, and the card comes back with the next batch or when
 * the app is opened again (the notification does that).
 */
class XferCard(
    private val ui: Ui,
    private val owner: View,
    onCancel: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    private val onDone: () -> Unit,
) {
    private val view = XferCardView(ui, onCancel, onPause, onResume, onRetry, ::close)
    private val autoDone = Runnable { onDone() }
    private var window: PopupWindow? = null
    private var lastPhase = XferPhase.IDLE
    private var hidden = false
    private var settled = false
    private var closedSettled = false
    private var closedFailed = 0
    private var lastFailed = 0

    /** Put aside for another screen's card, so it takes over again without fading in. */
    private var covered = false

    /** Shows [s], opening the window when it is not open; an idle snapshot closes it. */
    fun show(s: XferSnapshot) {
        if (s.phase == XferPhase.IDLE) {
            hide()
            return
        }
        // A new batch brings back a card closed on the one before.
        if (s.phase == XferPhase.RUNNING && lastPhase != XferPhase.RUNNING) hidden = false
        settled = s.settled
        if (hidden && !staysHidden(s, closedSettled, closedFailed)) hidden = false
        lastFailed = s.failed.size
        view.bind(s)
        if (s.phase != lastPhase) {
            lastPhase = s.phase
            owner.removeCallbacks(autoDone)
            if (s.phase == XferPhase.FINISHED) {
                // Longer when there is something to press; failures stay until the card is closed.
                if (s.failed.isEmpty()) owner.postDelayed(autoDone, if (buttonsOf(s).open) OPEN_MS else DONE_MS)
            }
        }
        if (hidden) return
        if (window?.isShowing != true) open()
    }

    /** Takes the window down while another screen shows the same transfer on its own card; [show] brings it back. */
    fun cover() {
        covered = window != null || covered
        window?.dismiss()
        window = null
    }

    fun hide() {
        owner.removeCallbacks(autoDone)
        lastPhase = XferPhase.IDLE
        hidden = false
        window?.dismiss()
        window = null
    }

    private fun close() {
        if (lastPhase != XferPhase.RUNNING) {
            onDone()
            return
        }
        hidden = true
        closedSettled = settled
        closedFailed = lastFailed
        window?.dismiss()
        window = null
    }

    private fun open() {
        if (!owner.isAttachedToWindow) return
        val bars =
            owner.rootWindowInsets?.barsAndCutout()
        val width =
            minOf(
                owner.width - (bars?.left ?: 0) - (bars?.right ?: 0) - 2 * ui.dp(Space.PAGE),
                ui.dp(MAX_WIDTH_DP),
            )
        (view.parent as? ViewGroup)?.removeView(view)
        val popup =
            PopupWindow(view, width, ViewGroup.LayoutParams.WRAP_CONTENT, false).apply {
                isOutsideTouchable = false
                setBackgroundDrawable(ui.rounded(ui.palette.card, Space.CARD_RADIUS))
                elevation = ui.dp(ELEVATION_DP).toFloat()
            }
        window = popup
        val side = maxOf(bars?.left ?: 0, bars?.right ?: 0) + ui.dp(Space.PAGE)
        val above = (bars?.bottom ?: 0) + ui.dp(Space.PAGE)
        popup.showAtLocation(owner, Gravity.BOTTOM or Gravity.END, side, above)
        if (Motion.enabled() && !covered) {
            view.alpha = 0f
            view
                .animate()
                .alpha(1f)
                .setDuration(Motion.ms(Motion.REVEAL))
                .start()
        } else {
            view.alpha = 1f
        }
        covered = false
    }

    companion object {
        const val MAX_WIDTH_DP = 352f
        const val ELEVATION_DP = 8f
        const val DONE_MS = 4_000L
        const val OPEN_MS = 8_000L
    }
}

/**
 * Whether a card the person closed while its batch ran stays closed at [s]. It comes back when it was closed on
 * "Saved" and another file starts, and for a failure that was not there at the close.
 */
internal fun staysHidden(
    s: XferSnapshot,
    closedSettled: Boolean,
    failedAtClose: Int,
): Boolean = !(closedSettled && !s.settled) && !(s.settled && s.failed.size > failedAtClose)
