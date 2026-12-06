package me.akshitbansal.edgepad.screens

import android.view.View
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.link.PhoneStats

/**
 * Stats: one page under a nav bar whose chip names the device being looked at and opens a dropdown of the connected
 * laptops and this phone. The activity keeps the page ([laptop]) to refresh it as frames arrive and is told whether
 * the phone is the device through [onDevice], since the laptop sends nothing while the phone is the device.
 *
 * The phone's own numbers are read only while the phone is the device and the app is in front: [setActive] says
 * whether it is, and every callback and timer [PhoneStats] holds is closed otherwise.
 */
class SystemHub(
    private val ui: Ui,
    state: () -> LaptopState,
    private val laptopName: () -> String,
    private val devices: DeviceSource,
    private val onDevice: (Boolean) -> Unit,
    onSpeed: (Boolean) -> Unit,
    private val onBack: () -> Unit,
) {
    private val phoneName = ui.string(R.string.battery_this_phone)
    private val chip = DeviceChip(ui, laptopName(), false, ::openMenu)
    private var onPhone = false
    private var active = true

    private val phone = PhoneScreen(ui)
    val laptop = SystemScreen(ui, state, ui.hubBar(ui.string(R.string.sys_title), chip, onBack), phone, onSpeed)

    private val stats = PhoneStats(ui.context, phone::show)

    val view: View = laptop.view

    private fun openMenu(anchor: View) {
        val rows = DeviceChoices.of(devices.laptops(), devices.selectedId(), phoneName, onPhone)
        ui.showDeviceMenu(anchor, rows) { pick ->
            show(pick.phone)
            if (!pick.phone) devices.select(pick.id)
        }
    }

    private fun show(phoneOn: Boolean) {
        if (phoneOn == onPhone) return
        onPhone = phoneOn
        chip.set(if (phoneOn) phoneName else laptopName(), phoneOn)
        laptop.showPhone(phoneOn)
        sync()
        onDevice(phoneOn)
    }

    /** Whether the app is in front. Out of it the phone's numbers are not read. */
    fun setActive(on: Boolean) {
        active = on
        sync()
    }

    private fun sync() {
        if (active && onPhone) stats.observe() else stats.stop()
    }
}
