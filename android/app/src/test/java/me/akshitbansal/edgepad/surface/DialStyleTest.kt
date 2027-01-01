package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.protocol.Frame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DialStyleTest {
    private val corners = listOf(DialKind.VOLUME, DialKind.BRIGHTNESS, null, DialKind.MEDIA)
    private val slots = List(Perimeter.SLOTS) { if (it == 5) DialKind.ZOOM else null }

    private fun placed(style: DialStyle): List<PlacedDial> = placeDials(style, { corners[it] }, { slots[it] })

    @Test
    fun beforeAStyleWasChosenTheOldSwitchSaysWhich() {
        assertEquals(DialStyle.CORNERS, DialStyle.of(null, false))
        assertEquals(DialStyle.ALL, DialStyle.of(null, true))
        assertEquals(DialStyle.VERTICAL, DialStyle.of("VERTICAL", true))
        assertEquals(DialStyle.CORNERS, DialStyle.of("unknown", false))
    }

    @Test
    fun everyCornerStyleKeepsEachCornersDialAndOnlyMovesIt() {
        assertEquals(listOf(-1, -1, -1), placed(DialStyle.CORNERS).map { it.slot })
        assertEquals(listOf(0, 3, 7), placed(DialStyle.VERTICAL).map { it.slot })
        assertEquals(listOf(1, 2, 6), placed(DialStyle.HORIZONTAL).map { it.slot })
        for (style in listOf(DialStyle.CORNERS, DialStyle.VERTICAL, DialStyle.HORIZONTAL)) {
            assertEquals(listOf(0, 1, 3), placed(style).map { it.corner })
            assertEquals(listOf(DialKind.VOLUME, DialKind.BRIGHTNESS, DialKind.MEDIA), placed(style).map { it.kind })
            // A place in every style is on its own corner.
            for (corner in 0 until Perimeter.CORNERS) {
                val slot = style.slotFor(corner)
                if (slot != Dial.WHOLE) assertEquals(corner, CornerSlots.corner(slot))
            }
        }
    }

    @Test
    fun allEightReadsTheSlots() {
        assertEquals(listOf(PlacedDial(DialKind.ZOOM, 2, 5)), placed(DialStyle.ALL))
    }

    @Test
    fun aDialsOwnHeightFallsBackToTheSharedOneAndIsResetWithIt() {
        val range = 0.4f..1.8f
        assertEquals(0.6f, DialHeights.resolve(null, 0.6f, range), 0f)
        assertEquals(1.2f, DialHeights.resolve(1.2f, 0.6f, range), 0f)
        assertEquals(1.8f, DialHeights.resolve(9f, 0.6f, range), 0f)
        val corner = DialHeights.key(DialStyle.VERTICAL, 1, 3)
        assertEquals(DialHeights.key(DialStyle.CORNERS, 1, Dial.WHOLE), corner)
        val slot = DialHeights.key(DialStyle.ALL, 1, 3)
        val keys = setOf("dialHeight", corner, slot, "dialLength")
        assertEquals(listOf(corner, slot), DialHeights.own(keys))
    }

    @Test
    fun aHoldASlideAndATap() {
        assertFalse(Dial.leftItsPlace(3f, 4f, 8f))
        assertTrue(Dial.leftItsPlace(6f, 7f, 8f))
        val sent = ArrayList<Frame>()
        val dial = DialKind.VOLUME.dial(0, "VOL", 0.25f, false, { sent.add(it) }, {})
        dial.fromLaptop(40, false)
        // Held: the finger moved less than the slide's slop, then the popup took the touch.
        dial.down()
        dial.slide(2f, 8f)
        dial.cancel()
        assertEquals(40, dial.value)
        assertTrue(sent.isEmpty())
        // Tapped: mute, and nothing else.
        dial.down()
        assertTrue(dial.up())
        assertEquals(1, sent.size)
        // Slid.
        dial.down()
        dial.slide(10f, 8f)
        dial.slide(20f, 8f)
        assertTrue(dial.armed)
        assertFalse(dial.up())
        assertEquals(45, dial.value)
    }
}
