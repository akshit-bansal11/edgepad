package me.akshitbansal.edgepad.link.wake

import me.akshitbansal.edgepad.link.SavedLaptop
import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.decodeSaved
import me.akshitbansal.edgepad.link.encodeSaved
import me.akshitbansal.edgepad.link.forgotten
import me.akshitbansal.edgepad.link.rememberLaptop
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MagicPacketTest {
    private val mac = "3c22fb0a1b2c"
    private val laptop =
        SavedLaptop("net:1", Transport.WIFI, "Desk", hosts = listOf("192.168.1.10"), port = 1, mac = mac)

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun thePacketIsSixFfThenTheAddressSixteenTimes() {
        val address = bytes(0x3c, 0x22, 0xfb, 0x0a, 0x1b, 0x2c)
        val expected = ByteArray(6) { -1 } + (1..16).fold(ByteArray(0)) { all, _ -> all + address }
        val packet = MagicPacket.bytes(mac)
        assertEquals(102, packet.size)
        assertArrayEquals(expected, packet)
    }

    @Test
    fun onlyTwelveLowercaseHexDigitsThatAreNotAllZeroAreAnAddress() {
        assertEquals(mac, MagicPacket.mac(mac))
        val bad =
            listOf(
                "",
                "000000000000",
                "3C22FB0A1B2C",
                "3c:22:fb:0a:1b:2c",
                "3c22fb0a1b2",
                "3c22fb0a1b2c0",
                "3c22fb0a1b2g",
            )
        bad.forEach { assertNull(it, MagicPacket.mac(it)) }
    }

    @Test
    fun theBroadcastAddressAndTheSameNetwork() {
        val phone = bytes(192, 168, 1, 23)
        assertArrayEquals(bytes(192, 168, 1, 255), MagicPacket.broadcast(phone, 24))
        assertArrayEquals(bytes(10, 0, 3, 255), MagicPacket.broadcast(bytes(10, 0, 2, 7), 23))
        assertTrue(MagicPacket.sameNetwork(phone, bytes(192, 168, 1, 10), 24))
        assertFalse(MagicPacket.sameNetwork(phone, bytes(192, 168, 2, 10), 24))
    }

    @Test
    fun theAddressIsSavedWithTheLaptopAndGoesOnForget() {
        assertEquals(listOf(laptop), decodeSaved(encodeSaved(listOf(laptop))))
        assertEquals(mac, rememberLaptop(listOf(laptop), laptop.copy(mac = ""), first = true).single().mac)
        assertTrue(forgotten(listOf(laptop), laptop.keys).isEmpty())
    }

    @Test
    fun aLaptopWithoutAnAddressKeepsTheOldSevenFieldLine() {
        val line = encodeSaved(listOf(laptop.copy(mac = "")))
        assertEquals(7, line.split('\t').size)
        assertEquals("", decodeSaved(line).single().mac)
        assertEquals("", decodeSaved(line + "\tnot-a-mac").single().mac)
    }
}
