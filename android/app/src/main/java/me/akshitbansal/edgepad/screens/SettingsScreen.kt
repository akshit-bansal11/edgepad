package me.akshitbansal.edgepad.screens

import android.app.AlertDialog
import android.app.LocaleManager
import android.app.UiModeManager
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.view.View
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings

/**
 * The app's settings, one page in five groups: Connection (the laptops, how Edgepad stays connected to them, the
 * clipboard and notifications), Screens (a row to each screen's own settings, so every one can be found without the
 * laptop's controls), Appearance (with the Feedback & input row), Help and about, and Advanced. A setting here and the
 * same setting on a feature's own screen or sheet edit the same stored value. Opened from the Devices list's gear and
 * from the surface's settings. Every change is saved as it is made. Sideways, the groups sit in two columns.
 */
object SettingsScreen {
    /** Where the rows lead. */
    class Routes(
        val devices: () -> Unit,
        val guide: () -> Unit,
        val documentation: () -> Unit,
        val update: () -> Unit,
        val licences: () -> Unit,
        val uses: () -> Unit,
        val sideways: (Boolean) -> Unit,
        val clipboard: () -> Unit,
        val stayConnected: () -> Unit,
        val back: () -> Unit,
        /** The notifications switch changed: on asks for the Android 13 permission, and NOTIFY is sent either way. */
        val notify: (Boolean) -> Unit = {},
        /** The Developer mode switch moved: DEVELOPER is sent to the laptop, whose FEATURES then confirm it. */
        val developer: (Boolean) -> Unit = {},
        /** The Feedback & input page, opened from its row. */
        val accessibility: () -> Unit = {},
        /** The rows of the Screens card, in the order they are listed. */
        val screens: List<ScreenRow> = emptyList(),
    )

    /** One row of the Screens card. [needsLaptop] rows are dimmed, and do not open, while no laptop is connected. */
    class ScreenRow(
        val label: Int,
        val needsLaptop: Boolean,
        val open: () -> Unit,
    )

    /**
     * The Updates row: what its summary says as the page opens, and [onSummary], which is handed the
     * summary's view. A check finishes while the page is open, and the activity rewrites that one view
     * rather than rebuild the page, which would throw the scroll position back to the top.
     */
    class Update(
        val summary: String,
        val onSummary: (TextView) -> Unit,
    )

    /**
     * [backLabel] names the screen the back link returns to: Devices, the surface or the surface's settings.
     * [laptops] is the Laptops row's summary. [developer] is developer mode as the laptop last reported it;
     * [developerEditable] is false with no laptop connected, when the switch is dimmed, since only a laptop can
     * change it.
     */
    fun build(
        ui: Ui,
        settings: Settings,
        version: String,
        backLabel: String,
        update: Update,
        routes: Routes,
        laptops: String? = null,
        developer: Boolean = false,
        developerEditable: Boolean = false,
        laptopConnected: Boolean = developerEditable,
    ): View =
        // The nav bar draws no title: the large title under it is the screen's name, and says so to a screen reader.
        ui.page(ui.bar("", routes.back, backLabel = backLabel)) {
            largeTitle(ui.string(R.string.settings_system))
            columns(
                {
                    section(ui.string(R.string.settings_connection))
                    card {
                        add(ui.link(ui.string(R.string.pairing_title), laptops, routes.devices))
                        hairline()
                        add(
                            ui.toggle(ui.string(R.string.reconnect_automatically), settings.reconnect) {
                                settings.reconnect = it
                            },
                        )
                        hairline()
                        add(
                            ui.toggle(ui.string(R.string.stay_connected), settings.stayConnected) {
                                settings.stayConnected = it
                                routes.stayConnected()
                            },
                        )
                        hairline()
                        add(
                            ui.toggle(ui.string(R.string.clipboard_share), settings.clipboardSync) {
                                settings.clipboardSync = it
                                routes.clipboard()
                            },
                        )
                        hairline()
                        add(
                            ui.toggle(ui.string(R.string.notify_setting), settings.notifyForward) {
                                settings.notifyForward = it
                                routes.notify(it)
                            },
                        )
                    }
                    footnote(ui.string(R.string.clipboard_share_caption))
                    footnote(ui.string(R.string.notify_setting_hint))

                    if (routes.screens.isNotEmpty()) screensCard(routes.screens, laptopConnected)
                },
                {
                    section(ui.string(R.string.settings_appearance))
                    card {
                        val themes =
                            listOf(
                                ui.string(R.string.theme_system),
                                ui.string(R.string.theme_dark),
                                ui.string(R.string.theme_light),
                            )
                        add(
                            ui.segmentedField(
                                ui.string(R.string.theme),
                                ui.segmented(themes, theme(ui, settings).ordinal) { i ->
                                    setTheme(ui, settings, Settings.Theme.entries[i])
                                },
                            ),
                        )
                        hairline()
                        val held =
                            listOf(ui.string(R.string.orientation_upright), ui.string(R.string.orientation_sideways))
                        add(
                            ui.segmentedField(
                                ui.string(R.string.orientation),
                                ui.segmented(held, if (settings.landscape) 1 else 0) { i -> routes.sideways(i == 1) },
                            ),
                        )
                        languageRow()
                        hairline()
                        add(ui.link(ui.string(R.string.accessibility_title), null, routes.accessibility))
                    }
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        footnote(ui.string(R.string.language_follows_phone))
                    }

                    section(ui.string(R.string.settings_help_about))
                    card {
                        add(ui.link(ui.string(R.string.guide_title), null, routes.guide))
                        hairline()
                        add(
                            ui.link(
                                ui.string(R.string.documentation_title),
                                // The site's own address, from the one string that holds it.
                                Uri.parse(ui.string(R.string.documentation_url)).host,
                                routes.documentation,
                            ),
                        )
                        hairline()
                        add(
                            ui.link(
                                ui.string(R.string.updates_title),
                                update.summary,
                                routes.update,
                                onSummary = update.onSummary,
                            ),
                        )
                        hairline()
                        add(
                            ui.toggle(ui.string(R.string.updates_auto), settings.autoUpdateCheck) {
                                settings.autoUpdateCheck = it
                            },
                        )
                        hairline()
                        add(ui.link(ui.string(R.string.uses_title), null, routes.uses))
                        hairline()
                        add(ui.link(ui.string(R.string.licences_title), null, routes.licences))
                    }
                    footnote(version)
                    footnote(ui.string(R.string.about_sends))

                    section(ui.string(R.string.settings_advanced))
                    card {
                        val toggle =
                            ui.toggle(ui.string(R.string.developer_mode_title), developer) { routes.developer(it) }
                        ui.enable(toggle, developerEditable)
                        add(toggle)
                    }
                    if (!developerEditable) footnote(ui.string(R.string.developer_mode_offline))
                },
            )
        }

    /**
     * The Screens card: a row to each screen's own settings. A row that needs a laptop is dimmed and does not open
     * without one, and a single line under the card says why.
     */
    private fun Column.screensCard(
        rows: List<ScreenRow>,
        laptopConnected: Boolean,
    ) {
        section(ui.string(R.string.settings_screens))
        card {
            rows.forEachIndexed { i, row ->
                if (i > 0) hairline()
                val link = ui.link(ui.string(row.label), null, row.open)
                if (row.needsLaptop) ui.enable(link, laptopConnected)
                add(link)
            }
        }
        if (!laptopConnected) footnote(ui.string(R.string.settings_screens_offline))
    }

    /**
     * The app's language: one row, in the Appearance card, naming the current one in its own words, opening a list of
     * every language in its own name, with System default first. From Android 13 the system keeps the choice per app
     * and rebuilds the activity; the link survives that. Before it the system has no per-app language, so there is no
     * row, and a line under the card says the app follows the phone.
     */
    private fun Column.languageRow() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val manager = ui.context.getSystemService(LocaleManager::class.java)
        val current = manager.applicationLocales
        val chosen = if (current.isEmpty) null else AppLanguages.match(current[0].toLanguageTag())
        val system = ui.string(R.string.language_system)
        val names = (listOf(system) + AppLanguages.all.map { it.name }).toTypedArray()
        val checked = if (chosen == null) 0 else AppLanguages.all.indexOf(chosen) + 1
        hairline()
        lateinit var row: View
        row =
            ui.link(ui.string(R.string.settings_language), chosen?.name ?: system, {
                AlertDialog
                    .Builder(ui.context)
                    .setTitle(ui.string(R.string.settings_language))
                    .setSingleChoiceItems(names, checked) { dialog, i ->
                        // Closed first: setting the language rebuilds the activity under the dialog.
                        dialog.dismiss()
                        manager.applicationLocales =
                            if (i == 0) {
                                LocaleList.getEmptyLocaleList()
                            } else {
                                LocaleList.forLanguageTags(AppLanguages.all[i - 1].tag)
                            }
                    }.setNegativeButton(android.R.string.cancel, null)
                    .openOver(row)
                    // A long list says it scrolls: its bar stays drawn instead of fading out.
                    .listView
                    .isScrollbarFadingEnabled = false
            })
        add(row)
    }

    /**
     * The Theme choice as last made. Before 3.2 only Dark and Light existed and neither was written down, so
     * for a choice made then it is worked out: a theme that differs from the phone's was chosen, and one that
     * matches it is shown as System, which from then on is also what it does.
     */
    private fun theme(
        ui: Ui,
        settings: Settings,
    ): Settings.Theme {
        settings.theme?.let { return it }
        val phoneDark =
            (Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        return when {
            ui.palette.dark == phoneDark -> Settings.Theme.SYSTEM
            ui.palette.dark -> Settings.Theme.DARK
            else -> Settings.Theme.LIGHT
        }
    }

    private fun setTheme(
        ui: Ui,
        settings: Settings,
        theme: Settings.Theme,
    ) {
        settings.theme = theme
        // The system keeps the choice for this app and rebuilds the activity when it changes what is drawn;
        // the link survives the rebuild. MODE_NIGHT_AUTO is how an app hands the choice back: the system then
        // sets no night mode of its own for the app, and the phone's applies.
        ui.context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(
            when (theme) {
                Settings.Theme.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                Settings.Theme.DARK -> UiModeManager.MODE_NIGHT_YES
                Settings.Theme.LIGHT -> UiModeManager.MODE_NIGHT_NO
            },
        )
    }
}
