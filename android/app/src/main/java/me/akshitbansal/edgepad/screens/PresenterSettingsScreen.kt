package me.akshitbansal.edgepad.screens

import android.view.View
import me.akshitbansal.edgepad.LaserSizes
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space

/** What is set for the Presenter's laser: size and trail, the same two stored values its own sheet edits. */
object PresenterSettingsScreen {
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
                val sizes =
                    listOf(
                        ui.string(R.string.presenter_size_small),
                        ui.string(R.string.presenter_size_medium),
                        ui.string(R.string.presenter_size_large),
                    )
                add(
                    ui.segmentedField(
                        ui.string(R.string.presenter_size_label),
                        Tiles.LASER_SIZE,
                        ui.segmented(sizes, LaserSizes.ALL.indexOf(settings.laserSize)) { i ->
                            settings.laserSize = LaserSizes.ALL[i]
                        },
                    ),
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
