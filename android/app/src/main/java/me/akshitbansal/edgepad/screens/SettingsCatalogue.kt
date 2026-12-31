package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.surface.DialKind
import me.akshitbansal.edgepad.surface.Overlay
import java.text.Normalizer
import java.util.Locale

/** The groups of Settings, in the order the page shows them. */
internal enum class SettingGroup(
    val label: Int,
) {
    CONNECTION(R.string.settings_connection),
    TOUCH(R.string.settings_group_touch),
    SCREENS(R.string.settings_group_screens),
    LOOK(R.string.settings_group_look),
    HELP(R.string.settings_group_help),
}

/** The pages under Settings. */
internal enum class SettingPage(
    val title: Int,
    val group: SettingGroup,
) {
    CONNECTION(R.string.settings_connection, SettingGroup.CONNECTION),
    SHARING(R.string.settings_sharing, SettingGroup.CONNECTION),
    TRACKPAD(R.string.gestures_title, SettingGroup.TOUCH),
    DIALS(R.string.settings_dials, SettingGroup.TOUCH),
    CORNERS(R.string.corners_title, SettingGroup.TOUCH),
    DIAL_FEEL(R.string.dial_feel_title, SettingGroup.TOUCH),
    WIDGETS(R.string.widgets_title, SettingGroup.LOOK),
    CONTROLS(R.string.controls_title, SettingGroup.SCREENS),
    KEYBOARD(R.string.keyboard_title, SettingGroup.SCREENS),
    MACROS(R.string.controls_macros, SettingGroup.SCREENS),
    CAPTURE(R.string.settings_capture_annotate, SettingGroup.SCREENS),
    PRESENTER(R.string.presenter_title, SettingGroup.SCREENS),
    APPEARANCE(R.string.settings_appearance, SettingGroup.LOOK),
    ACCESSIBILITY(R.string.accessibility_title, SettingGroup.LOOK),
    HELP(R.string.settings_guide_help, SettingGroup.HELP),
    ABOUT(R.string.settings_about, SettingGroup.HELP),
}

/**
 * Every setting there is. [label] is its name; [also] are the names of what its control holds besides, which the
 * search finds it by too.
 */
internal enum class SettingKey(
    val label: Int,
    val also: List<Int> = emptyList(),
) {
    DEVICES(R.string.pairing_title),
    RECONNECT(R.string.reconnect_automatically),
    STAY_CONNECTED(R.string.stay_connected),
    AUTO_LOCK(R.string.auto_lock),
    CLIPBOARD(R.string.clipboard_share),
    LAPTOP_NOTIFICATIONS(R.string.notify_setting),
    PHONE_NOTIFICATIONS(R.string.phone_notify_setting),
    PHONE_CAMERA(R.string.camera_use_setting),
    PHONE_CONTROL(R.string.phone_control),
    FRAME_RATE(R.string.flexible_rate, listOf(R.string.frame_rate)),
    HOLD(R.string.hold_title, listOf(R.string.action_nothing, R.string.hold_shape)
),
    POINTER_SPEED(R.string.pointer_speed),
    SCROLL_SPEED(R.string.scroll_speed),
    NATURAL_SCROLL(R.string.natural_scrolling),
    GESTURES(R.string.settings_gestures),
    SHAPES(R.string.shapes_title),
    BLACKOUT(R.string.controls_blackout),
    HIDE_MEDIA(R.string.controls_hide_media),
    CORNERS(R.string.corners_title),
    DIAL_FEEL(R.string.dial_feel_title),
    HIDE_DIALS(R.string.controls_hide_dials),
    FLOATING(R.string.controls_floating),
    WIDGETS(R.string.widgets_title),
    CORNER_SPLIT(R.string.corner_split),
    SENSITIVITY(R.string.slide_sensitivity),
    DIAL_LENGTH(R.string.dial_length),
    DIAL_HEIGHT(R.string.dial_height),
    SNAP(R.string.snap_round),
    SIMPLE_DIALS(R.string.dial_simple),
    REVERSE_DIAL(R.string.dial_reverse),
    EACH_DIAL(R.string.dial_feel_each),
    OVERLAY(R.string.widgets_title),
    WIDGET_LAYOUT(R.string.widgets_layout_title),
    PROFILES(R.string.settings_profiles),
    ICON_SIZE(R.string.controls_icon_size),
    LABELS(R.string.controls_show_labels),
    PER_PAGE(R.string.controls_per_page),
    ROWS(R.string.controls_rows),
    FUNCTION_KEYS(R.string.keyboard_function_keys, listOf(R.string.keyboard_with_fn, R.string.keyboard_direct)),
    KEY_LAYOUT(R.string.keyboard_size),
    KEY_TEXT(R.string.keyboard_text_size),
    GAMEPAD_EDIT(R.string.controls_gamepad, listOf(R.string.gamepad_edit)),
    ADD_FROM_LAPTOP(R.string.apps_add_from_laptop, listOf(R.string.apps_title)),
    MACRO_GRID(R.string.macros_per_page, listOf(R.string.macros_layout)),
    MACRO_LABELS(R.string.macros_labels),
    MACRO_ICON_SIZE(R.string.macros_icon_size),
    CAPTURE_TO_PHONE(R.string.capture_to_phone),
    PEN_COLOUR(R.string.settings_pen_colour),
    PEN_WIDTH(R.string.annotate_width),
    PEN_OPACITY(R.string.annotate_opacity),
    LASER_SIZE(R.string.presenter_size_label, listOf(R.string.presenter_laser_title)),
    LASER_TRAIL(R.string.presenter_laser_trail, listOf(R.string.presenter_laser_title)),
    VOLUME_KEYS(R.string.presenter_volume_keys),
    THEME(R.string.theme, listOf(R.string.theme_dark, R.string.theme_light)),
    ORIENTATION(R.string.orientation, listOf(R.string.orientation_upright, R.string.orientation_sideways)),
    LANGUAGE(R.string.settings_language),
    CONTROL_COLOUR(R.string.settings_controls),
    BACKGROUND(R.string.background, listOf(R.string.appearance_title)),
    PATTERN(R.string.pattern, listOf(R.string.appearance_title)),
    SOUNDS(R.string.accessibility_sounds),
    HAPTICS(R.string.haptic_ticks),
    HINTS(R.string.gesture_hints),
    REMOVE_ANIMATIONS(R.string.remove_animations),
    AIR_MOUSE(R.string.controls_air_mouse, listOf(R.string.air_sensitivity, R.string.air_dead_zone)),
    GUIDE(R.string.guide_title),
    DOCUMENTATION(R.string.documentation_title),
    DISCORD(R.string.opening_discord),
    SUPPORT(R.string.support_title),
    DEVELOPER(R.string.developer_mode_title),
    VERSION(R.string.settings_version_label),
    CRASH_LOG(R.string.crash_copy),
    WHATS_NEW(R.string.whats_new_title),
    UPDATES(R.string.updates_title),
    AUTO_UPDATE(R.string.updates_auto),
    USES(R.string.uses_title),
    LICENCES(R.string.licences_title),
    SOURCE(R.string.settings_source),
}

/**
 * One setting and its one home, read by its page and by the search alike. [page] is null for a row of Settings
 * itself. [needsLaptop] ones are dimmed, with the reason, while the laptop cannot do them. A page draws its
 * settings in cards: [card] numbers them, [head] is the header over one and [note] the line under it.
 */
internal data class SettingDef(
    val key: SettingKey,
    val page: SettingPage?,
    val group: SettingGroup,
    val needsLaptop: Boolean = false,
    val card: Int = 0,
    val head: Int? = null,
    val note: Int? = null,
    val dial: DialKind? = null,
    val overlay: Overlay? = null,
) {
    /** The string that names it; [name] fills the one that names a dial. */
    val label: Int get() = overlay?.nameRes ?: key.label

    /** Its name in words. [string] gives a string as it is written, and [format] one with [dial]'s name put in. */
    fun name(
        string: (Int) -> String,
        format: (Int, String) -> String,
    ): String = dial?.let { format(label, string(it.nameRes)) } ?: string(label)
}

/** The list of settings, made when asked for and kept by nobody else. */
internal object SettingsCatalogue {
    fun all(): List<SettingDef> =
        buildList {
            fun root(
                key: SettingKey,
                group: SettingGroup,
                needsLaptop: Boolean = false,
            ) = add(SettingDef(key, null, group, needsLaptop))

            fun on(
                page: SettingPage,
                key: SettingKey,
                card: Int = 0,
                head: Int? = null,
                note: Int? = null,
                needsLaptop: Boolean = false,
                dial: DialKind? = null,
                overlay: Overlay? = null,
            ) = add(SettingDef(key, page, page.group, needsLaptop, card, head, note, dial, overlay))

            root(SettingKey.DEVICES, SettingGroup.CONNECTION)
            on(SettingPage.CONNECTION, SettingKey.RECONNECT)
            on(SettingPage.CONNECTION, SettingKey.STAY_CONNECTED)
            on(SettingPage.CONNECTION, SettingKey.AUTO_LOCK, needsLaptop = true)
            on(SettingPage.SHARING, SettingKey.CLIPBOARD, note = R.string.clipboard_share_caption)
            on(SettingPage.SHARING, SettingKey.LAPTOP_NOTIFICATIONS, note = R.string.notify_setting_hint)
            on(SettingPage.SHARING, SettingKey.PHONE_NOTIFICATIONS)
            on(SettingPage.SHARING, SettingKey.PHONE_CAMERA, card = 1)
            on(SettingPage.SHARING, SettingKey.PHONE_CONTROL, card = 1)
            on(SettingPage.SHARING, SettingKey.FRAME_RATE, card = 2)

            on(SettingPage.TRACKPAD, SettingKey.HOLD)
            on(SettingPage.TRACKPAD, SettingKey.GESTURES)
            on(SettingPage.TRACKPAD, SettingKey.SHAPES)
            on(SettingPage.TRACKPAD, SettingKey.POINTER_SPEED, card = 1, head = R.string.trackpad_feel)
            on(SettingPage.TRACKPAD, SettingKey.SCROLL_SPEED, card = 1)
            on(SettingPage.TRACKPAD, SettingKey.NATURAL_SCROLL, card = 1)
            on(SettingPage.TRACKPAD, SettingKey.BLACKOUT, card = 2)
            on(SettingPage.TRACKPAD, SettingKey.HIDE_MEDIA, card = 2)

            on(SettingPage.DIALS, SettingKey.CORNERS)
            on(SettingPage.DIALS, SettingKey.DIAL_FEEL)
            on(SettingPage.DIALS, SettingKey.HIDE_DIALS)
            on(SettingPage.DIALS, SettingKey.FLOATING, note = R.string.floating_caption, needsLaptop = true)
            on(SettingPage.CORNERS, SettingKey.CORNER_SPLIT)
            on(SettingPage.DIAL_FEEL, SettingKey.SENSITIVITY)
            on(SettingPage.DIAL_FEEL, SettingKey.DIAL_LENGTH)
            on(SettingPage.DIAL_FEEL, SettingKey.DIAL_HEIGHT)
            on(SettingPage.DIAL_FEEL, SettingKey.SNAP)
            on(SettingPage.DIAL_FEEL, SettingKey.SIMPLE_DIALS)
            DialKind.entries.forEach { on(SettingPage.DIAL_FEEL, SettingKey.REVERSE_DIAL, dial = it) }
            on(SettingPage.DIAL_FEEL, SettingKey.EACH_DIAL, card = 1)
            Overlay.entries.forEach { on(SettingPage.WIDGETS, SettingKey.OVERLAY, overlay = it) }
            on(SettingPage.WIDGETS, SettingKey.WIDGET_LAYOUT, card = 1)
            root(SettingKey.PROFILES, SettingGroup.TOUCH)
            root(SettingKey.WIDGETS, SettingGroup.LOOK)

            on(SettingPage.CONTROLS, SettingKey.ICON_SIZE, head = R.string.controls_section_icons)
            on(SettingPage.CONTROLS, SettingKey.LABELS)
            on(SettingPage.CONTROLS, SettingKey.PER_PAGE, card = 1, head = R.string.controls_section_pages)
            on(SettingPage.CONTROLS, SettingKey.ROWS, card = 1)
            on(SettingPage.KEYBOARD, SettingKey.FUNCTION_KEYS)
            on(SettingPage.KEYBOARD, SettingKey.KEY_LAYOUT, card = 1, head = R.string.keyboard_size)
            on(SettingPage.KEYBOARD, SettingKey.KEY_TEXT, card = 2)
            root(SettingKey.GAMEPAD_EDIT, SettingGroup.SCREENS)
            on(SettingPage.MACROS, SettingKey.ADD_FROM_LAPTOP, note = R.string.apps_add_caption, needsLaptop = true)
            on(SettingPage.MACROS, SettingKey.MACRO_GRID, card = 1)
            on(SettingPage.MACROS, SettingKey.MACRO_LABELS, card = 2, head = R.string.macros_icons_title)
            on(SettingPage.MACROS, SettingKey.MACRO_ICON_SIZE, card = 2)
            on(SettingPage.CAPTURE, SettingKey.CAPTURE_TO_PHONE, head = R.string.controls_capture)
            on(SettingPage.CAPTURE, SettingKey.PEN_COLOUR, card = 1, head = R.string.controls_annotate)
            on(SettingPage.CAPTURE, SettingKey.PEN_WIDTH, card = 1)
            on(SettingPage.CAPTURE, SettingKey.PEN_OPACITY, card = 1)
            on(SettingPage.PRESENTER, SettingKey.LASER_SIZE, head = R.string.presenter_laser_title)
            on(SettingPage.PRESENTER, SettingKey.LASER_TRAIL)
            on(SettingPage.PRESENTER, SettingKey.VOLUME_KEYS, card = 1)

            on(SettingPage.APPEARANCE, SettingKey.THEME)
            on(SettingPage.APPEARANCE, SettingKey.ORIENTATION)
            on(SettingPage.APPEARANCE, SettingKey.LANGUAGE)
            on(SettingPage.APPEARANCE, SettingKey.CONTROL_COLOUR, card = 1, head = R.string.appearance_title)
            on(SettingPage.APPEARANCE, SettingKey.BACKGROUND, card = 2)
            on(SettingPage.APPEARANCE, SettingKey.PATTERN, card = 3)
            on(SettingPage.ACCESSIBILITY, SettingKey.SOUNDS)
            on(SettingPage.ACCESSIBILITY, SettingKey.HAPTICS)
            on(SettingPage.ACCESSIBILITY, SettingKey.HINTS)
            on(SettingPage.ACCESSIBILITY, SettingKey.REMOVE_ANIMATIONS)
            on(SettingPage.ACCESSIBILITY, SettingKey.AIR_MOUSE, card = 1)

            on(SettingPage.HELP, SettingKey.GUIDE)
            on(SettingPage.HELP, SettingKey.DOCUMENTATION)
            on(SettingPage.HELP, SettingKey.DISCORD)
            on(SettingPage.HELP, SettingKey.SUPPORT)
            root(SettingKey.DEVELOPER, SettingGroup.HELP, needsLaptop = true)
            on(SettingPage.ABOUT, SettingKey.VERSION)
            on(SettingPage.ABOUT, SettingKey.CRASH_LOG)
            on(SettingPage.ABOUT, SettingKey.WHATS_NEW)
            on(SettingPage.ABOUT, SettingKey.UPDATES)
            on(SettingPage.ABOUT, SettingKey.AUTO_UPDATE)
            on(SettingPage.ABOUT, SettingKey.USES)
            on(SettingPage.ABOUT, SettingKey.LICENCES)
            on(SettingPage.ABOUT, SettingKey.SOURCE, note = R.string.about_sends)
        }

    fun on(page: SettingPage): List<SettingDef> = all().filter { it.page == page }

    fun of(key: SettingKey): SettingDef = all().first { it.key == key }
}

/** Finds settings by words, ignoring case and accents. */
internal object SettingsSearch {
    /** Where a result sits: its page and [group], joined, or the group alone when there is no page or one name. */
    fun place(
        page: String?,
        group: String,
        join: (String, String) -> String,
    ): String = if (page == null || page == group) group else join(page, group)

    // Latin accents and Arabic vowel marks only: other scripts' marks, such as the Japanese voicing marks, change
    // the letter.
    private val marks = Regex("[\\u0300-\\u036F\\u0610-\\u061A\\u064B-\\u065F\\u0670]")

    fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(marks, "")

    /** One thing to be found: its [name], and [place], the words of its page, group and contents. */
    class Entry<T>(
        val item: T,
        name: String,
        place: String,
    ) {
        val name = fold(name)
        val all = fold("$name $place")
    }

    /** The entries that hold every word of [query], those whose name holds them first. Nothing for a blank query. */
    fun <T> find(
        query: String,
        entries: List<Entry<T>>,
    ): List<T> {
        val words = fold(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return entries
            .filter { entry -> words.all { it in entry.all } }
            .sortedBy { entry -> if (words.all { it in entry.name }) 0 else 1 }
            .map { it.item }
    }
}

/**
 * Whether [key] gives a laptop or another device more: such a control is never the laptop's to change while it has
 * this phone. No `else`, so that a new setting does not compile until somebody decides.
 */
internal fun givesMore(key: SettingKey): Boolean =
    when (key) {
        SettingKey.RECONNECT,
        SettingKey.STAY_CONNECTED,
        SettingKey.AUTO_LOCK,
        SettingKey.CLIPBOARD,
        SettingKey.LAPTOP_NOTIFICATIONS,
        SettingKey.PHONE_NOTIFICATIONS,
        SettingKey.PHONE_CAMERA,
        SettingKey.PHONE_CONTROL,
        SettingKey.CAPTURE_TO_PHONE,
        SettingKey.DEVELOPER,
        -> true

        // A link to Devices, which is guarded as a page: guarding the link would stop all of Settings.
        SettingKey.DEVICES,
        SettingKey.FRAME_RATE,
        SettingKey.HOLD,
        SettingKey.POINTER_SPEED,
        SettingKey.SCROLL_SPEED,
        SettingKey.NATURAL_SCROLL,
        SettingKey.GESTURES,
        SettingKey.SHAPES,
        SettingKey.BLACKOUT,
        SettingKey.HIDE_MEDIA,
        SettingKey.CORNERS,
        SettingKey.DIAL_FEEL,
        SettingKey.HIDE_DIALS,
        SettingKey.FLOATING,
        SettingKey.WIDGETS,
        SettingKey.CORNER_SPLIT,
        SettingKey.SENSITIVITY,
        SettingKey.DIAL_LENGTH,
        SettingKey.DIAL_HEIGHT,
        SettingKey.SNAP,
        SettingKey.SIMPLE_DIALS,
        SettingKey.REVERSE_DIAL,
        SettingKey.EACH_DIAL,
        SettingKey.OVERLAY,
        SettingKey.WIDGET_LAYOUT,
        SettingKey.PROFILES,
        SettingKey.ICON_SIZE,
        SettingKey.LABELS,
        SettingKey.PER_PAGE,
        SettingKey.ROWS,
        SettingKey.FUNCTION_KEYS,
        SettingKey.KEY_LAYOUT,
        SettingKey.KEY_TEXT,
        SettingKey.GAMEPAD_EDIT,
        SettingKey.ADD_FROM_LAPTOP,
        SettingKey.MACRO_GRID,
        SettingKey.MACRO_LABELS,
        SettingKey.MACRO_ICON_SIZE,
        SettingKey.PEN_COLOUR,
        SettingKey.PEN_WIDTH,
        SettingKey.PEN_OPACITY,
        SettingKey.LASER_SIZE,
        SettingKey.LASER_TRAIL,
        SettingKey.VOLUME_KEYS,
        SettingKey.THEME,
        SettingKey.ORIENTATION,
        SettingKey.LANGUAGE,
        SettingKey.CONTROL_COLOUR,
        SettingKey.BACKGROUND,
        SettingKey.PATTERN,
        SettingKey.SOUNDS,
        SettingKey.HAPTICS,
        SettingKey.HINTS,
        SettingKey.REMOVE_ANIMATIONS,
        SettingKey.AIR_MOUSE,
        SettingKey.GUIDE,
        SettingKey.DOCUMENTATION,
        SettingKey.DISCORD,
        SettingKey.SUPPORT,
        SettingKey.VERSION,
        SettingKey.CRASH_LOG,
        SettingKey.WHATS_NEW,
        SettingKey.UPDATES,
        SettingKey.AUTO_UPDATE,
        SettingKey.USES,
        SettingKey.LICENCES,
        SettingKey.SOURCE,
        -> false
    }
