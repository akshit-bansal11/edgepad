package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.protocol.MediaWire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayPageTest {
    @Test
    fun aPageBuiltBeforeTheLaptopNamedItsScreenIsBuiltAgain() {
        assertTrue(pageIsBehind(watches = false, shares = false, canWatch = true, canShare = false))
        assertTrue(pageIsBehind(watches = true, shares = false, canWatch = true, canShare = true))
        assertFalse(pageIsBehind(watches = true, shares = true, canWatch = true, canShare = true))
        assertFalse(pageIsBehind(watches = false, shares = false, canWatch = false, canShare = false))
    }

    @Test
    fun aCameraNamedLaterRebuildsThePage() {
        assertTrue(pageIsBehind(true, true, canWatch = true, canShare = true, films = false, canFilm = true))
        assertFalse(pageIsBehind(true, true, canWatch = true, canShare = true, films = true, canFilm = true))
    }

    @Test
    fun aCameraPageIsNotBehindWhenTheLaptopAlsoOffersItsScreen() {
        assertFalse(
            pageIsBehind(
                watches = false,
                shares = false,
                canWatch = false,
                canShare = false,
                films = true,
                canFilm = true,
            ),
        )
    }

    @Test
    fun theCameraSaysItsOwnReasons() {
        assertEquals(R.string.camera_remote_stopped, stateLine(MediaWire.STATE_STOPPED, camera = true))
        assertEquals(R.string.camera_remote_off, stateLine(MediaWire.STATE_STOPPED, camera = true, offered = false))
        assertEquals(R.string.display_stopped, stateLine(MediaWire.STATE_STOPPED, camera = false))
        assertEquals(R.string.camera_remote_busy, stateLine(MediaWire.STATE_BUSY, camera = true))
        assertEquals(R.string.camera_remote_none, stateLine(MediaWire.STATE_NO_CAMERA, camera = true))
        assertEquals(R.string.camera_remote_denied, stateLine(MediaWire.STATE_DENIED, camera = true))
        assertEquals(R.string.display_locked, stateLine(MediaWire.STATE_BLOCKED, camera = true))
        assertNull(stateLine(MediaWire.STATE_LIVE, camera = true))
    }

    @Test
    fun onlyLiveAndLockedComeBackByThemselves() {
        assertFalse(isLastWord(MediaWire.STATE_BLOCKED, camera = true))
        assertTrue(isLastWord(MediaWire.STATE_DENIED, camera = true))
        assertTrue(isLastWord(MediaWire.STATE_NO_CAMERA, camera = true))
        assertFalse(isLastWord(MediaWire.STATE_NO_CAMERA, camera = false))
    }

    @Test
    fun aSecondScreenThatCouldNotStartSaysSo() {
        assertEquals(R.string.second_failed, stateLine(MediaWire.STATE_FAILED, camera = false, second = true))
        assertEquals(R.string.display_lost, stateLine(MediaWire.STATE_FAILED, camera = false))
    }

    @Test
    fun aStopOnTheLaptopOffersNoButton() {
        assertFalse(worthRetrying(MediaWire.STATE_STOPPED))
        assertFalse(worthRetrying(MediaWire.STATE_NO_ENCODER))
        assertTrue(worthRetrying(MediaWire.STATE_BUSY))
    }
}
