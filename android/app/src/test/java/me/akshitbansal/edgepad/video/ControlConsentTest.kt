package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every consent surface, and the file that makes it known to [Consents]. */
class ControlConsentTest {
    private val surfaces =
        mapOf(
            Consent.CAMERA to "MainActivityStreams.kt",
            Consent.SHOW_SCREEN to "MainActivityStreams.kt",
            Consent.AGENT_PERMISSION to "screens/PermissionSheet.kt",
            Consent.DEVICES to "MainActivityNavigation.kt",
            Consent.PIN to "MainActivityNavigation.kt",
            Consent.PAIR_CODE to "MainActivityNavigation.kt",
            Consent.QR to "screens/QrScanScreen.kt",
            Consent.BLUETOOTH_PAIRING to "MainActivityNavigation.kt",
            Consent.SHARING_QUESTIONS to "MainActivityNavigation.kt",
            Consent.CONTROL_SHEET to "MainActivitySettingControls.kt",
            Consent.CAMERA_SETTING to "MainActivitySettingControls.kt",
            Consent.CONTROL_SETTING to "MainActivitySettingControls.kt",
        )

    @Test
    fun everySurfaceIsListedAndGuarded() {
        assertEquals(Consent.entries.toSet(), surfaces.keys)
        for ((consent, path) in surfaces) {
            val source = File("src/main/java/me/akshitbansal/edgepad/$path").readText()
            val guarded = Regex("""Consents\.guard\(\w+, Consent\.${consent.name}\)""")
            assertTrue("$path does not guard ${consent.name}", guarded.containsMatchIn(source))
        }
    }
}
