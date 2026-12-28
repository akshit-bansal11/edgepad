package me.akshitbansal.edgepad.screens

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type

/**
 * A first pairing's one acknowledgement: a small pill with a tick that draws itself, over the top of whichever screen
 * the connection leads to, where only a title stands. It takes no touches and no focus, is spoken once as it appears,
 * and removes itself.
 */
internal object PairedPill {
    private const val TAG = "paired"
    private const val SHOWN_MS = 2500L
    private const val ICON_DP = 18f
    private const val ELEVATION_DP = 6f

    fun show(
        ui: Ui,
        root: FrameLayout,
        words: String,
    ) {
        root.findViewWithTag<View>(TAG)?.let(root::removeView)
        val context = ui.context
        val ink = ui.palette.ink
        val tick = MovingIcon(null, context.tinted(R.drawable.ic_check, ink), Move.DRAW, ink, ui.palette.accent)
        val pill =
            LinearLayout(context).apply {
                tag = TAG
                gravity = Gravity.CENTER_VERTICAL
                background = ui.rounded(ui.palette.popover, Space.CARD_RADIUS)
                elevation = ui.dp(ELEVATION_DP).toFloat()
                setPadding(ui.dp(Space.L), ui.dp(Space.S), ui.dp(Space.L), ui.dp(Space.S))
                accessibilityPaneTitle = words
                val icon = ImageView(context).apply { setImageDrawable(tick) }
                addView(
                    icon,
                    LinearLayout.LayoutParams(ui.dp(ICON_DP), ui.dp(ICON_DP)).apply { marginEnd = ui.dp(Space.S) },
                )
                addView(ui.text(words, Type.SMALL, ink, face = Type.bold))
            }
        val params =
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL,
            )
        params.topMargin = (root.rootWindowInsets?.let { barsTop(root, it) } ?: 0) + ui.dp(Space.S)
        root.addView(pill, params)
        if (Motion.enabled()) {
            pill.alpha = 0f
            pill.animate().alpha(1f).setDuration(Motion.ms(Motion.REVEAL))
        }
        tick.play()
        pill.postDelayed({ root.removeView(pill) }, SHOWN_MS)
    }
}
