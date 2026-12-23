package me.akshitbansal.edgepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StayConnectedMigrationTest {
    /** The value the app reads after a launch with [stored] as the saved choice, as [Settings] does it. */
    private fun read(
        sharingAsked: Boolean,
        stored: Boolean?,
    ): Boolean =
        StayConnectedMigration.backfill(sharingAsked, stored != null) ?: stored ?: StayConnectedMigration.DEFAULT

    @Test
    fun newInstallIsOn() {
        assertEquals(true, read(sharingAsked = false, stored = null))
    }

    @Test
    fun answeredWithoutTouchingStaysOff() {
        assertEquals(false, read(sharingAsked = true, stored = null))
    }

    @Test
    fun explicitChoiceIsKept() {
        for (asked in listOf(false, true)) {
            for (choice in listOf(false, true)) {
                assertNull(StayConnectedMigration.backfill(asked, stored = true))
                assertEquals(choice, read(asked, choice))
            }
        }
    }

    @Test
    fun continueOnNewInstallSurvivesRestartAsOn() {
        // Continue writes the shown value together with the answer.
        val shown = read(sharingAsked = false, stored = null)
        assertEquals(true, read(sharingAsked = true, stored = shown))
    }
}
