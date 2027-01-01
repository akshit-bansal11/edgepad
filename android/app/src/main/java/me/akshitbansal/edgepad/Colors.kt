package me.akshitbansal.edgepad

import kotlin.math.pow

/** The three colour channels of an ARGB int, without its alpha: the mask every painter ands a colour with. */
internal const val RGB_MASK = 0x00FFFFFF

/** Where an ARGB int's alpha starts: `alpha shl ALPHA_SHIFT` puts an alpha byte in place. */
internal const val ALPHA_SHIFT = 24

/** An ARGB int's alpha at full: `OPAQUE or rgb` makes a colour from its three channels. */
internal const val OPAQUE = 0xFF shl ALPHA_SHIFT

/**
 * The themes' colours as constants, for what is drawn in one look whatever the app's theme (the opening, the
 * trackpad's overlays) or picks by its own background. res/values(-night)/colors.xml hold the same values for
 * [Palette].
 */
object ThemeColours {
    const val DARK_INK = 0xFFF2F3F5.toInt()
    const val DARK_DIM = 0xFF9A9CA3.toInt()
    const val DARK_ACCENT = 0xFF4DA3FF.toInt()
    const val DARK_ON_ACCENT = 0xFF0B1A2E.toInt()
    const val LIGHT_ACCENT = 0xFF0068D6.toInt()
    const val DARK_DANGER = 0xFFFF6961.toInt()
    const val LIGHT_DANGER = 0xFFD70015.toInt()
}

/** What a mark or a control needs against what is behind it (WCAG 2.2 SC 1.4.11). */
internal const val MARK_RATIO = 3.0

private const val WHITE_ARGB = -1

/** WCAG relative luminance of [argb]'s colour; its alpha is not read. Plain Kotlin, so a JVM test runs it. */
internal fun luminance(argb: Int): Double {
    fun channel(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF) / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}

/** The WCAG contrast ratio of two opaque colours, 1 to 21. */
internal fun contrast(
    a: Int,
    b: Int,
): Double {
    val x = luminance(a)
    val y = luminance(b)
    return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
}

/** [top], at its own alpha, as it shows on the opaque [ground]. */
internal fun over(
    top: Int,
    ground: Int,
): Int {
    val alpha = top ushr ALPHA_SHIFT

    fun mix(shift: Int): Int {
        val t = (top shr shift) and 0xFF
        val g = (ground shr shift) and 0xFF
        return (t * alpha + g * (255 - alpha) + 127) / 255 shl shift
    }
    return OPAQUE or mix(16) or mix(8) or mix(0)
}

/** Whether [colour] is at least 3:1 against every one of [grounds]. */
internal fun readsOn(
    colour: Int,
    grounds: IntArray,
): Boolean = grounds.all { contrast(colour, it) >= MARK_RATIO }

/** White or black: the one whose weakest ratio over [grounds] is the higher. */
internal fun blackOrWhite(grounds: IntArray): Int {
    val white = grounds.minOf { contrast(WHITE_ARGB, it) }
    val black = grounds.minOf { contrast(OPAQUE, it) }
    return if (white >= black) WHITE_ARGB else OPAQUE
}

/** Black at 35%: the scrim behind an open sheet, and a lifted box's shadow. */
internal const val SHADE = 0x59000000

/** 60% of opaque, as an alpha byte in place: `ink and RGB_MASK or DIM_ALPHA` is dimmed ink, 4.5:1 on either theme. */
internal const val DIM_ALPHA = 0x99000000.toInt()
