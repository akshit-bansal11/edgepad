package me.akshitbansal.edgepad.link

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.link.net.LinkKeys
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface

/** Android tells of the networks already there within a moment of asking; until then nothing is concluded. */
private const val SETTLE_MS = 1_000L

/** This phone's hotspot and its tethering are no networks of its own to Android; they stand in the set as this. */
private const val OWN = -1L
private val OWN_NAMES = listOf("ap", "swlan", "wlan", "rndis", "usb", "ncm")

/** Sent by Android as tethering or the hotspot is switched; heard only while a laptop is waited for. */
private const val TETHER_CHANGED = "android.net.conn.TETHER_STATE_CHANGED"

/**
 * [Networks] from a network callback, registered only between [watch] and its stop: no polling and no wake lock.
 * Every network is asked for, not only the default one, or a Wi-Fi without internet beside mobile data is never seen.
 */
class PhoneNetworks(
    private val context: Context,
) : Networks {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    // The main thread's: what the callback has said is there.
    private val found = HashMap<Long, NetworkCapabilities>()
    private var since: Long? = null

    override fun relayed(laptopId: ByteArray): Boolean {
        val keys = LinkKeys.open(context)
        return keys.relayAddress(laptopId) != null ||
            (context.resources.getBoolean(R.bool.remote_enabled) && keys.hasRemote(laptopId))
    }

    override fun usable(relayed: Boolean): Set<Long>? {
        val started = since ?: return null
        if (SystemClock.elapsedRealtime() - started < SETTLE_MS) return null
        val near =
            found.filterValues {
                it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    (relayed && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
            }
        return if (own()) near.keys + OWN else near.keys.toSet()
    }

    override fun watch(changed: () -> Unit): () -> Unit {
        val manager = connectivity ?: return {}
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    val new = found.put(network.networkHandle, networkCapabilities) == null
                    if (new) changed()
                }

                override fun onLost(network: Network) {
                    found.remove(network.networkHandle)
                    changed()
                }
            }
        found.clear()
        since = SystemClock.elapsedRealtime()
        manager.registerNetworkCallback(NetworkRequest.Builder().build(), callback, main)
        val tethering =
            object : BroadcastReceiver() {
                override fun onReceive(
                    received: Context,
                    intent: Intent,
                ) = changed()
            }
        // Exported: the tethering module sends it under its own user, and the action is one only the system may send.
        val filter = IntentFilter(TETHER_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(tethering, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(tethering, filter)
        }
        return {
            since = null
            manager.unregisterNetworkCallback(callback)
            context.unregisterReceiver(tethering)
        }
    }

    // A hotspot's or a tether's interface is up with an address while the phone itself is on no network.
    private fun own(): Boolean =
        try {
            NetworkInterface.getNetworkInterfaces()?.asSequence().orEmpty().any { face ->
                OWN_NAMES.any(face.name::startsWith) &&
                    face.isUp &&
                    face.inetAddresses.asSequence().any { it is Inet4Address }
            }
        } catch (e: IOException) {
            // Unreadable: taken as there, so that nobody is held back by it.
            true
        }
}
