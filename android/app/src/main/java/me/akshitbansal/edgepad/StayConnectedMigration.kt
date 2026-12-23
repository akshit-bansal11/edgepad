package me.akshitbansal.edgepad

/** Stay connected turned on by default in 5.5.2; this keeps it off for those who already saw it off. */
object StayConnectedMigration {
    const val DEFAULT = true

    /**
     * What to write at launch, or null to leave things alone. The first-connection screen wrote the setting only when
     * its switch was touched, so answered with nothing stored means it was seen off and left off.
     */
    fun backfill(
        sharingAsked: Boolean,
        stored: Boolean,
    ): Boolean? = if (sharingAsked && !stored) false else null
}
