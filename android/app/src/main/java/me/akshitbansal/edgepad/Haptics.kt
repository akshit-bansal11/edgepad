package me.akshitbansal.edgepad

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/** The Haptic feedback switch on the Accessibility page, as stored; [Settings] sets it as it loads, and that page. */
object Haptics {
    @Volatile
    var on = true
}

/**
 * One buzz of [kind], a [HapticFeedbackConstants] value, with the Haptic feedback switch on. In place of
 * [View.performHapticFeedback], which Android drops before the motor whenever the phone's own touch vibration is off:
 * Edgepad's switch decides instead (a Galaxy M42 with touch vibration off never buzzed). A phone whose motor has the
 * effect plays it; a plain coin motor, which has none, runs for a fixed time, long enough to be felt: the platform's
 * own 7 ms stand-in is not.
 */
fun View.buzz(kind: Int) {
    if (!Haptics.on) return
    // The VibratorManager is Android 12; before it the Vibrator is the service itself.
    val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        } ?: return
    if (!vibrator.hasVibrator()) return
    val reject = hapticReject
    val (effect, ms) =
        when (kind) {
            HapticFeedbackConstants.CLOCK_TICK -> VibrationEffect.EFFECT_TICK to TICK_MS
            HapticFeedbackConstants.LONG_PRESS -> VibrationEffect.EFFECT_HEAVY_CLICK to HOLD_MS
            reject -> VibrationEffect.EFFECT_DOUBLE_CLICK to HOLD_MS
            else -> VibrationEffect.EFFECT_CLICK to TAP_MS
        }
    // Which effects the motor supports is Android 11; on 10 the one-shot below is always used.
    val own =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            vibrator.areAllEffectsSupported(effect) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
    vibrator.vibrate(
        if (own) {
            VibrationEffect.createPredefined(effect)
        } else {
            VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
        },
    )
}

private const val TICK_MS = 25L
private const val TAP_MS = 30L
private const val HOLD_MS = 50L
