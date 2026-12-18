package me.akshitbansal.edgepad.link.wake

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Sends a sleeping laptop its magic packet over the phone's Wi-Fi: UDP port 9, to 255.255.255.255, to the Wi-Fi
 * network's own broadcast address, and to the laptop's last address when that is on the same network. Three rounds
 * 200 ms apart on one short-lived thread, then nothing runs. Bluetooth cannot wake a sleeping laptop (D10).
 */
class Waker(
    context: Context,
) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    /** The Wi-Fi network the phone is on now, or null when it is on none. */
    fun wifi(): Network? =
        connectivity?.activeNetwork?.takeIf {
            connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }

    /** Sends the packet for [mac] on [network], also to whichever of [hosts] is on that network. */
    fun wake(
        network: Network,
        mac: String,
        hosts: List<String>,
    ) {
        val link = connectivity?.getLinkProperties(network)?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        val targets = mutableListOf(InetAddress.getByAddress(ByteArray(IPV4_BYTES) { ALL_ONES }))
        if (link != null) {
            val own = link.address.address
            targets += InetAddress.getByAddress(MagicPacket.broadcast(own, link.prefixLength))
            // Only literals are saved, so this never looks a name up.
            hosts
                .map(InetAddress::getByName)
                .filter { it is Inet4Address && MagicPacket.sameNetwork(own, it.address, link.prefixLength) }
                .forEach(targets::add)
        }
        val packet = MagicPacket.bytes(mac)
        Thread({ send(network, packet, targets) }, "wake").start()
    }

    private fun send(
        network: Network,
        packet: ByteArray,
        targets: List<InetAddress>,
    ) {
        try {
            DatagramSocket().use { socket ->
                network.bindSocket(socket)
                socket.broadcast = true
                repeat(ROUNDS) { round ->
                    if (round > 0) Thread.sleep(GAP_MS)
                    targets.forEach { socket.send(DatagramPacket(packet, packet.size, it, PORT)) }
                }
            }
        } catch (e: IOException) {
            // Wi-Fi went while sending: the page says the laptop did not answer once its wait runs out.
        } catch (e: SecurityException) {
            // Local network access was taken away: the same outcome as above.
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private companion object {
        const val PORT = 9
        const val ROUNDS = 3
        const val GAP_MS = 200L
        const val IPV4_BYTES = 4
        const val ALL_ONES: Byte = -1
    }
}
