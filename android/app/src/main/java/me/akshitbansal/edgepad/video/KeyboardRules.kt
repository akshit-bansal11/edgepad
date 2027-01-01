package me.akshitbansal.edgepad.video

import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent

// Which way typing from the laptop reaches a field, and what a key is there. Pure but for [press].

/** Below Android 13, and only while Edgepad's own keyboard is the chosen one and has a field. */
fun throughKeyboard(
    sdk: Int,
    chosen: Boolean,
    field: Boolean,
): Boolean = sdk < Build.VERSION_CODES.TIRAMISU && chosen && field

enum class KeyboardMove { TAKE, LEAVE, NOTHING }

/**
 * What a change in whether a share with control is live does to the keyboard. It is taken only as control starts, so
 * a person who switched away is not switched back.
 */
fun keyboardMove(
    was: Boolean,
    live: Boolean,
): KeyboardMove =
    when {
        !live -> KeyboardMove.LEAVE
        !was -> KeyboardMove.TAKE
        else -> KeyboardMove.NOTHING
    }

/** What one key does in a text field. */
sealed interface Stroke {
    data class Commit(
        val text: String,
    ) : Stroke

    /** The field's own action, such as Search or Send. */
    data class Action(
        val id: Int,
    ) : Stroke

    data class Menu(
        val id: Int,
    ) : Stroke

    data class Press(
        val code: Int,
        val meta: Int,
    ) : Stroke
}

/** Null for the keys that are not a field's. [imeOptions] is the field's, null when it did not say. */
fun strokeFor(
    input: ControlInput.Key,
    imeOptions: Int?,
): Stroke? {
    var meta = 0
    if (input.shift) meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
    if (input.ctrl) meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON

    fun press(code: Int) = Stroke.Press(code, meta)
    return when (input.key) {
        LaptopKey.ENTER -> enterStroke(input.shift, imeOptions)
        LaptopKey.BACKSPACE -> press(KeyEvent.KEYCODE_DEL)
        LaptopKey.DELETE -> press(KeyEvent.KEYCODE_FORWARD_DEL)
        LaptopKey.LEFT -> press(KeyEvent.KEYCODE_DPAD_LEFT)
        LaptopKey.RIGHT -> press(KeyEvent.KEYCODE_DPAD_RIGHT)
        LaptopKey.UP -> press(KeyEvent.KEYCODE_DPAD_UP)
        LaptopKey.DOWN -> press(KeyEvent.KEYCODE_DPAD_DOWN)
        LaptopKey.TAB -> press(KeyEvent.KEYCODE_TAB)
        LaptopKey.LINE_START -> press(KeyEvent.KEYCODE_MOVE_HOME)
        LaptopKey.LINE_END -> press(KeyEvent.KEYCODE_MOVE_END)
        LaptopKey.SELECT_ALL -> Stroke.Menu(android.R.id.selectAll)
        LaptopKey.COPY -> Stroke.Menu(android.R.id.copy)
        LaptopKey.CUT -> Stroke.Menu(android.R.id.cut)
        LaptopKey.BACK, LaptopKey.HOME, LaptopKey.RECENTS, LaptopKey.NOTIFICATIONS -> null
    }
}

/** The field being typed in: the accessibility service's connection to it, or the keyboard's. */
internal interface Editing {
    val imeOptions: Int?

    fun commit(text: String)

    fun send(event: KeyEvent)

    fun action(id: Int)

    fun menu(id: Int)
}

internal fun Editing.press(input: ControlInput.Key) {
    when (val stroke = strokeFor(input, imeOptions) ?: return) {
        is Stroke.Commit -> {
            commit(stroke.text)
        }

        is Stroke.Action -> {
            action(stroke.id)
        }

        is Stroke.Menu -> {
            menu(stroke.id)
        }

        is Stroke.Press -> {
            val now = SystemClock.uptimeMillis()
            send(KeyEvent(now, now, KeyEvent.ACTION_DOWN, stroke.code, 0, stroke.meta))
            send(KeyEvent(now, now, KeyEvent.ACTION_UP, stroke.code, 0, stroke.meta))
        }
    }
}

// Shift asks for a new line whatever the field would do.
private fun enterStroke(
    shift: Boolean,
    imeOptions: Int?,
): Stroke {
    val action = imeOptions?.let { enterAction(it) }?.takeUnless { shift }
    return if (action == null) Stroke.Commit("\n") else Stroke.Action(action)
}
