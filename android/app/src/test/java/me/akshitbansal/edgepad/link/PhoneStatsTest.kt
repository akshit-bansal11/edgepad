package me.akshitbansal.edgepad.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneStatsTest {
    @Test
    fun thermalNamesFollowTheStatusNumbers() {
        assertEquals(ThermalLevel.NONE, PhoneStatsFormat.thermalOf(0))
        assertEquals(ThermalLevel.SEVERE, PhoneStatsFormat.thermalOf(3))
        assertEquals(ThermalLevel.SHUTDOWN, PhoneStatsFormat.thermalOf(6))
        assertEquals(ThermalLevel.UNKNOWN, PhoneStatsFormat.thermalOf(-1))
        assertEquals(ThermalLevel.UNKNOWN, PhoneStatsFormat.thermalOf(7))
    }

    @Test
    fun theBatteryStandsInForTheThermalStatus() {
        fun of(
            tenths: Int,
            overheat: Boolean = false,
        ) = PhoneStatsFormat.thermalFromBattery(tenths, overheat)
        assertEquals(ThermalLevel.UNKNOWN, of(-1))
        assertEquals(ThermalLevel.UNKNOWN, of(0))
        assertEquals(ThermalLevel.NONE, of(399))
        assertEquals(ThermalLevel.LIGHT, of(400))
        assertEquals(ThermalLevel.LIGHT, of(429))
        assertEquals(ThermalLevel.MODERATE, of(430))
        assertEquals(ThermalLevel.MODERATE, of(469))
        assertEquals(ThermalLevel.SEVERE, of(470))
        assertEquals(ThermalLevel.SEVERE, of(-1, overheat = true))
        assertEquals(ThermalLevel.SEVERE, of(300, overheat = true))
    }

    @Test
    fun nothingIsRegisteredUntilObservedAndEverythingIsClosedOnStop() {
        var opened = 0
        var closed = 0
        val registration = {
            opened++
            AutoCloseable { closed++ }
        }
        val observation = Observation(listOf(registration, registration, registration))
        assertEquals(0, opened)
        assertFalse(observation.observing)

        observation.observe()
        observation.observe()
        assertEquals(3, opened)
        assertTrue(observation.observing)

        observation.stop()
        observation.stop()
        assertEquals(3, closed)
        assertFalse(observation.observing)

        observation.observe()
        assertEquals(6, opened)
    }
}
