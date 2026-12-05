package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLogoPickTest {
    @Test
    fun theArtworkWinsOverEverything() {
        assertEquals("art", pickIcon("bundled", "app", "art"))
    }

    @Test
    fun withoutArtworkTheBundledLogoComesBeforeTheLaptopsIcon() {
        assertEquals("bundled", pickIcon("bundled", "app", null))
    }

    @Test
    fun theLaptopsIconForTheAppIsTheLastPicture() {
        assertEquals("app", pickIcon(null, "app", null))
    }

    @Test
    fun withNothingTheNoteIsDrawn() {
        assertNull(pickIcon<String>(null, null, null))
    }
}
