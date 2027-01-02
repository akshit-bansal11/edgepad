package me.akshitbansal.edgepad.link.net

import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Random
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Validated `wss://` endpoint and `Host` header value for the signalling WebSocket. */
internal data class SignalEndpoint(
    val connectHost: String,
    val port: Int,
    val authority: String,
    val path: String,
)

/**
 * Minimal RFC 6455 client for the direct-access signalling socket (`docs/PROTOCOL.md`, "Remote access (direct)").
 * Runs over `SSLSocket` with platform certificate and host name verification, sends no `Origin`, refuses extensions
 * and fragmented or oversize frames, masks every outgoing frame, and answers WebSocket pings.
 * No failure message names the host, account id, or key.
 */
internal class SignalSocket internal constructor(
    private val input: InputStream,
    private val output: OutputStream,
    private val underlying: Closeable,
    val host: String,
    private val random: Random = SecureRandom(),
) : Closeable {
    private val writeLock = Any()
    private val closed = AtomicBoolean(false)

    @Volatile var closeCode: Int? = null
        private set

    /** Reads the next complete text frame, answering pings automatically; returns null on close. */
    fun readText(): String? {
        while (true) {
            val b0 = readByte()
            val fin = (b0 and 0x80) != 0
            val rsv = b0 and 0x70
            val opcode = b0 and 0x0F
            if (rsv != 0 || !fin) throw IOException("Unsupported WebSocket frame")

            val b1 = readByte()
            val masked = (b1 and 0x80) != 0
            // RFC 6455 section 5.1: server-to-client frames are never masked.
            if (masked) throw IOException("Masked frame from server")

            val length = readLength(b1 and 0x7F)
            val isControl = (opcode and 0x08) != 0
            if (isControl && length > MAX_CONTROL_BYTES) throw IOException("Control frame too large")
            if (length > MAX_MESSAGE_BYTES) throw IOException("Signalling frame too large")

            when (opcode) {
                OP_TEXT -> {
                    val payload = ByteArray(length)
                    readFully(payload)
                    return decodeUtf8(payload)
                }

                OP_CLOSE -> {
                    if (length == 1) throw IOException("Invalid close frame")
                    val payload = ByteArray(length)
                    readFully(payload)
                    val echo =
                        if (length >= 2) {
                            closeCode = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
                            payload.copyOf(2)
                        } else {
                            ByteArray(0)
                        }
                    try {
                        sendFrame(OP_CLOSE, echo)
                    } catch (e: IOException) {
                        // Best effort before returning null.
                    }
                    return null
                }

                OP_PING -> {
                    val payload = ByteArray(length)
                    readFully(payload)
                    sendFrame(OP_PONG, payload)
                }

                OP_PONG -> {
                    val payload = ByteArray(length)
                    readFully(payload)
                }

                else -> {
                    throw IOException("Unsupported WebSocket opcode")
                }
            }
        }
    }

    /** Sends one complete masked UTF-8 text frame up to [MAX_MESSAGE_BYTES] bytes. */
    fun sendText(text: String) {
        val payload = text.toByteArray(Charsets.UTF_8)
        require(payload.size <= MAX_MESSAGE_BYTES) { "A signalling message is too big" }
        sendFrame(OP_TEXT, payload)
    }

    /** Sends a close frame off the main thread, then closes the underlying socket. */
    fun closeGracefully(code: Int = CLOSE_NORMAL) {
        if (code in 1000..4999) {
            try {
                sendFrame(OP_CLOSE, byteArrayOf((code shr 8).toByte(), code.toByte()))
            } catch (e: IOException) {
                // Closing anyway.
            }
        }
        close()
    }

    /** Closes only the underlying TCP socket so callers on the main thread never write TLS close_notify. */
    override fun close() {
        if (closed.compareAndSet(false, true)) {
            underlying.close()
        }
    }

    private fun readLength(len7: Int): Int =
        when (len7) {
            in 0..125 -> {
                len7
            }

            LEN_16 -> {
                val high = readByte()
                val low = readByte()
                val length = (high shl 8) or low
                // RFC 6455 section 5.2: extended length must use the minimal encoding.
                if (length < 126) throw IOException("Non-minimal frame length")
                length
            }

            // 64-bit length is only valid for payloads >= 65536 bytes, which always exceed MAX_MESSAGE_BYTES.
            else -> {
                throw IOException("Signalling frame too large")
            }
        }

    private fun readByte(): Int {
        val next = input.read()
        if (next < 0) throw EOFException("Signalling connection ended")
        return next
    }

    private fun readFully(target: ByteArray) {
        var offset = 0
        while (offset < target.size) {
            val count = input.read(target, offset, target.size - offset)
            if (count < 0) throw EOFException("Signalling connection ended")
            offset += count
        }
    }

    private fun sendFrame(
        opcode: Int,
        payload: ByteArray,
    ) {
        synchronized(writeLock) {
            if (closed.get()) throw IOException("The signalling connection is closed")
            val headerSize = if (payload.size <= 125) 2 else 4
            val frame = ByteArray(headerSize + MASK_BYTES + payload.size)
            frame[0] = (0x80 or opcode).toByte()
            if (payload.size <= 125) {
                frame[1] = (0x80 or payload.size).toByte()
            } else {
                frame[1] = (0x80 or LEN_16).toByte()
                frame[2] = (payload.size shr 8).toByte()
                frame[3] = payload.size.toByte()
            }
            val mask = ByteArray(MASK_BYTES).also(random::nextBytes)
            mask.copyInto(frame, headerSize)
            val bodyStart = headerSize + MASK_BYTES
            for (i in payload.indices) {
                frame[bodyStart + i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
            }
            output.write(frame)
            output.flush()
        }
    }

    companion object {
        const val MAX_MESSAGE_BYTES = 16_384
        const val CLOSE_NORMAL = 1000
        const val CLOSE_REPLACED = 4001
        const val CLOSE_PROTOCOL = 4400
        const val CLOSE_DENIED = 4401
        const val CLOSE_EXPIRED = 4408
        const val CLOSE_REMOVED = 4410
        const val CLOSE_RATE = 4429

        private const val WSS_PORT = 443
        private const val MAX_PORT = 65_535
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val MAX_HEAD = 4_096
        private const val MAX_CONTROL_BYTES = 125
        private const val KEY_BYTES = 16
        private const val MASK_BYTES = 4
        private const val LEN_16 = 126
        private const val OP_TEXT = 0x1
        private const val OP_CLOSE = 0x8
        private const val OP_PING = 0x9
        private const val OP_PONG = 0xA
        private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        private const val FAILED = "The signalling server could not be reached"
        private const val BAD_URI = "Invalid signalling server URI"

        /** Validates a `wss://` origin URI and 32-hex [accountId] before any socket is opened. */
        internal fun endpointOf(
            server: URI,
            accountId: String,
        ): SignalEndpoint {
            val scheme = server.scheme?.lowercase()
            val rawHost = server.host
            val path = server.rawPath.orEmpty()
            if (!server.isAbsolute || scheme != "wss" || rawHost.isNullOrEmpty()) {
                throw IllegalArgumentException(BAD_URI)
            }
            if (server.userInfo != null || server.rawQuery != null || server.rawFragment != null) {
                throw IllegalArgumentException(BAD_URI)
            }
            if ((path.isNotEmpty() && path != "/") || !RemoteCrypto.isId(accountId)) {
                throw IllegalArgumentException(BAD_URI)
            }
            val port = if (server.port == -1) WSS_PORT else server.port
            if (port !in 1..MAX_PORT) throw IllegalArgumentException(BAD_URI)
            val bareHost = rawHost.removePrefix("[").removeSuffix("]")
            val bracketed = if (':' in bareHost) "[$bareHost]" else bareHost
            val authority = if (port == WSS_PORT) bracketed else "$bracketed:$port"
            return SignalEndpoint(bareHost, port, authority, "/v1/a/$accountId")
        }

        /**
         * Opens a TLS WebSocket to [server]`/v1/a/`[accountId] with hostname verification and no `Origin` header.
         * Every failure is one [IOException] with no cause so no host or account id leaks.
         */
        fun open(
            server: URI,
            accountId: String,
            onSocket: (Socket) -> Unit = {},
            readTimeoutMs: Int = READ_TIMEOUT_MS,
        ): SignalSocket {
            val endpoint = endpointOf(server, accountId)
            val plain = Socket()
            return try {
                onSocket(plain)
                plain.connect(InetSocketAddress(endpoint.connectHost, endpoint.port), CONNECT_TIMEOUT_MS)
                plain.tcpNoDelay = true
                plain.soTimeout = readTimeoutMs
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val ssl = factory.createSocket(plain, endpoint.connectHost, endpoint.port, true) as SSLSocket
                ssl.sslParameters = RelayConnect.checked(ssl.sslParameters)
                ssl.startHandshake()
                val random = SecureRandom()
                val key = Base64.getEncoder().encodeToString(ByteArray(KEY_BYTES).also(random::nextBytes))
                handshake(ssl.getInputStream(), ssl.getOutputStream(), endpoint.authority, endpoint.path, key)
                SignalSocket(ssl.getInputStream(), ssl.getOutputStream(), plain, endpoint.authority, random)
            } catch (e: IOException) {
                plain.close()
                throw IOException(FAILED)
            }
        }

        /** Performs the HTTP/1.1 Upgrade exchange and reads nothing past `\r\n\r\n`. */
        internal fun handshake(
            input: InputStream,
            output: OutputStream,
            host: String,
            path: String,
            key: String,
        ) {
            // No Origin header (the server rejects browsers with 403) and no extensions.
            val request =
                "GET $path HTTP/1.1\r\n" +
                    "Host: $host\r\n" +
                    "Upgrade: websocket\r\n" +
                    "Connection: Upgrade\r\n" +
                    "Sec-WebSocket-Key: $key\r\n" +
                    "Sec-WebSocket-Version: 13\r\n\r\n"
            output.write(request.toByteArray(Charsets.US_ASCII))
            output.flush()
            val head = readHead(input)
            verifyUpgrade(head, acceptFor(key))
        }

        internal fun acceptFor(key: String): String {
            // SHA-1 is fixed by RFC 6455 section 1.3 for the Upgrade handshake token.
            val hash = MessageDigest.getInstance("SHA-1").digest((key + WS_GUID).toByteArray(Charsets.US_ASCII))
            return Base64.getEncoder().encodeToString(hash)
        }

        private fun readHead(input: InputStream): String {
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) {
                val next = input.read()
                if (next < 0 || head.length >= MAX_HEAD) throw IOException(FAILED)
                head.append(next.toChar())
            }
            return head.toString()
        }

        private fun verifyUpgrade(
            head: String,
            expectedAccept: String,
        ) {
            val lines = head.removeSuffix("\r\n\r\n").split("\r\n")
            val status = lines.firstOrNull()?.split(' ') ?: throw IOException(FAILED)
            if (status.getOrNull(0) != "HTTP/1.1" || status.getOrNull(1) != "101") throw IOException(FAILED)

            var upgradeOk = false
            var connectionOk = false
            var accept: String? = null
            for (line in lines.drop(1)) {
                val colon = line.indexOf(':')
                if (colon <= 0) throw IOException(FAILED)
                val name = line.substring(0, colon).trim().lowercase()
                val value = line.substring(colon + 1).trim()
                when (name) {
                    "upgrade" -> {
                        upgradeOk = value.lowercase() == "websocket"
                    }

                    "connection" -> {
                        connectionOk = value.split(',').any { it.trim().lowercase() == "upgrade" }
                    }

                    "sec-websocket-accept" -> {
                        if (accept != null) throw IOException(FAILED)
                        accept = value
                    }

                    "sec-websocket-extensions" -> {
                        throw IOException(FAILED)
                    }
                }
            }
            val acceptBytes = accept?.toByteArray(Charsets.US_ASCII) ?: throw IOException(FAILED)
            val expectedBytes = expectedAccept.toByteArray(Charsets.US_ASCII)
            if (!upgradeOk || !connectionOk || !MessageDigest.isEqual(acceptBytes, expectedBytes)) {
                throw IOException(FAILED)
            }
        }

        private fun decodeUtf8(bytes: ByteArray): String =
            try {
                Charsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString()
            } catch (e: CharacterCodingException) {
                throw IOException("Invalid UTF-8 in signalling message")
            }
    }
}
