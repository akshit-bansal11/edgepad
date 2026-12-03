package me.akshitbansal.edgepad.screens

import android.view.View
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.Transport

/**
 * The app's settings, as a hierarchy. The top shows what is connected and how well; under it, one row for each place a
 * setting lives: Devices and Connection, then Screens, Appearance and Feedback & input, then Guide & help, Advanced and
 * About. Each row opens its own page ([SettingsPages]), so no page is one long scroll. A setting here and the same
 * setting on a feature's own screen or sheet edit the same stored value. Opened from the Devices list's gear and from
 * the surface's settings. Every change is saved as it is made. Sideways, the groups sit in two columns.
 */
object SettingsScreen {
    /** A connected laptop, as the status card lists it. [rttMs] is NaN until the app has measured one. */
    class Linked(
        val id: String,
        val name: String,
        val via: Transport,
        val rttMs: Double,
    )

    /** Where the rows lead. */
    class Routes(
        val devices: () -> Unit,
        val connection: () -> Unit,
        val screens: () -> Unit,
        val appearance: () -> Unit,
        val accessibility: () -> Unit,
        val guide: () -> Unit,
        val advanced: () -> Unit,
        val about: () -> Unit,
        val back: () -> Unit,
    )

    /**
     * [backLabel] names the screen the back link returns to: Devices, the surface or the surface's settings.
     * [linked] are the connected laptops; [known] is how many laptops the phone knows, connected or not.
     * [tags] is filled with each connected laptop's detail line, so a measured round trip can be written into it as it
     * arrives, with no polling of its own.
     */
    fun build(
        ui: Ui,
        backLabel: String,
        linked: List<Linked>,
        known: Int,
        tags: MutableMap<String, TextView>,
        routes: Routes,
    ): View =
        // The nav bar draws no title: the large title under it is the screen's name, and says so to a screen reader.
        ui.page(ui.bar("", routes.back, backLabel = backLabel)) {
            largeTitle(ui.string(R.string.settings_system))
            columns(
                {
                    statusCard(linked, tags, routes.devices)
                    card(Space.XL) {
                        val count = SettingsStatus.count(known)
                        val plural = ui.context.resources
                        val value = count?.let { plural.getQuantityString(R.plurals.settings_laptops_count, it, it) }
                        add(ui.link(ui.string(R.string.pairing_title), value, routes.devices, tile = Tiles.DEVICES))
                        hairline()
                        add(row(R.string.settings_connection, Tiles.CONNECTION, routes.connection))
                    }
                    card(Space.XL) {
                        add(row(R.string.settings_screens, Tiles.SCREENS, routes.screens))
                        hairline()
                        add(row(R.string.settings_appearance, Tiles.APPEARANCE, routes.appearance))
                        hairline()
                        add(row(R.string.accessibility_title, Tiles.FEEDBACK, routes.accessibility))
                    }
                },
                {
                    card(if (ui.landscape) 0f else Space.XL) {
                        add(row(R.string.settings_guide_help, Tiles.GUIDE, routes.guide))
                        hairline()
                        add(row(R.string.settings_advanced, Tiles.ADVANCED, routes.advanced))
                        hairline()
                        add(row(R.string.settings_about, Tiles.ABOUT, routes.about))
                    }
                },
            )
        }

    /**
     * How a laptop is reached, then the round trip the app measured when there is one: written when the page is built
     * and again each time the link reports a new round trip.
     */
    fun detail(
        ui: Ui,
        via: Transport,
        rttMs: Double,
    ): String {
        val name = ui.string(via.label)
        val rtt = SettingsStatus.measured(rttMs) { ui.string(R.string.device_rtt, it) } ?: return name
        return ui.string(R.string.settings_status_join, name, rtt)
    }

    /** A top-level row: its name, its own tile and a chevron, with no value because it states nothing. */
    private fun Column.row(
        label: Int,
        tile: Tile,
        open: () -> Unit,
    ): View = ui.link(ui.string(label), null, open, tile = tile)

    /**
     * What is connected, first on the page: a line for each laptop with how it is reached and the round trip the app
     * measured, or, with none, a Connect button to Devices. A value is shown only when the app has measured it.
     */
    private fun Column.statusCard(
        linked: List<Linked>,
        tags: MutableMap<String, TextView>,
        onDevices: () -> Unit,
    ) {
        card {
            if (linked.isEmpty()) {
                val connect = ui.chip(ui.string(R.string.settings_status_connect), false, true, onDevices)
                add(ui.laptop(ui.string(R.string.settings_status_none), null, false, connect))
                return@card
            }
            linked.forEachIndexed { i, laptop ->
                if (i > 0) hairline()
                val sub = ui.secondary(detail(ui, laptop.via, laptop.rttMs), Type.SMALL, ui.palette.dim)
                tags[laptop.id] = sub
                val line = ui.laptop(laptop.name, sub, true, null)
                ui.tappable(line, onDevices)
                add(line)
            }
        }
    }
}
