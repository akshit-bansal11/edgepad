package me.akshitbansal.edgepad.screens

import android.app.Activity
import android.app.AlertDialog
import android.app.LocaleManager
import android.app.UiModeManager
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.video.CameraConsent
import me.akshitbansal.edgepad.video.RemoteStreams

/**
 * The pages one level under [SettingsScreen]: Connection, Screens, Appearance, Guide & help, Advanced and About. They
 * share one look, the large title over cards of tiled rows, and every one goes back to Settings. A setting here and
 * the same setting on a feature's own screen edit the same stored value.
 */
object SettingsPages {
    /** One row of the Screens page. [needsLaptop] rows are dimmed, and do not open, while no laptop is connected. */
    class ScreenRow(
        val label: Int,
        val tile: Tile,
        val needsLaptop: Boolean,
        val open: () -> Unit,
    )

    /**
     * The Updates row: what its summary says as the page opens, and [onSummary], which is handed the summary's view. A
     * check finishes while the page is open, and the activity rewrites that one view rather than rebuild the page,
     * which would throw the scroll position back to the top.
     */
    class Update(
        val summary: String,
        val onSummary: (TextView) -> Unit,
    )

    /** Where the About page's rows lead. [whatsNew] is handed the row, which the sheet opens over. */
    class AboutRoutes(
        val update: () -> Unit,
        val whatsNew: (View) -> Unit,
        val uses: () -> Unit,
        val licences: () -> Unit,
        val source: () -> Unit,
        /** When the kept crash happened, or null when no crash is kept and the row is left out. */
        val crashTime: String?,
        val copyCrash: () -> Unit,
    )

    private fun page(
        ui: Ui,
        title: Int,
        back: () -> Unit,
        fill: Column.() -> Unit,
    ): View =
        ui.page(ui.bar("", back, backLabel = ui.string(R.string.settings_system))) {
            largeTitle(ui.string(title))
            fill()
        }

    /** How Edgepad stays connected: reconnecting, staying connected, the clipboard and notifications. */
    fun connection(
        ui: Ui,
        settings: Settings,
        onClipboard: () -> Unit,
        onStayConnected: () -> Unit,
        onNotify: (Boolean) -> Unit,
        phoneNotifyAccess: () -> Boolean,
        onPhoneNotify: (Boolean) -> Unit,
        notificationsBlocked: () -> Boolean,
        onNotificationSettings: () -> Unit,
        onListenerSettings: () -> Unit,
        /** A connected laptop names autolock; without one the switch is off limits and a line says why. */
        autoLockAvailable: Boolean,
        onAutoLock: (Boolean) -> Unit,
        back: () -> Unit,
    ): View =
        page(ui, R.string.settings_connection, back) {
            card {
                add(
                    ui.toggle(ui.string(R.string.reconnect_automatically), settings.reconnect, Tiles.RECONNECT) {
                        settings.reconnect = it
                    },
                )
                hairline()
                val offNote =
                    ui.secondary(ui.string(R.string.stay_connected_off_note)).apply {
                        setPadding(0, 0, 0, ui.dp(Space.S))
                        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                        visibility = if (settings.stayConnected) View.GONE else View.VISIBLE
                    }
                add(
                    ui.toggle(ui.string(R.string.stay_connected), settings.stayConnected, Tiles.STAY) {
                        settings.stayConnected = it
                        offNote.visibility = if (it) View.GONE else View.VISIBLE
                        onStayConnected()
                    },
                )
                add(offNote)
                hairline()
                val autoLock =
                    ui.toggle(ui.string(R.string.auto_lock), settings.autoLock, Tiles.AUTO_LOCK) {
                        settings.autoLock = it
                        onAutoLock(it)
                    }
                ui.enable(autoLock, autoLockAvailable)
                add(autoLock)
                if (!autoLockAvailable) {
                    add(
                        ui.secondary(ui.string(R.string.auto_lock_unavailable)).apply {
                            setPadding(0, 0, 0, ui.dp(Space.S))
                        },
                    )
                }
                hairline()
                add(
                    ui.toggle(ui.string(R.string.clipboard_share), settings.clipboardSync, Tiles.CLIPBOARD) {
                        settings.clipboardSync = it
                        onClipboard()
                    },
                )
                hairline()
                val blocked =
                    blockedLine(ui, R.string.notify_blocked, onNotificationSettings) {
                        settings.notifyForward && notificationsBlocked()
                    }
                add(
                    ui.toggle(ui.string(R.string.notify_setting), settings.notifyForward, Tiles.NOTIFY) {
                        settings.notifyForward = it
                        onNotify(it)
                        blocked.refresh()
                    },
                )
                add(blocked.view)
                hairline()
                val noAccess =
                    blockedLine(ui, R.string.phone_notify_access, onListenerSettings) {
                        settings.phoneNotify && !phoneNotifyAccess()
                    }
                add(
                    ui.toggle(ui.string(R.string.phone_notify_setting), settings.phoneNotify, Tiles.PHONE) {
                        settings.phoneNotify = it
                        onPhoneNotify(it)
                        noAccess.refresh()
                    },
                )
                add(noAccess.view)
                hairline()
                // A row for each laptop allowed the camera, shown while the camera switch is on. Switched off, a row
                // forgets its laptop, so the next request asks.
                val allowed =
                    LinearLayout(ui.context).apply {
                        orientation = LinearLayout.VERTICAL
                        visibility = if (settings.phoneCamera) View.VISIBLE else View.GONE
                    }
                val rows = Column(ui, allowed)
                for (answer in CameraConsent.all(ui.context)) {
                    rows.hairline()
                    val label = ui.string(R.string.camera_setting, answer.name)
                    rows.add(
                        ui.toggle(label, true, Tiles.CAPTURE) {
                            RemoteStreams.asks.consentChanged(answer.id, answer.name, it)
                            onStayConnected()
                        },
                    )
                }
                add(
                    ui.toggle(ui.string(R.string.camera_use_setting), settings.phoneCamera, Tiles.CAPTURE) {
                        settings.phoneCamera = it
                        allowed.visibility = if (it) View.VISIBLE else View.GONE
                        if (!it) RemoteStreams.asks.switchedOff()
                        onStayConnected()
                    },
                )
                add(allowed)
            }
            footnote(ui.string(R.string.clipboard_share_caption))
            footnote(ui.string(R.string.notify_setting_hint))
        }

    private class BlockedLine(
        val view: TextView,
        val refresh: () -> Unit,
    )

    /**
     * A line under a switch that looks on while Android stands in its way, shown while [isBlocked] and opening the
     * system setting when tapped. It looks again when the window has the focus back, from that setting or a prompt.
     */
    private fun blockedLine(
        ui: Ui,
        text: Int,
        onTap: () -> Unit,
        isBlocked: () -> Boolean,
    ): BlockedLine {
        val line =
            ui.secondary(ui.string(text)).apply {
                minimumHeight = ui.dp(Space.ROW)
                gravity = Gravity.CENTER_VERTICAL
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
        ui.tappable(line, onTap)
        val refresh = { line.visibility = if (isBlocked()) View.VISIBLE else View.GONE }
        val focus = ViewTreeObserver.OnWindowFocusChangeListener { if (it) refresh() }
        line.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = v.viewTreeObserver.addOnWindowFocusChangeListener(focus)

                override fun onViewDetachedFromWindow(v: View) =
                    v.viewTreeObserver.removeOnWindowFocusChangeListener(focus)
            },
        )
        refresh()
        return BlockedLine(line, refresh)
    }

    /**
     * A row to each screen's own settings. A row that needs a laptop is dimmed and does not open without one, and a
     * single line under the card says why.
     */
    fun screens(
        ui: Ui,
        rows: List<ScreenRow>,
        laptopConnected: Boolean,
        back: () -> Unit,
    ): View =
        page(ui, R.string.settings_screens, back) {
            card {
                rows.forEachIndexed { i, row ->
                    if (i > 0) hairline()
                    val link = ui.link(ui.string(row.label), null, row.open, tile = row.tile)
                    if (row.needsLaptop) ui.enable(link, laptopConnected)
                    add(link)
                }
            }
            if (!laptopConnected) footnote(ui.string(R.string.settings_screens_offline))
        }

    /** Theme, Orientation and Language. */
    fun appearance(
        ui: Ui,
        settings: Settings,
        onSideways: (Boolean) -> Unit,
        back: () -> Unit,
    ): View =
        page(ui, R.string.settings_appearance, back) {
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
                        Tiles.THEME,
                        ui.segmented(themes, theme(ui, settings).ordinal) { i ->
                            setTheme(ui, settings, Settings.Theme.entries[i])
                        },
                    ),
                )
                hairline()
                val held = listOf(ui.string(R.string.orientation_upright), ui.string(R.string.orientation_sideways))
                add(
                    ui.segmentedField(
                        ui.string(R.string.orientation),
                        Tiles.ORIENTATION,
                        ui.segmented(held, if (settings.landscape) 1 else 0) { i -> onSideways(i == 1) },
                    ),
                )
                languageRow()
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                footnote(ui.string(R.string.language_follows_phone))
            }
        }

    /** The guide, the documentation site and the Discord invite. */
    fun guide(
        ui: Ui,
        onGuide: () -> Unit,
        onDocumentation: () -> Unit,
        onDiscord: () -> Unit,
        onSupport: () -> Unit,
        back: () -> Unit,
    ): View =
        page(ui, R.string.settings_guide_help, back) {
            card {
                add(ui.link(ui.string(R.string.guide_title), null, onGuide, tile = Tiles.GUIDE))
                hairline()
                // The site's own address, from the one string that holds it.
                val site = Uri.parse(ui.string(R.string.documentation_url)).host
                add(ui.link(ui.string(R.string.documentation_title), site, onDocumentation, tile = Tiles.DOCUMENTATION))
                hairline()
                add(ui.link(ui.string(R.string.opening_discord), null, onDiscord, tile = Tiles.DISCORD))
                hairline()
                val email = ui.string(R.string.support_email)
                add(ui.link(ui.string(R.string.support_title), email, onSupport, tile = Tiles.SUPPORT))
            }
        }

    /**
     * Developer mode, which only a laptop can change: [developer] is it as the laptop last reported it, and
     * [editable] is false with no laptop connected, when the switch is dimmed and a line says why.
     */
    fun advanced(
        ui: Ui,
        developer: Boolean,
        editable: Boolean,
        onDeveloper: (Boolean) -> Unit,
        back: () -> Unit,
    ): View =
        page(ui, R.string.settings_advanced, back) {
            card {
                val toggle =
                    ui.toggle(ui.string(R.string.developer_mode_title), developer, Tiles.ADVANCED) { onDeveloper(it) }
                ui.enable(toggle, editable)
                add(toggle)
            }
            if (!editable) footnote(ui.string(R.string.developer_mode_offline))
        }

    /** The version, the last crash if one is kept, what is new, updates, what Edgepad uses, licences, source. */
    fun about(
        ui: Ui,
        settings: Settings,
        version: String,
        update: Update,
        routes: AboutRoutes,
        back: () -> Unit,
    ): View =
        page(ui, R.string.settings_about, back) {
            card {
                add(ui.info(ui.string(R.string.settings_version_label), version, Tiles.VERSION))
                routes.crashTime?.let { time ->
                    hairline()
                    add(ui.link(ui.string(R.string.crash_copy), time, routes.copyCrash, tile = Tiles.CRASH_LOG))
                }
                hairline()
                lateinit var whatsNew: View
                val open = { routes.whatsNew(whatsNew) }
                whatsNew = ui.link(ui.string(R.string.whats_new_title), null, open, tile = Tiles.WHATS_NEW)
                add(whatsNew)
                hairline()
                // The store build has no updater: its store updates it.
                if (ui.context.resources.getBoolean(R.bool.updater_enabled)) {
                    add(
                        ui.link(
                            ui.string(R.string.updates_title),
                            update.summary,
                            routes.update,
                            tile = Tiles.UPDATES,
                            onSummary = update.onSummary,
                        ),
                    )
                    hairline()
                    add(
                        ui.toggle(ui.string(R.string.updates_auto), settings.autoUpdateCheck, Tiles.AUTO_UPDATE) {
                            settings.autoUpdateCheck = it
                        },
                    )
                    hairline()
                }
                add(ui.link(ui.string(R.string.uses_title), null, routes.uses, tile = Tiles.DATA_USES))
                hairline()
                add(ui.link(ui.string(R.string.licences_title), null, routes.licences, tile = Tiles.LICENCES))
                hairline()
                add(ui.link(ui.string(R.string.settings_source), null, routes.source, tile = Tiles.SOURCE))
            }
            footnote(ui.string(R.string.about_sends))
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
            }, tile = Tiles.LANGUAGE)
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
        // Below Android 12 there is no per-app night mode to hand the choice to, so the activity is rebuilt
        // with it as a configuration override (see [withAppTheme]).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ui.context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(
                when (theme) {
                    Settings.Theme.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                    Settings.Theme.DARK -> UiModeManager.MODE_NIGHT_YES
                    Settings.Theme.LIGHT -> UiModeManager.MODE_NIGHT_NO
                },
            )
        } else {
            (ui.context as? Activity)?.recreate()
        }
    }
}
