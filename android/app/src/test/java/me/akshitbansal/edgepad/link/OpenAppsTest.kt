package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.surface.Profile
import me.akshitbansal.edgepad.surface.Profiles
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenAppsTest {
    @Test
    fun linesBecomeAppsInOrderAndRepeatedTokensKeepTheFirst() {
        val apps = parseOpenApps("code.exe\tCode\nspotify.exe\tSpotify\ncode.exe\tCode again")

        assertEquals(listOf(ForegroundApp("code.exe", "Code"), ForegroundApp("spotify.exe", "Spotify")), apps)
    }

    @Test
    fun aProgramNameWithSpacesArrivesAsUnderscoresAndKeepsItsReadableName() {
        val app = ForegroundApp("adobe_premiere_pro.exe", "Adobe Premiere Pro")

        assertEquals(listOf(app), parseOpenApps("adobe_premiere_pro.exe\tAdobe Premiere Pro"))
        assertEquals(app, ForegroundApp.parse("adobe_premiere_pro.exe/Adobe Premiere Pro"))
        val saved = Profiles().with(app.token, app.name, Profile())
        assertEquals(listOf(app), Profiles(saved.encode()).all.map { it.first })
    }

    @Test
    fun aLineWithoutATabOrWithABadTokenIsDropped() {
        assertEquals(listOf(ForegroundApp("a.exe", "A")), parseOpenApps("notab\nbad token\tX\n\na.exe\tA"))
        assertEquals(emptyList<ForegroundApp>(), parseOpenApps(""))
    }

    @Test
    fun aNameKeepsItsSlashesAndIsCleanedLikeTheAppInFront() {
        assertEquals(listOf(ForegroundApp("a.exe", "A/B C")), parseOpenApps("a.exe\tA/B\u0001C"))
    }

    @Test
    fun atMostFortyAppsAreKept() {
        val text = (0 until 60).joinToString("\n") { "app$it.exe\tApp $it" }

        assertEquals(40, parseOpenApps(text).size)
    }

    @Test
    fun eachFrameIsAppendedInOrderWithoutRepeatsAndAnEmptyOneOnlyMarksTheAnswer() {
        val first = mergeOpenApps(null, "a.exe\tA\nb.exe\tB")
        val second = mergeOpenApps(first, "b.exe\tB again\nc.exe\tC")

        assertEquals(listOf("a.exe", "b.exe", "c.exe"), second.map { it.token })
        assertEquals(emptyList<ForegroundApp>(), mergeOpenApps(null, ""))
        assertEquals(second, mergeOpenApps(second, ""))
    }

    @Test
    fun framesTogetherStopAtFortyApps() {
        val frames = (0 until 6).map { f -> (0 until 10).joinToString("\n") { "app${f * 10 + it}.exe\tApp" } }
        var all: List<ForegroundApp>? = null
        for (text in frames) all = mergeOpenApps(all, text)

        assertEquals(40, all?.size)
    }
}
