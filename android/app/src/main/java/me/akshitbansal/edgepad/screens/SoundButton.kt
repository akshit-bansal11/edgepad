package me.akshitbansal.edgepad.screens

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.ThemeColours
import me.akshitbansal.edgepad.stateDescriptionCompat

private const val ICON_DP = 24f

/** Where the waves grow from: the speaker's mouth, in the icon's own 24 grid. */
private const val MOUTH_X = 14f / 24f
private const val MOUTH_Y = 0.5f
private const val SMALL_WAVES = 0.6f

/**
 * The speaker over the picture, off until tapped: white over a soft dark shadow, with a cross or waves. It only shows
 * what [set] is told; [onTap] decides.
 */
internal class SoundButton(
    ui: Ui,
    onTap: () -> Unit,
) {
    private val ink = ColorStateList.valueOf(ThemeColours.DARK_INK)
    private val body = icon(ui, R.drawable.ic_sound_body)
    private val waves = icon(ui, R.drawable.ic_sound_waves)
    private val cross = icon(ui, R.drawable.ic_sound_cross)
    private var amount = 0f
    private var running: ValueAnimator? = null
    private var on = false

    val view: View =
        FrameLayout(ui.context).apply {
            contentDescription = ui.string(R.string.display_sound)
            background = iconShadow(ui)
            val size = ui.dp(ICON_DP)
            listOf(body, waves, cross).forEach { addView(it, FrameLayout.LayoutParams(size, size, Gravity.CENTER)) }
            waves.pivotX = size * MOUTH_X
            waves.pivotY = size * MOUTH_Y
            ui.tappable(this, Space.TOUCH / 2, onTap)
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
        waves.alpha = amount
        waves.scaleX = SMALL_WAVES + (1 - SMALL_WAVES) * amount
        waves.scaleY = waves.scaleX
        cross.alpha = 1 - amount
    }

    private fun icon(
        ui: Ui,
        art: Int,
    ) = ImageView(ui.context).apply {
        setImageResource(art)
        imageTintList = ink
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
}
