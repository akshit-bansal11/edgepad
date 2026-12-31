package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.link.LaptopConnections.Companion.holdsWifi
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HoldsWifiTest {
    @Test
    fun heldOnlyWhileAllThreeHold() {
        assertTrue(holdsWifi(connected = true, overWifi = true, inFront = true))
        assertFalse(holdsWifi(connected = false, overWifi = true, inFront = true))
        assertFalse(holdsWifi(connected = true, overWifi = false, inFront = true))
        assertFalse(holdsWifi(connected = true, overWifi = true, inFront = false))
    }
}
