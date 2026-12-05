package me.akshitbansal.edgepad.screens

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import me.akshitbansal.edgepad.LaserSizes
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space

/** What is set for the Presenter's laser: size and trail, the same two stored values its own sheet edits. */
object PresenterSettingsScreen {
    /** The glow preview beside the size slider: a slice of the laptop's screen, 5 by 3. */
    private const val PREVIEW_WIDTH_DP = 70f
    private const val PREVIEW_HEIGHT_DP = 42f

    fun build(
        ui: Ui,
        settings: Settings,
        system: (() -> Unit)? = null,
        onBack: () -> Unit,
    ): View =
        ui.page(ui.bar("", onBack, backLabel = ui.string(R.string.presenter_title))) {
            largeTitle(ui.string(R.string.presenter_title))
            section(ui.string(R.string.presenter_laser_title))
            card {
                // Steps 1 to 5, with the glow beside the slider at the size it is on.
                val preview = LaserPreview(ui.context).apply { size = settings.laserSize }
                val slider =
                    ui.slider(
                        ui.string(R.string.presenter_size_label),
                        LaserSizes.STEPS.size - 1,
                        LaserSizes.step(settings.laserSize),
                        { step -> ui.string(R.string.annotate_width_value, step + 1) },
                        Tiles.LASER_SIZE,
                    ) { step ->
                        settings.laserSize = LaserSizes.at(step)
                        preview.size = settings.laserSize
                    }
                add(
                    LinearLayout(ui.context).apply {
                        gravity = Gravity.BOTTOM
                        addView(slider, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                        addView(
                            preview,
                            LinearLayout.LayoutParams(ui.dp(PREVIEW_WIDTH_DP), ui.dp(PREVIEW_HEIGHT_DP)).apply {
                                marginStart = ui.dp(Space.M)
                                bottomMargin = ui.dp(Space.XS)
                            },
                        )
                    },
                )
                hairline()
                add(
                    ui.toggle(ui.string(R.string.presenter_laser_trail), settings.laserTrail, Tiles.LASER) {
                        settings.laserTrail = it
                    },
                )
            }
            card(Space.XL) {
                add(
                    ui.toggle(
                        ui.string(R.string.presenter_volume_keys),
                        settings.presenterVolumeKeys,
                        Tiles.VOLUME_KEYS,
                    ) {
                        settings.presenterVolumeKeys = it
                    },
                )
            }
            system?.let { systemSettings(it) }
        }
}
