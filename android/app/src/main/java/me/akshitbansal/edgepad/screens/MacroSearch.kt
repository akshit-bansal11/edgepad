package me.akshitbansal.edgepad.screens

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Outline
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space

private const val PILL_DP = 40f
private const val GLYPH_DP = 24f

/**
 * The row over the paged macro grid: the folder [chips] and a magnifier button at the end. A tap grows a search
 * pill out of the button over the chips; its X clears the text, or closes the pill when there is none. The pill is
 * laid out at full width all along: growing only moves its clip and its leading icon, so no frame runs a layout.
 */
internal class MacroSearch(
    private val ui: Ui,
    chips: View,
    query: String,
    onText: (String) -> Unit,
    /** The pill closed: the search is over at once, not after the typing wait. */
    private val onClosed: () -> Unit,
) {
    private var open = query.isNotEmpty()
    private var shownAt = 0f
    private var animator: ValueAnimator? = null

    private val chipHolder = FrameLayout(ui.context).apply { addView(chips) }

    private val button =
        glyph(R.drawable.ic_search).apply {
            contentDescription = ui.string(R.string.macros_search_hint)
            tooltipText = contentDescription
            ui.tappable(this, Space.TOUCH / 2) { open() }
        }

    private val lead =
        glyph(R.drawable.ic_search).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }

    private val clear = glyph(R.drawable.ic_close)

    private val field =
        searchField(ui, ui.string(R.string.macros_search_hint)) { text ->
            labelClear(text)
            onText(text)
        }

    private val pill =
        LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(ui.palette.card)
            // Swallows the touches the chips under it would otherwise take while it grows.
            isClickable = true
            isFocusable = false
            outlineProvider =
                object : ViewOutlineProvider() {
                    override fun getOutline(
                        view: View,
                        outline: Outline,
                    ) {
                        val hidden = hidden(view)
                        val rtl = view.layoutDirection == View.LAYOUT_DIRECTION_RTL
                        val inset = (view.height - ui.dp(PILL_DP)) / 2
                        outline.setRoundRect(
                            if (rtl) 0 else hidden,
                            inset,
                            if (rtl) view.width - hidden else view.width,
                            view.height - inset,
                            ui.dp(PILL_DP) / 2f,
                        )
                    }
                }
            clipToOutline = true
            val touch = ui.dp(Space.TOUCH)
            addView(lead, LinearLayout.LayoutParams(touch, touch))
            addView(field, LinearLayout.LayoutParams(0, touch, 1f))
            addView(clear, LinearLayout.LayoutParams(touch, touch))
        }

    val view: View =
        FrameLayout(ui.context).apply {
            setPadding(0, 0, 0, ui.dp(Space.M))
            val touch = ui.dp(Space.TOUCH)
            val chipRoom = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, touch)
            chipRoom.marginEnd = touch + ui.dp(Space.S)
            addView(chipHolder, chipRoom)
            addView(button, FrameLayout.LayoutParams(touch, touch, Gravity.END))
            addView(pill, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, touch))
        }

    init {
        field.imeOptions =
            EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        field.minimumHeight = ui.dp(Space.TOUCH)
        field.setPadding(0, 0, 0, 0)
        ui.tappable(clear, Space.TOUCH / 2) { if (field.text.isEmpty()) close() else field.setText("") }
        labelClear(query)
        // A search kept from the last visit comes back open, without the keyboard.
        if (open) field.setText(query)
        draw(if (open) 1f else 0f)
        settle()
    }

    /** Closes the pill if it is open; false when it was not, so Back goes on to leave the screen. */
    fun close(): Boolean {
        if (!open) return false
        open = false
        hideKeyboard()
        field.setText("")
        field.clearFocus()
        onClosed()
        grow(0f)
        return true
    }

    /** The screen is going. */
    fun stop() {
        animator?.cancel()
        hideKeyboard()
    }

    private fun open() {
        open = true
        pill.visibility = View.VISIBLE
        button.visibility = View.INVISIBLE
        chipHolder.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        field.requestFocus()
        field.post { if (open) keyboard()?.showSoftInput(field, 0) }
        grow(1f)
    }

    private fun grow(to: Float) {
        animator?.cancel()
        if (!Motion.enabled()) {
            draw(to)
            settle()
            return
        }
        chipHolder.visibility = View.VISIBLE
        animator =
            ValueAnimator.ofFloat(shownAt, to).apply {
                duration = Motion.ms(Motion.REVEAL)
                addUpdateListener {
                    val at = it.animatedValue as Float
                    draw(at)
                    if (at == to) settle()
                }
                start()
            }
    }

    /** How much of the pill's width is still to grow. */
    private fun hidden(view: View): Int = ((view.width - ui.dp(Space.TOUCH)) * (1f - shownAt)).toInt()

    private fun draw(at: Float) {
        shownAt = at
        val rtl = pill.layoutDirection == View.LAYOUT_DIRECTION_RTL
        lead.translationX = (if (rtl) -hidden(pill) else hidden(pill)).toFloat()
        field.alpha = at
        clear.alpha = at
        chipHolder.alpha = 1f - at
        pill.invalidateOutline()
    }

    /** The end of a change, either way: what is not showing stops taking touches and screen-reader focus. */
    private fun settle() {
        pill.visibility = if (open) View.VISIBLE else View.INVISIBLE
        chipHolder.visibility = if (open) View.INVISIBLE else View.VISIBLE
        if (open) {
            button.visibility = View.INVISIBLE
            chipHolder.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            return
        }
        chipHolder.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        val returning = button.visibility == View.INVISIBLE
        button.visibility = View.VISIBLE
        if (!returning) return
        button.requestFocus()
        button.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
    }

    private fun labelClear(text: String) {
        clear.contentDescription = ui.string(if (text.isEmpty()) R.string.xfer_close else R.string.annotate_clear)
        clear.tooltipText = clear.contentDescription
    }

    private fun glyph(icon: Int): ImageView =
        ImageView(ui.context).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(ui.palette.dim)
            val pad = ui.dp((Space.TOUCH - GLYPH_DP) / 2)
            setPadding(pad, pad, pad, pad)
        }

    private fun keyboard(): InputMethodManager? = ui.context.getSystemService(InputMethodManager::class.java)

    private fun hideKeyboard() {
        keyboard()?.hideSoftInputFromWindow(field.windowToken, 0)
    }
}
