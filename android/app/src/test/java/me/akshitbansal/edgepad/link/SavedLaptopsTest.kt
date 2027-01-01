package me.akshitbansal.edgepad.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class SavedLaptopsTest {
    private val hex = "00112233445566778899aabbccddeeff"
    private val net = NET_KEY + hex
    private val bluetooth = "AA:BB:CC:DD:EE:FF"

    private fun wifi(
        hosts: List<String> = listOf("192.168.1.5"),
        name: String = "Desk",
    ) = SavedLaptop(net, Transport.WIFI, name, hosts = hosts, port = 47321)

    private fun found(transport: Transport) =
        Found(parseHex(hex)!!, "Desk", listOf(InetAddress.getByName("192.168.1.5")), 47321, transport)

    @Test
    fun aListRoundTrips() {
        val list =
            listOf(
                wifi(listOf("192.168.1.5", "fe80::1")),
                SavedLaptop(bluetooth, Transport.BLUETOOTH, "Old", btAddress = bluetooth, autoConnect = false),
            )
        assertEquals(list, decodeSaved(encodeSaved(list)))
    }

    @Test
    fun aNameCannotBreakTheFormat() {
        val list = listOf(wifi(name = "a\tb\nc"))
        assertEquals("a b c", decodeSaved(encodeSaved(list)).single().name)
    }

    @Test
    fun malformedLinesAreSkippedNotFatal() {
        val good = encodeSaved(listOf(wifi()))
        val noId = "\tWIFI\tn\t\t\t1\t1"
        val noKind = "$net\tCARRIER_PIGEON\tn\t\t\t1\t1"
        val noPort = "$net\tWIFI\tn\t\t\tport\t1"
        val text = listOf("nonsense", "", good, noId, noKind, noPort).joinToString("\n")
        assertEquals(listOf(wifi()), decodeSaved(text))
    }

    @Test
    fun anEmptyStringIsAnEmptyList() {
        assertTrue(decodeSaved("").isEmpty())
    }

    @Test
    fun aHostThatWouldNeedALookupIsDropped() {
        val text = encodeSaved(listOf(wifi(listOf("laptop.local", "192.168.1.5"))))
        assertEquals(listOf("192.168.1.5"), decodeSaved(text).single().hosts)
    }

    @Test
    fun anInvalidIpv4IsDroppedNotLookedUp() {
        val bad = listOf("256.1.1.1", "1..2", "1.2.3", "1.2.3.4.5", "1234.1.1.1", "")
        val text = encodeSaved(listOf(wifi(bad + "10.0.0.1")))
        assertEquals(listOf("10.0.0.1"), decodeSaved(text).single().hosts)
    }

    @Test
    fun aHostThatIsNotAStrictAsciiIpv4OrIpv6LiteralIsDropped() {
        val bad =
            listOf(
                "a:b",
                "host:80",
                ":",
                "::g",
                "1::2::3",
                ":::",
                "1:2:3:4:5:6:7:8:9",
                "1:2:3",
                "12345::1",
                "fe80::1%",
                "http://x",
                "\u0661\u0662\u0667.0.0.1",
                "\uff11.2.3.4",
                "01.2.3.4",
                "1.2.3.04",
                "010.1.1.1",
            )
        val text = encodeSaved(listOf(wifi(bad + "10.0.0.1")))
        assertEquals(listOf("10.0.0.1"), decodeSaved(text).single().hosts)
    }

    @Test
    fun strictIpv4AndIpv6LiteralsAreKept() {
        val good =
            listOf(
                "0.0.0.0",
                "10.0.0.1",
                "255.255.255.255",
                "::1",
                "::",
                "fe80::1",
                "2001:db8::ff00:42:8329",
                "1:2:3:4:5:6:7:8",
            )
        assertEquals(good, decodeSaved(encodeSaved(listOf(wifi(good)))).single().hosts)
    }

    @Test
    fun theOldSingleLaptopBecomesOneBluetoothEntry() {
        val entry = decodeSaved(migrateSaved("", bluetooth)).single()
        assertEquals(bluetooth, entry.id)
        assertEquals(bluetooth, entry.btAddress)
        assertEquals(Transport.BLUETOOTH, entry.kind)
        assertTrue(entry.autoConnect)
    }

    @Test
    fun migrationKeepsWhatIsThereAndAddsNoSecondCopy() {
        val once = migrateSaved(encodeSaved(listOf(wifi())), bluetooth)
        assertEquals(2, decodeSaved(once).size)
        assertEquals(once, migrateSaved(once, bluetooth))
    }

    @Test
    fun rememberingTheSameLaptopRenamesItAndKeepsItsAddresses() {
        val entry = SavedLaptop(net, Transport.USB, "Renamed")
        val merged = rememberLaptop(listOf(wifi()), entry, first = false).single()
        assertEquals("Renamed", merged.name)
        assertEquals(Transport.USB, merged.kind)
        assertEquals(listOf("192.168.1.5"), merged.hosts)
        assertEquals(47321, merged.port)
    }

    @Test
    fun aLaptopReachedOverATetherKeepsItsWifiAddress() {
        val overUsb = wifi(hosts = listOf("192.168.42.10")).copy(kind = Transport.USB)
        val merged = rememberLaptop(listOf(wifi()), overUsb, first = false).single()
        assertEquals(listOf("192.168.42.10", "192.168.1.5"), merged.hosts)
        assertEquals(2, merged.networkTarget()?.hosts?.size)
        assertEquals(merged, rememberLaptop(listOf(merged), overUsb, first = false).single())
    }

    @Test
    fun theOldestAddressesAreLetGo() {
        val old = wifi(hosts = (1..MAX_HOSTS).map { "10.0.0.$it" })
        val merged = rememberLaptop(listOf(old), wifi(), first = false).single()
        assertEquals(MAX_HOSTS, merged.hosts.size)
        assertEquals("192.168.1.5", merged.hosts.first())
        assertFalse("10.0.0.$MAX_HOSTS" in merged.hosts)
    }

    @Test
    fun anAddressOnAnInterfaceThatIsGoneDoesNotHideTheOthers() {
        val target = wifi(hosts = listOf("fe80::1%nosuchif", "10.0.0.1")).networkTarget()
        assertTrue(InetAddress.getByName("10.0.0.1") in target!!.hosts)
    }

    @Test
    fun rememberingANewLaptopAddsItAtTheEndOrTheFront() {
        val other = SavedLaptop(bluetooth, Transport.BLUETOOTH, "Old", btAddress = bluetooth)
        assertEquals(listOf(wifi(), other), rememberLaptop(listOf(wifi()), other, first = false))
        assertEquals(listOf(other, wifi()), rememberLaptop(listOf(wifi()), other, first = true))
    }

    @Test
    fun theActiveLaptopGoesFirst() {
        val other = SavedLaptop(bluetooth, Transport.BLUETOOTH, "Old", btAddress = bluetooth)
        assertEquals(listOf(other, wifi()), promoted(listOf(wifi(), other), setOf(bluetooth)))
    }

    @Test
    fun forgettingRemovesOnlyThatLaptop() {
        val other = SavedLaptop(bluetooth, Transport.BLUETOOTH, "Old", btAddress = bluetooth)
        assertEquals(listOf(wifi()), forgotten(listOf(wifi(), other), setOf(bluetooth)))
    }

    @Test
    fun onlyTheChosenTransportConnectsByItself() {
        val overBluetooth = SavedLaptop(bluetooth, Transport.BLUETOOTH, "Desk", btAddress = bluetooth)
        val unrelated = SavedLaptop("11:22:33:44:55:66", Transport.BLUETOOTH, "Other", btAddress = "11:22:33:44:55:66")
        val result = onlyAutoConnecting(listOf(overBluetooth, wifi(), unrelated), setOf(bluetooth, net), net)
        assertFalse(result[0].autoConnect)
        assertEquals(wifi(), result[1])
        assertTrue(result[2].autoConnect)
    }

    @Test
    fun aNetworkTargetNeedsAnIdAndAnAddress() {
        assertEquals(net, wifi().networkTarget()?.key)
        assertNull(wifi(hosts = emptyList()).networkTarget())
        assertNull(SavedLaptop(bluetooth, Transport.BLUETOOTH, "Old", btAddress = bluetooth).networkTarget())
    }

    @Test
    fun oneLaptopOnWifiAndUsbIsOneRow() {
        val rows =
            laptopRows(listOf(wifi()), emptyList(), emptyList(), listOf(found(Transport.WIFI), found(Transport.USB)))
        val row = rows.single()
        assertEquals(listOf(Transport.WIFI, Transport.USB), row.reach)
        assertEquals(Transport.WIFI, row.via)
        assertEquals(RowStatus.REMEMBERED, row.status)
    }

    @Test
    fun aBondedLaptopAndAFoundLaptopAreTwoRowsAsNothingProvesThemOne() {
        val rows = laptopRows(emptyList(), emptyList(), listOf(bluetooth to "Desk"), listOf(found(Transport.WIFI)))
        assertEquals(2, rows.size)
    }

    @Test
    fun aRowFallsBackWhenItsLastTransportIsGone() {
        val saved = listOf(wifi(hosts = emptyList()))
        val row = laptopRows(saved, emptyList(), emptyList(), listOf(found(Transport.USB))).single()
        assertEquals(Transport.USB, row.via)
    }

    @Test
    fun aRowPrefersTheBondedNameOverAMigratedAddress() {
        val saved = listOf(SavedLaptop(bluetooth, Transport.BLUETOOTH, bluetooth, btAddress = bluetooth))
        assertEquals("Desk", laptopRows(saved, emptyList(), listOf(bluetooth to "Desk"), emptyList()).single().name)
    }

    @Test
    fun aRemoteLaptopNotAutoConnectingRestsAsNothing() {
        val row = laptopRows(listOf(wifi().copy(autoConnect = false)), emptyList(), emptyList(), emptyList()).single()
        assertEquals(RowStatus.NONE, row.status)
        assertFalse(row.reach.isEmpty())
    }

    @Test
    fun aLaptopOnBluetoothAndWifiIsOneRowInTheListWithBothKeys() {
        val rows = laptopRows(emptyList(), emptyList(), listOf(bluetooth to "Desk"), listOf(found(Transport.WIFI)))
        val merged = mergedRows(rows, null).single()
        assertEquals(listOf(Transport.BLUETOOTH, Transport.WIFI), merged.reach)
        assertEquals(setOf(bluetooth, net), merged.keys)
    }

    @Test
    fun twoLaptopsWithDifferentNamesStayTwoRows() {
        val rows = laptopRows(emptyList(), emptyList(), listOf(bluetooth to "Travel"), listOf(found(Transport.WIFI)))
        assertEquals(2, mergedRows(rows, null).size)
    }

    @Test
    fun twoBluetoothLaptopsWithOneNameStayTwoRows() {
        val other = "11:22:33:44:55:66"
        val rows = laptopRows(emptyList(), emptyList(), listOf(bluetooth to "Desk", other to "Desk"), emptyList())
        assertEquals(2, mergedRows(rows, null).size)
    }

    @Test
    fun aBluetoothAndANetworkRecordWithOneNameAreOneMergedRow() {
        val target = Target.Network(parseHex(hex)!!, "Desk", listOf(InetAddress.getByName("192.168.1.5")), 47321)
        val bt = Laptop(bluetooth, "Desk", Transport.BLUETOOTH, target)
        val netRecord = Laptop(net, "Desk", Transport.WIFI, target)
        val rows = laptopRows(emptyList(), listOf(bt, netRecord), emptyList(), emptyList())
        val merged = mergedRows(rows, null)
        assertEquals(1, merged.size)
        assertEquals(setOf(bluetooth, net), merged.single().keys)
    }
}
