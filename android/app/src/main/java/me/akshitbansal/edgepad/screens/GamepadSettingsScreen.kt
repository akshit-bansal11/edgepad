package me.akshitbansal.edgepad.screens

import android.view.View
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.gamepad.layoutLabel

/**
 * What is set for the gamepad and nowhere else: the way into the layout editor. The layout is picked in one place,
 * the pad's own menu, where it can be switched in play; this page names the one now worn (UX-34).
 */
object GamepadSettingsScreen {
    fun build(
        ui: Ui,
        current: String,
        onEdit: () -> Unit,
        system: (() -> Unit)? = null,
        onBack: () -> Unit,
    ): View =
        ui.page(ui.bar("", onBack, backLabel = ui.string(R.string.controls_gamepad))) {
            largeTitle(ui.string(R.string.gamepad_settings_title))
            card {
                val layout = layoutLabel(ui.context, current)
                add(ui.link(ui.string(R.string.gamepad_edit), layout, onEdit, tile = Tiles.LAYOUT))
            }
            system?.let { systemSettings(it) }
        }
}
