package me.akshitbansal.edgepad.hid

/**
 * The bytes a Bluetooth host reads from the phone acting as its keyboard and mouse. Pure, so every table is tested on
 * the JVM. One report descriptor with three reports: a keyboard (id [KEYBOARD]: modifiers, a reserved byte and six
 * keys), a mouse (id [MOUSE]: three buttons, x, y, wheel and horizontal pan, each -127..127) and consumer control
 * (id [CONSUMER]: one 16-bit usage, 0 for none). US layout only; the boot protocol is not offered.
 *
 * Keys are named by the Windows virtual-key code the rest of the app uses ([usageOf]), so text becomes the same codes
 * the on-screen keyboard sends ([strokeOf]) before it becomes HID usages.
 */
object HidReports {
    const val KEYBOARD = 1
    const val MOUSE = 2
    const val CONSUMER = 3

    /** The left Shift bit of the keyboard report's modifier byte. */
    const val SHIFT = 0x02

    const val PLAY_PAUSE = 0xCD
    const val NEXT = 0xB5
    const val PREVIOUS = 0xB6
    const val VOLUME_UP = 0xE9
    const val VOLUME_DOWN = 0xEA
    const val MUTE = 0xE2

    /** The most one relative axis moves in one report. */
    const val AXIS_MAX = 127

    val DESCRIPTOR: ByteArray =
        hex(
            // Keyboard, report 1: eight modifier bits, a reserved byte, six keys.
            "05 01 09 06 A1 01 85 01",
            "05 07 19 E0 29 E7 15 00 25 01 75 01 95 08 81 02",
            "95 01 75 08 81 01",
            "95 06 75 08 15 00 25 65 05 07 19 00 29 65 81 00",
            "C0",
            // Mouse, report 2: three buttons and five bits of padding, then x, y, wheel and horizontal pan.
            "05 01 09 02 A1 01 85 02 09 01 A1 00",
            "05 09 19 01 29 03 15 00 25 01 95 03 75 01 81 02",
            "95 01 75 05 81 03",
            "05 01 09 30 09 31 09 38 15 81 25 7F 75 08 95 03 81 06",
            "05 0C 0A 38 02 15 81 25 7F 75 08 95 01 81 06",
            "C0 C0",
            // Consumer control, report 3: one 16-bit usage.
            "05 0C 09 01 A1 01 85 03",
            "15 00 26 FF 03 19 00 2A FF 03 75 10 95 01 81 00",
            "C0",
        )

    /** One key press as typed: a virtual-key code and whether Shift is held for it. */
    data class Stroke(
        val code: Int,
        val shift: Boolean,
    )

    /** The keyboard report holding [usage] down, with Shift when [shift]. */
    fun keyDown(
        usage: Int,
        shift: Boolean,
    ): ByteArray = byteArrayOf((if (shift) SHIFT else 0).toByte(), 0, usage.toByte(), 0, 0, 0, 0, 0)

    /** The keyboard report with every key and modifier up. */
    fun keysUp(): ByteArray = ByteArray(KEY_REPORT_SIZE)

    /** The mouse report: [buttons] bit 0 left, 1 right, 2 middle; each axis is clamped to -127..127. */
    fun mouse(
        buttons: Int,
        dx: Int,
        dy: Int,
        wheel: Int,
        pan: Int,
    ): ByteArray = byteArrayOf(buttons.toByte(), axis(dx), axis(dy), axis(wheel), axis(pan))

    /** The consumer-control report for [usage], little-endian; 0 lets go. */
    fun consumer(usage: Int): ByteArray = byteArrayOf((usage and BYTE).toByte(), ((usage shr BITS) and BYTE).toByte())

    /** The HID keyboard usage of a Windows virtual-key code, or null for a key this keyboard does not have. */
    fun usageOf(code: Int): Int? =
        when (code) {
            in VK_A..VK_Z -> USAGE_A + code - VK_A
            VK_0 -> USAGE_0
            in VK_1..VK_9 -> USAGE_1 + code - VK_1
            else -> KEYS[code]
        }

    /** How [codePoint] is typed on a US keyboard, or null when it cannot be: anything outside printable ASCII. */
    fun strokeOf(codePoint: Int): Stroke? {
        if (codePoint < 0 || codePoint > Char.MAX_VALUE.code) return null
        val c = codePoint.toChar()
        val shifted = SHIFTED_DIGITS.indexOf(c)
        return when {
            c in 'a'..'z' -> Stroke(VK_A + (c - 'a'), false)
            c in 'A'..'Z' -> Stroke(VK_A + (c - 'A'), true)
            c in '0'..'9' -> Stroke(VK_0 + (c - '0'), false)
            shifted >= 0 -> Stroke(VK_0 + shifted, true)
            c in PLAIN -> Stroke(PLAIN.getValue(c), false)
            c in SHIFTED -> Stroke(SHIFTED.getValue(c), true)
            else -> null
        }
    }

    private fun axis(value: Int): Byte = value.coerceIn(-AXIS_MAX, AXIS_MAX).toByte()

    private fun hex(vararg lines: String): ByteArray =
        lines
            .joinToString(" ")
            .split(' ')
            .map { it.toInt(HEX).toByte() }
            .toByteArray()

    private const val KEY_REPORT_SIZE = 8
    private const val BYTE = 0xFF
    private const val BITS = 8
    private const val HEX = 16

    private const val VK_A = 0x41
    private const val VK_Z = 0x5A
    private const val VK_0 = 0x30
    private const val VK_1 = 0x31
    private const val VK_9 = 0x39
    private const val USAGE_A = 0x04
    private const val USAGE_1 = 0x1E
    private const val USAGE_0 = 0x27

    /** Shift and the digit keys 0 to 9, in that order. */
    private const val SHIFTED_DIGITS = ")!@#$%^&*("

    /** Virtual-key code to HID usage for everything that is not a letter or a digit. */
    private val KEYS =
        mapOf(
            // Enter, Esc, Backspace, Tab, Space.
            0x0D to 0x28,
            0x1B to 0x29,
            0x08 to 0x2A,
            0x09 to 0x2B,
            0x20 to 0x2C,
            // The punctuation keys, by the character each types unshifted: - = [ ] \ ; ' ` , . /
            0xBD to 0x2D,
            0xBB to 0x2E,
            0xDB to 0x2F,
            0xDD to 0x30,
            0xDC to 0x31,
            0xBA to 0x33,
            0xDE to 0x34,
            0xC0 to 0x35,
            0xBC to 0x36,
            0xBE to 0x37,
            0xBF to 0x38,
            // Delete, then the arrows: right, left, down, up.
            0x2E to 0x4C,
            0x27 to 0x4F,
            0x25 to 0x50,
            0x28 to 0x51,
            0x26 to 0x52,
        )

    /** Characters typed without Shift, by the key that types them. */
    private val PLAIN =
        mapOf(
            '\n' to 0x0D,
            '\t' to 0x09,
            '\b' to 0x08,
            ' ' to 0x20,
            '-' to 0xBD,
            '=' to 0xBB,
            '[' to 0xDB,
            ']' to 0xDD,
            '\\' to 0xDC,
            ';' to 0xBA,
            '\'' to 0xDE,
            '`' to 0xC0,
            ',' to 0xBC,
            '.' to 0xBE,
            '/' to 0xBF,
        )

    /** Characters typed with Shift held. */
    private val SHIFTED =
        mapOf(
            '_' to 0xBD,
            '+' to 0xBB,
            '{' to 0xDB,
            '}' to 0xDD,
            '|' to 0xDC,
            ':' to 0xBA,
            '"' to 0xDE,
            '~' to 0xC0,
            '<' to 0xBC,
            '>' to 0xBE,
            '?' to 0xBF,
        )
}

/**
 * What a relative axis still owes the host. A move bigger than one report can say is sent as several: [take] gives
 * the most one report holds, in whole [step]s, and keeps the remainder for the next.
 */
class AxisCarry(
    private val step: Int = 1,
) {
    private var owed = 0

    fun add(amount: Int) {
        owed += amount
    }

    fun take(): Int {
        val out = (owed / step).coerceIn(-HidReports.AXIS_MAX, HidReports.AXIS_MAX)
        owed -= out * step
        return out
    }
}
