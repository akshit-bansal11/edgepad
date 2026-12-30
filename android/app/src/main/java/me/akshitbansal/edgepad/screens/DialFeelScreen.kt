package me.akshitbansal.edgepad.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.Toast
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.surface.DialKind
import me.akshitbansal.edgepad.surface.Perimeter
import me.akshitbansal.edgepad.video.Consents
import kotlin.math.roundToInt
import android.provider.Settings as SystemSettings

/**
 * How the corner dials respond and how big they are, with a live corner beside the sliders.
 *
 * Sensitivity comes in two layers. The shared slider is the one most people ever touch; under the preview,
 * each dial kind may take a speed of its own, because they do not want the same one — volume runs 0-100
 * over a thumb's width and wants a slow ruler, while the app switcher is a stepper that wants a fast one.
 * A per-dial slider at its lowest step reads Shared and removes the override rather than storing a second
 * default, so changing the shared slider later still moves every dial that never asked to differ.
 */
object DialFeelScreen {
    private const val PREVIEW_DP = 220f

    /** Step 0 of a per-dial slider: follow the shared value instead of holding one. */
    private const val SHARED_STEP = 0

    private val sensitivityRange = StepRange(Settings.MIN_SENSITIVITY, Settings.MAX_SENSITIVITY, 0.1f)
    private val lengthRange = StepRange(Settings.MIN_DIAL_LENGTH, Settings.MAX_DIAL_LENGTH, 10f)
    private val heightRange = StepRange(Settings.MIN_DIAL_HEIGHT, Settings.MAX_DIAL_HEIGHT, 0.1f)

    /** The page: the live corner beside (sideways) or under the settings [fill] adds, which it is told to redraw. */
    fun build(
        ui: Ui,
        settings: Settings,
        volume: Int?,
        onBack: () -> Unit,
        fill: Column.(resized: () -> Unit) -> Unit,
    ): View {
        val preview =
            DialPreview(ui.context, settings, volume?.toFloat() ?: DialPreview.SAMPLE_LEVEL).apply {
                tag = DialPreview.TAG
            }
        // The preview sits on a card of its own, clipped to the card's corners like every other surface here.
        val frame =
            FrameLayout(ui.context).apply {
                background = ui.rounded(ui.palette.card, Space.PANEL_RADIUS)
                clipToOutline = true
                addView(preview)
            }
        val bar = ui.bar("", onBack, backLabel = ui.string(R.string.settings_dials))
        return ui.page(bar, title = ui.string(R.string.dial_feel_title)) {
            columns(
                { fill { preview.show(settings.dialLength, settings.dialHeight) } },
                // Sideways the preview starts level with the first card.
                { add(frame, if (ui.landscape) 0f else Space.L, ui.dp(PREVIEW_DP)) },
            )
        }
    }

    fun sensitivity(
        ui: Ui,
        settings: Settings,
    ): View =
        ui.slider(
            ui.string(R.string.slide_sensitivity),
            sensitivityRange.steps,
            sensitivityRange.stepOf(settings.sensitivity),
            { step -> ui.string(R.string.multiplier_value, sensitivityRange.valueAt(step)) },
        ) { step -> settings.sensitivity = sensitivityRange.valueAt(step) }

    fun length(
        ui: Ui,
        settings: Settings,
        onResize: () -> Unit,
    ): View =
        ui.slider(
            ui.string(R.string.dial_length),
            lengthRange.steps,
            lengthRange.stepOf(settings.dialLength),
            { step -> ui.string(R.string.percent_value, lengthPercent(lengthRange.valueAt(step))) },
        ) { step ->
            settings.dialLength = lengthRange.valueAt(step)
            onResize()
        }

    fun height(
        ui: Ui,
        settings: Settings,
        onResize: () -> Unit,
    ): View =
        ui.slider(
            ui.string(R.string.dial_height),
            heightRange.steps,
            heightRange.stepOf(settings.dialHeight),
            { step -> ui.string(R.string.multiplier_value, heightRange.valueAt(step)) },
        ) { step ->
            settings.dialHeight = heightRange.valueAt(step)
            onResize()
        }

    /** The switch for a speed of each dial's own, over the speeds of the dials that are in a corner. */
    fun eachDial(
        ui: Ui,
        settings: Settings,
    ): View {
        val placed = placedDials(settings)
        // Off hides the list and nothing else: the speeds stored for each dial stay.
        val each = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        each.visibility = if (settings.eachDialSpeed) View.VISIBLE else View.GONE
        Column(ui, each).apply {
            placed.forEach { kind ->
                hairline()
                add(perDial(ui, settings, kind))
            }
        }
        val toggle =
            ui.toggle(ui.string(R.string.dial_feel_each), settings.eachDialSpeed, Tiles.EACH_DIAL) { on ->
                settings.eachDialSpeed = on
                each.visibility = if (on) View.VISIBLE else View.GONE
            }
        return LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            addView(toggle)
            addView(each)
        }
    }

    /**
     * The floating dials need a connected laptop, Stay connected (the service keeps the process) and the permission to
     * draw over other apps. Missing one, the switch stays off and says which; the permission is asked for from this
     * tap only.
     */
    internal fun floatingToggle(
        ui: Ui,
        settings: Settings,
        laptopConnected: () -> Boolean,
        onFloatingChanged: () -> Unit,
    ): View {
        lateinit var box: Switch
        box =
            ui.toggle(ui.string(R.string.controls_floating), settings.floatingDials, Tiles.FLOATING) { on ->
                val refusal =
                    when {
                        !on -> null
                        !laptopConnected() -> R.string.floating_needs_link
                        !settings.stayConnected -> R.string.floating_needs_stay
                        !SystemSettings.canDrawOverlays(ui.context) -> R.string.floating_permission
                        else -> null
                    }
                if (refusal == null) {
                    settings.floatingDials = on
                    onFloatingChanged()
                } else {
                    box.isChecked = false
                    if (refusal == R.string.floating_permission) askOverlay(ui)
                    Toast.makeText(ui.context, refusal, Toast.LENGTH_LONG).show()
                }
            }
        return box
    }

    private fun askOverlay(ui: Ui) {
        val context = ui.context
        val intent =
            Intent(SystemSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName))
        try {
            context.startActivity(intent)
            Consents.systemAsked(SystemSettings.ACTION_MANAGE_OVERLAY_PERMISSION)
        } catch (e: ActivityNotFoundException) {
            Log.w("DialFeelScreen", "no screen for the overlay permission", e)
        }
    }

    /** The dials in the corners now, in the order the list of dials has them, each once. */
    fun placedDials(settings: Settings): List<DialKind> {
        val split = settings.splitCorners
        val here =
            (0 until if (split) Perimeter.SLOTS else Perimeter.CORNERS)
                .mapNotNull { if (split) settings.slot(it) else settings.corner(it) }
                .toSet()
        return DialKind.entries.filter { it in here }
    }

    /** The length as a percent of the length a new install starts at, so the slider says more or less and not dp. */
    private fun lengthPercent(length: Float): Int = (length / Settings.DEFAULT_DIAL_LENGTH * 100f).roundToInt()

    /** One dial kind's own sensitivity, with Shared as the step below the range's bottom. */
    private fun perDial(
        ui: Ui,
        settings: Settings,
        kind: DialKind,
    ): View {
        val start =
            if (settings.hasOwnSensitivity(kind)) {
                sensitivityRange.stepOf(settings.sensitivityOf(kind)) + 1
            } else {
                SHARED_STEP
            }
        return ui.slider(
            ui.string(kind.nameRes),
            sensitivityRange.steps + 1,
            start,
            { step ->
                if (step == SHARED_STEP) {
                    ui.string(R.string.dial_feel_shared)
                } else {
                    ui.string(R.string.multiplier_value, sensitivityRange.valueAt(step - 1))
                }
            },
        ) { step ->
            settings.setSensitivityOf(kind, if (step == SHARED_STEP) null else sensitivityRange.valueAt(step - 1))
        }
    }
}
