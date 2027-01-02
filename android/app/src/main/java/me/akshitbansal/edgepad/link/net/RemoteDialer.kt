package me.akshitbansal.edgepad.link.net

import android.util.Log
import java.io.IOException
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.security.GeneralSecurityException
import java.util.Base64

/** ICE failed or timed out, or the laptop did not answer in time. */
class NoDirectPath : IOException("No direct connection from this network")

/** The laptop is not connected to the signalling server. */
class LaptopOffline : IOException("The laptop is not online")

/** The server no longer lists this phone or its laptop; the saved record has been deleted. */
class RemoteRemoved : IOException("Remote access was removed")

/**
 * Opens direct WebRTC connections to a paired laptop through the signalling server (`docs/PROTOCOL.md`,
 * "Remote access (direct)"). The first call (`main`) signs in, exchanges sealed SDP, opens `main`, and closes the
 * WebSocket. Later calls open `bulk` or `media` on the same peer. Closing `main` closes the peer and every channel.
 *
 * Nothing is loaded or allocated while remote access is off or no record exists. Blocks: never on the main thread.
 */
internal class RemoteDialer(
    private val enabled: () -> Boolean,
    private val server: URI?,
    private val pairingKey: (ByteArray) -> ByteArray?,
    private val remoteAccount: (ByteArray) -> RemoteAccount?,
    private val removeRemote: (ByteArray) -> Unit,
    private val deviceKeys: DeviceKeys,
    private val available: () -> Boolean = Rtc::available,
    private val openSignal: (URI, String, (Socket) -> Unit) -> SignalConnection = ::realSignal,
    private val openPeer: (String) -> RtcPeerHandle = ::realPeer,
    private val newId: () -> String = RemoteCrypto::newId,
    private val clockNs: () -> Long = System::nanoTime,
    private val stunUrl: String = DEFAULT_STUN_URL,
    private val signalTimeoutMs: Int = SIGNAL_TIMEOUT_MS,
    private val iceTimeoutMs: Int = ICE_TIMEOUT_MS,
    private val onLog: (String) -> Unit = { Log.w(TAG, it) },
) {
    /**
     * Returns a [RelayDial] for [laptopId], or null when remote access is off, no server is configured, no record is
     * saved for [laptopId], or the native library is unavailable.
     */
    fun dial(laptopId: ByteArray): RelayDial? {
        val uri = server ?: return null
        if (!enabled() || remoteAccount(laptopId) == null || !available()) return null
        val session = PeerSession(laptopId.copyOf())
        return { kind, opened -> open(uri, session, kind, opened) }
    }

    private fun open(
        uri: URI,
        session: PeerSession,
        kind: String,
        opened: (Socket) -> Unit,
    ): Socket {
        if (kind == MAIN_LABEL) return openMain(uri, session, opened)
        if (kind !in EXTRA_LABELS) throw IOException("Unsupported remote channel")
        return openExtra(session, kind, opened)
    }

    private fun openMain(
        uri: URI,
        session: PeerSession,
        opened: (Socket) -> Unit,
    ): Socket {
        val cancel = DialCancel()
        // Handed out before any blocking work so caller close() cancels the WebSocket, channel, or peer immediately.
        opened(cancel)
        val account = remoteAccount(session.laptopId) ?: throw IOException(NO_RECORD)
        val key = pairingKey(session.laptopId) ?: throw IOException(NO_KEY)
        var succeeded = false
        try {
            val signal = openSignal(uri, account.accountId) { cancel.track(it) }
            cancel.track(signal)
            signIn(signal, session.laptopId, account)

            val sid = newId()
            val np = newId()
            sendSealed(signal, key, account, sid, RemoteJson.encodeHello(np))
            val nl = awaitReady(signal, key, account, sid, np, cancel)

            if (cancel.cancelled) throw IOException(CANCELLED)
            val peer = openPeer(stunUrl)
            cancel.track(peer)
            val pendingMain = peer.createChannel(MAIN_LABEL)
            cancel.track(pendingMain)

            val offerSdp = peer.offer(iceTimeoutMs)
            if (offerSdp.toByteArray(Charsets.UTF_8).size !in 1..Rtc.MAX_SDP) throw NoDirectPath()
            if (cancel.cancelled) throw IOException(CANCELLED)

            sendSealed(signal, key, account, sid, RemoteJson.encodeOffer(np, nl, offerSdp))
            val answerSdp = awaitAnswer(signal, key, account, sid, np, nl, cancel)
            if (cancel.cancelled) throw IOException(CANCELLED)

            peer.acceptAnswer(answerSdp)
            val dataChannel = pendingMain.waitOpen(iceTimeoutMs)
            cancel.track(dataChannel)
            if (cancel.cancelled) throw IOException(CANCELLED)

            // The WebSocket is no longer needed once the data channel is open (PROTOCOL.md 2.4).
            closeQuietly(signal)
            if (cancel.cancelled || !session.attachMain(peer, dataChannel)) throw IOException(CANCELLED)
            val socket = ChannelSocket(dataChannel, onClose = session::close)
            opened(socket)
            cancel.release()
            succeeded = true
            return socket
        } catch (e: RemoteRemoved) {
            removeQuietly(session.laptopId)
            throw e
        } catch (e: LaptopOffline) {
            throw e
        } catch (e: NoDirectPath) {
            throw e
        } catch (e: GeneralSecurityException) {
            onLog("Remote dial failed (${e::class.java.simpleName})")
            throw IOException(FAILED)
        } catch (e: IOException) {
            onLog("Remote dial failed (${e::class.java.simpleName})")
            throw if (cancel.cancelled) IOException(CANCELLED) else e
        } finally {
            key.fill(0)
            if (!succeeded) {
                cancel.close()
                session.close()
            }
        }
    }

    private fun openExtra(
        session: PeerSession,
        kind: String,
        opened: (Socket) -> Unit,
    ): Socket {
        val peer = session.activePeer() ?: throw IOException(CLOSED)
        val cancel = DialCancel()
        opened(cancel)
        var channel: DataChannel? = null
        var succeeded = false
        return try {
            val pending = peer.createChannel(kind)
            cancel.track(pending)
            val openedChannel = pending.waitOpen(iceTimeoutMs)
            channel = openedChannel
            cancel.track(openedChannel)
            if (cancel.cancelled || !session.addChannel(openedChannel)) throw IOException(CLOSED)
            val socket = ChannelSocket(openedChannel, onClose = { session.removeChannel(openedChannel) })
            opened(socket)
            cancel.release()
            succeeded = true
            socket
        } catch (e: IOException) {
            onLog("Remote channel failed (${e::class.java.simpleName})")
            throw if (cancel.cancelled) IOException(CANCELLED) else e
        } finally {
            if (!succeeded) {
                cancel.close()
                channel?.let(::closeQuietly)
            }
        }
    }

    /** Best-effort removal of this phone's device entry from the signalling server before local deletion. */
    fun remove(laptopId: ByteArray): Boolean {
        val uri = server ?: return false
        if (!enabled()) return false
        val account = remoteAccount(laptopId) ?: return false
        if (!available()) return false
        var signal: SignalConnection? = null
        return try {
            val conn = openSignal(uri, account.accountId) {}
            signal = conn
            authenticate(conn, laptopId, account)
            conn.sendText(RemoteJson.encodeRemove(account.myDev))
            true
        } catch (e: RemoteRemoved) {
            // Already removed on the server.
            true
        } catch (e: IOException) {
            onLog("Remote remove failed (${e::class.java.simpleName})")
            false
        } catch (e: GeneralSecurityException) {
            onLog("Remote remove failed (${e::class.java.simpleName})")
            false
        } finally {
            signal?.let(::closeQuietly)
        }
    }

    private fun signIn(
        signal: SignalConnection,
        laptopId: ByteArray,
        account: RemoteAccount,
    ) {
        val message = authenticate(signal, laptopId, account)
        val laptop = message.devices.firstOrNull { it.dev == account.laptopDev && it.role == "laptop" }
        if (laptop == null) throw RemoteRemoved()
        if (!laptop.online) throw LaptopOffline()
    }

    private fun authenticate(
        signal: SignalConnection,
        laptopId: ByteArray,
        account: RemoteAccount,
    ): ServerMessage.Ok {
        val hello =
            RemoteJson.parseServer(signal.readText() ?: throw closedError(signal)) as? ServerMessage.Hello
                ?: throw IOException(BAD_REPLY)
        val signedText = RemoteCrypto.authText(signal.host, account.accountId, account.myDev, hello.nonce)
        val signature = Base64.getUrlEncoder().withoutPadding().encodeToString(deviceKeys.sign(laptopId, signedText))
        signal.sendText(RemoteJson.encodeAuth(account.myDev, signature))

        val deadline = deadlineAfter(signalTimeoutMs)
        while (remainingMs(deadline) > 0) {
            val raw = signal.readText() ?: throw closedError(signal)
            when (val message = RemoteJson.parseServer(raw)) {
                is ServerMessage.Ok -> {
                    val me = message.devices.firstOrNull { it.dev == account.myDev && it.role == "phone" }
                    if (me == null) throw RemoteRemoved()
                    return message
                }

                is ServerMessage.Pong -> {
                    continue
                }

                is ServerMessage.Err -> {
                    throw errorFor(message.code)
                }

                else -> {
                    throw IOException(BAD_REPLY)
                }
            }
        }
        throw NoDirectPath()
    }

    private fun awaitReady(
        signal: SignalConnection,
        key: ByteArray,
        account: RemoteAccount,
        sid: String,
        np: String,
        cancel: DialCancel,
    ): String {
        val deadline = deadlineAfter(signalTimeoutMs)
        while (!cancel.cancelled && remainingMs(deadline) > 0) {
            val sealed = nextLaptopSignal(signal, key, account, sid, cancel) ?: continue
            when (sealed) {
                is LaptopSignal.Ready -> if (sealed.np == np) return sealed.nl
                is LaptopSignal.No -> if (sealed.np == np) throw IOException("The laptop refused the remote connection")
                is LaptopSignal.Answer -> Unit
            }
        }
        if (cancel.cancelled) throw IOException(CANCELLED)
        throw NoDirectPath()
    }

    private fun awaitAnswer(
        signal: SignalConnection,
        key: ByteArray,
        account: RemoteAccount,
        sid: String,
        np: String,
        nl: String,
        cancel: DialCancel,
    ): String {
        val deadline = deadlineAfter(iceTimeoutMs + ANSWER_SLACK_MS)
        while (!cancel.cancelled && remainingMs(deadline) > 0) {
            val sealed = nextLaptopSignal(signal, key, account, sid, cancel) ?: continue
            if (sealed is LaptopSignal.Answer && sealed.np == np && sealed.nl == nl) return sealed.sdp
        }
        if (cancel.cancelled) throw IOException(CANCELLED)
        throw NoDirectPath()
    }

    private fun nextLaptopSignal(
        signal: SignalConnection,
        key: ByteArray,
        account: RemoteAccount,
        sid: String,
        cancel: DialCancel,
    ): LaptopSignal? {
        val raw =
            try {
                signal.readText()
            } catch (e: SocketTimeoutException) {
                throw if (cancel.cancelled) IOException(CANCELLED) else NoDirectPath()
            } ?: throw closedError(signal)
        return when (val message = RemoteJson.parseServer(raw)) {
            is ServerMessage.Msg -> {
                if (message.from != account.laptopDev || message.sid != sid) return null
                val route = SignalRoute(account.accountId, account.laptopDev, account.myDev, sid)
                val plain = RemoteCrypto.open(key, SignalDirection.LAPTOP_TO_PHONE, route, message.body) ?: return null
                RemoteJson.parseLaptopSignal(plain)
            }

            is ServerMessage.Removed -> {
                if (message.dev == account.myDev || message.dev == account.laptopDev) throw RemoteRemoved()
                null
            }

            is ServerMessage.Err -> {
                throw errorFor(message.code)
            }

            else -> {
                null
            }
        }
    }

    private fun sendSealed(
        signal: SignalConnection,
        key: ByteArray,
        account: RemoteAccount,
        sid: String,
        json: ByteArray,
    ) {
        val route = SignalRoute(account.accountId, account.myDev, account.laptopDev, sid)
        val body = RemoteCrypto.seal(key, SignalDirection.PHONE_TO_LAPTOP, route, json)
        signal.sendText(RemoteJson.encodeMsg(account.laptopDev, sid, body))
    }

    private fun errorFor(code: String): IOException =
        when (code) {
            "offline" -> LaptopOffline()
            "denied" -> RemoteRemoved()
            else -> IOException("Signalling error ($code)")
        }

    private fun closedError(signal: SignalConnection): IOException =
        when (signal.closeCode) {
            SignalSocket.CLOSE_DENIED, SignalSocket.CLOSE_REMOVED -> RemoteRemoved()
            else -> IOException("Signalling connection closed")
        }

    private fun removeQuietly(laptopId: ByteArray) {
        try {
            removeRemote(laptopId)
        } catch (e: IOException) {
            onLog("Remote record cleanup failed (${e::class.java.simpleName})")
        } catch (e: GeneralSecurityException) {
            onLog("Remote record cleanup failed (${e::class.java.simpleName})")
        }
    }

    private fun deadlineAfter(timeoutMs: Int): Long = clockNs() + timeoutMs * NANOS_PER_MS

    private fun remainingMs(deadline: Long): Long = (deadline - clockNs()) / NANOS_PER_MS

    companion object {
        const val DEFAULT_STUN_URL = "stun:stun.cloudflare.com:3478"
        const val SIGNAL_TIMEOUT_MS = 10_000
        const val ICE_TIMEOUT_MS = 15_000

        /** Left null until M5 deploys the signalling server and fixes its production `wss://` origin. */
        val DEFAULT_SERVER: URI? = null

        private const val TAG = "RemoteDialer"
        private const val MAIN_LABEL = "main"
        private val EXTRA_LABELS = setOf("bulk", "media")
        private const val ANSWER_SLACK_MS = 5_000
        private const val SIGNAL_READ_TIMEOUT_MS = 20_000
        private const val NANOS_PER_MS = 1_000_000L
        private const val NO_RECORD = "No remote access record"
        private const val NO_KEY = "No pairing key"
        private const val BAD_REPLY = "Unexpected signalling reply"
        private const val CANCELLED = "Remote dial cancelled"
        private const val CLOSED = "The direct connection is closed"
        private const val FAILED = "The direct connection failed"

        fun create(
            keys: LinkKeys,
            deviceKeys: DeviceKeys = KeystoreDeviceKeys(),
        ): RemoteDialer =
            RemoteDialer(
                enabled = { true },
                server = DEFAULT_SERVER,
                pairingKey = keys::pairingKey,
                remoteAccount = keys::remoteAccount,
                removeRemote = keys::removeRemote,
                deviceKeys = deviceKeys,
            )

        private fun realSignal(
            uri: URI,
            accountId: String,
            onSocket: (Socket) -> Unit,
        ): SignalConnection =
            SignalSocketConnection(
                SignalSocket.open(uri, accountId, onSocket, readTimeoutMs = SIGNAL_READ_TIMEOUT_MS),
            )

        private fun realPeer(stunUrl: String): RtcPeerHandle = NativeRtcPeerHandle(Rtc.check(Rtc.peerNew(stunUrl)))
    }
}
