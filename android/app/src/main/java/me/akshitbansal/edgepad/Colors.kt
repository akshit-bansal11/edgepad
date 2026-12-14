package me.akshitbansal.edgepad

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
}

/** Black at 35%: the scrim behind an open sheet, and a lifted box's shadow. */
internal const val SHADE = 0x59000000

/** 55% of opaque, as an alpha byte in place: `ink and RGB_MASK or DIM_ALPHA` is dimmed ink. */
internal const val DIM_ALPHA = 0x8C000000.toInt()
