package me.akshitbansal.edgepad.link.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import javax.net.ssl.SSLParameters
import kotlin.concurrent.thread

/** The relay's keys, address and join, against protocol/relay-vectors.txt, which the laptop's suite reads too. */
class RelayTest {
    private val secret = "abcdefghijklmnopqrstuvwxyz012345"
    private val url = "https://relay.example.com/$secret"
    private val pairingKey = ByteArray(32) { it.toByte() }

    private val lines: List<List<String>> =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "protocol/relay-vectors.txt") }
            .first { it.isFile }
            .readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split(" ") }

    @Test
    fun theIdAndTokenMatchTheSharedVector() {
        val (_, key, id, token) = lines.single { it[0] == "KEYS" }
        val bytes = key.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertEquals(id, RelayKeys.id(bytes))
        assertEquals(token, RelayKeys.token(bytes))
    }

    @Test
    fun onlyAnHttpsAddressWithAKeyIsTaken() {
        for (line in lines) {
            when (line[0]) {
                "ADDRESS" -> {
                    val address = RelayAddress.parse(line[1])
                    assertNotNull(address)
                    assertEquals(line[2], address?.host)
                    assertEquals(line[3].toInt(), address?.port)
                }

                "REJECT" -> {
                    assertNull(RelayAddress.parse(line[1]))
                }
            }
        }
        assertNull(RelayAddress.parse("$url\n"))
    }

    @Test
    fun theCertificateIsCheckedAgainstTheHostName() {
        assertEquals("HTTPS", RelayConnect.checked(SSLParameters()).endpointIdentificationAlgorithm)
    }

    @Test
    fun aJoinSendsTheRequestAndReadsNothingPastTheRelaysByte() {
        val input = ByteArrayInputStream("HTTP/1.1 101 Switching Protocols\r\nVia: x\r\n\r\n\u0001Z".toByteArray())
        val sent = ByteArrayOutputStream()
        val relay = requireNotNull(RelayAddress.parse(url))

        RelayConnect.join(input, sent, relay, pairingKey, "main")

        val expected =
            "GET /$secret/v1/join HTTP/1.1\r\nHost: relay.example.com\r\nConnection: Upgrade\r\n" +
                "Upgrade: edgepad-relay\r\nEdgepad-Id: ${RelayKeys.id(pairingKey)}\r\n" +
                "Edgepad-Token: ${RelayKeys.token(pairingKey)}\r\nEdgepad-Kind: main\r\n\r\n"
        assertEquals(expected, sent.toString("US-ASCII"))
        assertEquals('Z'.code, input.read())
    }

    @Test
    fun anythingButAJoinFails() {
        val relay = requireNotNull(RelayAddress.parse(url))
        for (answer in listOf("HTTP/1.1 404 Not Found\r\n\r\n", "HTTP/1.1 101 OK\r\n\r\n\u0002", "nonsense")) {
            assertThrows(IOException::class.java) {
                val input = ByteArrayInputStream(answer.toByteArray())
                RelayConnect.join(input, ByteArrayOutputStream(), relay, pairingKey, "main")
            }
        }
    }

    @Test
    fun closingTheJoinedSocketNeverClosesTheTlsOne() {
        var tlsClosed = false
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val relay =
                thread {
                    server.accept().use { s ->
                        val input = s.getInputStream()
                        val head = StringBuilder()
                        while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
                        s.getOutputStream().write("HTTP/1.1 101 OK\r\n\r\n\u0001".toByteArray())
                        input.read()
                    }
                }
            var tcp: Socket? = null
            val url = "https://127.0.0.1:${server.localPort}/$secret"
            val secure = { plain: Socket, _: RelayAddress -> FakeTls(plain) { tlsClosed = true }.also { tcp = plain } }
            val joined = RelayConnect.open(url, pairingKey, "main", {}, {}, secure)

            joined.close()

            assertEquals(true, tcp?.isClosed)
            assertEquals(false, tlsClosed)
            relay.join()
        }
    }

    @Test
    fun aFailureNamesNeitherTheHostNorTheKey() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val relay = thread { server.accept().close() }
            val failure =
                assertThrows(IOException::class.java) {
                    RelayConnect.open("https://127.0.0.1:${server.localPort}/$secret", pairingKey, "main", {}, {})
                }
            relay.join()
            assertEquals("The relay could not be reached", failure.message)
            assertNull(failure.cause)
        }
    }
}

/** Stands for the TLS socket over [plain], telling [onClose] if it is ever closed. */
private class FakeTls(
    private val plain: Socket,
    private val onClose: () -> Unit,
) : Socket() {
    override fun getInputStream(): InputStream = plain.getInputStream()

    override fun getOutputStream(): OutputStream = plain.getOutputStream()

    override fun close() = onClose()
}
