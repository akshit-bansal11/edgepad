package me.akshitbansal.edgepad

import android.app.AlertDialog
import android.app.LocaleManager
import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import me.akshitbansal.edgepad.MainActivity.Companion.DISCORD_URL
import me.akshitbansal.edgepad.MainActivity.Companion.GITHUB_URL
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.gamepad.GamepadLayout
import me.akshitbansal.edgepad.gamepad.layoutLabel
import me.akshitbansal.edgepad.link.CaptureInbox
import me.akshitbansal.edgepad.link.LaptopFollowers
import me.akshitbansal.edgepad.link.LaptopSwitch
import me.akshitbansal.edgepad.protocol.CaptureTarget
import me.akshitbansal.edgepad.protocol.DeviceOs
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.screens.AppLanguages
import me.akshitbansal.edgepad.screens.AppearanceScreen
import me.akshitbansal.edgepad.screens.ColorPicker
import me.akshitbansal.edgepad.screens.Column
import me.akshitbansal.edgepad.screens.ControlsPlan
import me.akshitbansal.edgepad.screens.DialFeelScreen
import me.akshitbansal.edgepad.screens.FnMode
import me.akshitbansal.edgepad.screens.GestureScreen
import me.akshitbansal.edgepad.screens.KeyboardHeight
import me.akshitbansal.edgepad.screens.KeyboardSize
import me.akshitbansal.edgepad.screens.LaserPreview
import me.akshitbansal.edgepad.screens.MacroGrid
import me.akshitbansal.edgepad.screens.OverlayControls
import me.akshitbansal.edgepad.screens.PadPlace
import me.akshitbansal.edgepad.screens.SettingDef
import me.akshitbansal.edgepad.screens.SettingKey
import me.akshitbansal.edgepad.screens.StepRange
import me.akshitbansal.edgepad.screens.ThemeReveal
import me.akshitbansal.edgepad.screens.Tiles
import me.akshitbansal.edgepad.screens.TipCard
import me.akshitbansal.edgepad.screens.choices
import me.akshitbansal.edgepad.screens.givesMore
import me.akshitbansal.edgepad.screens.layoutFor
import me.akshitbansal.edgepad.screens.openOver
import me.akshitbansal.edgepad.screens.padSplit
import me.akshitbansal.edgepad.screens.segmented
import me.akshitbansal.edgepad.screens.segmentedFull
import me.akshitbansal.edgepad.screens.slider
import me.akshitbansal.edgepad.screens.toggle
import me.akshitbansal.edgepad.surface.DialStyle
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.Perimeter
import me.akshitbansal.edgepad.surface.Profiles
import me.akshitbansal.edgepad.surface.Shapes
import me.akshitbansal.edgepad.surface.Strokes
import me.akshitbansal.edgepad.video.CameraConsent
import me.akshitbansal.edgepad.video.Consent
import me.akshitbansal.edgepad.video.Consents
import me.akshitbansal.edgepad.video.EdgepadKeyboard
import me.akshitbansal.edgepad.video.LaptopControlService
import me.akshitbansal.edgepad.video.MIN_RATE
import me.akshitbansal.edgepad.video.RemoteStreams
import me.akshitbansal.edgepad.video.ShareService
import me.akshitbansal.edgepad.video.controlSwitchShown
import me.akshitbansal.edgepad.video.screenMaxRate
import kotlin.math.roundToInt
import android.provider.Settings as SystemSettings

// The one definition of every setting's control, used by its page and by the search alike.

private const val PERCENT = 100
private const val NO_DIAL = "—"

/** The laser's glow preview beside its size slider: a slice of the laptop's screen, 5 by 3. */
private const val PREVIEW_WIDTH_DP = 70f
private const val PREVIEW_HEIGHT_DP = 42f

private val keyTextRange = StepRange(Settings.MIN_KEY_TEXT_SCALE, Settings.MAX_KEY_TEXT_SCALE, 0.1f)
private const val PERCENT_OF_ONE = 100f
private val speedRange = StepRange(Settings.MIN_SPEED, Settings.MAX_SPEED, 0.1f)
private val zoomRange = StepRange(Settings.MIN_ICON_ZOOM, Settings.MAX_ICON_ZOOM, 0.05f)

/** What the page a control is drawn on wants to hear: the preview of the look, and the preview of the dials. */
internal class SettingHooks(
    val preview: AppearanceScreen.Preview? = null,
    val dialsResized: () -> Unit = {},
)

/**
 * The control of [def], or null when this phone or laptop has no such setting. One that needs a laptop the phone does
 * not have is dimmed, with the reason under it.
 */
internal fun MainActivity.settingView(
    def: SettingDef,
    hooks: SettingHooks,
): View? {
    val control = settingControl(def, hooks) ?: return null
    // The one place a setting's control is built, for its page and the search alike.
    if (givesMore(def.key)) Consents.guard(control, Consent.SETTING)
    val reason = (if (def.needsLaptop) missing(def.key) else null) ?: return control
    ui.enable(control, false)
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(control)
        addView(ui.secondary(ui.string(reason)).apply { setPadding(0, 0, 0, ui.dp(Space.S)) })
    }
}

/** What the laptop's switch says of one row, and the line to show when it is off there. */
private class LaptopRow(
    val switch: () -> LaptopSwitch,
    val windows: Int,
    val linux: Int = windows,
    val mac: Int = windows,
    // Shut even while on, for a switch that does nothing at all on a laptop that cannot.
    val needsIt: Boolean = false,
)

private fun MainActivity.named(feature: Feature): () -> LaptopSwitch =
    { LaptopSwitch.of(connected, state.features, state.unavailable, feature) }

/**
 * [toggle], shown as [content], over the line that says why the laptop cannot do this now. Shut, it cannot be switched
 * on but can still be switched off. Here, not in a page, so the settings search gets it too.
 */
private fun MainActivity.laptopRow(
    toggle: Switch,
    row: LaptopRow,
    content: View = toggle,
): View {
    val line =
        ui.secondary("").apply {
            setPadding(0, 0, 0, ui.dp(Space.S))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
    val column = column(content, line)
    val show: () -> Unit = {
        val switch = row.switch()
        val text =
            when (switch) {
                LaptopSwitch.OFF -> {
                    val path =
                        when (state.os) {
                            DeviceOs.LINUX -> row.linux
                            DeviceOs.MACOS -> row.mac
                            DeviceOs.WINDOWS, null -> row.windows
                        }
                    ui.string(R.string.laptop_turn_on, ui.string(path))
                }

                LaptopSwitch.UNSUPPORTED -> {
                    ui.string(R.string.unavailable_unsupported)
                }

                LaptopSwitch.ON, LaptopSwitch.UNKNOWN -> {
                    ""
                }
            }
        line.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
        if (line.text.toString() != text) line.text = text
        val cannot = row.needsIt && switch == LaptopSwitch.UNSUPPORTED
        ui.enable(toggle, !switch.shuts(toggle.isChecked) && !cannot)
    }
    column.addOnAttachStateChangeListener(
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = LaptopFollowers.add(show)

            override fun onViewDetachedFromWindow(v: View) = LaptopFollowers.remove(show)
        },
    )
    show()
    return column
}

/** Why [key] cannot be changed now, or null when it can. */
private fun MainActivity.missing(key: SettingKey): Int? =
    when (key) {
        SettingKey.AUTO_LOCK -> {
            R.string.auto_lock_unavailable.takeUnless {
                manager.laptops.any { it.connected && Feature.AUTO_LOCK in it.state.features }
            }
        }

        SettingKey.DEVELOPER -> {
            R.string.developer_mode_offline.takeUnless { connected }
        }

        // Switching them off needs nothing.
        SettingKey.FLOATING -> {
            R.string.floating_needs_link.takeUnless { connected || settings.floatingDials }
        }

        SettingKey.ADD_FROM_LAPTOP -> {
            when {
                !connected -> R.string.floating_needs_link
                Feature.APPS !in state.features -> R.string.controls_needs_newer
                else -> null
            }
        }

        else -> {
            null
        }
    }

private fun MainActivity.settingControl(
    def: SettingDef,
    hooks: SettingHooks,
): View? {
    val label = settingName(def)
    return when (def.key) {
        SettingKey.DEVICES -> {
            ui.link(label, laptopCount(), this::openDevicesFromSettings, tile = Tiles.DEVICES)
        }

        SettingKey.RECONNECT -> {
            ui.toggle(label, settings.reconnect, Tiles.RECONNECT) { settings.reconnect = it }
        }

        SettingKey.STAY_CONNECTED -> {
            stayConnected(label)
        }

        SettingKey.AUTO_LOCK -> {
            ui.toggle(label, settings.autoLock, Tiles.AUTO_LOCK) {
                settings.autoLock = it
                manager.autoLock = it
            }
        }

        SettingKey.CLIPBOARD -> {
            val toggle =
                ui.toggle(label, settings.clipboardSync, Tiles.CLIPBOARD) {
                    settings.clipboardSync = it
                    shareClipboard()
                    syncService()
                    LaptopFollowers.changed()
                }
            clipboardRow(toggle)
        }

        SettingKey.LAPTOP_NOTIFICATIONS -> {
            val blocked =
                blockedLine(R.string.notify_blocked, this::openNotificationSettings) {
                    settings.notifyForward && notificationsBlocked()
                }
            val toggle =
                ui.toggle(label, settings.notifyForward, Tiles.NOTIFY) {
                    settings.notifyForward = it
                    notifyChanged(it)
                    blocked.refresh()
                    LaptopFollowers.changed()
                }
            val row =
                LaptopRow(
                    named(Feature.NOTIFY),
                    R.string.path_laptop_notify,
                    R.string.path_laptop_notify_linux,
                )
            laptopRow(toggle, row, column(toggle, blocked.view))
        }

        SettingKey.PHONE_NOTIFICATIONS -> {
            val noAccess =
                blockedLine(R.string.phone_notify_access, this::openListenerSettings) {
                    settings.phoneNotify && !phoneNotifyAccess()
                }
            val toggle =
                ui.toggle(label, settings.phoneNotify, Tiles.PHONE_NOTIFY) {
                    settings.phoneNotify = it
                    phoneNotifyChanged(it)
                    noAccess.refresh()
                    LaptopFollowers.changed()
                }
            val row =
                LaptopRow(
                    named(Feature.PHONE_NOTIFY),
                    R.string.path_phone_notify,
                    R.string.path_phone_notify_linux,
                    R.string.path_phone_notify_mac,
                )
            laptopRow(toggle, row, column(toggle, noAccess.view))
        }

        SettingKey.PHONE_CAMERA -> {
            phoneCamera(label)
        }

        SettingKey.FRAME_RATE -> {
            frameRate(label)
        }

        SettingKey.PHONE_CONTROL -> {
            phoneControl(label)
        }

        SettingKey.HOLD -> {
            ui.segmentedField(
                label,
                Tiles.HOLD,
                ui.segmented(
                    listOf(ui.string(R.string.action_nothing), ui.string(R.string.hold_shape)),
                    if (settings.shapeHold) 1 else 0,
                ) { settings.shapeHold = it == 1 },
            )
        }

        SettingKey.POINTER_SPEED -> {
            speed(label, settings.pointerSpeed) { settings.pointerSpeed = it }
        }

        SettingKey.SCROLL_SPEED -> {
            speed(label, settings.scrollSpeed) { settings.scrollSpeed = it }
        }

        SettingKey.NATURAL_SCROLL -> {
            ui.toggle(label, settings.naturalScroll, Tiles.SCROLL) { settings.naturalScroll = it }
        }

        SettingKey.GESTURES -> {
            ui.link(label, null, { openSettingsPage(Screen.GESTURES) }, tile = Tiles.POINTER)
        }

        SettingKey.SHAPES -> {
            ui.link(label, shapesSummary(), { openSettingsPage(Screen.SHAPES) }, tile = Tiles.SHAPES)
        }

        // Issue #56. The surface reads the setting again when it takes the focus back.
        SettingKey.BLACKOUT -> {
            ui.toggle(label, settings.blackout, Tiles.BLACKOUT) { settings.blackout = it }
        }

        SettingKey.HIDE_MEDIA -> {
            ui.toggle(label, mediaHidden, Tiles.HIDE_MEDIA) {
                mediaHidden = it
                mediaFromFocus = false
                surface?.setMediaHidden(it)
            }
        }

        SettingKey.CORNERS -> {
            ui.link(
                label,
                cornersSummary(),
                { openSettingsPage(Screen.CORNERS) },
                summaryLines = 2,
                tile = Tiles.CORNERS,
            )
        }

        SettingKey.DIAL_FEEL -> {
            val value = ui.string(R.string.multiplier_value, settings.sensitivity)
            ui.link(label, value, { openSettingsPage(Screen.DIAL_FEEL) }, tile = Tiles.DIAL_FEEL)
        }

        SettingKey.HIDE_DIALS -> {
            ui.toggle(label, dialsHidden, Tiles.HIDE) { on ->
                dialsHidden = on
                if (!on && mediaFromFocus) {
                    mediaFromFocus = false
                    mediaHidden = false
                }
                surface?.setDialsHidden(on)
            }
        }

        SettingKey.FLOATING -> {
            DialFeelScreen.floatingToggle(ui, settings, { connected }, this::syncFloating)
        }

        SettingKey.WIDGETS -> {
            val count = Overlay.shown(settings.developerMode).count { settings.overlayOn(it) }
            val value = resources.getQuantityString(R.plurals.widgets_summary, count, count)
            ui.link(label, value, { openSettingsPage(Screen.OVERLAYS) }, tile = Tiles.WIDGETS)
        }

        SettingKey.DIAL_STYLE -> {
            val names =
                listOf(
                    R.string.corners_title,
                    R.string.dial_style_vertical,
                    R.string.dial_style_horizontal,
                    R.string.dial_style_all,
                ).map { ui.string(it) }
            ui.segmentedFull(names, settings.dialStyle.ordinal) { i ->
                val style = DialStyle.entries[i]
                if (style == DialStyle.ALL) settings.seedSlotsOnce()
                val wasSplit = settings.splitCorners
                settings.dialStyle = style
                styleChanged(wasSplit)
            }
        }

        SettingKey.NAV_BUTTONS -> {
            ui.toggle(label, settings.navigationButtons, Tiles.LAYOUT) { settings.navigationButtons = it }
        }

        SettingKey.SENSITIVITY -> {
            DialFeelScreen.sensitivity(ui, settings)
        }

        SettingKey.DIAL_LENGTH -> {
            DialFeelScreen.length(ui, settings, hooks.dialsResized)
        }

        SettingKey.DIAL_HEIGHT -> {
            DialFeelScreen.height(ui, settings, hooks.dialsResized)
        }

        SettingKey.SNAP -> {
            ui.toggle(label, settings.snap, Tiles.SNAP) { settings.snap = it }
        }

        SettingKey.SIMPLE_DIALS -> {
            ui.toggle(label, settings.simpleDials, Tiles.SIMPLE_DIALS) { settings.simpleDials = it }
        }

        SettingKey.REVERSE_DIAL -> {
            def.dial?.takeIf { it in DialFeelScreen.placedDials(settings) }?.let { kind ->
                ui.toggle(label, settings.reversedDial(kind), Tiles.REVERSE) { settings.setReversedDial(kind, it) }
            }
        }

        SettingKey.EACH_DIAL -> {
            DialFeelScreen.eachDial(ui, settings)
        }

        SettingKey.OVERLAY -> {
            def.overlay?.takeIf { it in Overlay.shown(developerOn()) }?.let { overlay ->
                val toggle =
                    ui.toggle(label, settings.overlayOn(overlay), Tiles.overlay(overlay)) {
                        settings.setOverlayOn(overlay, it)
                        LaptopFollowers.changed()
                    }
                overlayRow(toggle, overlay)
            }
        }

        SettingKey.WIDGET_LAYOUT -> {
            ui.link(label, null, { openSettingsPage(Screen.OVERLAY_LAYOUT) }, tile = Tiles.LAYOUT)
        }

        SettingKey.PROFILES -> {
            ui.link(label, profilesSummary(), { openSettingsPage(Screen.PROFILES) }, tile = Tiles.PROFILES)
        }

        SettingKey.ICON_SIZE -> {
            val first = ControlsPlan.ICON_PERCENT.first
            val step = ControlsPlan.ICON_PERCENT_STEP
            ui.slider(
                label,
                (ControlsPlan.ICON_PERCENT.last - first) / step,
                (settings.controlsIconPercent - first) / step,
                { at -> ui.string(R.string.controls_icon_size_value, first + at * step) },
                Tiles.ICON_SIZE,
            ) { at -> settings.controlsIconPercent = first + at * step }
        }

        SettingKey.LABELS -> {
            ui.toggle(label, settings.controlsLabels, Tiles.LABELS) { settings.controlsLabels = it }
        }

        SettingKey.PER_PAGE -> {
            val min = ControlsPlan.PER_PAGE.first
            ui.slider(
                label,
                ControlsPlan.PER_PAGE.last - min,
                settings.controlsPerPage - min,
                { at -> ui.string(R.string.controls_per_page_value, at + min) },
                Tiles.PER_PAGE,
            ) { at -> settings.controlsPerPage = at + min }
        }

        SettingKey.ROWS -> {
            ui.slider(
                label,
                ControlsPlan.ROWS.last,
                settings.controlsRows,
                { at ->
                    if (at == 0) {
                        ui.string(R.string.controls_rows_auto)
                    } else {
                        ui.string(R.string.controls_per_page_value, at)
                    }
                },
                Tiles.ROWS,
            ) { at -> settings.controlsRows = at }
        }

        SettingKey.FUNCTION_KEYS -> {
            val modes = FnMode.entries
            ui.segmentedField(
                label,
                Tiles.FN_KEYS,
                ui.segmented(
                    listOf(ui.string(R.string.keyboard_with_fn), ui.string(R.string.keyboard_direct)),
                    modes.indexOf(settings.functionKeys),
                ) { i -> settings.functionKeys = modes[i] },
            )
        }

        SettingKey.TEXT_BOX -> {
            val toggle =
                ui.toggle(label, settings.openOnTextBox, Tiles.TEXT_BOX) {
                    settings.openOnTextBox = it
                    syncPhoneNotify()
                }
            // The laptop has no switch of its own for this, so no line ever says "turn it on there".
            val row = LaptopRow(named(Feature.TEXT_BOX), R.string.unavailable_unsupported, needsIt = true)
            laptopRow(toggle, row)
        }

        SettingKey.KEYBOARD_PAD -> {
            ui.segmentedField(
                label,
                Tiles.KEYBOARD_PAD,
                ui.segmented(
                    listOf(ui.string(R.string.keyboard_layout_only), ui.string(R.string.keyboard_layout_pad)),
                    if (settings.keyboardPad) 1 else 0,
                ) { i -> settings.keyboardPad = i == 1 },
            )
        }

        SettingKey.KEY_LAYOUT -> {
            val sizes = KeyboardSize.entries
            ui.choices(
                sizes.map { ui.string(R.string.keyboard_layout_choice, it.percent) },
                sizes.indexOf(settings.keyboardSize),
            ) { i -> settings.keyboardSize = sizes[i] }
        }

        SettingKey.KEY_HEIGHT -> {
            keyboardHeight(label)
        }

        // The keyboard shrinks the lot if any label would leave its key.
        SettingKey.KEY_TEXT -> {
            ui.slider(
                label,
                keyTextRange.steps,
                keyTextRange.stepOf(settings.keyTextScale),
                { step -> ui.string(R.string.multiplier_value, keyTextRange.valueAt(step)) },
                Tiles.TEXT_SIZE,
            ) { step -> settings.keyTextScale = keyTextRange.valueAt(step) }
        }

        SettingKey.GAMEPAD_EDIT -> {
            val name = GamepadLayout.forStatus(gamepads.current, null, state.guest).name
            ui.link(
                label,
                layoutLabel(this, name),
                { openSettingsPage(Screen.GAMEPAD_LAYOUT) },
                tile = Tiles.GAMEPAD,
            )
        }

        SettingKey.ADD_FROM_LAPTOP -> {
            ui.link(label, null, this::openAppsFromSettings, tile = Tiles.MACROS)
        }

        SettingKey.MACRO_GRID -> {
            MacroGrid.build(ui, settings, label)
        }

        SettingKey.MACRO_LABELS -> {
            ui.toggle(label, settings.macroLabels, Tiles.LABELS) { settings.macroLabels = it }
        }

        SettingKey.MACRO_ICON_SIZE -> {
            ui.slider(
                label,
                zoomRange.steps,
                zoomRange.stepOf(settings.macroIconZoom),
                { step -> ui.string(R.string.percent_value, (zoomRange.valueAt(step) * PERCENT).roundToInt()) },
                Tiles.ICON_SIZE,
            ) { step -> settings.macroIconZoom = zoomRange.valueAt(step) }
        }

        // The capture inbox is set up and the laptop hears it.
        SettingKey.CAPTURE_TO_PHONE -> {
            ui.toggle(label, settings.captureToPhone, Tiles.TO_PHONE) {
                settings.captureToPhone = it
                val target = if (it) CaptureTarget.PHONE else CaptureTarget.LAPTOP
                CaptureInbox.install(applicationContext, target)
                if (connected) manager.send(target.frame())
            }
        }

        SettingKey.PEN_COLOUR -> {
            ColorPicker.build(ui, label, OPAQUE or settings.penRgb, editable = true) { colour ->
                settings.penRgb = colour and RGB_MASK
            }
        }

        SettingKey.PEN_WIDTH -> {
            ui.slider(
                label,
                Strokes.WIDTH_STEPS,
                Strokes.widthStep(settings.penWidth),
                { step -> ui.string(R.string.annotate_width_value, step + 1) },
                Tiles.PEN_WIDTH,
            ) { step -> settings.penWidth = Strokes.widthAt(step) }
        }

        SettingKey.PEN_OPACITY -> {
            ui.slider(
                label,
                Strokes.OPACITY_STEPS,
                Strokes.opacityStep(settings.penOpacity),
                { step -> ui.string(R.string.percent_value, Strokes.opacityAt(step)) },
                Tiles.PEN_OPACITY,
            ) { step -> settings.penOpacity = Strokes.opacityAt(step) }
        }

        SettingKey.LASER_SIZE -> {
            laserSize(label)
        }

        SettingKey.LASER_TRAIL -> {
            ui.toggle(label, settings.laserTrail, Tiles.LASER) { settings.laserTrail = it }
        }

        SettingKey.VOLUME_KEYS -> {
            ui.toggle(label, settings.presenterVolumeKeys, Tiles.VOLUME_KEYS) { settings.presenterVolumeKeys = it }
        }

        SettingKey.THEME -> {
            val themes =
                listOf(
                    ui.string(R.string.theme_system),
                    ui.string(R.string.theme_dark),
                    ui.string(R.string.theme_light),
                )
            ui.segmentedField(
                label,
                Tiles.THEME,
                ui.segmented(themes, chosenTheme().ordinal) { i -> setTheme(Settings.Theme.entries[i]) },
            )
        }

        SettingKey.ORIENTATION -> {
            val held = listOf(ui.string(R.string.orientation_upright), ui.string(R.string.orientation_sideways))
            ui.segmentedField(
                label,
                Tiles.ORIENTATION,
                ui.segmented(held, if (settings.landscape) 1 else 0) { i ->
                    settings.landscape = i == 1
                    applyOrientation()
                },
            )
        }

        SettingKey.LANGUAGE -> {
            languageRow(label)
        }

        SettingKey.CONTROL_COLOUR -> {
            val rows = AppearanceScreen.controlColor(ui, settings)
            // Named on its own page: Auto and Custom are about this colour only, not the background under it.
            if (hooks.preview == null) rows else column(AppearanceScreen.header(ui, label), rows)
        }

        SettingKey.BACKGROUND -> {
            val preview = hooks.preview ?: AppearanceScreen.Preview(this, settings)
            val rows = AppearanceScreen.background(ui, settings, preview, this::pickImage)
            if (hooks.preview == null) rows else column(AppearanceScreen.header(ui, label), rows)
        }

        SettingKey.PATTERN -> {
            val preview = hooks.preview ?: AppearanceScreen.Preview(this, settings)
            val rows = AppearanceScreen.pattern(ui, settings, preview)
            if (hooks.preview == null) rows else column(AppearanceScreen.header(ui, label), rows)
        }

        SettingKey.SOUNDS -> {
            ui.toggle(label, settings.sounds, Tiles.SOUNDS) {
                settings.sounds = it
                Sounds.on = it
                if (!it) Sounds.release()
            }
        }

        SettingKey.HAPTICS -> {
            ui.toggle(label, settings.haptics, Tiles.HAPTICS) {
                settings.haptics = it
                Haptics.on = it
            }
        }

        SettingKey.HINTS -> {
            ui.toggle(label, settings.hints, Tiles.HINTS) {
                settings.hints = it
                if (it) settings.hintsSeen = 0
            }
        }

        SettingKey.REMOVE_ANIMATIONS -> {
            ui.toggle(label, settings.removeAnimations, Tiles.REDUCE_MOTION) {
                settings.removeAnimations = it
                Motion.removed = it
            }
        }

        SettingKey.AIR_MOUSE -> {
            GestureScreen.airMouse(ui, settings)
        }

        SettingKey.GUIDE -> {
            ui.link(label, null, { openSettingsPage(Screen.GUIDE) }, tile = Tiles.GUIDE)
        }

        // The site's own address, from the one string that holds it.
        SettingKey.DOCUMENTATION -> {
            val site = Uri.parse(ui.string(R.string.documentation_url)).host
            ui.link(label, site, { open(getString(R.string.documentation_url)) }, tile = Tiles.DOCUMENTATION)
        }

        SettingKey.DISCORD -> {
            ui.link(label, null, { open(DISCORD_URL) }, tile = Tiles.DISCORD)
        }

        SettingKey.SUPPORT -> {
            val email = ui.string(R.string.support_email)
            ui.link(label, email, { open("mailto:$email") }, tile = Tiles.SUPPORT)
        }

        SettingKey.DEVELOPER -> {
            ui.toggle(label, developerOn(), Tiles.ADVANCED) { developerChanged(it) }
        }

        SettingKey.VERSION -> {
            ui.info(label, versionLine(), Tiles.VERSION)
        }

        SettingKey.CRASH_LOG -> {
            CrashLog.time(this)?.let { time -> ui.link(label, time, this::copyCrashLog, tile = Tiles.CRASH_LOG) }
        }

        SettingKey.WHATS_NEW -> {
            lateinit var row: View
            row = ui.link(label, null, { showWhatsNewFrom(row) }, tile = Tiles.WHATS_NEW)
            row
        }

        // The store build has no updater: its store updates it.
        SettingKey.UPDATES -> {
            if (!resources.getBoolean(R.bool.updater_enabled)) {
                null
            } else {
                ui.link(label, updateSummary(), this::openUpdate, tile = Tiles.UPDATES, onSummary = { view ->
                    // The summary changes with nobody touching it, so a screen reader is told when it does.
                    view.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                    updateSummaryView = view
                })
            }
        }

        SettingKey.AUTO_UPDATE -> {
            if (!resources.getBoolean(R.bool.updater_enabled)) {
                null
            } else {
                ui.toggle(label, settings.autoUpdateCheck, Tiles.AUTO_UPDATE) { settings.autoUpdateCheck = it }
            }
        }

        SettingKey.USES -> {
            ui.link(label, null, { openSettingsPage(Screen.USES) }, tile = Tiles.DATA_USES)
        }

        SettingKey.LICENCES -> {
            ui.link(label, null, { openSettingsPage(Screen.LICENCES) }, tile = Tiles.LICENCES)
        }

        SettingKey.SOURCE -> {
            ui.link(label, null, { open(GITHUB_URL) }, tile = Tiles.SOURCE)
        }
    }
}

/** The Share clipboard switch under what the laptop's own says, here and on the first-run page. */
internal fun MainActivity.clipboardRow(toggle: Switch): View {
    val row =
        LaptopRow(
            named(Feature.CLIPBOARD),
            R.string.path_clipboard,
            R.string.path_clipboard_linux,
            R.string.path_clipboard_mac,
        )
    return laptopRow(toggle, row)
}

/** The overlays whose data the laptop has a switch for follow it; the rest are the toggle alone. */
private fun MainActivity.overlayRow(
    toggle: Switch,
    overlay: Overlay,
): View =
    when (overlay) {
        Overlay.STATS, Overlay.NETWORK -> {
            val row =
                LaptopRow(
                    named(Feature.STATS),
                    R.string.path_stats,
                    R.string.path_stats_linux,
                    R.string.path_stats_mac,
                )
            laptopRow(toggle, row)
        }

        Overlay.AI -> {
            val row =
                LaptopRow(
                    { LaptopSwitch.ai(connected, state.features, state.unavailable) },
                    R.string.path_ai,
                    R.string.path_ai_linux,
                    R.string.path_ai_mac,
                )
            laptopRow(toggle, row)
        }

        else -> {
            toggle
        }
    }

private fun MainActivity.column(vararg views: View): View =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        views.forEach {
            addView(it, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

private fun MainActivity.speed(
    label: String,
    current: Float,
    onChange: (Float) -> Unit,
): View =
    ui.slider(
        label,
        speedRange.steps,
        speedRange.stepOf(current),
        { step -> ui.string(R.string.multiplier_value, speedRange.valueAt(step)) },
    ) { step -> onChange(speedRange.valueAt(step)) }

private fun MainActivity.stayConnected(label: String): View {
    val offNote =
        ui.secondary(ui.string(R.string.stay_connected_off_note)).apply {
            setPadding(0, 0, 0, ui.dp(Space.S))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            visibility = if (settings.stayConnected) View.GONE else View.VISIBLE
        }
    val toggle =
        ui.toggle(label, settings.stayConnected, Tiles.STAY) {
            settings.stayConnected = it
            offNote.visibility = if (it) View.GONE else View.VISIBLE
            syncService()
        }
    return column(toggle, offNote)
}

/**
 * The camera switch, and a row for each laptop allowed the camera, shown while it is on. Switched off, a row forgets
 * its laptop, so the next request asks.
 */
private fun MainActivity.phoneCamera(label: String): View {
    val allowed =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (settings.phoneCamera) View.VISIBLE else View.GONE
        }
    val rows = Column(ui, allowed)
    for (answer in CameraConsent.all(this)) {
        rows.hairline()
        rows.add(
            ui.toggle(ui.string(R.string.camera_setting, answer.name), true, Tiles.WEBCAM) {
                RemoteStreams.asks.consentChanged(answer.id, answer.name, it)
                syncService()
            },
        )
    }
    val toggle =
        ui.toggle(label, settings.phoneCamera, Tiles.WEBCAM) {
            settings.phoneCamera = it
            allowed.visibility = if (it) View.VISIBLE else View.GONE
            if (!it) RemoteStreams.asks.switchedOff()
            syncService()
        }
    return column(toggle, allowed)
}

/** The switch, and while it is off the rate to hold, up to what this screen does. A running share reads both. */
private fun MainActivity.frameRate(label: String): View {
    val max = screenMaxRate()
    val slider =
        ui.slider(
            ui.string(R.string.frame_rate),
            max - MIN_RATE,
            minOf(settings.frameRate, max) - MIN_RATE,
            { at -> ui.string(R.string.frame_rate_value, at + MIN_RATE) },
            dots = false,
        ) { at -> settings.frameRate = at + MIN_RATE }
    slider.visibility = if (settings.flexibleRate) View.GONE else View.VISIBLE
    val toggle =
        ui.toggle(label, settings.flexibleRate, Tiles.DIAL_FEEL) {
            settings.flexibleRate = it
            slider.visibility = if (it) View.GONE else View.VISIBLE
        }
    return column(toggle, slider)
}

/**
 * On only while Android's own Accessibility switch is on too, looked at again when the window has the focus back.
 * Turning it on without Android's switch opens a sheet that leads there.
 */
private fun MainActivity.phoneControl(label: String): View {
    var syncing = false
    var toggle: Switch? = null
    val keyboard = laptopKeyboardRow()

    fun show() {
        syncing = true
        val shown = controlSwitchShown(settings.phoneControl, LaptopControlService.enabled(this))
        toggle?.isChecked = shown
        keyboard?.visibility = if (shown) View.VISIBLE else View.GONE
        syncing = false
    }
    val made =
        ui.toggle(label, false, Tiles.POINTER) { on ->
            if (!syncing) {
                // Turning it on is written by the sheet's yes alone, so a sheet that goes away leaves it off.
                if (!on) settings.phoneControl = false
                ShareService.controlSwitched()
                if (!on) keyboard?.visibility = View.GONE
                if (on) {
                    askControl(LaptopControlService.enabled(this))
                    show()
                }
            }
        }
    toggle = made
    val focus =
        ViewTreeObserver.OnWindowFocusChangeListener {
            if (it) {
                show()
                ShareService.controlSwitched()
            }
        }
    made.addOnAttachStateChangeListener(
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = v.viewTreeObserver.addOnWindowFocusChangeListener(focus)

            override fun onViewDetachedFromWindow(v: View) = v.viewTreeObserver.removeOnWindowFocusChangeListener(focus)
        },
    )
    // Only what Android was asked for at the time is controllable, so a share already running may have to end first.
    val next = ui.secondary(ui.string(R.string.phone_control_next))
    next.visibility = if (ShareService.controlWaits) View.VISIBLE else View.GONE
    show()
    return if (keyboard == null) column(made, next) else column(made, next, keyboard)
}

/** Below Android 13, where typing through Android's accessibility falls short: Edgepad's own keyboard. */
private fun MainActivity.laptopKeyboardRow(): View? {
    if (!resources.getBoolean(R.bool.laptop_keyboard_enabled)) return null
    val row = ui.link(ui.string(R.string.laptop_keyboard), null, { chooseLaptopKeyboard() })
    val caption = ui.secondary(ui.string(R.string.laptop_keyboard_about))
    caption.setPadding(0, 0, 0, ui.dp(Space.S))
    return column(row, caption)
}

// Not turned on: Android's list of keyboards, which is its question. Turned on: Android's picker.
private fun MainActivity.chooseLaptopKeyboard() {
    if (EdgepadKeyboard.enabled(this)) {
        getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
        return
    }
    try {
        startActivity(Intent(SystemSettings.ACTION_INPUT_METHOD_SETTINGS))
        Consents.systemAsked(SystemSettings.ACTION_INPUT_METHOD_SETTINGS)
    } catch (e: ActivityNotFoundException) {
        Log.w("Edgepad", "No keyboard settings on this phone", e)
        openAppSettings()
    }
}

/**
 * What it allows, at every turn-on, and where Android asks for it while its switch is not yet [granted]. Leaving
 * without agreeing leaves the switch off.
 */
private fun MainActivity.askControl(granted: Boolean) {
    var text = ui.string(R.string.phone_control_reach)
    if (!granted) {
        text = ui.string(R.string.phone_control_sheet) + "\n\n" + text
        // Android 13 and later may refuse the switch to an app installed from a file.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            text += "\n\n" + ui.string(R.string.phone_control_restricted)
        }
    }
    AlertDialog
        .Builder(this)
        .setTitle(R.string.phone_control)
        .setMessage(text)
        .setPositiveButton(if (granted) android.R.string.ok else R.string.phone_control_open) { _, _ ->
            settings.phoneControl = true
            ShareService.controlSwitched()
            if (!granted) openControlSettings()
        }.setNegativeButton(android.R.string.cancel, null)
        .openOver(findViewById<View>(android.R.id.content))
        .also { Consents.guard(it, Consent.CONTROL_SHEET) }
}

// The two extras make Android's settings scroll to Edgepad and mark it, where they are understood.
private fun MainActivity.openControlSettings() {
    val key = ":settings:fragment_args_key"
    val service = ComponentName(this, LaptopControlService::class.java).flattenToString()
    val intent =
        Intent(SystemSettings.ACTION_ACCESSIBILITY_SETTINGS)
            .putExtra(key, service)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(key, service) })
    try {
        startActivity(intent)
        Consents.systemAsked(SystemSettings.ACTION_ACCESSIBILITY_SETTINGS)
    } catch (e: ActivityNotFoundException) {
        Log.w("Edgepad", "No Accessibility settings on this phone", e)
        openAppSettings()
    }
}

/** The keyboard's height, signed percent of the default, within what this screen held sideways has room for. */
private fun MainActivity.keyboardHeight(label: String): View {
    val config = resources.configuration
    val long = maxOf(config.screenWidthDp, config.screenHeightDp).toFloat()
    val room = minOf(config.screenWidthDp, config.screenHeightDp) - Space.BAR
    val board = layoutFor(settings.keyboardSize)
    val widest = KeyboardSize.entries.maxOf { layoutFor(it).width }
    val split = if (settings.keyboardPad) padSplit(long, room, board.width, widest) else null
    val width = split?.takeIf { it.place == PadPlace.SIDE }?.keyboardWidth ?: long
    val rows = board.rows.size
    val limits = KeyboardHeight.limits(KeyboardHeight.default(width, room, board.width, rows), room, rows)
    return ui.slider(
        label,
        KeyboardHeight.steps(limits),
        KeyboardHeight.stepOf(settings.keyboardHeight, limits),
        { step -> OverlayControls.signed(ui, KeyboardHeight.percentAt(step, limits) / PERCENT_OF_ONE) },
        Tiles.KEYBOARD,
    ) { step -> settings.keyboardHeight = KeyboardHeight.percentAt(step, limits) }
}

/** Steps 1 to 5, with the glow under the slider at the size it is on. */
private fun MainActivity.laserSize(label: String): View {
    val preview = LaserPreview(this).apply { size = settings.laserSize }
    val slider =
        ui.slider(
            label,
            LaserSizes.STEPS.size - 1,
            LaserSizes.step(settings.laserSize),
            { step -> ui.string(R.string.annotate_width_value, step + 1) },
            Tiles.LASER_SIZE,
        ) { step ->
            settings.laserSize = LaserSizes.at(step)
            preview.size = settings.laserSize
        }
    // The glow under the slider: beside it, the slider's value stood left of every other value.
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val wide = ViewGroup.LayoutParams.MATCH_PARENT
        addView(slider, LinearLayout.LayoutParams(wide, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(
            preview,
            LinearLayout.LayoutParams(ui.dp(PREVIEW_WIDTH_DP), ui.dp(PREVIEW_HEIGHT_DP)).apply {
                bottomMargin = ui.dp(Space.XS)
            },
        )
    }
}

private class BlockedLine(
    val view: TextView,
    val refresh: () -> Unit,
)

/**
 * A line under a switch that looks on while Android stands in its way, shown while [isBlocked] and opening the system
 * setting when tapped. It looks again when the window has the focus back, from that setting or a prompt.
 */
private fun MainActivity.blockedLine(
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

            override fun onViewDetachedFromWindow(v: View) = v.viewTreeObserver.removeOnWindowFocusChangeListener(focus)
        },
    )
    refresh()
    return BlockedLine(line, refresh)
}

/**
 * The app's language: a row naming the current one in its own words, opening a list of every language in its own
 * name, with System default first. From Android 13 the system keeps the choice per app and rebuilds the activity;
 * before it Edgepad keeps it and rebuilds the activity itself. The link survives either.
 */
private fun MainActivity.languageRow(label: String): View {
    val checked = AppLanguages.position(languageTag())
    val chosen = AppLanguages.all.getOrNull(checked - 1)
    val system = ui.string(R.string.language_system)
    val names = (listOf(system) + AppLanguages.all.map { it.name }).toTypedArray()
    lateinit var row: View
    row =
        ui.link(label, chosen?.name ?: system, {
            AlertDialog
                .Builder(this)
                .setTitle(label)
                .setSingleChoiceItems(names, checked) { dialog, i ->
                    // Closed first: setting the language rebuilds the activity under the dialog.
                    dialog.dismiss()
                    chooseLanguage(if (i == 0) "" else AppLanguages.all[i - 1].tag)
                }.setNegativeButton(android.R.string.cancel, null)
                .openOver(row)
                // A long list says it scrolls: its bar stays drawn instead of fading out.
                .listView
                .isScrollbarFadingEnabled = false
        }, tile = Tiles.LANGUAGE)
    return row
}

private fun MainActivity.languageTag(): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return settings.language
    val current = getSystemService(LocaleManager::class.java).applicationLocales
    return if (current.isEmpty) "" else current[0].toLanguageTag()
}

private fun MainActivity.chooseLanguage(tag: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getSystemService(LocaleManager::class.java).applicationLocales =
            if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
    } else {
        settings.language = tag
        AppLanguage.use(tag)
        recreate()
    }
}

/**
 * The Theme choice as last made. Before 3.2 only Dark and Light existed and neither was written down, so for a choice
 * made then it is worked out: a theme that differs from the phone's was chosen, and one that matches it is shown as
 * System, which from then on is also what it does.
 */
private fun MainActivity.chosenTheme(): Settings.Theme {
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

private fun MainActivity.setTheme(theme: Settings.Theme) {
    // Taken before anything changes: the new theme opens over a picture of the old one.
    ThemeReveal.capture(this, darkAfter(theme))
    settings.theme = theme
    // Below Android 12 there is no per-app night mode to hand the choice to, so the activity is rebuilt with it as a
    // configuration override (see [withAppLook]).
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(UiModeManager::class.java)?.setApplicationNightMode(
            when (theme) {
                Settings.Theme.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                Settings.Theme.DARK -> UiModeManager.MODE_NIGHT_YES
                Settings.Theme.LIGHT -> UiModeManager.MODE_NIGHT_NO
            },
        )
    } else {
        recreate()
    }
}

/** Whether [theme] draws the app dark: System follows the phone. */
private fun darkAfter(theme: Settings.Theme): Boolean =
    when (theme) {
        Settings.Theme.DARK -> {
            true
        }

        Settings.Theme.LIGHT -> {
            false
        }

        Settings.Theme.SYSTEM -> {
            val night = Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            night == Configuration.UI_MODE_NIGHT_YES
        }
    }

/** The dial style changed: its page is drawn again for it. Only All 8, new now ([wasSplit] false), ends profiles. */
private fun MainActivity.styleChanged(wasSplit: Boolean) {
    syncForegroundWatch()
    if (screen == Screen.CORNERS) goTo(Screen.CORNERS)
    if (!wasSplit && settings.splitCorners && settings.profilesOn) {
        TipCard.notice(stage, null, R.string.profiles_split_off, gravity = Gravity.BOTTOM or Gravity.END)
    }
}

/** Off, the number of apps with a profile of their own, or Automatic when only the kinds of app are followed. */
private fun MainActivity.profilesSummary(): String {
    if (!settings.profilesOn) return ui.string(R.string.profiles_summary_off)
    val apps = Profiles(settings.profiles).all.size
    return when {
        apps > 0 -> resources.getQuantityString(R.plurals.profiles_summary_apps, apps, apps)
        settings.autoProfiles -> ui.string(R.string.profiles_summary_auto)
        else -> ui.string(R.string.profiles_summary_off)
    }
}

/**
 * How many shapes are drawn. A set that failed to decode counts as none, because that is exactly what the pad will do
 * with it, and a row claiming four shapes over a trackpad that recognises none would send the owner looking in the
 * wrong place.
 */
private fun MainActivity.shapesSummary(): String {
    val count = Shapes.decode(settings.shapes)?.size ?: 0
    if (count == 0) return ui.string(R.string.shapes_none)
    return resources.getQuantityString(R.plurals.shapes_summary, count, count)
}

/** The four corners' dials, clockwise from the top left, or a count when each corner is split in two. */
private fun MainActivity.cornersSummary(): String =
    if (settings.splitCorners) {
        ui.string(R.string.corners_summary_split)
    } else {
        (0 until Perimeter.CORNERS).joinToString(ui.string(R.string.list_separator)) { corner ->
            settings.corner(corner)?.let { ui.string(it.nameRes) } ?: NO_DIAL
        }
    }
