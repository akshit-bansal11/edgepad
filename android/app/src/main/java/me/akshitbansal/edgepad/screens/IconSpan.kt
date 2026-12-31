package me.akshitbansal.edgepad.screens

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ImageSpan

/** How far under the line's middle an icon sits, in dp, so it is centred on the lower-case letters beside it. */
private const val X_HEIGHT_DROP_DP = 1f

// [ImageSpan.ALIGN_CENTER] is Android 10; before it the same place is worked out here.
private fun centred(drawable: Drawable): ImageSpan =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ImageSpan(drawable, ImageSpan.ALIGN_CENTER)
    } else {
        CentredSpan(drawable)
    }

private class CentredSpan(
    drawable: Drawable,
) : ImageSpan(drawable) {
    override fun draw(
        canvas: Canvas,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        canvas.save()
        canvas.translate(x, (top + (bottom - top) / 2 - drawable.bounds.height() / 2).toFloat())
        drawable.draw(canvas)
        canvas.restore()
    }
}

/** [words] after [icon] drawn [sizeDp] square, [gapDp] apart, as one run of text, so a button centres both. */
internal fun Ui.withIcon(
    icon: Drawable,
    words: CharSequence,
    sizeDp: Float,
    gapDp: Float,
): CharSequence {
    val drop = dp(X_HEIGHT_DROP_DP)
    icon.setBounds(0, drop, dp(sizeDp), drop + dp(sizeDp))
    // The gap is an empty drawable of that width: a space character's width is the font's, not the design's.
    val gap = ColorDrawable(0).apply { setBounds(0, 0, dp(gapDp), 1) }
    return SpannableStringBuilder("  ")
        .append(words)
        .apply {
            setSpan(centred(icon), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(centred(gap), 1, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
}
