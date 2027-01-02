package me.akshitbansal.edgepad.link.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.util.Random

/** Unit tests for [SignalSocket] against in-memory streams: handshake, masking, 126 length, and frame rejections. */
class SignalSocketTest {
    private val account = "000102030405060708090a0b0c0d0e0f"
    private val wsKey = "dGhlIHNhbXBsZSBub25jZQ=="
    private val wsAccept = "s3pPLMBiTxaQ9kYGzzhZRbK+xOo="

    @Test
    fun endpointValidationMatchesProductionWssRules() {
        val ok = SignalSocket.endpointOf(URI("wss://signal.example.com"), account)
        assertEquals("signal.example.com", ok.connectHost)
        assertEquals(443, ok.port)
        assertEquals("signal.example.com", ok.authority)
        assertEquals("/v1/a/$account", ok.path)

        val withPort = SignalSocket.endpointOf(URI("wss://signal.example.com:8443/"), account)
        assertEquals("signal.example.com:8443", withPort.authority)

        val ipv6 = SignalSocket.endpointOf(URI("wss://[::1]:8443"), account)
        assertEquals("::1", ipv6.connectHost)
        assertEquals("[::1]:8443", ipv6.authority)

        val bad =
            listOf(
                URI("ws://signal.example.com"),
                URI("https://signal.example.com"),
                URI("wss://user@signal.example.com"),
                URI("wss://signal.example.com/extra"),
                URI("wss://signal.example.com?a=1"),
                URI("wss://signal.example.com#frag"),
            )
        for (uri in bad) {
            assertThrows(IllegalArgumentException::class.java) { SignalSocket.endpointOf(uri, account) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            SignalSocket.endpointOf(URI("wss://signal.example.com"), "bad-id")
        }
    }

    @Test
    fun handshakeChecksAcceptSendsNoOriginAndLeavesBodyUnread() {
        val response =
            "HTTP/1.1 101 Switching Protocols\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: keep-alive, Upgrade\r\n" +
                "Sec-WebSocket-Accept: $wsAccept\r\n\r\nZ"
        val input = ByteArrayInputStream(response.toByteArray(Charsets.US_ASCII))
        val output = ByteArrayOutputStream()

        assertEquals(wsAccept, SignalSocket.acceptFor(wsKey))
        SignalSocket.handshake(input, output, "signal.example.com", "/v1/a/$account", wsKey)

        val sent = output.toString("US-ASCII")
        assertTrue(sent.startsWith("GET /v1/a/$account HTTP/1.1\r\n"))
        assertTrue(sent.contains("Host: signal.example.com\r\n"))
        assertTrue(sent.contains("Sec-WebSocket-Key: $wsKey\r\n"))
        assertTrue(sent.contains("Sec-WebSocket-Version: 13\r\n"))
        assertFalse(sent.lowercase().contains("origin:"))
        assertFalse(sent.lowercase().contains("sec-websocket-extensions:"))
        assertEquals('Z'.code, input.read())
    }

    @Test
    fun handshakeRejectsBadAcceptExtensionsAndDuplicates() {
        val badResponses =
            listOf(
                "HTTP/1.1 403 Forbidden\r\n\r\n",
                "HTTP/1.1 101 Switching Protocols\r\n" +
                    "Upgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: wrong\r\n\r\n",
                "HTTP/1.1 101 Switching Protocols\r\n" +
                    "Upgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $wsAccept\r\n" +
                    "Sec-WebSocket-Extensions: permessage-deflate\r\n\r\n",
                "HTTP/1.1 101 Switching Protocols\r\n" +
                    "Upgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $wsAccept\r\n" +
                    "Sec-WebSocket-Accept: $wsAccept\r\n\r\n",
                "HTTP/1.1 101 Switching Protocols\r\n" +
                    "Upgrade: h2c\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $wsAccept\r\n\r\n",
            )
        for (reply in badResponses) {
            assertThrows(IOException::class.java) {
                SignalSocket.handshake(
                    ByteArrayInputStream(reply.toByteArray(Charsets.US_ASCII)),
                    ByteArrayOutputStream(),
                    "signal.example.com",
                    "/v1/a/$account",
                    wsKey,
                )
            }
        }
    }

    @Test
    fun outgoingFramesAreMaskedForShortAnd126Lengths() {
        val output = ByteArrayOutputStream()
        val socket = SignalSocket(ByteArrayInputStream(ByteArray(0)), output, {}, "h", FixedMask())

        val shortText = """{"t":"ping"}"""
        socket.sendText(shortText)
        val first = output.toByteArray()
        assertEquals(0x81, first[0].toInt() and 0xFF)
        assertEquals(0x80 or shortText.length, first[1].toInt() and 0xFF)
        assertArrayEquals(shortText.toByteArray(Charsets.UTF_8), unmask(first, 2))

        output.reset()
        val mediumText = "a".repeat(300)
        socket.sendText(mediumText)
        val second = output.toByteArray()
        assertEquals(0x81, second[0].toInt() and 0xFF)
        assertEquals(0x80 or 126, second[1].toInt() and 0xFF)
        assertEquals(300, ((second[2].toInt() and 0xFF) shl 8) or (second[3].toInt() and 0xFF))
        assertArrayEquals(mediumText.toByteArray(Charsets.UTF_8), unmask(second, 4))

        assertThrows(IllegalArgumentException::class.java) {
            socket.sendText("x".repeat(SignalSocket.MAX_MESSAGE_BYTES + 1))
        }
    }

    @Test
    fun incoming126FrameAndLimitWork() {
        val medium = "b".repeat(500)
        val max = "c".repeat(SignalSocket.MAX_MESSAGE_BYTES)
        val incoming = serverFrame(0x81, medium.toByteArray()) + serverFrame(0x81, max.toByteArray())
        val socket = SignalSocket(ByteArrayInputStream(incoming), ByteArrayOutputStream(), {}, "h")

        assertEquals(medium, socket.readText())
        assertEquals(max, socket.readText())
    }

    @Test
    fun fragmentedOversizeMaskedAndInvalidFramesAreRejected() {
        val oversized = byteArrayOf(0x81.toByte(), 126, 0x40, 0x01) + ByteArray(SignalSocket.MAX_MESSAGE_BYTES + 1)
        val len127 = byteArrayOf(0x81.toByte(), 127, 0, 0, 0, 0, 0, 1, 0, 0)
        val nonMinimal126 = byteArrayOf(0x81.toByte(), 126, 0, 10) + ByteArray(10)
        val fragmented = byteArrayOf(0x01, 2, 'h'.code.toByte(), 'i'.code.toByte())
        val continuation = byteArrayOf(0x80.toByte(), 2, 'h'.code.toByte(), 'i'.code.toByte())
        val maskedServer = byteArrayOf(0x81.toByte(), 0x81.toByte(), 1, 2, 3, 4, 0)
        val rsvSet = byteArrayOf(0xC1.toByte(), 1, 'a'.code.toByte())
        val binary = serverFrame(0x82, byteArrayOf(1, 2, 3))
        val badUtf8 = serverFrame(0x81, byteArrayOf(0xFF.toByte(), 0xFE.toByte()))
        val bigPing = serverFrame(0x89, ByteArray(126))
        val oneByteClose = serverFrame(0x88, byteArrayOf(1))

        val badFrames =
            listOf(
                oversized,
                len127,
                nonMinimal126,
                fragmented,
                continuation,
                maskedServer,
                rsvSet,
                binary,
                badUtf8,
                bigPing,
                oneByteClose,
            )
        for (bytes in badFrames) {
            val socket = SignalSocket(ByteArrayInputStream(bytes), ByteArrayOutputStream(), {}, "h")
            assertThrows(IOException::class.java) { socket.readText() }
        }
    }

    @Test
    fun pingIsAnsweredWithMaskedPongAndCloseRecordsCode() {
        val pingPayload = "hi".toByteArray(Charsets.US_ASCII)
        val closePayload = byteArrayOf(0x11, 0x3A) // 4410 removed
        val incoming =
            serverFrame(0x89, pingPayload) +
                serverFrame(0x81, """{"t":"pong"}""".toByteArray()) +
                serverFrame(0x88, closePayload)
        val output = ByteArrayOutputStream()
        var closedCount = 0
        val socket =
            SignalSocket(ByteArrayInputStream(incoming), output, { closedCount++ }, "h", FixedMask())

        assertEquals("""{"t":"pong"}""", socket.readText())
        assertNull(socket.readText())
        assertEquals(SignalSocket.CLOSE_REMOVED, socket.closeCode)

        val sent = output.toByteArray()
        assertEquals(0x8A, sent[0].toInt() and 0xFF)
        assertEquals(0x82, sent[1].toInt() and 0xFF)
        assertArrayEquals(pingPayload, unmask(sent.copyOfRange(0, 8), 2))
        assertEquals(0x88, sent[8].toInt() and 0xFF)
        assertEquals(0x82, sent[9].toInt() and 0xFF)
        assertArrayEquals(closePayload, unmask(sent.copyOfRange(8, 16), 2))

        socket.close()
        socket.close()
        assertEquals(1, closedCount)
    }

    private fun serverFrame(
        first: Int,
        payload: ByteArray,
    ): ByteArray {
        val header =
            if (payload.size <= 125) {
                byteArrayOf(first.toByte(), payload.size.toByte())
            } else {
                byteArrayOf(first.toByte(), 126, (payload.size shr 8).toByte(), payload.size.toByte())
            }
        return header + payload
    }

    private fun unmask(
        frame: ByteArray,
        maskAt: Int,
    ): ByteArray {
        val bodyAt = maskAt + 4
        return ByteArray(frame.size - bodyAt) { i ->
            (frame[bodyAt + i].toInt() xor frame[maskAt + (i and 3)].toInt()).toByte()
        }
    }

    private class FixedMask : Random() {
        override fun nextBytes(bytes: ByteArray) {
            for (i in bytes.indices) bytes[i] = (0xA0 + i).toByte()
        }
    }
}
