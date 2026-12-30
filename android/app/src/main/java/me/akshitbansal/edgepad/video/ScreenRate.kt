package me.akshitbansal.edgepad.video

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.view.Display
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.thermalStatusOrNone

/** The highest rate this phone's screen can be chosen at. */
fun Context.screenMaxRate(): Int {
    val screen = getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
    val hz = screen?.supportedModes?.maxOfOrNull { it.refreshRate } ?: return DEFAULT_RATE
    return screenRate(hz)
}

/** The person's one choice, held inside this screen, and whether the phone is hot or saving its battery. */
fun Context.ownRate(settings: Settings): RateLimit {
    val screen = screenMaxRate()
    val power = getSystemService(PowerManager::class.java)
    val hot =
        power != null &&
            (power.thermalStatusOrNone >= PowerManager.THERMAL_STATUS_MODERATE || power.isPowerSaveMode)
    val max = if (settings.flexibleRate) screen else minOf(settings.frameRate, screen)
    return RateLimit(max, fixed = !settings.flexibleRate, hot = hot)
}
