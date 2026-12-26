package me.akshitbansal.edgepad.screens

import android.view.View
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.link.LaptopState

/**
 * Developer: the AI page, under a nav bar whose chip names the laptop being looked at and opens a dropdown of the
 * connected laptops (the phone is not a developer device). The activity keeps the page ([ai]) to refresh it as frames
 * arrive.
 */
class DeveloperHub(
    private val ui: Ui,
    state: () -> LaptopState,
    laptopName: () -> String,
    private val devices: DeviceSource,
    onBack: () -> Unit,
) {
    val ai =
        AiScreen(
            ui,
            state,
            ui.hubBar(ui.string(R.string.dev_title), DeviceChip(ui, laptopName(), false, ::openMenu), onBack),
        )
    val view: View = ai.view

    private fun openMenu(anchor: View) {
        val rows = DeviceChoices.of(devices.laptops(), devices.selectedId(), null, false)
        ui.showDeviceMenu(anchor, rows) { pick -> devices.select(pick.id) }
    }
}
