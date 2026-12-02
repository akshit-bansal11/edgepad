package me.akshitbansal.edgepad.screens

import android.view.View
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.surface.Perimeter
import me.akshitbansal.edgepad.surface.Profiles
import me.akshitbansal.edgepad.surface.Shapes
import me.akshitbansal.edgepad.surface.SurfaceWidget

/**
 * The surface's own settings, behind its gear and, as its Trackpad row, from the app's Settings page. The trackpad
 * comes first: pointer speed, shapes and what a hold does. The dials and the display, each a longer group, are pages of
 * their own under it. The last row leads on to the app's settings, unless this page was opened from there. The other
 * screens keep theirs behind their own gear and a row of Settings.
 */
object SurfaceSettingsScreen {
    /** Where the rows lead. */
    class Rows(
        val corners: () -> Unit,
        val gestures: () -> Unit,
        val shapes: () -> Unit,
        val dialFeel: () -> Unit,
        val mediaLayout: () -> Unit,
        val appearance: () -> Unit,
        val profiles: () -> Unit,
        val widgets: () -> Unit,
        val dials: () -> Unit,
        val display: () -> Unit,
    )

    /**
     * Where this page's own rows lead: the shared [rows], the app's settings ([system], null when this page was opened
     * from there) and back. [dialsHidden] and [onHideDials] are the surface's switch, which the activity keeps across
     * rebuilds; [laptopConnected] and [onFloatingChanged] are what the floating dials need and what follows a change.
     */
    class Routes(
        val rows: Rows,
        val system: (() -> Unit)?,
        val back: () -> Unit,
        val dialsHidden: Boolean,
        val onHideDials: (Boolean) -> Unit,
        val mediaHidden: Boolean,
        val onHideMedia: (Boolean) -> Unit,
        val laptopConnected: () -> Boolean,
        val onFloatingChanged: () -> Unit,
    )

    private const val NO_DIAL = "—"

    fun build(
        ui: Ui,
        settings: Settings,
        backLabel: String,
        routes: Routes,
    ): View =
        // The nav bar draws no title: the large title under it is the screen's name, and says so to a screen reader.
        ui.page(ui.bar("", routes.back, backLabel = backLabel)) {
            largeTitle(ui.string(R.string.gestures_title))
            val rows = routes.rows
            // The trackpad itself first, as the most used; the dials and the display are pages of their own.
            card {
                val pointer = ui.string(R.string.multiplier_value, settings.pointerSpeed)
                add(ui.link(ui.string(R.string.pointer_speed_row), pointer, rows.gestures, tile = Tiles.POINTER))
                hairline()
                add(
                    ui.link(
                        ui.string(R.string.shapes_title),
                        shapesSummary(ui, settings),
                        rows.shapes,
                        tile = Tiles.SHAPES,
                    ),
                )
                hairline()
                add(
                    ui.segmentedField(
                        ui.string(R.string.hold_title),
                        Tiles.HOLD,
                        ui.segmented(
                            listOf(ui.string(R.string.hold_drag), ui.string(R.string.hold_shape)),
                            if (settings.shapeHold) 1 else 0,
                        ) { settings.shapeHold = it == 1 },
                    ),
                )
            }
            card(Space.XL) {
                add(ui.link(ui.string(R.string.settings_dials), null, rows.dials, tile = Tiles.DIALS))
                hairline()
                add(ui.link(ui.string(R.string.settings_display), null, rows.display, tile = Tiles.DISPLAY))
            }
            routes.system?.let { systemSettings(it) }
        }

    /** The dials: corners, app profiles, dial feel, hide dials and floating dials. */
    fun dials(
        ui: Ui,
        settings: Settings,
        routes: Routes,
    ): View =
        ui.page(ui.bar("", routes.back, backLabel = ui.string(R.string.gestures_title))) {
            largeTitle(ui.string(R.string.settings_dials))
            val rows = routes.rows
            card {
                add(
                    ui.link(
                        ui.string(R.string.corners_title),
                        cornersSummary(ui, settings),
                        rows.corners,
                        summaryLines = 2,
                        tile = Tiles.CORNERS,
                    ),
                )
                hairline()
                add(
                    ui.link(
                        ui.string(R.string.settings_profiles),
                        profilesSummary(ui, settings),
                        rows.profiles,
                        tile = Tiles.PROFILES,
                    ),
                )
                hairline()
                val feel = ui.string(R.string.multiplier_value, settings.sensitivity)
                add(ui.link(ui.string(R.string.dial_feel_title), feel, rows.dialFeel, tile = Tiles.DIAL_FEEL))
                hairline()
                add(
                    ui.toggle(ui.string(R.string.controls_hide_dials), routes.dialsHidden, Tiles.HIDE) {
                        routes.onHideDials(it)
                    },
                )
                hairline()
                // Last in the card, so the note under it reads as this row's.
                add(DialFeelScreen.floatingToggle(ui, settings, routes.laptopConnected, routes.onFloatingChanged))
            }
            footnote(ui.string(R.string.floating_caption))
        }

    /** The display: widgets, media layout, background and colours, hide media and blackout. */
    fun display(
        ui: Ui,
        settings: Settings,
        routes: Routes,
    ): View =
        ui.page(ui.bar("", routes.back, backLabel = ui.string(R.string.gestures_title))) {
            largeTitle(ui.string(R.string.settings_display))
            val rows = routes.rows
            card {
                add(
                    ui.link(
                        ui.string(R.string.widgets_title),
                        widgetsSummary(ui, settings),
                        rows.widgets,
                        tile = Tiles.WIDGETS,
                    ),
                )
                hairline()
                add(ui.link(ui.string(R.string.media_layout_title), null, rows.mediaLayout, tile = Tiles.MEDIA_LAYOUT))
                hairline()
                add(
                    ui.link(
                        ui.string(R.string.appearance_title),
                        AppearanceScreen.summary(ui, settings),
                        rows.appearance,
                        tile = Tiles.BACKGROUND,
                    ),
                )
                hairline()
                add(
                    ui.toggle(ui.string(R.string.controls_hide_media), routes.mediaHidden, Tiles.HIDE) {
                        routes.onHideMedia(it)
                    },
                )
                hairline()
                // Issue #56. The surface reads the setting again when it takes the focus back.
                add(
                    ui.toggle(ui.string(R.string.controls_blackout), settings.blackout, Tiles.BLACKOUT) {
                        settings.blackout = it
                    },
                )
            }
        }

    /** Off, the number of apps with a profile of their own, or Automatic when only the kinds of app are followed. */
    private fun profilesSummary(
        ui: Ui,
        settings: Settings,
    ): String {
        if (!settings.profilesOn) return ui.string(R.string.profiles_summary_off)
        val apps = Profiles(settings.profiles).all.size
        return when {
            apps > 0 -> ui.context.resources.getQuantityString(R.plurals.profiles_summary_apps, apps, apps)
            settings.autoProfiles -> ui.string(R.string.profiles_summary_auto)
            else -> ui.string(R.string.profiles_summary_off)
        }
    }

    /** How many widgets are drawn behind the trackpad. */
    private fun widgetsSummary(
        ui: Ui,
        settings: Settings,
    ): String {
        val count = SurfaceWidget.entries.count { settings.widgetOn(it) }
        return ui.context.resources.getQuantityString(R.plurals.widgets_summary, count, count)
    }

    /**
     * How many shapes are drawn. A set that failed to decode counts as none, because that is exactly what
     * the pad will do with it, and a row claiming four shapes over a trackpad that recognises none would
     * send the owner looking in the wrong place.
     */
    private fun shapesSummary(
        ui: Ui,
        settings: Settings,
    ): String {
        val count = Shapes.decode(settings.shapes)?.size ?: 0
        if (count == 0) return ui.string(R.string.shapes_none)
        return ui.context.resources.getQuantityString(R.plurals.shapes_summary, count, count)
    }

    /** The four corners' dials, clockwise from the top left, or a count when each corner is split in two. */
    private fun cornersSummary(
        ui: Ui,
        settings: Settings,
    ): String =
        if (settings.splitCorners) {
            ui.string(R.string.corners_summary_split)
        } else {
            (0 until Perimeter.CORNERS).joinToString(ui.string(R.string.list_separator)) { corner ->
                settings.corner(corner)?.let { ui.string(it.nameRes) } ?: NO_DIAL
            }
        }
}
