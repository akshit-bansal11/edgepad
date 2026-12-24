package me.akshitbansal.edgepad.link.xfer

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import android.util.Log
import java.io.IOException
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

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
        val started = System.nanoTime()
        val deadline = started + TimeUnit.MILLISECONDS.toNanos(JOIN_MS)
        var missed: BroadcastReceiver? = null
        try {
            val opened = wifi.initialize(app, Looper.getMainLooper(), null) ?: return false
            synchronized(lock) {
                if (left) {
                    opened.close()
                    return false
                }
                manager = wifi
                channel = opened
                ssid = offer.ssid
            }
            missed = watchConnection(started)
            app.registerReceiver(
                missed,
                IntentFilter(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION),
                Context.RECEIVER_NOT_EXPORTED,
            )
            // One channel to scan when the laptop named it; a try that fails on it is followed by one of them all.
            val tries = if (offer.frequency > 0) listOf(offer.frequency, 0) else listOf(0)
            for (frequency in tries) {
                val builder =
                    WifiP2pConfig
                        .Builder()
                        .setNetworkName(offer.ssid)
                        .setPassphrase(offer.passphrase)
                if (frequency > 0) builder.setGroupOperatingFrequency(frequency)
                val on = if (frequency > 0) "on $frequency MHz" else "on every channel"
                val asked = System.nanoTime()
                val answered = CountDownLatch(1)
                val failed = AtomicBoolean(false)
                // Each try has its share of the deadline.
                val until = minOf(deadline, asked + TimeUnit.MILLISECONDS.toNanos(JOIN_MS / tries.size))
                synchronized(lock) {
                    if (left) return false
                    connect = Connect.PENDING
                }
                wifi.connect(
                    opened,
                    builder.build(),
                    object : WifiP2pManager.ActionListener {
                        override fun onSuccess() {
                            answered.countDown()
                        }

                        override fun onFailure(reason: Int) {
                            synchronized(lock) { connect = Connect.REFUSED }
                            failed.set(true)
                            Log.i(TAG, "Joining the direct link $on was refused: $reason")
                            answered.countDown()
                        }
                    },
                )
                if (!answered.await(until - System.nanoTime(), TimeUnit.NANOSECONDS)) return false
                Log.i(TAG, "Way 1 $on: connect answered after ${millis(System.nanoTime() - asked)} ms")
                // Joined once DHCP has given the group's interface an address beside the laptop's.
                val laptop = InetAddress.getByName(offer.ip)
                var found = 0L
                while (!left && !failed.get() && System.nanoTime() < until) {
                    // The group's own interface is made once the search has found the laptop. Gone again, the join
                    // failed: a connection broadcast with no group also arrives while it is only starting.
                    val made = hasGroupInterface()
                    if (found == 0L && made) {
                        found = System.nanoTime()
                        Log.i(TAG, "Way 1 $on: group interface after ${millis(found - asked)} ms")
                    } else if (found != 0L && !made) {
                        Log.i(TAG, "Way 1 $on: group interface gone, the join failed")
                        failed.set(true)
                    }
                    if (hasGroupAddress(laptop)) {
                        synchronized(lock) { connect = Connect.JOINED }
                        val searched = if (found == 0L) "unknown" else "${millis(found - asked)} ms"
                        val took = millis(System.nanoTime() - started)
                        Log.i(TAG, "Direct link $on: search $searched, joined after $took ms")
                        wifi.requestGroupInfo(opened) { group ->
                            if (group != null) Log.i(TAG, "Direct link on ${group.frequency} MHz")
                        }
                        return true
                    }
                    Thread.sleep(POLL_MS)
                }
                Log.i(TAG, "Direct link $on: no group after ${millis(System.nanoTime() - asked)} ms")
                // The pending connect is given up, and its answer waited for, before another is asked.
                if (left || !cancelled(wifi, opened)) return false
            }
        } catch (e: SecurityException) {
            Log.i(TAG, "Joining the direct link is not permitted", e)
        } catch (e: IOException) {
            Log.i(TAG, "The network interfaces could not be read", e)
        } finally {
            missed?.let { app.unregisterReceiver(it) }
        }
        return false
    }

    private fun millis(nanos: Long) = TimeUnit.NANOSECONDS.toMillis(nanos)

    private fun watchConnection(started: Long) =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
                val info =
                    intent.getParcelableExtra(
                        WifiP2pManager.EXTRA_WIFI_P2P_INFO,
                        WifiP2pInfo::class.java,
                    )
                val after = millis(System.nanoTime() - started)
                Log.i(TAG, "Way 1: connection changed after $after ms, group formed ${info?.groupFormed}")
            }
        }

    // True once nothing is pending, so another connect may be asked.
    private fun cancelled(
        wifi: WifiP2pManager,
        open: WifiP2pManager.Channel,
    ): Boolean {
        val answered = CountDownLatch(1)
        wifi.cancelConnect(
            open,
            object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    Log.i(TAG, "Way 1: pending connect cancelled")
                    answered.countDown()
                }

                override fun onFailure(reason: Int) {
                    Log.i(TAG, "Way 1: nothing to cancel, reason $reason")
                    answered.countDown()
                }
            },
        )
        val done = answered.await(CANCEL_MS, TimeUnit.MILLISECONDS)
        if (done) synchronized(lock) { connect = Connect.NOT_ASKED }
        Thread.sleep(SETTLE_MS)
        return done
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

    companion object {
        private const val TAG = "P2pJoiner"
        private const val JOIN_MS = 20_000L
        private const val POLL_MS = 200L
        private const val CANCEL_MS = 3_000L
        private const val SETTLE_MS = 1_000L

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

internal fun hasGroupInterface(): Boolean =
    NetworkInterface
        .getNetworkInterfaces()
        ?.toList()
        .orEmpty()
        .any { it.name.startsWith("p2p-") }

internal fun hasGroupAddress(laptop: InetAddress): Boolean =
    NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().any { nic ->
        nic.name.startsWith("p2p") &&
            nic.interfaceAddresses.any { samePrefix(it.address, laptop, it.networkPrefixLength.toInt()) }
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
