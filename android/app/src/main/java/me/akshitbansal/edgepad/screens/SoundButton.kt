package me.akshitbansal.edgepad.screens

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.InsetDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.ThemeColours
import me.akshitbansal.edgepad.stateDescriptionCompat

private const val ICON_DP = 20f
private const val RADIUS_DP = 9f

/** The clear edge around the drawn 40 by 32, out to the 48 by 48 that takes the tap. */
private const val SIDE_DP = 4f
private const val ABOVE_DP = 8f

/** Where the waves grow from: the speaker's mouth, in the icon's own 24 grid. */
private const val MOUTH_X = 11f / 24f
private const val MOUTH_Y = 0.5f
private const val SMALL_WAVES = 0.6f

/**
 * The speaker over the picture, off until tapped: on [off] with a cross, or on the accent with waves. It only shows
 * what [set] is told; [onTap] decides.
 */
internal class SoundButton(
    ui: Ui,
    private val off: Int,
    onTap: () -> Unit,
) {
    private val backing = ui.rounded(off, RADIUS_DP)
    private val body = icon(ui, R.drawable.ic_sound_body)
    private val waves = icon(ui, R.drawable.ic_sound_waves)
    private val cross = icon(ui, R.drawable.ic_sound_cross)
    private var amount = 0f
    private var running: ValueAnimator? = null
    private var on = false

    val view: View =
        FrameLayout(ui.context).apply {
            contentDescription = ui.string(R.string.display_sound)
            val side = ui.dp(SIDE_DP)
            val above = ui.dp(ABOVE_DP)
            background = InsetDrawable(backing, side, above, side, above)
            // After the background: a drawable with insets resets the view's padding to those insets.
            setPadding(0, 0, 0, 0)
            val size = ui.dp(ICON_DP)
            listOf(body, waves, cross).forEach { addView(it, FrameLayout.LayoutParams(size, size, Gravity.CENTER)) }
            waves.pivotX = size * MOUTH_X
            waves.pivotY = size * MOUTH_Y
            ui.tappable(this, RADIUS_DP, onTap)
            foreground = InsetDrawable(foreground, side, above, side, above)
            // After tappable, which sets the delegate Android 10 keeps this in.
            stateDescriptionCompat = ui.string(R.string.display_sound_off)
        }

    init {
        draw()
    }

    fun set(next: Boolean) {
        if (next == on) return
        on = next
        view.stateDescriptionCompat =
            view.context.getString(if (next) R.string.display_sound_on else R.string.display_sound_off)
        running?.cancel()
        val target = if (next) 1f else 0f
        if (!view.isShown || !Motion.enabled()) {
            amount = target
            draw()
            return
        }
        running =
            ValueAnimator.ofFloat(amount, target).apply {
                duration = Motion.ms(Motion.REVEAL)
                interpolator = controlEase
                addUpdateListener {
                    amount = it.animatedValue as Float
                    draw()
                }
                start()
            }
    }

    private fun draw() {
        backing.setColor(mix(off, ThemeColours.DARK_ACCENT))
        val ink = ColorStateList.valueOf(mix(Color.WHITE, ThemeColours.DARK_ON_ACCENT))
        listOf(body, waves, cross).forEach { it.imageTintList = ink }
        waves.alpha = amount
        waves.scaleX = SMALL_WAVES + (1 - SMALL_WAVES) * amount
        waves.scaleY = waves.scaleX
        cross.alpha = 1 - amount
    }

    private fun mix(
        from: Int,
        to: Int,
    ): Int {
        fun part(shift: Int): Int {
            val a = from ushr shift and 0xFF
            return (a + ((to ushr shift and 0xFF) - a) * amount).toInt() shl shift
        }
        return part(24) or part(16) or part(8) or part(0)
    }

    private fun icon(
        ui: Ui,
        art: Int,
    ) = ImageView(ui.context).apply {
        setImageResource(art)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
}
