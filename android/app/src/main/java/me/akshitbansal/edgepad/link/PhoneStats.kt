package me.akshitbansal.edgepad.link

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.StatFs

/** Battery health, from EXTRA_HEALTH. */
enum class BatteryHealth { GOOD, OVERHEAT, DEAD, OVER_VOLTAGE, FAILURE, COLD, UNKNOWN }

/** Thermal status, from [PowerManager.getCurrentThermalStatus]. */
enum class ThermalLevel { NONE, LIGHT, MODERATE, SEVERE, CRITICAL, EMERGENCY, SHUTDOWN, UNKNOWN }

/** This phone's battery. [tempTenthsC] is -1 when unknown. */
data class PhoneBatteryInfo(
    val level: Int,
    val charging: Boolean,
    val tempTenthsC: Int,
    val health: BatteryHealth,
)

/** A used/total pair in bytes; both -1 when unknown. */
data class ByteRatio(
    val usedBytes: Long,
    val totalBytes: Long,
)

/** Everything [PhoneStats] knows right now; null fields are not read yet. */
data class PhoneSnapshot(
    val battery: PhoneBatteryInfo? = null,
    val memory: ByteRatio? = null,
    val storage: ByteRatio? = null,
    val thermal: ThermalLevel = ThermalLevel.UNKNOWN,
)

/** Pure mappings from system numbers to the tokens a screen names. */
object PhoneStatsFormat {
    fun thermalOf(status: Int): ThermalLevel =
        when (status) {
            PowerManager.THERMAL_STATUS_NONE -> ThermalLevel.NONE
            PowerManager.THERMAL_STATUS_LIGHT -> ThermalLevel.LIGHT
            PowerManager.THERMAL_STATUS_MODERATE -> ThermalLevel.MODERATE
            PowerManager.THERMAL_STATUS_SEVERE -> ThermalLevel.SEVERE
            PowerManager.THERMAL_STATUS_CRITICAL -> ThermalLevel.CRITICAL
            PowerManager.THERMAL_STATUS_EMERGENCY -> ThermalLevel.EMERGENCY
            PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalLevel.SHUTDOWN
            else -> ThermalLevel.UNKNOWN
        }

    // ponytail: these limits are our estimate, and the battery stands in for the phone's own status; tune them if a
    // real Android 9 phone shows otherwise.

    /**
     * The thermal level read from the battery, for Android 9, which has no thermal status: its temperature in tenths of
     * a degree C and whether it reports overheating.
     */
    fun thermalFromBattery(
        tempTenthsC: Int,
        overheat: Boolean,
    ): ThermalLevel =
        when {
            overheat || tempTenthsC >= SEVERE_FROM -> ThermalLevel.SEVERE
            tempTenthsC <= 0 -> ThermalLevel.UNKNOWN
            tempTenthsC >= MODERATE_FROM -> ThermalLevel.MODERATE
            tempTenthsC >= LIGHT_FROM -> ThermalLevel.LIGHT
            else -> ThermalLevel.NONE
        }

    /** [thermalFromBattery] of an [Intent.ACTION_BATTERY_CHANGED] intent. */
    fun thermalOf(battery: Intent): ThermalLevel =
        thermalFromBattery(
            battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1),
            battery.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) == BatteryManager.BATTERY_HEALTH_OVERHEAT,
        )

    private const val LIGHT_FROM = 400
    private const val MODERATE_FROM = 430
    private const val SEVERE_FROM = 470

    fun healthOf(health: Int): BatteryHealth =
        when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> BatteryHealth.GOOD
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> BatteryHealth.OVERHEAT
            BatteryManager.BATTERY_HEALTH_DEAD -> BatteryHealth.DEAD
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> BatteryHealth.OVER_VOLTAGE
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> BatteryHealth.FAILURE
            BatteryManager.BATTERY_HEALTH_COLD -> BatteryHealth.COLD
            else -> BatteryHealth.UNKNOWN
        }
}

/**
 * Starts every registration on [observe] and closes every one on [stop]; nothing is registered otherwise. Pure, so a
 * JVM test holds the lifecycle over fake registrations.
 */
class Observation(
    private val registrations: List<() -> AutoCloseable>,
) {
    private var open: List<AutoCloseable> = emptyList()

    val observing: Boolean get() = open.isNotEmpty()

    fun observe() {
        if (observing) return
        open = registrations.map { it() }
    }

    fun stop() {
        val closing = open
        open = emptyList()
        for (c in closing.asReversed()) c.close()
    }
}

/**
 * The phone's own numbers for the Phone view of Stats. [observe] starts the battery receiver and the thermal listener,
 * and a read of memory and storage every [POLL_MS]; [stop] ends all of them. Nothing runs between. Callbacks run on the
 * main thread.
 */
class PhoneStats(
    private val context: Context,
    private val onChange: (PhoneSnapshot) -> Unit,
) {
    var snapshot = PhoneSnapshot()
        private set

    private val handler = Handler(Looper.getMainLooper())
    private val observation = Observation(listOf(::watchBattery, ::watchThermal, ::watchPoll))

    fun observe() = observation.observe()

    fun stop() = observation.stop()

    private fun update(next: PhoneSnapshot) {
        snapshot = next
        onChange(next)
    }

    private fun watchBattery(): AutoCloseable {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    c: Context?,
                    intent: Intent?,
                ) {
                    if (intent != null) readBattery(intent)
                }
            }
        // The sticky intent comes back from the same call that registers, so there is no separate first read.
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::readBattery)
        return AutoCloseable { context.unregisterReceiver(receiver) }
    }

    private fun readBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val info =
            PhoneBatteryInfo(
                (level * PERCENT / scale).coerceIn(0, PERCENT),
                status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
                i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1),
                PhoneStatsFormat.healthOf(i.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)),
            )
        // Android 9 has no thermal status, so the battery stands in for it.
        val thermal =
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) PhoneStatsFormat.thermalOf(i) else snapshot.thermal
        update(snapshot.copy(battery = info, thermal = thermal))
    }

    private fun watchThermal(): AutoCloseable {
        // Android 9 has no thermal status: [readBattery] works it out there.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return AutoCloseable {}
        val pm = context.getSystemService(PowerManager::class.java)
        val listener =
            PowerManager.OnThermalStatusChangedListener {
                update(snapshot.copy(thermal = PhoneStatsFormat.thermalOf(it)))
            }
        pm.addThermalStatusListener(context.mainExecutor, listener)
        update(snapshot.copy(thermal = PhoneStatsFormat.thermalOf(pm.currentThermalStatus)))
        return AutoCloseable { pm.removeThermalStatusListener(listener) }
    }

    private fun watchPoll(): AutoCloseable {
        val tick =
            object : Runnable {
                override fun run() {
                    readMemoryAndStorage()
                    handler.postDelayed(this, POLL_MS)
                }
            }
        tick.run()
        return AutoCloseable { handler.removeCallbacks(tick) }
    }

    private fun readMemoryAndStorage() {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        val stat = StatFs(context.dataDir.path)
        update(
            snapshot.copy(
                memory = ByteRatio(info.totalMem - info.availMem, info.totalMem),
                storage = ByteRatio(stat.totalBytes - stat.availableBytes, stat.totalBytes),
            ),
        )
    }

    private companion object {
        const val POLL_MS = 5_000L
        const val PERCENT = 100
    }
}
