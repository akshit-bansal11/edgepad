package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.UnavailableReason
import org.junit.Assert.assertEquals
import org.junit.Test

class LaptopSwitchTest {
    private val features =
        listOf(Feature.STATS, Feature.CLIPBOARD, Feature.NOTIFY, Feature.PHONE_NOTIFY, Feature.CLAUDE)
    private val other = setOf(Feature.ANNOTATE)

    @Test
    fun `every switch reads on, off, unsupported and not connected`() {
        for (feature in features) {
            val off = mapOf(feature.token to UnavailableReason.OFF)
            val cannot = mapOf(feature.token to UnavailableReason.UNSUPPORTED)
            val none = emptyMap<String, UnavailableReason>()
            val cases =
                listOf(
                    // The switch moved: TEXT 9 names it before the next TEXT 24 clears the old reason.
                    LaptopSwitch.of(true, setOf(feature), off, feature) to LaptopSwitch.ON,
                    LaptopSwitch.of(true, other, off, feature) to LaptopSwitch.OFF,
                    LaptopSwitch.of(true, other, cannot, feature) to LaptopSwitch.UNSUPPORTED,
                    // An older laptop says nothing of it.
                    LaptopSwitch.of(true, other, none, feature) to LaptopSwitch.UNSUPPORTED,
                    // Player 2 hears nothing at all.
                    LaptopSwitch.of(true, emptySet(), none, feature) to LaptopSwitch.UNKNOWN,
                    LaptopSwitch.of(false, other, off, feature) to LaptopSwitch.UNKNOWN,
                )
            for ((index, case) in cases.withIndex()) assertEquals("$feature $index", case.second, case.first)
        }
    }

    @Test
    fun `the surface says stats are off only when told`() {
        val off = mapOf(Feature.STATS.token to UnavailableReason.OFF)
        assertEquals(true, LaptopSwitch.saysOff(off, Feature.STATS))
        // On, and not connected: a lost link clears the reasons.
        assertEquals(false, LaptopSwitch.saysOff(emptyMap(), Feature.STATS))
    }

    @Test
    fun `what is already on can always go off`() {
        for (switch in LaptopSwitch.entries) {
            assertEquals(switch.name, false, switch.shuts(checked = true))
            val shut = switch == LaptopSwitch.OFF || switch == LaptopSwitch.UNSUPPORTED
            assertEquals(switch.name, shut, switch.shuts(checked = false))
        }
    }

    @Test
    fun `the AI overlay is on while either tool is, and off only when told`() {
        val off = mapOf(Feature.CLAUDE.token to UnavailableReason.OFF)
        assertEquals(LaptopSwitch.ON, LaptopSwitch.ai(true, setOf(Feature.CODEX), off))
        assertEquals(LaptopSwitch.OFF, LaptopSwitch.ai(true, other, off))
        assertEquals(LaptopSwitch.UNKNOWN, LaptopSwitch.ai(true, other, emptyMap()))
    }

    @Test
    fun `a shown row follows a change until it is gone`() {
        var seen = 0
        val show: () -> Unit = { seen++ }
        LaptopFollowers.add(show)
        LaptopFollowers.changed()
        LaptopFollowers.remove(show)
        LaptopFollowers.changed()
        assertEquals(2, seen)
    }
}
