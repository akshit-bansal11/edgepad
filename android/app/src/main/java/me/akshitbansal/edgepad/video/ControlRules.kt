package me.akshitbansal.edgepad.video

import android.os.Build
import android.view.Surface
import android.view.inputmethod.EditorInfo
import me.akshitbansal.edgepad.protocol.MediaWire
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

// What input from the laptop means and when it is taken. Pure: LaptopControlService does the doing.

private const val U16 = 0xFFFF
private const val SAME_SHAPE = 0.02f

/** In the order of the wire's state byte. */
enum class Press { UP, DOWN, MOVE, CANCEL }

/** In the order of the wire's key byte, which starts at 1. */
enum class LaptopKey {
    BACK,
    HOME,
    RECENTS,
    ENTER,
    BACKSPACE,
    DELETE,
    LEFT,
    RIGHT,
    UP,
    DOWN,
    TAB,
    LINE_START,
    LINE_END,
    SELECT_ALL,
    COPY,
    CUT,
    NOTIFICATIONS,
}

/** One input record. [x] and [y] are 0 to 65535 across the picture. */
sealed interface ControlInput {
    data class Pointer(
        val press: Press,
        val x: Int,
        val y: Int,
    ) : ControlInput

    data class Scroll(
        val x: Int,
        val y: Int,
        val dx: Int,
        val dy: Int,
    ) : ControlInput

    data class Text(
        val text: String,
    ) : ControlInput

    data class Key(
        val key: LaptopKey,
        val shift: Boolean,
        val ctrl: Boolean,
    ) : ControlInput

    companion object {
        /** A POINTER, SCROLL, TEXT or KEY record that [MediaWire.read] accepted. */
        fun of(record: MediaWire.Record): ControlInput {
            val bytes = ByteBuffer.wrap(record.payload).order(ByteOrder.LITTLE_ENDIAN)

            fun u16() = bytes.short.toInt() and U16
            return when (record.type) {
                MediaWire.POINTER -> {
                    Pointer(Press.entries[bytes.get().toInt()], u16(), u16())
                }

                MediaWire.SCROLL -> {
                    Scroll(u16(), u16(), bytes.short.toInt(), bytes.short.toInt())
                }

                MediaWire.TEXT -> {
                    Text(record.payload.toString(Charsets.UTF_8))
                }

                else -> {
                    val key = LaptopKey.entries[bytes.get().toInt() - 1]
                    val mods = bytes.get().toInt()
                    Key(key, mods and 1 != 0, mods and 2 != 0)
                }
            }
        }
    }
}

/** Input is acted on only while every one of these holds; asked again for each record. */
data class ControlGate(
    val switchOn: Boolean,
    val shareLive: Boolean,
    /** The record came on the running share's own media socket. */
    val ownSocket: Boolean,
    val trusted: Boolean,
    val unlocked: Boolean,
    /** The share was asked for as the whole screen, so nothing typed reaches what is not shown. */
    val wholeScreen: Boolean,
    /** Android says the captured content is on the screen. */
    val visible: Boolean,
    /** Edgepad shows no consent surface ([Consents]) that takes the whole screen. */
    val noQuestion: Boolean,
    /** A setting that gives a laptop more is shown. Touches on it are [Box.crosses]'s to refuse; keys are here. */
    val settingShown: Boolean,
    /** The link the share belongs to still stands. */
    val alive: Boolean,
    /** The first CONFIG has been sent: before it the laptop has seen no picture. */
    val configured: Boolean,
) {
    /** The name of what refuses [input], for the log; null when nothing does. */
    fun closedBy(input: ControlInput): String? =
        when {
            !switchOn -> "switch off"
            !shareLive -> "share not live"
            !ownSocket -> "other socket"
            !trusted -> "not trusted"
            !unlocked -> "locked"
            !wholeScreen -> "not the whole screen"
            !visible -> "not visible"
            !alive -> "link gone"
            !configured -> "not configured"
            leaves(input) -> null
            !noQuestion -> "question"
            settingShown && !edits(input) -> "setting key"
            else -> null
        }

    fun allows(input: ControlInput): Boolean = closedBy(input) == null

    /** Acts on [input], or ends what is running: a finger is never left down behind a closed gate. */
    fun pass(
        input: ControlInput,
        act: (ControlInput) -> Unit,
        release: () -> Unit,
    ) {
        if (allows(input)) act(input) else release()
    }

    // Back, Home, Recents and Notifications only take the phone away from a question.
    private fun leaves(input: ControlInput): Boolean =
        input is ControlInput.Key &&
            (
                input.key == LaptopKey.BACK || input.key == LaptopKey.HOME || input.key == LaptopKey.RECENTS ||
                    input.key == LaptopKey.NOTIFICATIONS
            )

    // Beside a setting: what only touches and edits the focused field, so the settings search can be typed in. No
    // guarded setting is a field, and no other key may reach a focused switch.
    private fun edits(input: ControlInput): Boolean =
        input !is ControlInput.Key || input.key == LaptopKey.ENTER || input.key == LaptopKey.BACKSPACE
}

/** A rectangle on the display, in its pixels. */
data class Box(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    /** Whether a finger going straight [from] one place [to] another touches this, edges included. */
    fun crosses(
        from: Dot,
        to: Dot,
    ): Boolean {
        var near = 0f
        var far = 1f

        fun clip(
            start: Float,
            end: Float,
            low: Float,
            high: Float,
        ): Boolean {
            val run = end - start
            if (run == 0f) return start in low..high
            val a = (low - start) / run
            val b = (high - start) / run
            near = maxOf(near, minOf(a, b))
            far = minOf(far, maxOf(a, b))
            return near <= far
        }
        return clip(from.x, to.x, left, right) && clip(from.y, to.y, top, bottom)
    }
}

/** Whether a magnifier at [scale] moves what is seen. Null, a scale Android did not tell, counts as one that does. */
fun magnified(scale: Float?): Boolean = scale == null || scale > 1f

private const val QUIET_MS = 1000L

/** At most one line a second for each reason. */
class Quiet(
    private val now: () -> Long,
) {
    private val last = HashMap<String, Long>()

    fun due(reason: String): Boolean {
        val at = now()
        val before = last[reason]
        if (before != null && at - before < QUIET_MS) return false
        last[reason] = at
        return true
    }
}

/**
 * Whether a share asked for now is of the whole screen. Before Android 14 every share is; from 14 it is asked for as
 * one only while control is on, since a person may otherwise choose one app.
 */
fun asksWholeScreen(
    sdk: Int,
    controlOn: Boolean,
): Boolean = sdk < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || controlOn

/** The switch shows on only when Edgepad's [wanted] and Android's own switch [granted] both are. */
fun controlSwitchShown(
    wanted: Boolean,
    granted: Boolean,
): Boolean = wanted && granted

/** Whether [setting], Android's colon-separated list of enabled accessibility services, names this one. */
fun serviceListed(
    setting: String?,
    packageName: String,
    className: String,
): Boolean =
    setting.orEmpty().split(':').any { entry ->
        val name = entry.substringAfter('/', "")
        val full = if (name.startsWith(".")) packageName + name else name
        entry.substringBefore('/') == packageName && full == className
    }

/** The panel's natural size, turned as the screen is now. */
fun turned(
    width: Int,
    height: Int,
    rotation: Int,
): Pair<Int, Int> =
    if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
        height to width
    } else {
        width to height
    }

/** A place on the display, in its pixels. */
data class Dot(
    val x: Float,
    val y: Float,
)

/** Where 0 to 65535 across the picture lands on a display of [width] by [height] that the picture shows whole. */
fun screenDot(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
): Dot = Dot(x.toFloat() / U16 * (width - 1), y.toFloat() / U16 * (height - 1))

/**
 * Whether what is captured has the display's shape. One shared app (Android 14) may not, and where its window sits
 * is not told, so a place in that picture cannot be found on the display.
 */
fun samePicture(
    captured: Pair<Int, Int>,
    screen: Pair<Int, Int>,
): Boolean {
    val (width, height) = captured
    val (across, down) = screen
    if (width <= 0 || height <= 0 || across <= 0 || down <= 0) return false
    val shape = width.toFloat() / height
    return abs(shape - across.toFloat() / down) <= shape * SAME_SHAPE
}

/** The field's own action for Enter, or null when Enter should make a new line. */
fun enterAction(imeOptions: Int): Int? {
    if (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return null
    val action = imeOptions and EditorInfo.IME_MASK_ACTION
    return action.takeIf { it != EditorInfo.IME_ACTION_NONE && it != EditorInfo.IME_ACTION_UNSPECIFIED }
}

/** A text field's content and selection, for the Android versions that only let the whole text be set. */
data class Field(
    val text: String,
    val start: Int,
    val end: Int,
) {
    private val from = minOf(start, end).coerceIn(0, text.length)
    private val to = maxOf(start, end).coerceIn(0, text.length)

    /** [typed] in place of the selection, the cursor after it. */
    fun type(typed: String): Field {
        val at = from + typed.length
        return Field(text.substring(0, from) + typed + text.substring(to), at, at)
    }

    /** Backspace, or Delete when [forward]: the selection, else one whole character. Null when nothing is there. */
    fun erase(forward: Boolean): Field? {
        if (from != to) return type("")
        if (if (forward) to == text.length else from == 0) return null
        val other = text.offsetByCodePoints(from, if (forward) 1 else -1)
        return Field(text, other, from).type("")
    }

    /** The cursor at the start or [end] of its line, keeping the far side of the selection when [extend]. */
    fun lineEdge(
        toEnd: Boolean,
        extend: Boolean,
    ): Field {
        val edge =
            if (toEnd) {
                text.indexOf('\n', to).takeIf { it >= 0 } ?: text.length
            } else {
                text.lastIndexOf('\n', from - 1).takeIf { from > 0 }?.plus(1) ?: 0
            }
        return when {
            !extend -> Field(text, edge, edge)
            toEnd -> Field(text, from, edge)
            else -> Field(text, edge, to)
        }
    }
}
