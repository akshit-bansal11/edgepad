package me.akshitbansal.edgepad.hid

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HidReportsTest {
    private fun usage(c: Char): Pair<Int?, Boolean?> {
        val stroke = HidReports.strokeOf(c.code)
        return (stroke?.let { HidReports.usageOf(it.code) }) to stroke?.shift
    }

    @Test
    fun lettersAreUsagesFourOnwardShiftedWhenCapital() {
        for ((i, c) in ('a'..'z').withIndex()) {
            assertEquals(0x04 + i to false, usage(c))
            assertEquals(0x04 + i to true, usage(c.uppercaseChar()))
        }
    }

    @Test
    fun digitsAndTheirShiftedSymbols() {
        for ((i, c) in ('1'..'9').withIndex()) assertEquals(0x1E + i to false, usage(c))
        assertEquals(0x27 to false, usage('0'))
        assertEquals(0x1E to true, usage('!'))
        assertEquals(0x1F to true, usage('@'))
        assertEquals(0x27 to true, usage(')'))
    }

    @Test
    fun punctuationFollowsTheUsLayout() {
        assertEquals(0x2D to false, usage('-'))
        assertEquals(0x2D to true, usage('_'))
        assertEquals(0x34 to false, usage('\''))
        assertEquals(0x34 to true, usage('"'))
        assertEquals(0x31 to false, usage('\\'))
        assertEquals(0x38 to true, usage('?'))
        assertEquals(0x2C to false, usage(' '))
    }

    @Test
    fun enterBackspaceTabAndArrowKeys() {
        assertEquals(0x28 to false, usage('\n'))
        assertEquals(0x2A to false, usage('\b'))
        assertEquals(0x2B to false, usage('\t'))
        assertEquals(0x28, HidReports.usageOf(0x0D))
        assertEquals(0x2A, HidReports.usageOf(0x08))
        assertEquals(0x4F, HidReports.usageOf(0x27))
        assertEquals(0x50, HidReports.usageOf(0x25))
        assertEquals(0x51, HidReports.usageOf(0x28))
        assertEquals(0x52, HidReports.usageOf(0x26))
    }

    @Test
    fun nonAsciiIsNotTyped() {
        assertNull(HidReports.strokeOf('é'.code))
        assertNull(HidReports.strokeOf("😀".codePointAt(0)))
        assertNull(HidReports.usageOf(0x7C))
    }

    @Test
    fun keyReportsCarryShiftAndTheUsage() {
        assertArrayEquals(byteArrayOf(0x02, 0, 0x04, 0, 0, 0, 0, 0), HidReports.keyDown(0x04, true))
        assertArrayEquals(byteArrayOf(0, 0, 0x28, 0, 0, 0, 0, 0), HidReports.keyDown(0x28, false))
        assertArrayEquals(ByteArray(8), HidReports.keysUp())
    }

    @Test
    fun eachMediaUsageIsLittleEndian() {
        assertArrayEquals(byteArrayOf(0xCD.toByte(), 0), HidReports.consumer(HidReports.PLAY_PAUSE))
        assertArrayEquals(byteArrayOf(0xB5.toByte(), 0), HidReports.consumer(HidReports.NEXT))
        assertArrayEquals(byteArrayOf(0xB6.toByte(), 0), HidReports.consumer(HidReports.PREVIOUS))
        assertArrayEquals(byteArrayOf(0xE9.toByte(), 0), HidReports.consumer(HidReports.VOLUME_UP))
        assertArrayEquals(byteArrayOf(0xEA.toByte(), 0), HidReports.consumer(HidReports.VOLUME_DOWN))
        assertArrayEquals(byteArrayOf(0xE2.toByte(), 0), HidReports.consumer(HidReports.MUTE))
        assertArrayEquals(byteArrayOf(0, 0), HidReports.consumer(0))
    }

    @Test
    fun mouseAxesAreClamped() {
        assertArrayEquals(byteArrayOf(1, 127, -127, 3, -4), HidReports.mouse(1, 400, -400, 3, -4))
    }

    @Test
    fun aMoveTooBigForOneReportCarriesItsRemainder() {
        val carry = AxisCarry()
        carry.add(300)
        assertEquals(127, carry.take())
        assertEquals(127, carry.take())
        assertEquals(46, carry.take())
        assertEquals(0, carry.take())
        carry.add(-130)
        assertEquals(-127, carry.take())
        carry.add(1)
        assertEquals(-2, carry.take())
    }

    @Test
    fun wheelUnitsCarryUntilAWholeNotch() {
        val wheel = AxisCarry(120)
        wheel.add(100)
        assertEquals(0, wheel.take())
        wheel.add(100)
        assertEquals(1, wheel.take())
        wheel.add(40)
        assertEquals(1, wheel.take())
    }

    @Test
    fun descriptorMatchesTheGoldenBytes() {
        // The keyboard (report 1), the mouse (report 2) and consumer control (report 3). Hosts cache a descriptor by
        // pairing, so a change to it must be on purpose: change this line with it.
        val golden =
            "05 01 09 06 A1 01 85 01 05 07 19 E0 29 E7 15 00 25 01 75 01 95 08 81 02 95 01 75 08 81 01 " +
                "95 06 75 08 15 00 25 65 05 07 19 00 29 65 81 00 C0 " +
                "05 01 09 02 A1 01 85 02 09 01 A1 00 05 09 19 01 29 03 15 00 25 01 95 03 75 01 81 02 " +
                "95 01 75 05 81 03 05 01 09 30 09 31 09 38 15 81 25 7F 75 08 95 03 81 06 " +
                "05 0C 0A 38 02 15 81 25 7F 75 08 95 01 81 06 C0 C0 " +
                "05 0C 09 01 A1 01 85 03 15 00 26 FF 03 19 00 2A FF 03 75 10 95 01 81 00 C0"
        val bytes = golden.split(' ').map { it.toInt(16).toByte() }.toByteArray()
        assertArrayEquals(bytes, HidReports.DESCRIPTOR)
    }
}
