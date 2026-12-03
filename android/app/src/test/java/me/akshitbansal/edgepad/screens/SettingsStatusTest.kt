package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsStatusTest {
    private val format = { ms: Double -> "%.0f ms".format(ms) }

    @Test
    fun noRoundTripIsShownBeforeTheFirstAnswer() {
        assertNull(SettingsStatus.measured(Double.NaN, format))
    }

    @Test
    fun aZeroOrNegativeRoundTripIsNotAMeasurement() {
        assertNull(SettingsStatus.measured(0.0, format))
        assertNull(SettingsStatus.measured(-3.0, format))
    }

    @Test
    fun aMeasuredRoundTripIsWrittenAsMeasured() {
        assertEquals("12 ms", SettingsStatus.measured(12.0, format))
    }

    @Test
    fun theDevicesRowStatesACountOnlyWhenThereAreLaptops() {
        assertNull(SettingsStatus.count(0))
        assertEquals(2, SettingsStatus.count(2))
    }
}
