package me.akshitbansal.edgepad.link

import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.util.Log
import me.akshitbansal.edgepad.link.net.LinkInitiator
import me.akshitbansal.edgepad.link.net.LinkWire
import me.akshitbansal.edgepad.link.net.PairingKeys
import me.akshitbansal.edgepad.link.net.RelayAddress
import me.akshitbansal.edgepad.link.net.RelayConnect
import me.akshitbansal.edgepad.link.net.RelayDial
import me.akshitbansal.edgepad.link.net.RemoteUiRules
import me.akshitbansal.edgepad.link.net.Sas
import me.akshitbansal.edgepad.link.net.SecureChannel
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketException
import java.security.GeneralSecurityException
import java.util.Collections
import java.util.WeakHashMap

/**
 * A TCP connection to a laptop on the same Wi-Fi or over USB tethering, with EDGL1 in front of the frames: a
 * resume when [keys] holds a pairing key for [laptopId], a pairing otherwise. The laptop's addresses are tried
 * one after another, the likeliest first ([orderHosts]), each for at most [CONNECT_TIMEOUT_MS]; one that answers
 * a resume but cannot prove it is the laptop ([LaptopLink.Cause.NOT_THIS_LAPTOP]) is passed over for the next.
 *
 * Once the socket is up every failure is a [LinkFailure]: the laptop was reached, so it is never
 * [LaptopLink.Cause.UNREACHABLE]. A stored key is never dropped on anything the network says, since a status or a
 * failed confirmation is no proof: a laptop that no longer knows this phone closes as
 * [LaptopLink.Cause.NOT_PAIRED], and the key is replaced only by a new pairing, [forcePair], that the owner
 * confirmed on the phone.
 *
 * When no address answers, and the laptop has sent a relay address (TEXT 62) for a pairing made here, the same resume
 * is tried through the relay. It only ever resumes: nothing pairs from away.
 */
class TcpTransport(
    private val hosts: List<InetAddress>,
    private val port: Int,
    private val laptopId: ByteArray,
    private val keys: () -> PairingKeys,
    private val phoneName: () -> String,
    private val forcePair: Boolean = false,
    // A scanned QR code's one-time secret: this attempt pairs by it, never resumes, and zeroes it when done.
    private val qrSecret: ByteArray? = null,
    private val initiator: LinkInitiator = LinkInitiator(),
    // Injected so the JVM tests, which have no android.os, can skip the keep-alive timers.
    private val tuneSocket: (Socket) -> Unit = ::shortenKeepAlive,
    private val relayOpen: (String, ByteArray, String, (Socket) -> Unit) -> Socket = { address, key, kind, opened ->
        RelayConnect.open(address, key, kind, tuneSocket, opened)
    },
    private val ownAddresses: () -> List<Pair<String, InetAddress>> = ::localAddresses,
    private val homeBudgetMs: Int = HOME_BUDGET_MS,
    // The transport the owner chose, tried ahead of other shared subnets when both are up.
    private val prefer: Transport? = null,
    // Direct remote dialer for this laptop, or null when remote access is off, unconfigured, or has no record.
    private val remote: (ByteArray) -> RelayDial? = { null },
) : LinkTransport {
    @Volatile private var socket: Socket? = null

    @Volatile private var closed = false

    @Volatile private var connectedHost: InetAddress? = null

    // Set once a laptop has proved it is the one asked for.
    @Volatile private var proved = false

    // The dialer that opened this link from away (direct remote or relay), null on the home network.
    @Volatile private var awayDial: RelayDial? = null

    @Volatile private var remoteLink = false

    override val peer: InetAddress? get() = connectedHost

    @Volatile override var via: Transport? = null
        private set

    @Volatile override var deviceId: String? = null
        private set

    override fun relayAddress(address: String) {
        if (!proved || (address.isNotEmpty() && RelayAddress.parse(address) == null)) return
        // An address that cannot be kept costs only reaching the laptop from away, never this link.
        try {
            keys().saveRelayAddress(laptopId, address)
        } catch (e: IOException) {
            return
        } catch (e: GeneralSecurityException) {
            return
        }
    }

    override fun remoteJoin(text: String): Pair<String, String>? {
        // Remote links and pairing attempts never join or wipe remote access records.
        if (!proved || awayDial != null || forcePair || qrSecret != null) return null
        if (text.isEmpty()) {
            try {
                val stored = keys()
                if (stored.hasRemote(laptopId)) stored.removeRemote(laptopId)
            } catch (e: IOException) {
                return null
            } catch (e: GeneralSecurityException) {
                return null
            }
            return null
        }
        return parseRemoteJoin(text)
    }

    override val relayDial: RelayDial?
        get() = awayDial

    override val isRemote: Boolean
        get() = remoteLink

    override fun open(
        showCode: (Sas) -> Unit,
        confirmed: () -> Boolean,
    ): Streams =
        try {
            openAny(showCode, confirmed)
        } finally {
            qrSecret?.fill(0)
        }

    // The home network first, always; the relay only when nothing there became a link.
    private fun openAny(
        showCode: (Sas) -> Unit,
        confirmed: () -> Boolean,
    ): Streams {
        val order = orderHosts(hosts, ownAddresses(), prefer)
        // The addresses the short home budget skipped or cut off.
        val cut = mutableListOf<InetAddress>()
        return try {
            openHome(showCode, confirmed, homeDeadline(), order, cut)
        } catch (e: IOException) {
            if (closed) throw e
            val awayFailure =
                try {
                    openAway()?.let { return it }
                    null
                } catch (failure: LinkFailure) {
                    failure
                }
            // With no away link after all, cut addresses get their full time, or a slow laptop at home is missed.
            if (cut.isEmpty()) throw awayFailure ?: e
            try {
                openHome(showCode, confirmed, null, cut, mutableListOf())
            } catch (homeAgain: IOException) {
                if (closed || awayFailure == null) throw homeAgain
                throw awayFailure
            }
        }
    }

    // With a remote record or relay to fall back to, the whole home attempt is short: the phone that is away must not
    // wait out every address on every retry. Null without one, where each address keeps its own limits.
    private fun homeDeadline(): Long? {
        if (forcePair || qrSecret != null) return null
        val stored = keys()
        if (stored.relayAddress(laptopId) == null && !stored.hasRemote(laptopId)) return null
        return System.nanoTime() + homeBudgetMs * NANOS_PER_MS
    }

    private fun openAway(): Streams? {
        if (closed || forcePair || qrSecret != null) return null
        val stored = keys()
        val direct = remote(laptopId)
        if (direct != null) {
            val key = stored.pairingKey(laptopId) ?: return null
            return openVia(direct, stored, key, savedDial = direct, directRemote = true)
        }
        val address = stored.relayAddress(laptopId) ?: return null
        val key = stored.pairingKey(laptopId) ?: return null
        return openVia(
            { kind, opened -> relayOpen(address, key, kind, opened) },
            stored,
            key,
            savedDial = relayDialFor(address),
        )
    }

    private fun openVia(
        dial: RelayDial,
        stored: PairingKeys,
        key: ByteArray,
        savedDial: RelayDial,
        directRemote: Boolean = false,
    ): Streams? {
        var joined: Socket? = null
        try {
            val s = dial("main", ::adopt)
            joined = s
            s.soTimeout = MESSAGE_TIMEOUT_MS
            val result = initiator.resume(s.getInputStream(), s.getOutputStream(), stored.phoneId, laptopId, key)
            val channel = result.channel
            if (result.status != LinkWire.STATUS_OK || channel == null) {
                closeQuietly(s)
                return null
            }
            remoteLink = directRemote
            awayDial = savedDial
            return ready(s, stored, channel)
        } catch (e: IOException) {
            joined?.let(::closeQuietly)
            if (directRemote) RemoteUiRules.remoteErrorCause(e)?.let { throw LinkFailure(LaptopLink.Closure(it)) }
            return null
        } catch (e: GeneralSecurityException) {
            joined?.let(::closeQuietly)
            return null
        } finally {
            key.fill(0)
        }
    }

    private fun relayDialFor(address: String): RelayDial =
        { kind: String, opened: (Socket) -> Unit ->
            val key = keys().pairingKey(laptopId) ?: throw IOException("Not paired with this laptop")
            try {
                relayOpen(address, key, kind, opened)
            } finally {
                key.fill(0)
            }
        }

    private fun adopt(s: Socket) {
        socket = s
        // A close() that ran before this found no socket to close.
        if (closed) closeQuietly(s)
    }

    private fun ready(
        s: Socket,
        stored: PairingKeys,
        channel: SecureChannel,
    ): Streams {
        s.soTimeout = 0
        // Read here, where the keys already are, for LaptopLink to send once the laptop has taken this phone. A device
        // id that cannot be saved costs only this link's TEXT 43, never the link.
        deviceId =
            try {
                stored.deviceIdFor(laptopId)
            } catch (e: IOException) {
                null
            }
        proved = true
        return Streams(channel.input, channel.output)
    }

    private fun openHome(
        showCode: (Sas) -> Unit,
        confirmed: () -> Boolean,
        deadline: Long?,
        order: List<InetAddress>,
        cut: MutableList<InetAddress>,
    ): Streams {
        var last = IOException("The laptop has no address to connect to")
        for ((index, host) in order.withIndex()) {
            val left = deadline?.let { ((it - System.nanoTime()) / NANOS_PER_MS).toInt() }
            if (left != null && left <= 0) {
                cut += order.drop(index)
                break
            }
            val s =
                try {
                    connect(host, left)
                } catch (e: IOException) {
                    if (closed) throw e
                    if (left != null && left < CONNECT_TIMEOUT_MS) cut += host
                    last = e
                    continue
                }
            try {
                val streams = handshake(s, showCode, confirmed)
                connectedHost = host
                via = interfaceOf(s.localAddress)?.let(::transportOfInterface)
                return streams
            } catch (e: LinkFailure) {
                // Something else on the network may answer at one of the laptop's addresses: one that cannot
                // prove it is the laptop ends the try at that address only, never the attempt.
                closeQuietly(s)
                if (closed || e.closure.cause != LaptopLink.Cause.NOT_THIS_LAPTOP) {
                    throw e
                }
                last = e
            } catch (e: IOException) {
                closeQuietly(s)
                // A hang-up is the owner's no; a laptop that went quiet past the timeout is a lost link.
                throw LinkFailure(closureOf(e, connectReturned = true, handshakeDone = false))
            } catch (e: GeneralSecurityException) {
                // The laptop sent a key that is not a point on the curve: nothing it says can be trusted.
                closeQuietly(s)
                throw LinkFailure(LaptopLink.Closure(LaptopLink.Cause.PAIRING_FAILED))
            }
        }
        throw last
    }

    override fun close() {
        closed = true
        socket?.let(::closeQuietly)
    }

    private fun closeQuietly(s: Socket) {
        try {
            s.close()
        } catch (e: IOException) {
            // Already broken; closing is all that was asked for.
        }
    }

    private fun connect(
        host: InetAddress,
        limitMs: Int?,
    ): Socket {
        val s = Socket()
        socket = s
        // A close() that ran before the line above found no socket to close.
        if (closed) {
            s.close()
            throw IOException("Closed before connecting")
        }
        try {
            s.connect(InetSocketAddress(host, port), minOf(CONNECT_TIMEOUT_MS, limitMs ?: CONNECT_TIMEOUT_MS))
            s.tcpNoDelay = true
            s.keepAlive = true
            tuneSocket(s)
            s.soTimeout = minOf(MESSAGE_TIMEOUT_MS, limitMs ?: MESSAGE_TIMEOUT_MS)
            return s
        } catch (e: IOException) {
            s.close()
            throw e
        }
    }

    private fun handshake(
        s: Socket,
        showCode: (Sas) -> Unit,
        confirmed: () -> Boolean,
    ): Streams {
        val input = s.getInputStream()
        val output = s.getOutputStream()
        // Opened here, on the link thread: the first open reads storage, and the name is a settings lookup.
        val stored = keys()
        val key = if (forcePair || qrSecret != null) null else stored.pairingKey(laptopId)
        val result =
            when {
                key != null -> {
                    try {
                        initiator.resume(input, output, stored.phoneId, laptopId, key)
                    } finally {
                        key.fill(0)
                    }
                }

                qrSecret != null -> {
                    initiator.pairQr(input, output, stored.phoneId, phoneName(), laptopId, qrSecret)
                }

                else -> {
                    initiator.pair(input, output, stored.phoneId, phoneName(), laptopId, confirmed) { sas ->
                        // The owner walks to the laptop and types; the phone's own limit on that is the screen's.
                        s.soTimeout = PAIRING_TIMEOUT_MS
                        showCode(sas)
                    }
                }
            }
        closureForStatus(result.status)?.let { throw LinkFailure(it) }
        // A resume whose answer could not prove it came from the laptop, or a pairing another laptop answered,
        // nobody finished on the laptop, or the owner said was not accepted. Nothing is stored or forgotten either
        // way, and a failed proof is no reason to pair again: whatever answered may not be the laptop at all. A QR
        // pairing answered under another id than the code's is not the laptop on the screen: the next address may be.
        val channel = result.channel
        if (channel == null) {
            val other = qrSecret != null && !result.laptopId.contentEquals(laptopId)
            val cause = if (key != null || other) LaptopLink.Cause.NOT_THIS_LAPTOP else LaptopLink.Cause.PAIRING_FAILED
            throw LinkFailure(LaptopLink.Closure(cause))
        }
        if (key == null) {
            // The owner said yes, and the laptop proved it is the one asked for: only now is a key kept or replaced.
            stored.save(laptopId, result.pairingKey)
            result.pairingKey.fill(0)
        }
        return ready(s, stored, channel)
    }

    // The name of the interface that carries [address], null when it cannot be told.
    private fun interfaceOf(address: InetAddress): String? =
        try {
            NetworkInterface.getByInetAddress(address)?.name
        } catch (e: SocketException) {
            null
        }

    /**
     * The link sends nothing while idle and its read has no timeout, so a laptop that vanished (lid shut, Wi-Fi
     * gone) would look connected until the kernel's default keep-alive gave up, about fifteen minutes. These
     * timers make the dead peer fail the read in KEEPALIVE_IDLE_S + KEEPALIVE_COUNT * KEEPALIVE_INTERVAL_S, the
     * existing read-failure path then reports the drop. The wire protocol is untouched. A device that refuses
     * the timers keeps the system's slower plain keep-alive.
     */
    internal companion object {
        fun shortenKeepAlive(s: Socket) {
            try {
                // The Socket has no public descriptor; this one reaches the same socket and its options.
                val pfd = ParcelFileDescriptor.fromSocket(s)
                try {
                    Os.setsockoptInt(pfd.fileDescriptor, OsConstants.IPPROTO_TCP, TCP_KEEPIDLE, KEEPALIVE_IDLE_S)
                    Os.setsockoptInt(pfd.fileDescriptor, OsConstants.IPPROTO_TCP, TCP_KEEPINTVL, KEEPALIVE_INTERVAL_S)
                    Os.setsockoptInt(pfd.fileDescriptor, OsConstants.IPPROTO_TCP, TCP_KEEPCNT, KEEPALIVE_COUNT)
                    // An unanswered ping keeps the kernel retransmitting, which holds keep-alive off: this bounds it.
                    Os.setsockoptInt(pfd.fileDescriptor, OsConstants.IPPROTO_TCP, TCP_USER_TIMEOUT, USER_TIMEOUT_MS)
                } finally {
                    // From Android 10 it is a copy, to be closed. Android 9 wraps the socket's own descriptor: closing
                    // or detaching it ends the connection, and so would collecting it, so it is kept with the socket.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) pfd.close() else heldDescriptors[s] = pfd
                }
            } catch (e: ErrnoException) {
                Log.w(TAG, "Short keep-alive timers refused; using the system default", e)
            } catch (e: IOException) {
                Log.w(TAG, "Short keep-alive timers unavailable; using the system default", e)
            }
        }

        // Android 9 only. Once the socket is closed the shared descriptor is spent, so a later collection closes nothing.
        private val heldDescriptors: MutableMap<Socket, ParcelFileDescriptor> =
            Collections.synchronizedMap(WeakHashMap())

        const val TAG = "TcpTransport"

        // Linux's TCP option numbers (linux/tcp.h); android.system.OsConstants does not expose them.
        const val TCP_KEEPIDLE = 4
        const val TCP_KEEPINTVL = 5
        const val TCP_KEEPCNT = 6
        const val TCP_USER_TIMEOUT = 18

        /** Data sent and not acknowledged for this long fails the socket. */
        const val USER_TIMEOUT_MS = 20_000

        /** Idle 10 s, then 3 probes 5 s apart: a dead peer is seen after about 25 s. */
        const val KEEPALIVE_IDLE_S = 10
        const val KEEPALIVE_INTERVAL_S = 5
        const val KEEPALIVE_COUNT = 3

        const val CONNECT_TIMEOUT_MS = 3_000

        /** The whole try at the home addresses when the relay can be tried after it. */
        const val HOME_BUDGET_MS = 5_000
        const val NANOS_PER_MS = 1_000_000L

        /** The longest wait for one handshake message, as the laptop allows. */
        const val MESSAGE_TIMEOUT_MS = 10_000

        /** The pairing screen's countdown: the laptop gives its owner 60 s, the phone a little more. */
        const val PAIRING_TIMEOUT_MS = 90_000
    }
}

/**
 * What a handshake reply's status closes the link with, or null to carry on. Pure, so a test covers it without
 * a socket.
 */
internal fun closureForStatus(status: Int): LaptopLink.Closure? =
    when (status) {
        LinkWire.STATUS_OK -> null
        LinkWire.STATUS_BUSY -> LaptopLink.Closure(LaptopLink.Cause.PAIRING_LOCKED)
        LinkWire.STATUS_UNKNOWN_PHONE -> LaptopLink.Closure(LaptopLink.Cause.NOT_PAIRED)
        LinkWire.STATUS_QR_GONE -> LaptopLink.Closure(LaptopLink.Cause.QR_GONE)
        else -> LaptopLink.Closure(LaptopLink.Cause.UNEXPECTED, "link status $status")
    }

/**
 * The laptop's addresses in the order to try them: those on the same /24 as one of this phone's IPv4 addresses on
 * [prefer] first, then those on the same /24 as another of this phone's IPv4 addresses, then other IPv4, then IPv6,
 * each group in the order given. Nothing is dropped, so the remaining addresses stay a fallback. [own] pairs each
 * interface name with its address, mapped through [transportOfInterface]; with [prefer] null the order is unchanged.
 */
internal fun orderHosts(
    hosts: List<InetAddress>,
    own: List<Pair<String, InetAddress>>,
    prefer: Transport? = null,
): List<InetAddress> {
    val preferred =
        if (prefer == null) {
            emptySet()
        } else {
            own
                .filter { (iface, _) -> transportOfInterface(iface) == prefer }
                .mapNotNull { (_, address) -> slash24(address) }
                .toSet()
        }
    val shared = own.mapNotNull { (_, address) -> slash24(address) }.toSet()
    return hosts.sortedBy {
        val net = slash24(it)
        when {
            net != null && net in preferred -> 0
            net != null && net in shared -> 1
            it is Inet4Address -> 2
            else -> 3
        }
    }
}

private fun slash24(address: InetAddress): List<Byte>? =
    if (address is Inet4Address) address.address.copyOf(3).toList() else null

private fun localAddresses(): List<Pair<String, InetAddress>> =
    try {
        NetworkInterface
            .getNetworkInterfaces()
            ?.toList()
            .orEmpty()
            .filter { it.isUp }
            .flatMap { net -> net.inetAddresses.toList().map { net.name to it } }
    } catch (e: SocketException) {
        emptyList()
    }
