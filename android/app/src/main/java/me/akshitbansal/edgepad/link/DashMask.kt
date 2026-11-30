package me.akshitbansal.edgepad.link

/**
 * The bitmask the phone sends in DASH_WATCH: what it draws right now, so the laptop sends only that. Pure, so a JVM
 * test holds its truth table. Bits 2 (was the Weather widget) and 4 (was the GitHub screen) are reserved, never reuse.
 */
object DashMask {
    /** Bit 0: the System or Network widget on the surface. */
    const val STATS_WIDGET = 1

    /** Bit 1: the System screen. */
    const val SYSTEM_SCREEN = 2

    /** Bit 3: the AI widget or the AI screen. */
    const val AI = 8

    /** Bit 5: the Network page. */
    const val NETWORK_SCREEN = 32

    /** The dashboard screens that watch by themselves. */
    enum class Screen { SYSTEM, NETWORK, AI }

    /**
     * What is drawn. Nothing is watched ([active] false: the app is paused or the link is down) gives 0. The widgets
     * count only while the surface is shown ([onSurface]); a dashboard [screen] counts for itself.
     */
    fun of(
        active: Boolean,
        onSurface: Boolean,
        statsWidget: Boolean,
        aiWidget: Boolean,
        screen: Screen?,
    ): Int {
        if (!active) return 0
        var mask = 0
        if (onSurface) {
            if (statsWidget) mask = mask or STATS_WIDGET
            if (aiWidget) mask = mask or AI
        }
        when (screen) {
            Screen.SYSTEM -> mask = mask or SYSTEM_SCREEN
            Screen.NETWORK -> mask = mask or NETWORK_SCREEN
            Screen.AI -> mask = mask or AI
            null -> Unit
        }
        return mask
    }
}
