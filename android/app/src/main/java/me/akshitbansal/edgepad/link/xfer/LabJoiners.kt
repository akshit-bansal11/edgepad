package me.akshitbansal.edgepad.link.xfer

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import android.util.Log
import java.net.InetAddress
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.SocketFactory

private const val TAG = "DirectLab"
private const val ANSWER_MS = 3_000L
private const val POLL_MS = 500L
private const val PAIR_MS = 30_000L
private const val ADDRESS_MS = 20_000L
private const val DIALOG_MS = 40_000

/** The joiner for one way of the lab. Nothing here logs a name, an address, an SSID or a passphrase. */
fun labJoiner(
    app: Context,
    way: DirectWay,
): DirectJoiner =
    when (way) {
        DirectWay.JOIN -> P2pJoiner(app)
        DirectWay.PAIRED -> PairedJoiner(app)
        DirectWay.SPECIFIER -> SpecifierJoiner(app)
        DirectWay.REVERSE -> ReverseJoiner(app)
    }

/** One Wi-Fi Direct channel, and the calls on it that answer once. */
private class Radio(
    private val app: Context,
    private val tag: String,
) {
    private val manager = app.getSystemService(WifiP2pManager::class.java)
    private var channel: WifiP2pManager.Channel? = null

    @Volatile var left = false
        private set

    @Synchronized
    fun open(): Pair<WifiP2pManager, WifiP2pManager.Channel>? {
        val wifi = manager ?: return null
        if (left) return null
        val held = channel ?: wifi.initialize(app, Looper.getMainLooper(), null) ?: return null
        channel = held
        return wifi to held
    }

    /** Runs [call] and waits for its answer; true when it was accepted. */
    fun asked(
        what: String,
        call: (WifiP2pManager.ActionListener) -> Unit,
    ): Boolean {
        val answered = CountDownLatch(1)
        var accepted = false
        call(
            object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    accepted = true
                    Log.i(TAG, "$tag: $what accepted")
                    answered.countDown()
                }

                override fun onFailure(reason: Int) {
                    Log.i(TAG, "$tag: $what refused, reason $reason")
                    answered.countDown()
                }
            },
        )
        if (!answered.await(ANSWER_MS, TimeUnit.MILLISECONDS)) Log.i(TAG, "$tag: $what not answered")
        return accepted
    }

    /** This phone's Wi-Fi Direct name, which the laptop compares with who asks to connect. */
    fun ownName(): String? {
        val (wifi, open) = open() ?: return null
        val answered = CountDownLatch(1)
        val name = AtomicReference<String>()
        try {
            wifi.requestDeviceInfo(open) { device ->
                name.set(device?.deviceName)
                answered.countDown()
            }
        } catch (e: SecurityException) {
            Log.i(TAG, "$tag: own device not permitted", e)
            return null
        }
        answered.await(ANSWER_MS, TimeUnit.MILLISECONDS)
        val found = name.get()?.takeIf { it.isNotBlank() && '\n' !in it }
        if (found == null) Log.i(TAG, "$tag: this phone's direct name could not be read")
        return found
    }

    @Synchronized
    fun leave(undo: (WifiP2pManager, WifiP2pManager.Channel) -> Unit) {
        left = true
        val wifi = manager ?: return
        val held = channel ?: return
        channel = null
        undo(wifi, held)
    }
}

/** Waits for an address beside [laptop] on the group's interface, saying when the interface comes and goes. */
private fun awaitAddress(
    tag: String,
    laptop: InetAddress,
    ms: Long,
    left: () -> Boolean,
): Boolean {
    val started = System.nanoTime()
    var seen = false
    while (!left() && System.nanoTime() - started < TimeUnit.MILLISECONDS.toNanos(ms)) {
        val made = hasGroupInterface()
        if (made != seen) {
            val after = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
            Log.i(TAG, "$tag: group interface ${if (made) "up" else "gone"} after $after ms")
            seen = made
        }
        if (hasGroupAddress(laptop)) {
            Log.i(TAG, "$tag: address received")
            return true
        }
        Thread.sleep(POLL_MS)
    }
    Log.i(TAG, "$tag: no address in $ms ms")
    return false
}

/** Way 2: finds the laptop by its device name and pairs with push button, as Wi-Fi Direct devices do. */
private class PairedJoiner(
    app: Context,
) : DirectJoiner {
    private val radio = Radio(app, "Way 2")

    override fun prepare(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return radio.ownName()
    }

    override fun join(offer: DirectOffer): Boolean {
        if (offer.peer.isEmpty()) return false
        val (wifi, open) = radio.open() ?: return false
        try {
            if (!radio.asked("discovery") { wifi.discoverPeers(open, it) }) return false
            val peer = find(wifi, open, offer.peer) ?: return false
            val config = WifiP2pConfig()
            config.deviceAddress = peer.deviceAddress
            // The laptop is the owner already; the push button method is the default.
            config.groupOwnerIntent = 0
            // No dialog is expected on this side, which asks. One that shows is a finding: note it.
            if (!radio.asked("connect") { wifi.connect(open, config, it) }) return false
        } catch (e: SecurityException) {
            Log.i(TAG, "Way 2: not permitted", e)
            return false
        }
        return awaitAddress("Way 2", InetAddress.getByName(offer.ip), PAIR_MS) { radio.left }
    }

    private fun find(
        wifi: WifiP2pManager,
        open: WifiP2pManager.Channel,
        name: String,
    ): WifiP2pDevice? {
        val started = System.nanoTime()
        var most = 0
        while (!radio.left && System.nanoTime() - started < TimeUnit.MILLISECONDS.toNanos(ADDRESS_MS)) {
            val answered = CountDownLatch(1)
            val found = AtomicReference<WifiP2pDevice>()
            try {
                wifi.requestPeers(open) { list ->
                    most = maxOf(most, list.deviceList.size)
                    found.set(list.deviceList.firstOrNull { it.deviceName.equals(name, ignoreCase = true) })
                    answered.countDown()
                }
            } catch (e: SecurityException) {
                Log.i(TAG, "Way 2: peers not permitted", e)
                return null
            }
            answered.await(ANSWER_MS, TimeUnit.MILLISECONDS)
            found.get()?.let {
                val after = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
                Log.i(TAG, "Way 2: laptop found after $after ms, group owner ${it.isGroupOwner}")
                return it
            }
            Thread.sleep(POLL_MS)
        }
        Log.i(TAG, "Way 2: laptop not found among $most peers")
        return null
    }

    override fun leave() =
        radio.leave { wifi, open ->
            val closing =
                object : WifiP2pManager.ActionListener {
                    override fun onSuccess() = open.close()

                    override fun onFailure(reason: Int) = open.close()
                }
            val remove =
                object : WifiP2pManager.ActionListener {
                    override fun onSuccess() = wifi.removeGroup(open, closing)

                    override fun onFailure(reason: Int) = wifi.removeGroup(open, closing)
                }
            wifi.stopPeerDiscovery(open, null)
            wifi.cancelConnect(open, remove)
        }
}

/** Way 3: the group joined as a plain access point, only on a phone that keeps its router Wi-Fi meanwhile. */
private class SpecifierJoiner(
    private val app: Context,
) : DirectJoiner {
    private var callback: ConnectivityManager.NetworkCallback? = null

    @Volatile private var network: Network? = null

    override val sockets: SocketFactory?
        get() = network?.socketFactory

    override fun prepare(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val wifi = app.getSystemService(WifiManager::class.java) ?: return null
        val both = wifi.isStaConcurrencyForLocalOnlyConnectionsSupported
        Log.i(TAG, "Way 3: isStaConcurrencyForLocalOnlyConnectionsSupported $both")
        return if (both) "" else null
    }

    override fun join(offer: DirectOffer): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val connectivity = app.getSystemService(ConnectivityManager::class.java) ?: return false
        val done = CountDownLatch(1)
        val asked =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(found: Network) {
                    network = found
                    Log.i(TAG, "Way 3: network available")
                    done.countDown()
                }

                override fun onUnavailable() {
                    Log.i(TAG, "Way 3: unavailable, refused in the dialog or not found")
                    done.countDown()
                }
            }
        try {
            val specifier =
                WifiNetworkSpecifier
                    .Builder()
                    .setSsid(offer.ssid)
                    .setWpa2Passphrase(offer.passphrase)
                    .build()
            val request =
                NetworkRequest
                    .Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .setNetworkSpecifier(specifier)
                    .build()
            synchronized(this) {
                connectivity.requestNetwork(request, asked, DIALOG_MS)
                callback = asked
            }
            Log.i(TAG, "Way 3: asked, Android shows its dialog")
        } catch (e: SecurityException) {
            Log.i(TAG, "Way 3: not permitted", e)
            return false
        }
        done.await(DIALOG_MS + ANSWER_MS, TimeUnit.MILLISECONDS)
        return network != null
    }

    @Synchronized
    override fun leave() {
        val held = callback ?: return
        callback = null
        network = null
        app.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(held)
    }
}

/** Way 4: the roles reversed. This phone owns the group and the laptop pairs into it; the phone asks its user once. */
private class ReverseJoiner(
    private val app: Context,
) : DirectJoiner {
    private val radio = Radio(app, "Way 4")

    @Volatile private var made = false

    override fun prepare(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val name = radio.ownName() ?: return null
        val (wifi, open) = radio.open() ?: return null
        val frequency = routerFrequency()
        val on = if (frequency > 0) listOf(frequency, 0) else listOf(0)
        try {
            made = on.any { mhz -> radio.asked("group on $mhz MHz") { wifi.createGroup(open, config(mhz), it) } }
        } catch (e: SecurityException) {
            Log.i(TAG, "Way 4: not permitted", e)
        }
        return if (made) name else null
    }

    private fun config(mhz: Int): WifiP2pConfig {
        val random = UUID.randomUUID().toString().replace("-", "")
        val builder =
            WifiP2pConfig
                .Builder()
                .setNetworkName("DIRECT-ep-${random.take(6)}")
                .setPassphrase(random.takeLast(20))
        if (mhz > 0) builder.setGroupOperatingFrequency(mhz)
        return builder.build()
    }

    // The router's channel, so the radio need not share its time between two.
    private fun routerFrequency(): Int {
        val connectivity = app.getSystemService(ConnectivityManager::class.java) ?: return 0
        val capabilities = connectivity.activeNetwork?.let { connectivity.getNetworkCapabilities(it) }
        return (capabilities?.transportInfo as? WifiInfo)?.frequency?.coerceAtLeast(0) ?: 0
    }

    // The offer comes once the laptop is in the group, with its address there.
    override fun join(offer: DirectOffer): Boolean =
        awaitAddress("Way 4", InetAddress.getByName(offer.ip), ADDRESS_MS) { radio.left }

    override fun leave() =
        radio.leave { wifi, open ->
            if (!made) {
                open.close()
            } else {
                wifi.removeGroup(
                    open,
                    object : WifiP2pManager.ActionListener {
                        override fun onSuccess() = open.close()

                        override fun onFailure(reason: Int) = open.close()
                    },
                )
            }
        }
}
