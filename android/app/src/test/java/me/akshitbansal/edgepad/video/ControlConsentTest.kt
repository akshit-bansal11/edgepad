package me.akshitbansal.edgepad.video

import me.akshitbansal.edgepad.screens.SettingKey
import me.akshitbansal.edgepad.screens.SettingsCatalogue
import me.akshitbansal.edgepad.screens.givesMore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            Consent.SHARE_SEND to "ShareActivity.kt",
            Consent.REMOTE_JOIN to "MainActivityRemote.kt",
            Consent.REMOTE to "RemoteActivity.kt",
            Consent.SETTING to "MainActivitySettingControls.kt",
        )

    // Asked on top or behind something else, then left and returned to as each case says.
    private fun heldAfter(vararg steps: Boolean?): Boolean {
        Consents.reset()
        // null is the question being asked; true and false are what onTop says.
        for (top in steps) if (top == null) Consents.systemAsked("question") else Consents.onTop(top)
        return Consents.showing().also {
            Consents.reset()
        }
    }

    @Test
    fun aQuestionAskedOnTopEndsWithTheReturn() {
        assertFalse(heldAfter(null, false, true))
    }

    @Test
    fun aQuestionAskedWhileAwayEndsWithOneReturn() {
        assertFalse(heldAfter(false, null, true))
    }

    @Test
    fun aQuestionEdgepadWasNeverLeftForStillHolds() {
        assertTrue(heldAfter(null))
        assertTrue(heldAfter(null, true))
    }

    @Test
    fun everySurfaceIsListedAndGuarded() {
        assertEquals(Consent.entries.toSet(), surfaces.keys)
        for ((consent, path) in surfaces) {
            val source = source(path)
            val guarded = Regex("""Consents\.guard\(\w+, Consent\.${consent.name}\)""")
            assertTrue("$path does not guard ${consent.name}", guarded.containsMatchIn(source))
        }
    }

    @Test
    fun everyGuardedSettingIsBuiltThroughTheGuard() {
        val controls = source("MainActivitySettingControls.kt")
        assertTrue("if (givesMore(def.key)) Consents.guard(control, Consent.SETTING)" in controls)
        // The pages and the search both build through settingView.
        val pages = source("MainActivitySettings.kt")
        assertTrue("settingView(SettingsCatalogue.of(key), hooks)" in pages)
        assertTrue("settingView(def, hooks)" in pages)
        val listed = SettingsCatalogue.all().map { it.key }.toSet()
        for (key in SettingKey.entries.filter(::givesMore)) {
            assertTrue(key.name, key in listed)
        }
        assertTrue(givesMore(SettingKey.CLIPBOARD))
        assertTrue(givesMore(SettingKey.PHONE_NOTIFICATIONS))
        assertTrue(givesMore(SettingKey.STAY_CONNECTED))
        assertFalse(givesMore(SettingKey.THEME))
    }

    @Test
    fun comingBackDropsWhatWaitedAndTheNoticeOpensThePageOnce() {
        val activity = source("MainActivity.kt")
        assertTrue("Consents.returned()" in activity)
        assertTrue("if (started) openControlPage()" in activity)
        // The extra is taken before the page opens, so the second caller finds none.
        assertTrue("intent.removeExtra(EXTRA_OPEN_CONTROL)" in activity)
    }

    @Test
    fun anAndroidQuestionHoldsTheLaptopOffUntilItIsGone() {
        Consents.systemAsked("question")
        // Still on top: the question has not taken the screen yet.
        Consents.onTop(true)
        assertTrue(Consents.showing())
        Consents.onTop(false)
        assertTrue(Consents.showing())
        Consents.onTop(true)
        assertFalse(Consents.showing())
        Consents.systemAsked("question")
        Consents.systemAnswered("question")
        assertFalse(Consents.showing())
    }

    @Test
    fun aPageAskedForOnceOnTopStaysHeldWhenItCoversEdgepad() {
        assertTrue(heldAfter(false, true, null, false))
        // So Android's page for brightness is opened from the on-top callback, never from onStart.
        val activity = source("MainActivity.kt")
        assertTrue("if (isTopResumedActivity) openBrightnessPage()" in activity)
        assertTrue("if (onTop) openBrightnessPage()" in activity)
        assertEquals(3, Regex("""openBrightnessPage\(\)""").findAll(activity).count())
    }

    // A setting found from a screen's own page is the same guarded control as on Settings.
    @Test
    fun everyPagesSearchBuildsItsResultsThroughTheGuard() {
        val pages = source("MainActivitySettings.kt")
        assertTrue("built.getOrPut(def) { settingView(def, hooks) }" in pages)
        assertTrue("settingsSearch(screenOf(page))" in pages)
        assertTrue("search = settingsSearch(Screen.SETTINGS)" in pages)
        // One field for all of them, a text field, which is all the laptop's typing may reach beside a setting.
        assertTrue("val field = searchField(ui," in source("screens/SettingsScreen.kt"))
    }

    private fun source(path: String): String = File("src/main/java/me/akshitbansal/edgepad/$path").readText()
}
