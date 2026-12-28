package me.akshitbansal.edgepad.screens

import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ImageSpan

/** How far under the line's middle an icon sits, in dp, so it is centred on the lower-case letters beside it. */
private const val X_HEIGHT_DROP_DP = 1f

/** [words] after [icon] drawn [sizeDp] square, [gapDp] apart, as one run of text so a button centres the two together. */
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
            setSpan(ImageSpan(icon, ImageSpan.ALIGN_CENTER), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ImageSpan(gap, ImageSpan.ALIGN_CENTER), 1, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
}
