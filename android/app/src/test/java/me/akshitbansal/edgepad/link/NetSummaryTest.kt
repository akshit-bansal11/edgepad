package me.akshitbansal.edgepad.link

import org.junit.Assert.assertTrue
import org.junit.Test

class NetSummaryTest {
    @Test
    fun noNetworkNameIsKeptAnywhere() {
        val classes = listOf(NetInfo::class.java, PhoneSnapshot::class.java)
        val fields = classes.flatMap { it.declaredFields.toList() }.map { it.name.lowercase() }
        assertTrue(fields.none { "ssid" in it || "bssid" in it || it == "name" || "network" in it })
    }
}
