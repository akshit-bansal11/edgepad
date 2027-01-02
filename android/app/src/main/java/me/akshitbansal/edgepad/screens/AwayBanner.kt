package me.akshitbansal.edgepad.screens

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.barsAndCutout

/**
 * Header shown above every screen while the selected laptop is connected from away, using the same bar palette and
 * touch sizing as [PowerBanner]. One tap on Disconnect ends the remote session.
 */
class AwayBanner(
    ui: Ui,
    onDisconnect: () -> Unit,
) {
    private val label =
        ui.text(ui.string(R.string.remote_from_away), Type.SMALL, ui.palette.accent, face = Type.bold)

    private val row =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ui.rounded(ui.palette.popover, Space.CARD_RADIUS)
            elevation = ui.dp(ELEVATION_DP).toFloat()
            setPaddingRelative(ui.dp(Space.L), ui.dp(Space.XS), ui.dp(Space.XS), ui.dp(Space.XS))
            addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val disconnect = ui.button(ui.string(R.string.device_disconnect), Ui.Style.QUIET, onDisconnect)
            disconnect.minHeight = ui.dp(Space.TOUCH)
            disconnect.minimumWidth = ui.dp(Space.TOUCH)
            addView(
                disconnect,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
        }

    /** Gone unless [show] is called with true. */
    val view: View =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            val horizontal = ui.dp(Space.PAGE)
            val vertical = ui.dp(Space.XS)
            setPadding(horizontal, vertical, horizontal, vertical)
            addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
            )
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.barsAndCutout()
                val top = barsTop(v, insets) + vertical
                v.setPadding(bars.left + horizontal, top, bars.right + horizontal, vertical)
                insets
            }
        }

    fun show(visible: Boolean) {
        view.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private companion object {
        const val ELEVATION_DP = 2f
    }
}
