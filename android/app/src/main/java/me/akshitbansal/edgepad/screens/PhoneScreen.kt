package me.akshitbansal.edgepad.screens

import android.os.Build
import android.view.View
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.BatteryHealth
import me.akshitbansal.edgepad.link.ByteRatio
import me.akshitbansal.edgepad.link.PhoneBatteryInfo
import me.akshitbansal.edgepad.link.PhoneSnapshot
import me.akshitbansal.edgepad.link.StatsFormat
import me.akshitbansal.edgepad.link.ThermalLevel

/**
 * This phone as a device of Stats: its model, battery, memory, storage and hardware, shown as the
 * [body] of the System page when "This phone" is picked. The numbers are the phone's own, read by
 * [me.akshitbansal.edgepad.link.PhoneStats] only while the phone is the device looked at; [show] draws what it last
 * read, with a dash for what it has not read yet. Nothing here leaves the phone.
 */
class PhoneScreen(
    private val ui: Ui,
) {
    private val none = ui.string(R.string.sys_none)
    private val fmt = StatsFormat(none)
    private val net = NetText(ui)
    private val holder = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }

    val body: View = holder

    /** What writes a new reading into the views already there, so a screen reader and the scroll keep their place. */
    private val updates = ArrayList<(PhoneSnapshot) -> Unit>()

    init {
        Column(ui, holder).render()
        show(PhoneSnapshot())
    }

    /** Writes [snapshot] over what was shown. */
    fun show(snapshot: PhoneSnapshot) {
        updates.forEach { it(snapshot) }
    }

    private fun Column.render() {
        columns(
            first = {
                deviceCard()
                batteryCard()
            },
            second = {
                usageCard()
                hardwareCard()
            },
        )
    }

    /** This phone's model and its Android version. */
    private fun Column.deviceCard() {
        val model = ui.text(Build.MODEL.ifEmpty { none }, Type.BODY, ui.palette.ink, face = Type.bold)
        card { add(ui.row(model, ui.secondary("Android ${Build.VERSION.RELEASE}", Type.VALUE))) }
    }

    /** What the phone is built on and how hot it is. No processor load: Android does not let an app read it. */
    private fun Column.hardwareCard() {
        card(Space.M) {
            val chip = Build.HARDWARE.ifEmpty { none }
            val abi = Build.SUPPORTED_ABIS.firstOrNull()
            kv(ui.string(R.string.stats_hardware), if (abi == null) chip else net.joined(chip, abi))
            hairline()
            val heat = kv(ui.string(R.string.phone_thermal), none)
            updates.add { heat.text = thermal(it.thermal) }
        }
    }

    /** The charge large, whether it is charging, a bar, and the temperature and health the battery reports. */
    private fun Column.batteryCard() {
        card(Space.M) {
            add(ui.text(ui.string(R.string.phone_battery), Type.BODY, ui.palette.ink, face = Type.bold), Space.M)
            val charge =
                add(ui.text(none, Type.LARGE_TITLE, ui.palette.ink, Type.TRACKING_TIGHT, Type.black), Space.S)
            val charging =
                add(ui.text(ui.string(R.string.phone_charging), Type.SMALL, ui.palette.accent, face = Type.bold))
            add(View(ui.context), height = ui.dp(Space.S))
            val bar = meter(ui.string(R.string.phone_battery), 0)
            add(View(ui.context), height = ui.dp(Space.S))
            val heat = kv(ui.string(R.string.phone_temperature), none)
            val state = kv(ui.string(R.string.phone_health), none)
            add(View(ui.context), height = ui.dp(Space.S))
            updates.add {
                val battery = it.battery
                val level = battery?.level ?: -1
                charge.text = if (level < 0) none else ui.string(R.string.battery_percent, level)
                charging.visibility = if (battery?.charging == true) View.VISIBLE else View.GONE
                bar(level.coerceAtLeast(0), batteryColor(battery))
                heat.text = temperature(battery?.tempTenthsC ?: -1)
                state.text = health(battery?.health ?: BatteryHealth.UNKNOWN)
            }
        }
    }

    private fun batteryColor(battery: PhoneBatteryInfo?): Int =
        if (battery != null && battery.level <= LOW && !battery.charging) ui.palette.danger else ui.palette.accent

    /** Memory and storage, each a title, what is used of the total and a bar. */
    private fun Column.usageCard() {
        // Sideways it heads the second column, level with the first column's first card.
        card(if (ui.landscape) 0f else Space.M) {
            add(View(ui.context), height = ui.dp(Space.S))
            usage(ui.string(R.string.sys_ram)) { it.memory }
            add(View(ui.context), height = ui.dp(Space.M))
            usage(ui.string(R.string.phone_storage)) { it.storage }
            add(View(ui.context), height = ui.dp(Space.M))
        }
    }

    private fun Column.usage(
        title: String,
        read: (PhoneSnapshot) -> ByteRatio?,
    ) {
        val used = ui.secondary(none, Type.VALUE)
        add(ui.row(ui.text(title, Type.BODY, ui.palette.ink, face = Type.bold), used))
        val bar = meter(title, 0)
        val free = secondary(none, Type.SMALL, topDp = Space.S)
        updates.add { snapshot ->
            val ratio = read(snapshot)?.takeIf { it.totalBytes > 0 && it.usedBytes >= 0 }
            used.text =
                if (ratio == null) {
                    none
                } else {
                    ui.string(R.string.phone_used_of, fmt.gib(mib(ratio.usedBytes)), fmt.gib(mib(ratio.totalBytes)))
                }
            val pct = if (ratio == null) 0 else (ratio.usedBytes * FULL / ratio.totalBytes).toInt()
            bar(pct, if (pct >= DANGER_FROM) ui.palette.danger else ui.palette.accent)
            free.text =
                if (ratio == null) {
                    none
                } else {
                    net.joined(
                        ui.string(R.string.battery_percent, pct),
                        ui.string(R.string.sys_free, fmt.gib(mib(ratio.totalBytes - ratio.usedBytes))),
                    )
                }
        }
    }

    private fun mib(bytes: Long): Int = (bytes / BYTES_PER_MIB).toInt()

    private fun temperature(tenths: Int): String =
        if (tenths < 0) none else ui.string(R.string.phone_celsius, net.decimal(tenths / TENTHS))

    private fun health(health: BatteryHealth): String =
        when (health) {
            BatteryHealth.GOOD -> ui.string(R.string.phone_health_good)
            BatteryHealth.OVERHEAT -> ui.string(R.string.phone_health_hot)
            BatteryHealth.DEAD -> ui.string(R.string.phone_health_worn)
            BatteryHealth.OVER_VOLTAGE -> ui.string(R.string.phone_health_voltage)
            BatteryHealth.FAILURE -> ui.string(R.string.phone_health_fault)
            BatteryHealth.COLD -> ui.string(R.string.phone_health_cold)
            BatteryHealth.UNKNOWN -> none
        }

    private fun thermal(level: ThermalLevel): String =
        when (level) {
            ThermalLevel.NONE -> ui.string(R.string.phone_thermal_none)
            ThermalLevel.LIGHT -> ui.string(R.string.phone_thermal_light)
            ThermalLevel.MODERATE -> ui.string(R.string.phone_thermal_moderate)
            ThermalLevel.SEVERE -> ui.string(R.string.phone_thermal_severe)
            ThermalLevel.UNKNOWN -> none
            else -> ui.string(R.string.phone_thermal_critical)
        }

    private companion object {
        const val FULL = 100
        const val LOW = 20
        const val DANGER_FROM = 90
        const val BYTES_PER_MIB = 1_048_576L
        const val TENTHS = 10.0
    }
}
