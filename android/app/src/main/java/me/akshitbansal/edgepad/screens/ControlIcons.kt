package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import me.akshitbansal.edgepad.R

/**
 * A Controls tile's icon: its lines in the ink, with the [accent] part and a light [fill] of its shape in the accent.
 * [fillAlpha] is out of 255; Send's dart is the one filled whole.
 */
enum class ControlArt(
    val line: Int,
    val fill: Int,
    val accent: Int,
    val fillAlpha: Int = CONTROL_FILL_ALPHA,
) {
    KEYBOARD(R.drawable.ic_set_keyboard, R.drawable.ic_set_keyboard_fill, R.drawable.ic_set_keyboard_accent),
    GAMEPAD(R.drawable.ic_set_gamepad, R.drawable.ic_set_gamepad_fill, R.drawable.ic_set_gamepad_accent),
    MACROS(R.drawable.ic_macro, R.drawable.ic_macro_fill, R.drawable.ic_macro_accent),
    PRESENTER(R.drawable.ic_set_presenter, R.drawable.ic_set_presenter_fill, R.drawable.ic_set_presenter_accent),
    CAPTURE(R.drawable.ic_set_camera, R.drawable.ic_set_camera_fill, R.drawable.ic_set_camera_accent),
    ANNOTATE(R.drawable.ic_annotate, R.drawable.ic_annotate_fill, R.drawable.ic_annotate_accent),
    DISPLAY(R.drawable.ic_displays, R.drawable.ic_displays_fill, R.drawable.ic_displays_accent),
    WEBCAM(R.drawable.ic_webcam, R.drawable.ic_webcam_fill, R.drawable.ic_webcam_accent),
    SECOND_SCREEN(R.drawable.ic_second_screen, R.drawable.ic_second_screen_fill, R.drawable.ic_second_screen_accent),
    CLIPBOARD(R.drawable.ic_clipboard, 0, R.drawable.ic_clipboard_accent),
    SYSTEM(R.drawable.ic_system, R.drawable.ic_system_fill, R.drawable.ic_system_accent),
    DEVELOPER(R.drawable.ic_set_code, R.drawable.ic_set_code_fill, R.drawable.ic_set_code_accent),
    POWER(R.drawable.ic_power, 0, R.drawable.ic_power_accent),
    SEND(R.drawable.ic_send, R.drawable.ic_send_fill, R.drawable.ic_send_accent, OPAQUE_ALPHA),
}

private const val CONTROL_FILL_ALPHA = 77
private const val OPAQUE_ALPHA = 255

/** [art] in the [ink] and the [accent]; a fill filled whole belongs to the ink. */
fun controlIcon(
    context: Context,
    art: ControlArt,
    ink: Int,
    accent: Int,
): Drawable {
    val layers = ArrayList<Drawable>()
    if (art.fill != 0) {
        val whole = art.fillAlpha == OPAQUE_ALPHA
        layers += context.tinted(art.fill, if (whole) ink else accent).apply { alpha = art.fillAlpha }
    }
    layers += context.tinted(art.line, ink)
    layers += context.tinted(art.accent, accent)
    return LayerDrawable(layers.toTypedArray())
}
