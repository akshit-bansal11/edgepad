package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.surface.Overlay

/** The fill of a settings row's icon tile; each is a colour token with a light and a dark value. */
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

/** A settings row's own icon: a white [icon] on a rounded tile of [tone]. */
class Tile(
    val icon: Int,
    val tone: Tone,
)

/** Every settings row's tile, so a row's icon is named once and a page cannot drift from the page it came from. */
object Tiles {
    // The top level of Settings.
    val DEVICES = Tile(R.drawable.ic_laptop, Tone.BLUE)
    val CONNECTION = Tile(R.drawable.ic_set_link, Tone.GREEN)
    val SCREENS = Tile(R.drawable.ic_set_grid, Tone.PURPLE)
    val APPEARANCE = Tile(R.drawable.ic_set_palette, Tone.ORANGE)
    val FEEDBACK = Tile(R.drawable.ic_set_hand, Tone.TEAL)
    val GUIDE = Tile(R.drawable.ic_set_book, Tone.AMBER)
    val ADVANCED = Tile(R.drawable.ic_set_code, Tone.GREY)
    val ABOUT = Tile(R.drawable.ic_set_info, Tone.GREY)

    // Screens.
    val TRACKPAD = Tile(R.drawable.ic_set_trackpad, Tone.BLUE)
    val CONTROLS = Tile(R.drawable.ic_controls, Tone.PURPLE)
    val KEYBOARD = Tile(R.drawable.ic_set_keyboard, Tone.ORANGE)
    val GAMEPAD = Tile(R.drawable.ic_set_gamepad, Tone.GREEN)
    val MACROS = Tile(R.drawable.ic_macro, Tone.AMBER)
    val CAPTURE = Tile(R.drawable.ic_set_camera, Tone.TEAL)
    val PRESENTER = Tile(R.drawable.ic_set_presenter, Tone.GREY)

    // Connection and Appearance.
    val RECONNECT = Tile(R.drawable.ic_refresh_cw, Tone.GREEN)
    val STAY = Tile(R.drawable.ic_set_pin, Tone.BLUE)
    val CLIPBOARD = Tile(R.drawable.ic_clipboard, Tone.ORANGE)
    val NOTIFY = Tile(R.drawable.ic_set_bell, Tone.PURPLE)
    val THEME = Tile(R.drawable.ic_set_sun, Tone.ORANGE)
    val ORIENTATION = Tile(R.drawable.ic_set_rotate, Tone.BLUE)
    val LANGUAGE = Tile(R.drawable.ic_set_globe, Tone.TEAL)

    // Feedback & input.
    val SOUNDS = Tile(R.drawable.ic_volume_up, Tone.BLUE)
    val HAPTICS = Tile(R.drawable.ic_set_vibrate, Tone.PURPLE)
    val HINTS = Tile(R.drawable.ic_set_bulb, Tone.AMBER)
    val REDUCE_MOTION = Tile(R.drawable.ic_set_wind, Tone.TEAL)
    val AUTO_LOCK = Tile(R.drawable.ic_lock, Tone.GREEN)

    // Guide & help, Advanced and About.
    val DOCUMENTATION = Tile(R.drawable.ic_file, Tone.BLUE)
    val DISCORD = Tile(R.drawable.ic_discord, Tone.PURPLE)
    val SUPPORT = Tile(R.drawable.ic_set_mail, Tone.TEAL)
    val VERSION = Tile(R.drawable.ic_set_info, Tone.GREY)
    val CRASH_LOG = Tile(R.drawable.ic_file, Tone.GREY)
    val WHATS_NEW = Tile(R.drawable.ic_set_sparkles, Tone.ORANGE)
    val UPDATES = Tile(R.drawable.ic_set_download, Tone.BLUE)
    val AUTO_UPDATE = Tile(R.drawable.ic_refresh_cw, Tone.GREEN)
    val DATA_USES = Tile(R.drawable.ic_set_shield, Tone.GREEN)
    val LICENCES = Tile(R.drawable.ic_set_scale, Tone.GREY)
    val SOURCE = Tile(R.drawable.ic_github, Tone.GREY)

    // The Trackpad's own page.
    val CORNERS = Tile(R.drawable.ic_set_corners, Tone.BLUE)
    val PROFILES = Tile(R.drawable.ic_set_layers, Tone.PURPLE)
    val DIAL_FEEL = Tile(R.drawable.ic_sliders_horizontal, Tone.ORANGE)
    val HIDE = Tile(R.drawable.ic_eye_off, Tone.GREY)
    val FLOATING = Tile(R.drawable.ic_set_cube, Tone.TEAL)
    val POINTER = Tile(R.drawable.ic_set_pointer, Tone.GREEN)
    val HOLD = Tile(R.drawable.ic_set_tap, Tone.ORANGE)
    val SHAPES = Tile(R.drawable.ic_set_shapes, Tone.AMBER)
    val WIDGETS = Tile(R.drawable.ic_set_widgets, Tone.PURPLE)
    val MEDIA_LAYOUT = Tile(R.drawable.ic_set_media, Tone.ORANGE)
    val BACKGROUND = Tile(R.drawable.ic_set_image, Tone.TEAL)
    val BLACKOUT = Tile(R.drawable.ic_set_moon, Tone.GREY)

    // The other screens' pages.
    val LAYOUT = Tile(R.drawable.ic_sliders_horizontal, Tone.GREEN)
    val LABELS = Tile(R.drawable.ic_set_tag, Tone.AMBER)
    val SCROLL = Tile(R.drawable.ic_set_scroll, Tone.BLUE)
    val SPLIT = Tile(R.drawable.ic_set_split, Tone.PURPLE)
    val SNAP = Tile(R.drawable.ic_set_target, Tone.GREEN)
    val SIMPLE_DIALS = Tile(R.drawable.ic_set_gauge, Tone.ORANGE)
    val PHONE = Tile(R.drawable.ic_smartphone, Tone.TEAL)
    val LASER = Tile(R.drawable.ic_set_laser, Tone.GREEN)
    val VOLUME_KEYS = Tile(R.drawable.ic_volume_up, Tone.PURPLE)
    val AUTO_PROFILES = Tile(R.drawable.ic_set_user, Tone.BLUE)
    val AIR_MOUSE = Tile(R.drawable.ic_set_cube, Tone.PURPLE)
    val ALL_SETTINGS = Tile(R.drawable.ic_settings, Tone.GREY)
    val DIALS = Tile(R.drawable.ic_set_gauge, Tone.ORANGE)
    val DISPLAY = Tile(R.drawable.ic_set_widgets, Tone.PURPLE)
    val FN_KEYS = Tile(R.drawable.ic_set_keyboard, Tone.BLUE)
    val TEXT_SIZE = Tile(R.drawable.ic_set_type, Tone.TEAL)
    val LASER_SIZE = Tile(R.drawable.ic_set_size, Tone.AMBER)
    val ICON_SIZE = Tile(R.drawable.ic_set_size, Tone.ORANGE)
    val PER_PAGE = Tile(R.drawable.ic_set_grid, Tone.PURPLE)
    val ROWS = Tile(R.drawable.ic_set_split, Tone.GREEN)
    val PEN_WIDTH = Tile(R.drawable.ic_tool_pen, Tone.BLUE)
    val PEN_OPACITY = Tile(R.drawable.ic_set_layers, Tone.PURPLE)

    /** One tile for each overlay switch, so no two rows of the Widgets page show the same icon. */
    fun overlay(overlay: Overlay): Tile =
        when (overlay) {
            Overlay.CLOCK -> {
                Tile(R.drawable.ic_set_sun, Tone.ORANGE)
            }

            Overlay.STATS -> {
                Tile(R.drawable.ic_set_terminal, Tone.GREY)
            }

            Overlay.NETWORK -> {
                Tile(R.drawable.ic_set_globe, Tone.TEAL)
            }

            Overlay.NOW_PLAYING -> {
                Tile(R.drawable.ic_music, Tone.PURPLE)
            }

            Overlay.TRANSPORT -> {
                Tile(R.drawable.ic_play, Tone.BLUE)
            }

            Overlay.AI -> {
                Tile(R.drawable.ic_set_sparkles, Tone.AMBER)
            }
        }
}
