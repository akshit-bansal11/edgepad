package me.akshitbansal.edgepad.screens

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.stateDescriptionCompat
import me.akshitbansal.edgepad.useDelegate

private const val TURN = 90f

/**
 * A heading with a chevron at its end that opens and closes [body], which starts closed. It says expanded or
 * collapsed, and offers the matching action to a screen reader.
 */
internal fun foldHeader(
    ui: Ui,
    title: String,
    sp: Float,
    body: View,
): View {
    body.visibility = View.GONE
    val still = !Motion.enabled()
    val span = if (still) 0L else Motion.REVEAL
    val chevron =
        Glyph(ui.context, Glyph.Shape.CHEVRON_RIGHT, ui.palette.dim).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
    val header =
        LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = ui.dp(Space.TOUCH)
            isAccessibilityHeading = true
            addView(
                ui.text(title, sp, ui.palette.ink, face = Type.bold),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(chevron, LinearLayout.LayoutParams(ui.dp(Space.XL), ui.dp(Space.XL)))
        }
    var open = false

    fun toggle() {
        open = !open
        val turned = if (header.layoutDirection == View.LAYOUT_DIRECTION_RTL) -TURN else TURN
        chevron
            .animate()
            .rotation(if (open) turned else 0f)
            .setDuration(span)
            .start()
        header.stateDescriptionCompat =
            ui.string(if (open) R.string.annotate_menu_expanded else R.string.annotate_menu_collapsed)
        body.animate().cancel()
        if (open) {
            body.alpha = if (still) 1f else 0f
            body.visibility = View.VISIBLE
            body
                .animate()
                .alpha(1f)
                .setDuration(span)
                .start()
        } else if (still) {
            body.visibility = View.GONE
        } else {
            body
                .animate()
                .alpha(0f)
                .setDuration(span)
                .withEndAction { body.visibility = View.GONE }
                .start()
        }
    }
    ui.tappable(header, Space.CARD_RADIUS) { toggle() }
    header.useDelegate(
        object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View,
                info: AccessibilityNodeInfo,
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = Button::class.java.name
                info.addAction(
                    if (open) {
                        AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE
                    } else {
                        AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND
                    },
                )
            }

            override fun performAccessibilityAction(
                host: View,
                action: Int,
                args: Bundle?,
            ): Boolean {
                val expand = AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND.id
                val collapse = AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE.id
                if ((action == expand && !open) || (action == collapse && open)) {
                    toggle()
                    return true
                }
                return super.performAccessibilityAction(host, action, args)
            }
        },
    )
    // After the delegate above: on Android 10 the setter wraps it (see Platform.kt), and a setter first
    // would have its wrapper replaced here, losing the state words.
    header.stateDescriptionCompat = ui.string(R.string.annotate_menu_collapsed)
    return header
}
