package me.akshitbansal.edgepad.screens

import android.view.View
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.overlayOn
import me.akshitbansal.edgepad.setOverlayOn
import me.akshitbansal.edgepad.surface.Overlay

/**
 * The overlays drawn on the surface: a switch each, then the layout editor that moves and sizes the ones that are on.
 * The AI usage overlay is offered only in developer mode. Opened from the surface's settings.
 */
object OverlaysScreen {
    /** Where the rows lead. */
    class Routes(
        val layout: () -> Unit,
        val back: () -> Unit,
    )

    fun build(
        ui: Ui,
        settings: Settings,
        developer: Boolean,
        routes: Routes,
    ): View =
        // The nav bar draws no title: the large title under it is the screen's name, and says so to a screen reader.
        ui.page(ui.bar("", routes.back, backLabel = ui.string(R.string.settings_display))) {
            largeTitle(ui.string(R.string.widgets_title))
            card {
                Overlay.shown(developer).forEachIndexed { index, overlay ->
                    if (index > 0) hairline()
                    val label = ui.string(overlay.nameRes)
                    val on = settings.overlayOn(overlay)
                    add(
                        ui.toggle(label, on, Tiles.overlay(overlay)) { checked ->
                            settings.setOverlayOn(overlay, checked)
                        },
                    )
                }
            }
            card(Space.XL) {
                add(ui.link(ui.string(R.string.widgets_layout_title), null, routes.layout, tile = Tiles.LAYOUT))
            }
        }
}
