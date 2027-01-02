package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class CpuTemperatureTest {
    @Test
    fun aDashOnlyUntilAReadingArrives() {
        assertEquals("-", cpuTemperature(-1, arrived = false, dash = "-"))
        assertEquals("", cpuTemperature(-1, arrived = true, dash = "-"))
        assertEquals("55°C", cpuTemperature(55, arrived = true, dash = "-"))
    }
}
