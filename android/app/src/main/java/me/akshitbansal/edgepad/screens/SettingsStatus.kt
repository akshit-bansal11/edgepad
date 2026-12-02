package me.akshitbansal.edgepad.screens

/** What the top of Settings says about a connected laptop, and what the Devices row says about how many there are. */
internal object SettingsStatus {
    /**
     * The round trip as text, or null when the app has not measured one: [ms] is NaN until the first answer. Never a
     * guess, so a laptop that has not answered yet is shown without a number rather than with a made-up one.
     */
    fun measured(
        ms: Double,
        format: (Double) -> String,
    ): String? = if (ms.isNaN() || ms <= 0.0) null else format(ms)

    /** The Devices row's value: how many laptops are known, or nothing at all when there are none. */
    fun count(known: Int): Int? = known.takeIf { it > 0 }
}
