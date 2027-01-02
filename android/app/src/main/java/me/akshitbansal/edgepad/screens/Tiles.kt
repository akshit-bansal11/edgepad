package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.surface.Overlay

/** The colour of a settings row's icon; each is a colour token with a light and a dark value. */
enum class Tone(
    val colour: Int,
) {
    BLUE(R.color.tile_blue),
    GREEN(R.color.tile_green),
    PURPLE(R.color.tile_purple),
    ORANGE(R.color.tile_orange),
    TEAL(R.color.tile_teal),
    AMBER(R.color.tile_amber),
    GREY(R.color.tile_grey),
}

/**
 * A settings row's own icon: the lines of [icon] in [tone] over the light [fill] of its shape, with no tile behind.
 * [rings] marks the bell, which swings when its switch is turned on.
 */
class Tile(
    val icon: Int,
    val tone: Tone,
    val fill: Int = 0,
    val rings: Boolean = false,
)

/** Every settings row's icon, so a row's icon is named once and a page cannot drift from the page it came from. */
object Tiles {
    // The Power page.
    val POWER_LOCK = Tile(R.drawable.ic_lock, Tone.BLUE)
    val POWER_SLEEP = Tile(R.drawable.ic_set_moon, Tone.PURPLE, R.drawable.ic_set_moon_fill)
    val POWER_RESTART = Tile(R.drawable.ic_refresh_cw, Tone.ORANGE)
    val POWER_SHUT_DOWN = Tile(R.drawable.ic_power, Tone.ORANGE)

    // The top level of Settings.
    val DEVICES = Tile(R.drawable.ic_laptop, Tone.BLUE, R.drawable.ic_laptop_fill)
    val CONNECTION = Tile(R.drawable.ic_set_link, Tone.GREEN)
    val SHARING = Tile(R.drawable.ic_set_share, Tone.PURPLE, R.drawable.ic_set_share_fill)
    val APPEARANCE = Tile(R.drawable.ic_set_palette, Tone.ORANGE, R.drawable.ic_set_palette_fill)
    val FEEDBACK = Tile(R.drawable.ic_set_feedback, Tone.TEAL, R.drawable.ic_set_feedback_fill)
    val GUIDE = Tile(R.drawable.ic_set_book, Tone.AMBER, R.drawable.ic_set_book_fill)
    val ADVANCED = Tile(R.drawable.ic_set_code, Tone.GREY, R.drawable.ic_set_code_fill)
    val ABOUT = Tile(R.drawable.ic_set_info, Tone.GREY, R.drawable.ic_set_info_fill)

    // Trackpad and dials, screens and tools.
    val TRACKPAD = Tile(R.drawable.ic_set_trackpad, Tone.BLUE, R.drawable.ic_set_trackpad_fill)
    val DIALS = Tile(R.drawable.ic_set_dials, Tone.ORANGE, R.drawable.ic_set_dials_fill)
    val CONTROLS = Tile(R.drawable.ic_controls, Tone.PURPLE, R.drawable.ic_controls_fill)
    val KEYBOARD = Tile(R.drawable.ic_set_keyboard, Tone.ORANGE, R.drawable.ic_set_keyboard_fill)
    val GAMEPAD = Tile(R.drawable.ic_set_gamepad, Tone.GREEN, R.drawable.ic_set_gamepad_fill)
    val MACROS = Tile(R.drawable.ic_macro, Tone.AMBER, R.drawable.ic_macro_fill)
    val CAPTURE = Tile(R.drawable.ic_set_camera, Tone.TEAL, R.drawable.ic_set_camera_fill)
    val PRESENTER = Tile(R.drawable.ic_set_presenter, Tone.GREY, R.drawable.ic_set_presenter_fill)

    // Connection and sharing.
    val RECONNECT = Tile(R.drawable.ic_set_reconnect, Tone.GREEN, R.drawable.ic_set_reconnect_fill)
    val STAY = Tile(R.drawable.ic_set_pin, Tone.TEAL, R.drawable.ic_set_pin_fill)
    val AUTO_LOCK = Tile(R.drawable.ic_set_autolock, Tone.BLUE, R.drawable.ic_set_autolock_fill)
    val CLIPBOARD = Tile(R.drawable.ic_clipboard, Tone.TEAL)
    val NOTIFY = Tile(R.drawable.ic_set_bell, Tone.PURPLE, R.drawable.ic_set_bell_fill, rings = true)
    val PHONE_NOTIFY = Tile(R.drawable.ic_set_phone_notify, Tone.TEAL, R.drawable.ic_set_phone_notify_fill)
    val WEBCAM = Tile(R.drawable.ic_set_webcam, Tone.BLUE, R.drawable.ic_set_webcam_fill)

    // Look and feel.
    val THEME = Tile(R.drawable.ic_set_theme, Tone.ORANGE, R.drawable.ic_set_theme_fill)
    val ORIENTATION = Tile(R.drawable.ic_set_rotate, Tone.BLUE, R.drawable.ic_set_rotate_fill)
    val LANGUAGE = Tile(R.drawable.ic_set_globe, Tone.TEAL, R.drawable.ic_set_globe_fill)
    val BACKGROUND = Tile(R.drawable.ic_set_image, Tone.TEAL, R.drawable.ic_set_image_fill)
    val SOUNDS = Tile(R.drawable.ic_volume_up, Tone.BLUE, R.drawable.ic_volume_up_fill)
    val HAPTICS = Tile(R.drawable.ic_set_vibrate, Tone.PURPLE, R.drawable.ic_set_vibrate_fill)
    val HINTS = Tile(R.drawable.ic_set_bulb, Tone.AMBER, R.drawable.ic_set_bulb_fill)
    val REDUCE_MOTION = Tile(R.drawable.ic_set_wind, Tone.TEAL)
    val AIR_MOUSE = Tile(R.drawable.ic_set_air_mouse, Tone.PURPLE, R.drawable.ic_set_air_mouse_fill)

    // Help and About.
    val DOCUMENTATION = Tile(R.drawable.ic_set_docs, Tone.BLUE, R.drawable.ic_set_docs_fill)
    val DISCORD = Tile(R.drawable.ic_discord, Tone.PURPLE)
    val SUPPORT = Tile(R.drawable.ic_set_mail, Tone.TEAL, R.drawable.ic_set_mail_fill)
    val VERSION = Tile(R.drawable.ic_set_version, Tone.GREY)
    val CRASH_LOG = Tile(R.drawable.ic_set_crash, Tone.GREY, R.drawable.ic_set_crash_fill)
    val WHATS_NEW = Tile(R.drawable.ic_set_whats_new, Tone.ORANGE, R.drawable.ic_set_whats_new_fill)
    val UPDATES = Tile(R.drawable.ic_set_download, Tone.BLUE, R.drawable.ic_set_download_fill)
    val AUTO_UPDATE = Tile(R.drawable.ic_set_auto_update, Tone.GREEN, R.drawable.ic_set_auto_update_fill)
    val DATA_USES = Tile(R.drawable.ic_set_shield, Tone.GREEN, R.drawable.ic_set_shield_fill)
    val LICENCES = Tile(R.drawable.ic_set_scale, Tone.GREY)
    val SOURCE = Tile(R.drawable.ic_github, Tone.GREY)

    // Trackpad and dials.
    val HOLD = Tile(R.drawable.ic_set_tap, Tone.ORANGE)
    val POINTER = Tile(R.drawable.ic_set_pointer, Tone.GREEN)
    val SHAPES = Tile(R.drawable.ic_set_shapes, Tone.AMBER, R.drawable.ic_set_shapes_fill)
    val SCROLL = Tile(R.drawable.ic_set_scroll, Tone.BLUE, R.drawable.ic_set_scroll_fill)
    val BLACKOUT = Tile(R.drawable.ic_set_moon, Tone.GREY, R.drawable.ic_set_moon_fill)
    val HIDE_MEDIA = Tile(R.drawable.ic_set_hide_media, Tone.ORANGE, R.drawable.ic_set_hide_media_fill)
    val CORNERS = Tile(R.drawable.ic_set_corners, Tone.BLUE, R.drawable.ic_set_corners_fill)
    val DIAL_FEEL = Tile(R.drawable.ic_set_feel, Tone.ORANGE, R.drawable.ic_set_feel_fill)
    val HIDE = Tile(R.drawable.ic_eye_off, Tone.GREY, R.drawable.ic_eye_off_fill)
    val FLOATING = Tile(R.drawable.ic_set_floating, Tone.TEAL, R.drawable.ic_set_floating_fill)
    val WIDGETS = Tile(R.drawable.ic_set_widgets, Tone.PURPLE, R.drawable.ic_set_widgets_fill)
    val LAYOUT = Tile(R.drawable.ic_set_layout, Tone.BLUE, R.drawable.ic_set_layout_fill)
    val SNAP = Tile(R.drawable.ic_set_snap, Tone.GREEN, R.drawable.ic_set_snap_fill)
    val SIMPLE_DIALS = Tile(R.drawable.ic_set_direction, Tone.ORANGE)
    val REVERSE = Tile(R.drawable.ic_set_reverse, Tone.ORANGE)
    val EACH_DIAL = Tile(R.drawable.ic_set_each_dial, Tone.PURPLE, R.drawable.ic_set_each_dial_fill)
    val PROFILES = Tile(R.drawable.ic_set_profiles, Tone.BLUE, R.drawable.ic_set_profiles_fill)
    val AUTO_PROFILES = Tile(R.drawable.ic_set_auto_profiles, Tone.BLUE, R.drawable.ic_set_auto_profiles_fill)

    // Screens and tools.
    val ICON_SIZE = Tile(R.drawable.ic_set_icon_size, Tone.ORANGE, R.drawable.ic_set_icon_size_fill)
    val LABELS = Tile(R.drawable.ic_set_tag, Tone.AMBER, R.drawable.ic_set_tag_fill)
    val PER_PAGE = Tile(R.drawable.ic_set_grid, Tone.PURPLE, R.drawable.ic_set_grid_fill)
    val ROWS = Tile(R.drawable.ic_set_rows, Tone.GREEN, R.drawable.ic_set_rows_fill)
    val FN_KEYS = Tile(R.drawable.ic_set_fn, Tone.BLUE, R.drawable.ic_set_fn_fill)
    val KEYBOARD_PAD = Tile(R.drawable.ic_set_trackpad, Tone.BLUE, R.drawable.ic_set_trackpad_fill)
    val TEXT_BOX = Tile(R.drawable.ic_set_keyboard, Tone.GREEN, R.drawable.ic_set_keyboard_fill)
    val TEXT_SIZE = Tile(R.drawable.ic_set_type, Tone.TEAL)
    val MEDIA_LAYOUT = Tile(R.drawable.ic_set_transport, Tone.BLUE, R.drawable.ic_set_transport_fill)
    val TO_PHONE = Tile(R.drawable.ic_set_to_phone, Tone.GREEN, R.drawable.ic_set_to_phone_fill)
    val PEN_WIDTH = Tile(R.drawable.ic_tool_pen, Tone.AMBER, R.drawable.ic_tool_pen_fill)
    val PEN_OPACITY = Tile(R.drawable.ic_set_opacity, Tone.PURPLE, R.drawable.ic_set_opacity_fill)
    val LASER_SIZE = Tile(R.drawable.ic_set_laser_size, Tone.AMBER, R.drawable.ic_set_laser_size_fill)
    val LASER = Tile(R.drawable.ic_set_laser, Tone.GREEN, R.drawable.ic_set_laser_fill)
    val VOLUME_KEYS = Tile(R.drawable.ic_set_volume_keys, Tone.PURPLE, R.drawable.ic_set_volume_keys_fill)

    /** One icon for each overlay switch, so no two rows of the Overlays page show the same one. */
    fun overlay(overlay: Overlay): Tile =
        when (overlay) {
            Overlay.CLOCK -> {
                Tile(R.drawable.ic_set_clock, Tone.ORANGE, R.drawable.ic_set_clock_fill)
            }

            Overlay.STATS -> {
                Tile(R.drawable.ic_set_stats, Tone.GREY, R.drawable.ic_set_stats_fill)
            }

            Overlay.NETWORK -> {
                Tile(R.drawable.ic_set_network, Tone.GREEN)
            }

            Overlay.NOW_PLAYING -> {
                Tile(R.drawable.ic_music, Tone.PURPLE, R.drawable.ic_music_fill)
            }

            Overlay.TRANSPORT -> {
                Tile(R.drawable.ic_set_transport, Tone.BLUE, R.drawable.ic_set_transport_fill)
            }

            Overlay.AI -> {
                Tile(R.drawable.ic_set_ai_usage, Tone.AMBER, R.drawable.ic_set_ai_usage_fill)
            }
        }
}
