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
    val ms =
        when (kind) {
            HapticFeedbackConstants.CLOCK_TICK -> TICK_MS
            HapticFeedbackConstants.LONG_PRESS, reject -> HOLD_MS
            else -> TAP_MS
        }
    // Which effects the motor supports is Android 11; before it the one-shot is always used.
    var own: VibrationEffect? = null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val effect =
            when (kind) {
                HapticFeedbackConstants.CLOCK_TICK -> VibrationEffect.EFFECT_TICK
                HapticFeedbackConstants.LONG_PRESS -> VibrationEffect.EFFECT_HEAVY_CLICK
                reject -> VibrationEffect.EFFECT_DOUBLE_CLICK
                else -> VibrationEffect.EFFECT_CLICK
            }
        if (vibrator.areAllEffectsSupported(effect) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES) {
            own = VibrationEffect.createPredefined(effect)
        }
    }
    vibrator.vibrate(own ?: VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
}

private const val TICK_MS = 25L
private const val TAP_MS = 30L
private const val HOLD_MS = 50L
