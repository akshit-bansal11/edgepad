package me.akshitbansal.edgepad.screens

import android.hardware.Sensor
import android.hardware.SensorManager
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.stateDescriptionCompat
import me.akshitbansal.edgepad.surface.Gesture
import me.akshitbansal.edgepad.surface.GestureAction
import kotlin.math.roundToInt

/**
 * Tabs for three and four fingers over a row for each assignable
 * gesture: its drawing, its name and what it does now. Tapping a row opens [GestureActionSheet] to choose another.
 * One and two fingers are not here: they are fixed in [me.akshitbansal.edgepad.surface.TrackpadRecognizer].
 */
object GestureScreen {
    private const val PERCENT = 100
    private const val GLYPH_DP = 40f

    private val sensitivityRange =
        StepRange(Settings.MIN_AIR_SENSITIVITY, Settings.MAX_AIR_SENSITIVITY, 0.1f)
    private val deadZoneRange = StepRange(Settings.MIN_AIR_DEAD_ZONE, Settings.MAX_AIR_DEAD_ZONE, 0.01f)

    fun build(
        ui: Ui,
        settings: Settings,
        navKeys: Boolean = false,
        onBack: () -> Unit,
    ): View {
        val groups = Gesture.entries.groupBy { it.fingers }
        val counts = groups.keys.toList()
        val actions = GestureAction.entries.filter { navKeys || !it.needsNavKeys }
        val rows = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        var tab = 0
        lateinit var sheet: GestureActionSheet

        fun render() {
            rows.removeAllViews()
            Column(ui, rows).apply {
                card {
                    groups.getValue(counts[tab]).forEachIndexed { i, gesture ->
                        if (i > 0) hairline()
                        val line = row(ui, settings, gesture)
                        ui.tappable(line) { sheet.show(line, gesture) }
                        add(line)
                    }
                }
            }
        }
        sheet = GestureActionSheet(ui, settings, actions, ::render)
        render()
        val tabs =
            ui.segmentedFull(
                counts.map { ui.context.resources.getQuantityString(R.plurals.gestures_fingers, it, it) },
                tab,
            ) {
                tab = it
                render()
            }
        return ui.page(
            ui.bar(ui.string(R.string.settings_gestures), onBack, backLabel = ui.string(R.string.gestures_title)),
            title = ui.string(R.string.settings_gestures),
        ) {
            add(tabs, Space.M)
            add(rows, Space.M)
        }
    }

    /**
     * The air mouse, in a card: its switch, how it is held and, while it is on, its sensitivity and dead zone. Turning
     * it on says how to use it; without a gyroscope the switch is dimmed and says that instead.
     */
    fun airMouse(
        ui: Ui,
        settings: Settings,
    ): View {
        val sensors = ui.context.getSystemService(SensorManager::class.java)
        val gyroscope = sensors?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val armed = settings.airMouse && gyroscope != null
        val air = ui.toggle(ui.string(R.string.controls_air_mouse), armed, Tiles.AIR_MOUSE) { }
        val box = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        val tuning = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        Column(ui, box).apply {
            add(air)
            // One line on how it is held, so the switch is not a guess (UX-21).
            secondary(ui.string(R.string.air_mouse_hint)).setPadding(0, 0, 0, ui.dp(Space.M))
            add(tuning)
        }
        Column(ui, tuning).apply {
            add(
                ui.slider(
                    ui.string(R.string.air_sensitivity),
                    sensitivityRange.steps,
                    sensitivityRange.stepOf(settings.airSensitivity),
                    { step -> ui.string(R.string.multiplier_value, sensitivityRange.valueAt(step)) },
                ) { step -> settings.airSensitivity = sensitivityRange.valueAt(step) },
            )
            hairline()
            add(
                ui.slider(
                    ui.string(R.string.air_dead_zone),
                    deadZoneRange.steps,
                    deadZoneRange.stepOf(settings.airDeadZone),
                    { step ->
                        ui.string(R.string.percent_value, (deadZoneRange.valueAt(step) * PERCENT).roundToInt())
                    },
                ) { step -> settings.airDeadZone = deadZoneRange.valueAt(step) },
            )
            secondary(ui.string(R.string.air_caption)).setPadding(0, 0, 0, ui.dp(Space.M))
        }
        val tune = { on: Boolean -> tuning.visibility = if (on) View.VISIBLE else View.GONE }
        tune(armed)
        if (gyroscope == null) {
            ui.enable(air, false)
            air.stateDescriptionCompat = ui.string(R.string.air_no_sensor)
        } else {
            air.setOnCheckedChangeListener { _, on ->
                settings.airMouse = on
                tune(on)
                if (on) Toast.makeText(ui.context, R.string.air_how, Toast.LENGTH_LONG).show()
            }
        }
        return box
    }

    /** A gesture's drawing, its name, and what it does now at the far side. */
    private fun row(
        ui: Ui,
        settings: Settings,
        gesture: Gesture,
    ): LinearLayout {
        val value = ui.secondary(ui.string(settings.gesture(gesture).nameRes), Type.VALUE, ui.palette.dim)
        return ui.field(ui.string(gesture.nameRes), value).apply {
            minimumHeight = ui.dp(Space.TOUCH)
            setPadding(0, ui.dp(Space.S), 0, ui.dp(Space.S))
            addView(
                GestureGlyph(ui.context, gesture.fingers, gesture.kind, ui.palette.ink, ui.palette.dim),
                0,
                LinearLayout.LayoutParams(ui.dp(GLYPH_DP), ui.dp(GLYPH_DP)).apply { marginEnd = ui.dp(Space.M) },
            )
        }
    }
}
