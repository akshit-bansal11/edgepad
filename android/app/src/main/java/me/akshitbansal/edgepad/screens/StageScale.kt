package me.akshitbansal.edgepad.screens

import android.content.Context
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import me.akshitbansal.edgepad.R
import kotlin.math.min
import kotlin.math.roundToInt

// The screen the opening and the introduction were drawn for, and how far they may move from it.
private const val BASE_WIDTH_DP = 360f
private const val BASE_HEIGHT_DP = 400f

// The widest screen the top row stays as drawn on: every phone is narrower.
private const val SURFACE_WIDTH_DP = 480f
private const val MIN_SCALE = 0.8f
private const val MAX_SCALE = 1.6f

/** How much the opening and the introduction's head grow or shrink on a screen of [widthDp] by [heightDp]. */
fun stageScale(
    widthDp: Float,
    heightDp: Float,
): Float = min(widthDp / BASE_WIDTH_DP, heightDp / BASE_HEIGHT_DP).coerceIn(MIN_SCALE, MAX_SCALE)

/** How much the trackpad's battery strip and top buttons grow on a screen [smallestWidthDp] wide at its narrowest. */
fun surfaceScale(smallestWidthDp: Float): Float = (smallestWidthDp / SURFACE_WIDTH_DP).coerceIn(1f, MAX_SCALE)

/** [surfaceScale] of the screen this context is on; no phone is wide enough to move from 1. */
internal fun Context.topRowScale(): Float = surfaceScale(resources.configuration.smallestScreenWidthDp.toFloat())

/**
 * This context with its density multiplied by [scale], so dp, sp and every drawing follow. Everything else in the
 * configuration is left unset, and so stays the activity's.
 */
internal fun Context.scaledBy(scale: Float): Context {
    if (scale == 1f) return this
    val dpi = resources.configuration.densityDpi
    val scaled = ContextThemeWrapper(this, R.style.Theme_Edgepad)
    scaled.applyOverrideConfiguration(
        Configuration().apply {
            // A new Configuration says font scale 1, which would override the user's; 0 leaves it alone.
            fontScale = 0f
            densityDpi = (dpi * scale).roundToInt()
        },
    )
    return scaled
}

/**
 * This Ui scaled by [stageScale] to the screen. System bar insets are pixels: pad for them with the unscaled Ui.
 */
internal fun Ui.staged(): Ui {
    val config = context.resources.configuration
    val scale = stageScale(config.screenWidthDp.toFloat(), config.screenHeightDp.toFloat())
    return if (scale == 1f) this else Ui(context.scaledBy(scale))
}
