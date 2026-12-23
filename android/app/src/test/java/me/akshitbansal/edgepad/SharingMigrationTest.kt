package me.akshitbansal.edgepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharingMigrationTest {
    private val prefs = mutableMapOf<String, Boolean>()

    private fun launch() {
        prefs += SharingMigration.plan(prefs["onboarded"] == true, prefs::containsKey) { prefs[it] == true }
    }

    /** What the guide's last button stores. */
    private fun finishGuide() {
        prefs["sharingAsked"] = prefs["sharingAsked"] == true
        prefs["onboarded"] = true
    }

    private fun stay() = prefs["stayConnected"] ?: SharingMigration.STAY_DEFAULT

    @Test
    fun aFreshInstallIsOn() {
        launch()
        assertEquals(true, stay())
        assertNull(prefs["clipboardSync"])
    }

    @Test
    fun aRestartAfterTheGuideStillAsks() {
        launch()
        finishGuide()
        launch()
        assertEquals(false, prefs["sharingAsked"])
        assertEquals(true, stay())
        assertNull(prefs["clipboardSync"])
    }

    @Test
    fun anAnswerIsKept() {
        finishGuide()
        prefs["stayConnected"] = false
        prefs["clipboardSync"] = true
        prefs["sharingAsked"] = true
        launch()
        assertEquals(false, stay())
        assertEquals(true, prefs["clipboardSync"])
    }

    @Test
    fun aVeryOldInstallKeepsBothOn() {
        prefs["onboarded"] = true
        launch()
        assertEquals(true, prefs["sharingAsked"])
        assertEquals(true, prefs["stayConnected"])
        assertEquals(true, prefs["clipboardSync"])
    }

    @Test
    fun answeredOn551WithoutTouchingStaysOff() {
        prefs["onboarded"] = true
        prefs["sharingAsked"] = true
        launch()
        launch()
        assertEquals(false, stay())
        assertNull(prefs["clipboardSync"])
    }
}
