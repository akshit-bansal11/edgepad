package me.akshitbansal.edgepad

import me.akshitbansal.edgepad.link.Transport
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeAddressTest {
    @Test
    fun aRelayedSessionLeavesTheSavedWakeAddressAlone() {
        assertTrue(keepsWakeAddress(Transport.WIFI, relayed = false))
        assertFalse(keepsWakeAddress(Transport.WIFI, relayed = true))
        assertFalse(keepsWakeAddress(Transport.USB, relayed = false))
    }
}
