package me.akshitbansal.edgepad.screens

import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.format.DateUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.ThemeColours
import me.akshitbansal.edgepad.Type

private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
private const val DOT_DP = 20f
private const val SQUARE_DP = 4f

/** Photo and Record under the laptop's camera, and over them, while recording, a red dot and the time. */
internal class CameraBar(
    private val ui: Ui,
    backing: Int,
    photo: () -> Unit,
    record: () -> Unit,
) {
    private val dot = GradientDrawable().apply { setColor(ui.palette.levelRed) }

    private val time =
        ui.text("", Type.LABEL, ThemeColours.DARK_INK).apply {
            background = ui.rounded(backing, Space.CARD_RADIUS)
            val side = ui.dp(Space.S)
            setPadding(side, ui.dp(Space.XS), side, ui.dp(Space.XS))
            visibility = View.INVISIBLE
        }

    private val recordButton =
        FrameLayout(ui.context).apply {
            background = ui.rounded(backing, Space.CARD_RADIUS)
            val size = ui.dp(DOT_DP)
            val mark = ImageView(ui.context).apply { setImageDrawable(dot) }
            addView(mark, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
            ui.tappable(this, Space.CARD_RADIUS, record)
        }

    val view: View =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val buttons = LinearLayout(context)
            val shoot =
                ImageView(ui.context).apply {
                    setImageResource(R.drawable.ic_set_camera)
                    setColorFilter(ThemeColours.DARK_INK)
                    scaleType = ImageView.ScaleType.CENTER
                    background = ui.rounded(backing, Space.CARD_RADIUS)
                    contentDescription = ui.string(R.string.screens_photo)
                    tooltipText = contentDescription
                    ui.tappable(this, Space.CARD_RADIUS, photo)
                }
            val size = ui.dp(Space.TOUCH)
            buttons.addView(shoot, LinearLayout.LayoutParams(size, size))
            buttons.addView(
                recordButton,
                LinearLayout.LayoutParams(size, size).apply { marginStart = ui.dp(Space.M) },
            )
            addView(time, LinearLayout.LayoutParams(WRAP, WRAP).apply { bottomMargin = ui.dp(Space.S) })
            addView(buttons, LinearLayout.LayoutParams(WRAP, WRAP))
        }

    init {
        recording(null)
    }

    /** [seconds] recorded so far, or null while nothing is being recorded. */
    fun recording(seconds: Long?) {
        dot.shape = if (seconds == null) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
        dot.cornerRadius = if (seconds == null) 0f else ui.dp(SQUARE_DP).toFloat()
        val name = ui.string(if (seconds == null) R.string.screens_record else R.string.screens_record_stop)
        recordButton.contentDescription = name
        recordButton.tooltipText = name
        time.visibility = if (seconds == null) View.INVISIBLE else View.VISIBLE
        if (seconds == null) return
        time.text =
            SpannableString("● ${DateUtils.formatElapsedTime(seconds)}").apply {
                setSpan(ForegroundColorSpan(ui.palette.levelRed), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
    }
}
