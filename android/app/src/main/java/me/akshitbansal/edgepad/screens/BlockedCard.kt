package me.akshitbansal.edgepad.screens

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.protocol.DeviceOs

/** What the card says: the title, the line under it when there is one, and the steps. All take the laptop's name. */
internal data class BlockedWords(
    val title: Int,
    val why: Int?,
    val steps: List<Int>,
)

/** Only Windows blocks behind an administrator window; macOS and Linux wait for Edgepad to be allowed. */
internal fun blockedWords(os: DeviceOs?): BlockedWords =
    if (os == DeviceOs.WINDOWS) {
        BlockedWords(
            R.string.blocked_title_windows,
            R.string.blocked_body_windows,
            listOf(R.string.blocked_step_click, R.string.blocked_step_restart),
        )
    } else {
        BlockedWords(R.string.blocked_title, null, listOf(R.string.blocked_step_allow))
    }

/**
 * The card over the trackpad while the laptop refuses input (TEXT 18): a small picture, why, and what to do. It is
 * not a dialog: touches beside it still reach the pad, since moving the pointer is what clears the state.
 * [refresh] is called for every word from the laptop; the card is built only when it appears.
 */
class BlockedCard(
    private val host: FrameLayout,
    private val state: LaptopState,
) {
    private var card: View? = null

    /** The system the card on screen was worded for. */
    private var cardOs: DeviceOs? = null

    fun refresh() {
        if (!state.blockedCardDue || cardOs != state.os) {
            card?.let(host::removeView)
            card = null
        }
        if (state.blockedCardDue && card == null) show()
    }

    /** "Got it" or Back: gone until the laptop takes input again and then refuses it. False when no card is up. */
    fun dismiss(): Boolean {
        val shown = card ?: return false
        state.dismissBlockedCard()
        card = null
        shown
            .animate()
            .alpha(0f)
            .setDuration(Motion.ms(Motion.PRESS))
            .withEndAction { host.removeView(shown) }
            .start()
        return true
    }

    private fun show() {
        val ui = Ui(host.context)
        val p = ui.palette
        cardOs = state.os
        val windows = state.os == DeviceOs.WINDOWS
        val words = blockedWords(state.os)
        val name = state.laptopName?.takeIf { it.isNotEmpty() } ?: ui.string(R.string.capture_save_laptop)
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val title =
            ui.text("", Type.LABEL, p.ink, face = Type.bold).apply {
                gravity = Gravity.CENTER
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
        val column =
            LinearLayout(host.context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                val pad = ui.dp(Space.L)
                setPadding(pad, pad, pad, pad)
                addView(picture(ui, windows), LinearLayout.LayoutParams(wrap, wrap))
                addView(title, spaced(ui, match, Space.M))
            }
        words.why?.let {
            val why = ui.secondary(ui.string(it, name), color = p.ink).apply { gravity = Gravity.CENTER }
            column.addView(why, spaced(ui, match, Space.S))
        }
        words.steps.forEachIndexed { at, step ->
            val line = if (words.steps.size > 1) "${at + 1}  ${ui.string(step)}" else ui.string(step)
            column.addView(ui.secondary(line), spaced(ui, match, Space.S))
        }
        val gotIt = ui.button(ui.string(R.string.blocked_got_it), Ui.Style.FILLED) { dismiss() }
        column.addView(gotIt, spaced(ui, wrap, Space.M).apply { gravity = Gravity.END })

        val scroll =
            ScrollView(host.context).apply {
                background = ui.rounded(p.popover, Space.CARD_RADIUS)
                elevation = ui.dp(ELEVATION_DP).toFloat()
                clipToOutline = true
                // A touch on the card stops here; one beside it goes on to the pad.
                isClickable = true
                // The surface's own screen is laid out left to right; the card reads in the phone's direction.
                layoutDirection = View.LAYOUT_DIRECTION_LOCALE
                alpha = 0f
                addView(column)
            }
        val room = host.resources.displayMetrics.widthPixels - ui.dp(Space.L) * 2
        val at = FrameLayout.LayoutParams(minOf(room, ui.dp(MAX_WIDTH_DP)), wrap, Gravity.CENTER)
        at.setMargins(ui.dp(Space.L), ui.dp(Space.L), ui.dp(Space.L), ui.dp(Space.L))
        host.addView(scroll, at)
        card = scroll
        // Set once the view is in the window, so the live region says it, and says it once.
        title.post { title.text = ui.string(words.title, name) }
        scroll
            .animate()
            .alpha(1f)
            .setDuration(Motion.ms(Motion.REVEAL))
            .start()
    }

    /** Phone, a broken line, the laptop; a Windows laptop shows the shield that stands in the way. */
    private fun picture(
        ui: Ui,
        windows: Boolean,
    ): View {
        val context = host.context
        val p = ui.palette

        fun icon(
            res: Int,
            color: Int,
        ) = ImageView(context).apply { setImageDrawable(context.tinted(res, color)) }

        val laptop =
            FrameLayout(context).apply {
                val side = ui.dp(PICTURE_DP)
                addView(icon(R.drawable.ic_laptop, p.ink), FrameLayout.LayoutParams(side, side))
                if (windows) {
                    val shield = ui.dp(SHIELD_DP)
                    val at = FrameLayout.LayoutParams(shield, shield, Gravity.CENTER_HORIZONTAL)
                    // Over the laptop's screen, which sits above the icon's middle.
                    at.topMargin = ui.dp(SHIELD_TOP_DP)
                    addView(icon(R.drawable.ic_set_shield, p.accent), at)
                }
            }
        return LinearLayout(context).apply {
            // The phone stays on the left of the picture in every language.
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.CENTER_VERTICAL
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            val phone = ui.dp(PHONE_DP)
            addView(icon(R.drawable.ic_smartphone, p.ink), LinearLayout.LayoutParams(phone, phone))

            fun dash() =
                addView(
                    View(context).apply { setBackgroundColor(p.dim) },
                    LinearLayout.LayoutParams(ui.dp(Space.S), ui.dp(2f)).apply { marginStart = ui.dp(Space.XS) },
                )
            dash()
            dash()
            val cross = ui.dp(Space.L)
            addView(
                icon(R.drawable.ic_close, p.danger),
                LinearLayout.LayoutParams(cross, cross).apply { marginStart = ui.dp(Space.XS) },
            )
            dash()
            dash()
            addView(laptop, LinearLayout.LayoutParams(wrap(), wrap()).apply { marginStart = ui.dp(Space.S) })
        }
    }

    private fun wrap() = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun spaced(
        ui: Ui,
        width: Int,
        topDp: Float,
    ) = LinearLayout.LayoutParams(width, wrap()).apply { topMargin = ui.dp(topDp) }

    private companion object {
        const val MAX_WIDTH_DP = 360f
        const val ELEVATION_DP = 4f
        const val PICTURE_DP = 64f
        const val PHONE_DP = 44f
        const val SHIELD_DP = 24f
        const val SHIELD_TOP_DP = 14f
    }
}
