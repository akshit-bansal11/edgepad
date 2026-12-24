package me.akshitbansal.edgepad

/** What Stay connected and Share clipboard are for an install that was already there, worked out at each launch. */
object SharingMigration {
    const val STAY_DEFAULT = true
    private const val ASKED = "sharingAsked"
    private const val STAY = "stayConnected"
    private const val CLIPBOARD = "clipboardSync"

    /** The booleans to write, by key; none when there is nothing to change. [has] and [read] look at what is stored. */
    fun plan(
        onboarded: Boolean,
        has: (String) -> Boolean,
        read: (String) -> Boolean,
    ): Map<String, Boolean> {
        // Both used to come on by themselves: a finished guide with no answer stored at all is such an install, and
        // keeps what it had, which for a key never written was on. The guide now stores "not asked" as it ends.
        if (!has(ASKED)) {
            if (!onboarded) return emptyMap()
            return mapOf(ASKED to true) + listOf(STAY, CLIPBOARD).filterNot(has).associateWith { true }
        }
        // The first-connection screen wrote Stay connected only when its switch was touched, so answered with nothing
        // stored means it was seen off and left off.
        return if (read(ASKED) && !has(STAY)) mapOf(STAY to false) else emptyMap()
    }
}
