package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.UnavailableReason
import org.junit.Assert.assertEquals
import org.junit.Test

class LaptopSwitchTest {
    private val on = setOf(Feature.STATS)
    private val off = mapOf(Feature.STATS.token to UnavailableReason.OFF)
    private val cannot = mapOf(Feature.STATS.token to UnavailableReason.UNSUPPORTED)

    @Test
    fun `only what the laptop said is shown`() {
        val cases =
            listOf(
                Triple(true, on, emptyMap<String, UnavailableReason>()) to LaptopSwitch.ON,
                // The switch moved: TEXT 9 names it before the next TEXT 24 clears the old reason.
                Triple(true, on, off) to LaptopSwitch.ON,
                Triple(true, emptySet<Feature>(), off) to LaptopSwitch.OFF,
                Triple(true, emptySet<Feature>(), cannot) to LaptopSwitch.UNSUPPORTED,
                Triple(true, emptySet<Feature>(), emptyMap<String, UnavailableReason>()) to LaptopSwitch.UNKNOWN,
                Triple(false, emptySet<Feature>(), off) to LaptopSwitch.UNKNOWN,
            )
        for ((given, expected) in cases) {
            val (connected, features, reasons) = given
            assertEquals(given.toString(), expected, LaptopSwitch.of(connected, features, reasons, Feature.STATS))
        }
    }
}
