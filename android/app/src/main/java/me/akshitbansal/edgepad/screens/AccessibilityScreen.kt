package me.akshitbansal.edgepad.screens

import android.view.View
import me.akshitbansal.edgepad.Haptics
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Sounds

/**
 * The single-switch features, together, as the Feedback & input page: Sounds, Haptic feedback, Show gesture hints and
 * Remove animations, Lock laptop when the phone drops (only while a connected laptop names autolock), then Air mouse
 * (with its tuning, which shows while it is on). Each switch edits the value its old page did, under the same stored
 * key.
 */
object AccessibilityScreen {
    fun build(
        ui: Ui,
        settings: Settings,
        autoLockShown: Boolean,
        onAutoLock: (Boolean) -> Unit,
        onBack: () -> Unit,
    ): View =
        ui.page(ui.bar("", onBack, backLabel = ui.string(R.string.settings_system))) {
            largeTitle(ui.string(R.string.accessibility_title))
            card {
                add(
                    ui.toggle(ui.string(R.string.accessibility_sounds), settings.sounds, Tiles.SOUNDS) {
                        settings.sounds = it
                        Sounds.on = it
                        if (!it) Sounds.release()
                    },
                )
                hairline()
                add(
                    ui.toggle(ui.string(R.string.haptic_ticks), settings.haptics, Tiles.HAPTICS) {
                        settings.haptics = it
                        Haptics.on = it
                    },
                )
                hairline()
                add(
                    ui.toggle(ui.string(R.string.gesture_hints), settings.hints, Tiles.HINTS) {
                        settings.hints = it
                        if (it) settings.hintsSeen = 0
                    },
                )
                hairline()
                add(
                    ui.toggle(ui.string(R.string.remove_animations), settings.removeAnimations, Tiles.REDUCE_MOTION) {
                        settings.removeAnimations = it
                        Motion.removed = it
                    },
                )
                if (autoLockShown) {
                    hairline()
                    add(
                        ui.toggle(ui.string(R.string.auto_lock), settings.autoLock, Tiles.AUTO_LOCK) {
                            settings.autoLock = it
                            onAutoLock(it)
                        },
                    )
                }
            }
            with(GestureScreen) { airMouse(ui, settings) }
        }
}
