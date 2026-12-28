package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.link.BatteryEntry
import me.akshitbansal.edgepad.protocol.BatteryKind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryListTest {
    private fun e(
        name: String,
        level: Int,
        kind: BatteryKind = BatteryKind.MOUSE,
        charging: Boolean = false,
    ) = BatteryEntry(kind, level, charging, name)

    private val phone = BatteryRow("This phone", null, true, 100, true, "This phone")

    private fun lines(vararg entries: BatteryEntry) =
        BatteryList.lines(
            BatteryModel.build(
                LaptopView("a", "Desk", entries.toList()),
                listOf(LaptopView("b", "Studio", listOf(e("battery", 70, BatteryKind.LAPTOP)))),
                phone,
            ),
            "Laptop",
        )

    @Test
    fun laptopThenPhoneThenLowOnesThenByLevel() {
        val got = lines(e("m", 93), e("charging", 10, charging = true), e("k", 15), e("laptop", 98, BatteryKind.LAPTOP))
        assertEquals(listOf("Laptop", "This phone", "k", "charging", "Studio", "m"), got.map { it.name })
    }

    @Test
    fun aChangedLevelMovesNoLine() {
        val shown = lines(e("m", 40), e("k", 50))
        val now = BatteryList.keep(shown, lines(e("m", 60), e("k", 50)))
        assertEquals(shown.map { it.name }, now.map { it.name })
        assertEquals(60, now.first { it.name == "m" }.row.level)
    }

    @Test
    fun aDeviceComingSortsAgain() {
        val now = lines(e("m", 40), e("k", 5))
        assertEquals(now, BatteryList.keep(lines(e("m", 40)), now))
    }

    @Test
    fun widthKeepsToTheGridTheStripAndTheLimits() {
        assertEquals(304f, BatteryList.width(299f, 200f, 400f), 0f)
        assertEquals(288f, BatteryList.width(200f, 288f, 400f), 0f)
        assertEquals(360f, BatteryList.width(500f, 200f, 800f), 0f)
        assertEquals(320f, BatteryList.width(500f, 200f, 320f), 0f)
    }

    @Test
    fun panelIsCentredAndStaysInside() {
        assertEquals(100f, BatteryList.left(200f, 200f, 0f, 400f), 0f)
        assertEquals(40f, BatteryList.left(100f, 200f, 40f, 400f), 0f)
        assertEquals(200f, BatteryList.left(390f, 200f, 0f, 400f), 0f)
    }

    private val pill = floatArrayOf(60f, 8f, 260f, 32f)

    private fun box(at: Float) = FloatArray(BatteryList.BOX).also { BatteryList.box(pill, 320f, 224f, 16f, at, it) }

    @Test
    fun theBoxGrowsFromThePillWithASquareTop() {
        assertArrayEquals(floatArrayOf(60f, -12f, 260f, 32f, 12f), box(0f), 0f)
        assertArrayEquals(floatArrayOf(30f, -14f, 290f, 128f, 14f), box(0.5f), 0f)
        assertArrayEquals(floatArrayOf(0f, -16f, 320f, 224f, 16f), box(1f), 0f)
    }

    @Test
    fun aClosingPanelTurnsRoundFromWhereItStands() {
        val stood = BatteryList.between(1f, 0f, 0.5f)
        assertArrayEquals(box(stood), box(BatteryList.between(stood, 1f, 0f)), 0f)
        assertArrayEquals(box(1f), box(BatteryList.between(stood, 1f, 1f)), 0f)
    }

    @Test
    fun theStripIsGoneBeforeTheLinesShow() {
        assertEquals(1f, BatteryList.stripAlpha(0f), 0f)
        assertEquals(0f, BatteryList.linesAlpha(1f / 3), 0f)
        assertEquals(0f, BatteryList.stripAlpha(1f / 3), 0f)
        assertEquals(1f, BatteryList.linesAlpha(0.6f), 0f)
        assertEquals(1f, BatteryList.linesAlpha(1f), 0f)
    }
}
