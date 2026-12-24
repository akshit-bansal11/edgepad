package me.akshitbansal.edgepad.link.xfer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import android.util.Log
import java.io.IOException
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Joins a laptop's Wi-Fi Direct group by name and passphrase, keeping the phone on its router Wi-Fi. Nothing is held
 * before [join] or after [leave]; Android drops the group of a process that dies. Nothing here logs the offer.
 */
class P2pJoiner(
    private val app: Context,
) : DirectJoiner {
    private val lock = Any()
    private var manager: WifiP2pManager? = null
    private var channel: WifiP2pManager.Channel? = null
    private var ssid = ""
    private var connect = Connect.NOT_ASKED

    @Volatile private var left = false

    override fun join(offer: DirectOffer): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val wifi = app.getSystemService(WifiP2pManager::class.java) ?: return false
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(JOIN_MS)
        try {
            val opened = wifi.initialize(app, Looper.getMainLooper(), null) ?: return false
            synchronized(lock) {
                if (left) {
                    opened.close()
                    return false
                }
                manager = wifi
                channel = opened
            }
            val config =
                WifiP2pConfig
                    .Builder()
                    .setNetworkName(offer.ssid)
                    .setPassphrase(offer.passphrase)
                    .build()
            val answered = CountDownLatch(1)
            synchronized(lock) {
                if (left) return false
                ssid = offer.ssid
                connect = Connect.PENDING
            }
            wifi.connect(
                opened,
                config,
                object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        answered.countDown()
                    }

                    override fun onFailure(reason: Int) {
                        synchronized(lock) { connect = Connect.REFUSED }
                        Log.i(TAG, "Joining the direct link was refused: $reason")
                        answered.countDown()
                    }
                },
            )
            val inTime = answered.await(JOIN_MS, TimeUnit.MILLISECONDS)
            if (!inTime || synchronized(lock) { connect } == Connect.REFUSED) return false
            // Joined once DHCP has given the group's interface an address beside the laptop's.
            val laptop = InetAddress.getByName(offer.ip)
            while (!left && System.nanoTime() < deadline) {
                if (hasGroupAddress(laptop)) {
                    synchronized(lock) { connect = Connect.JOINED }
                    wifi.requestGroupInfo(opened) { group ->
                        if (group != null) Log.i(TAG, "Direct link on ${group.frequency} MHz")
                    }
                    return true
                }
                Thread.sleep(POLL_MS)
            }
        } catch (e: SecurityException) {
            Log.i(TAG, "Joining the direct link is not permitted", e)
        } catch (e: IOException) {
            Log.i(TAG, "The network interfaces could not be read", e)
        }
        return false
    }

    override fun leave() {
        left = true
        val wifi: WifiP2pManager
        val open: WifiP2pManager.Channel
        val step: Leave
        val name: String
        synchronized(lock) {
            wifi = manager ?: return
            open = channel ?: return
            step = leaveStep(connect)
            name = ssid
            manager = null
            channel = null
        }
        when (step) {
            Leave.CLOSE -> {
                open.close()
            }

            Leave.REMOVE -> {
                removeOwn(wifi, open, name)
            }

            Leave.CANCEL_THEN_REMOVE -> {
                wifi.cancelConnect(
                    open,
                    object : WifiP2pManager.ActionListener {
                        override fun onSuccess() = removeOwn(wifi, open, name)

                        override fun onFailure(reason: Int) = removeOwn(wifi, open, name)
                    },
                )
            }
        }
    }

    // Only the group this attempt asked for: another app's is left alone.
    private fun removeOwn(
        wifi: WifiP2pManager,
        open: WifiP2pManager.Channel,
        name: String,
    ) {
        try {
            wifi.requestGroupInfo(open) { group ->
                if (group?.networkName == name) wifi.removeGroup(open, closing(open)) else open.close()
            }
        } catch (e: SecurityException) {
            Log.i(TAG, "The group could not be read", e)
            open.close()
        }
    }

    private fun closing(open: WifiP2pManager.Channel) =
        object : WifiP2pManager.ActionListener {
            override fun onSuccess() = open.close()

            override fun onFailure(reason: Int) = open.close()
        }

    private fun hasGroupAddress(laptop: InetAddress): Boolean =
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().any { nic ->
            nic.name.startsWith("p2p") &&
                nic.interfaceAddresses.any { samePrefix(it.address, laptop, it.networkPrefixLength.toInt()) }
        }

    companion object {
        private const val TAG = "P2pJoiner"
        private const val JOIN_MS = 8_000L
        private const val POLL_MS = 200L

        /**
         * Whether a transfer to [laptop] may ask for a direct link: Android 13 or later, the nearby-devices
         * permission already granted (it is never asked for here), and [laptop] on the router Wi-Fi's own subnet,
         * so not over USB tethering, a hotspot of this phone or a VPN.
         */
        fun usable(
            app: Context,
            laptop: InetAddress,
        ): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
            val granted = app.checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES)
            if (granted != PackageManager.PERMISSION_GRANTED) return false
            val connectivity = app.getSystemService(ConnectivityManager::class.java) ?: return false
            val network = connectivity.activeNetwork ?: return false
            val wifi = connectivity.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            if (wifi != true) return false
            val addresses = connectivity.getLinkProperties(network)?.linkAddresses.orEmpty()
            return addresses.any { samePrefix(it.address, laptop, it.prefixLength) }
        }
    }
}

/** How far an attempt's `connect` got. */
internal enum class Connect { NOT_ASKED, PENDING, REFUSED, JOINED }

/** What leaving an attempt does. */
internal enum class Leave { CLOSE, CANCEL_THEN_REMOVE, REMOVE }

// Nothing asked for, or refused: nothing of ours to cancel, and another app's connection may be there.
internal fun leaveStep(connect: Connect): Leave =
    when (connect) {
        Connect.NOT_ASKED, Connect.REFUSED -> Leave.CLOSE
        Connect.PENDING -> Leave.CANCEL_THEN_REMOVE
        Connect.JOINED -> Leave.REMOVE
    }

/** Whether [a] and [b] are IPv4 or IPv6 addresses of one subnet of [bits] bits. */
internal fun samePrefix(
    a: InetAddress,
    b: InetAddress,
    bits: Int,
): Boolean {
    val own = a.address
    val other = b.address
    if (own.size != other.size || bits !in 1..own.size * Byte.SIZE_BITS) return false
    return (0 until bits).all { bit ->
        val mask = 0x80 shr (bit % Byte.SIZE_BITS)
        val at = bit / Byte.SIZE_BITS
        own[at].toInt() and mask == other[at].toInt() and mask
    }
}
