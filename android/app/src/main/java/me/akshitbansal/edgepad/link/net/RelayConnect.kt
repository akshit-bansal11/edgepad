package me.akshitbansal.edgepad.link.net

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Dials one more socket of `kind` through the relay; `opened` is handed it at once, so it can be closed. */
typealias RelayDial = (kind: String, opened: (Socket) -> Unit) -> Socket

/**
 * The owner's relay as the laptop sends it: `https://host[:port]/key`, at most [MAX_LENGTH] ASCII bytes, the key 32
 * to 128 characters of `A-Z a-z 0-9 _ -`. The key makes the whole address a secret: never log it or put it in an
 * error. Not a data class, so nothing prints its parts by accident.
 */
class RelayAddress private constructor(
    val host: String,
    val port: Int,
    /** `host[:port]` as typed, for the Host header. */
    val authority: String,
    val key: String,
) {
    companion object {
        const val MAX_LENGTH = 200
        private const val HTTPS_PORT = 443
        private const val MAX_PORT = 65535
        private val form =
            Regex("https://(([A-Za-z0-9.-]+|\\[[0-9A-Fa-f:]+])(?::([0-9]{1,5}))?)/([A-Za-z0-9_-]{32,128})")

        /** Null for anything else than the form above. */
        fun parse(text: String): RelayAddress? {
            if (text.length > MAX_LENGTH) return null
            val (authority, host, port, key) = form.matchEntire(text)?.destructured ?: return null
            val number = if (port.isEmpty()) HTTPS_PORT else port.toInt()
            if (number !in 1..MAX_PORT) return null
            return RelayAddress(host.removePrefix("[").removeSuffix("]"), number, authority, key)
        }
    }
}

/**
 * The phone's side of the relay: TLS with the certificate and host name checked, a join request, the relay's one byte,
 * and then the socket is as good as one to the laptop. Blocks: never on the main thread.
 */
internal object RelayConnect {
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_HEAD = 4096
    private const val JOINED = "101"
    private const val FAILED = "The relay could not be reached"

    /**
     * A socket joined to the laptop waiting for [pairingKey]. Every failure is one [IOException] with no cause, since
     * the cause's own message can name the host.
     */
    fun open(
        address: String,
        pairingKey: ByteArray,
        kind: String,
        tune: (Socket) -> Unit,
        opened: (Socket) -> Unit,
        secure: (Socket, RelayAddress) -> Socket = ::tls,
    ): Socket {
        val relay = RelayAddress.parse(address) ?: throw IOException(FAILED)
        val plain = Socket()
        return try {
            opened(plain)
            plain.connect(InetSocketAddress(relay.host, relay.port), CONNECT_TIMEOUT_MS)
            plain.tcpNoDelay = true
            plain.keepAlive = true
            tune(plain)
            plain.soTimeout = READ_TIMEOUT_MS
            val socket = secure(plain, relay)
            join(socket.getInputStream(), socket.getOutputStream(), relay, pairingKey, kind)
            Joined(plain, socket)
        } catch (e: IOException) {
            plain.close()
            throw IOException(FAILED)
        }
    }

    /** Asks to join, and returns once the relay has sent its byte; nothing past it is read. */
    fun join(
        input: InputStream,
        output: OutputStream,
        relay: RelayAddress,
        pairingKey: ByteArray,
        kind: String,
    ) {
        val request =
            "GET /${relay.key}/v1/join HTTP/1.1\r\n" +
                "Host: ${relay.authority}\r\n" +
                "Connection: Upgrade\r\n" +
                "Upgrade: edgepad-relay\r\n" +
                "Edgepad-Id: ${RelayKeys.id(pairingKey)}\r\n" +
                "Edgepad-Token: ${RelayKeys.token(pairingKey)}\r\n" +
                "Edgepad-Kind: $kind\r\n\r\n"
        output.write(request.toByteArray(Charsets.US_ASCII))
        output.flush()
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            val next = input.read()
            if (next < 0 || head.length >= MAX_HEAD) throw IOException(FAILED)
            head.append(next.toChar())
        }
        if (head.split(' ').getOrNull(1)?.take(JOINED.length) != JOINED || input.read() != 1) throw IOException(FAILED)
    }

    /** The platform's own certificate check, and the host name checked against it. */
    fun checked(parameters: SSLParameters): SSLParameters =
        parameters.apply { endpointIdentificationAlgorithm = "HTTPS" }

    private fun tls(
        plain: Socket,
        relay: RelayAddress,
    ): Socket {
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val socket = factory.createSocket(plain, relay.host, relay.port, true) as SSLSocket
        socket.sslParameters = checked(socket.sslParameters)
        socket.startHandshake()
        return socket
    }
}

/**
 * The joined connection as one socket whose [close] closes only the TCP socket under the TLS one. Closing a TLS socket
 * writes a goodbye to the network, which Android refuses on the main thread, where a link can be closed from.
 */
private class Joined(
    private val plain: Socket,
    private val secured: Socket,
) : Socket() {
    override fun getInputStream(): InputStream = secured.getInputStream()

    override fun getOutputStream(): OutputStream = secured.getOutputStream()

    override fun setSoTimeout(timeout: Int) {
        secured.soTimeout = timeout
    }

    override fun getSoTimeout(): Int = secured.soTimeout

    override fun setTcpNoDelay(on: Boolean) {
        plain.tcpNoDelay = on
    }

    override fun setKeepAlive(on: Boolean) {
        plain.keepAlive = on
    }

    override fun isClosed(): Boolean = plain.isClosed

    override fun close() = plain.close()
}
