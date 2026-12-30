package me.akshitbansal.edgepad.video

import android.content.Context
import android.media.AudioManager
import android.util.Log
import me.akshitbansal.edgepad.protocol.MediaWire
import kotlin.math.roundToInt
import android.provider.Settings as SystemSettings

private const val TAG = "Edgepad"
private const val PERCENT = 100f

/** Android's brightness runs to this; 0 is left out, which would black the screen. */
private const val BRIGHTEST = 255
private const val DIMMEST = 1

/** A value from the laptop, 0 to 100, as a step from [min] to [max] and back. */
internal fun stepFor(
    percent: Int,
    min: Int,
    max: Int,
): Int = min + (percent * (max - min) / PERCENT).roundToInt()

internal fun percentOf(
    step: Int,
    min: Int,
    max: Int,
): Int = if (max <= min) 0 else ((step - min) * PERCENT / (max - min)).roundToInt().coerceIn(0, PERCENT.toInt())

/**
 * The media volume and the screen's brightness, as the laptop's two sliders see them. Nothing is watched: the share
 * reads them on its own once-a-second beat. After [putBack] nothing is set again.
 */
internal class PhoneLevels(
    private val context: Context,
) {
    private var automatic: Int? = null
    private var over = false

    private val audio get() = context.getSystemService(AudioManager::class.java)

    /** Whether Android's "Modify system settings" is allowed, without which brightness cannot be set. */
    val mayDim: Boolean get() = SystemSettings.System.canWrite(context)

    /** 0 to 100, or [MediaWire.LEVEL_FIXED] when it cannot be changed now. */
    fun read(kind: Int): Int {
        if (kind == MediaWire.LEVEL_VOLUME) {
            val sound = audio?.takeUnless { it.isVolumeFixed } ?: return MediaWire.LEVEL_FIXED
            val stream = AudioManager.STREAM_MUSIC
            return percentOf(
                sound.getStreamVolume(stream),
                sound.getStreamMinVolume(stream),
                sound.getStreamMaxVolume(stream),
            )
        }
        if (!mayDim) return MediaWire.LEVEL_FIXED
        val now = SystemSettings.System.getInt(context.contentResolver, SystemSettings.System.SCREEN_BRIGHTNESS, -1)
        return if (now < 0) MediaWire.LEVEL_FIXED else percentOf(now, DIMMEST, BRIGHTEST)
    }

    @Synchronized
    fun set(
        kind: Int,
        percent: Int,
    ) {
        if (over) return
        try {
            if (kind == MediaWire.LEVEL_VOLUME) volume(percent) else brightness(percent)
        } catch (e: SecurityException) {
            // Do not disturb, or the access taken away a moment ago.
            Log.w(TAG, "Android refused the laptop's level", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Android refused the laptop's level", e)
        }
    }

    /** The screen is no longer shown: automatic brightness returns where it was on. */
    @Synchronized
    fun putBack() {
        over = true
        val mode = automatic ?: return
        automatic = null
        // ponytail: a process killed mid-share leaves brightness manual; storing the mode would mend that.
        if (mayDim) write(SystemSettings.System.SCREEN_BRIGHTNESS_MODE, mode)
    }

    private fun volume(percent: Int) {
        val sound = audio?.takeUnless { it.isVolumeFixed } ?: return
        val stream = AudioManager.STREAM_MUSIC
        val step = stepFor(percent, sound.getStreamMinVolume(stream), sound.getStreamMaxVolume(stream))
        sound.setStreamVolume(stream, step, 0)
    }

    private fun brightness(percent: Int) {
        if (!mayDim) return
        val mode = SystemSettings.System.SCREEN_BRIGHTNESS_MODE
        val now = SystemSettings.System.getInt(context.contentResolver, mode, -1)
        if (now == SystemSettings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) {
            automatic = now
            write(mode, SystemSettings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        }
        write(SystemSettings.System.SCREEN_BRIGHTNESS, stepFor(percent, DIMMEST, BRIGHTEST))
    }

    private fun write(
        name: String,
        value: Int,
    ) {
        SystemSettings.System.putInt(context.contentResolver, name, value)
    }
}
