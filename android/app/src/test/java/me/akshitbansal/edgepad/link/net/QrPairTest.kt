package me.akshitbansal.edgepad.link.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress

/**
 * Pairing by QR code on the phone: protocol/qr-vectors.txt (the laptop's C# worked the values out) through the
 * Kotlin port, the code's text, and [LinkInitiator.pairQr] against a laptop replayed from the vectors.
 */
class QrPairTest {
    private val qr: List<Pair<String, Map<String, String>>> =
        fixture()
            .readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line ->
                val parts = line.split(" ")
                parts[0] to parts.drop(1).associate { it.substringBefore('=') to it.substringAfter('=') }
            }

    private fun qrLine(name: String): Map<String, String> = qr.single { it.first == name }.second

    private fun qrBytes(
        name: String,
        key: String,
    ): ByteArray = Vectors.hex(qrLine(name).getValue(key))

    private val secret = qrBytes("QR_INPUT", "s")
    private val laptopId = Vectors.bytes("PAIR_INPUT", "laptopId")
    private val phoneId = Vectors.bytes("PAIR_INPUT", "phoneId")

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    @Test
    fun theProofsAndKeysMatchTheSharedVectors() {
        val th =
            LinkCrypto.pairTranscript(
                phoneId,
                laptopId,
                Vectors.bytes("PAIR_INPUT", "nameP"),
                Vectors.bytes("PAIR_INPUT", "nameL"),
                Vectors.bytes("PAIR_INPUT", "pkP"),
                Vectors.bytes("PAIR_INPUT", "nP"),
                Vectors.bytes("PAIR_INPUT", "pkL"),
                Vectors.bytes("PAIR_INPUT", "nL"),
                LinkWire.MODE_QR_PAIR,
            )
        val prk = LinkCrypto.pairPrk(th, Vectors.bytes("PAIR", "z"))
        val want = qrLine("QR")
        assertEquals(want["th"], hex(th))
        assertEquals(want["proofP"], hex(LinkCrypto.qrPhoneProof(secret, th)))
        assertEquals(want["proofL"], hex(LinkCrypto.qrLaptopProof(secret, th)))
        assertEquals(want["prk"], hex(prk))
        assertEquals(want["pk"], hex(LinkCrypto.pairingKey(prk)))
    }

    @Test
    fun theCodeTextReadsAsTheLaptopWroteIt() {
        val want = qrLine("QR_URI")
        val read = checkNotNull(QrText.read(want.getValue("uri")))
        assertEquals(want["id"], hex(read.laptopId))
        assertEquals(want["s"], hex(read.secret))
        assertEquals(want["port"], read.port.toString())
        assertEquals(want["hosts"], read.hosts.joinToString(",") { it.hostAddress.orEmpty() })
        assertEquals(want["name"], read.name)
    }

    @Test
    fun textOutOfShapeIsRefused() {
        val bad = qr.filter { it.first == "QR_BAD" }
        assertEquals(8, bad.size)
        for ((_, fields) in bad) assertNull(fields["uri"], QrText.read(fields.getValue("uri")))
    }

    @Test
    fun aCodeForAPairedLaptopAtAnotherAddressIsRefused() {
        val code = checkNotNull(QrText.read(qrLine("QR_URI").getValue("uri")))
        val known = InetAddress.getByName("192.168.1.23")
        val other = InetAddress.getByName("192.168.1.99")

        // A laptop never paired here is dialled at every address the code names.
        assertEquals(code.hosts, code.dialable(emptyList(), paired = false))
        // A paired laptop is dialled only where it is known: an extra address in the code is dropped.
        assertEquals(listOf(known), code.dialable(listOf(known), paired = true))
        assertNull(code.dialable(listOf(other), paired = true))
        // Paired with no known address (say over Bluetooth): a QR code cannot replace its key.
        assertNull(code.dialable(emptyList(), paired = true))
    }

    private fun withHosts(hosts: String): String =
        qrLine("QR_URI").getValue("uri").replace("h=192.168.1.23,10.0.0.5", "h=$hosts")

    @Test
    fun onlyLocalStrictHostsAreKept() {
        assertNull(QrText.read(withHosts("8.8.8.8")))
        assertNull(QrText.read(withHosts("1:2:3")))
        assertNull(QrText.read(withHosts("010.0.0.1")))
        assertNull(QrText.read(withHosts("2001:db8::1")))
        val kept = QrText.read(withHosts("192.168.1.5"))?.hosts
        assertEquals("192.168.1.5", kept?.single()?.hostAddress)
        assertEquals(listOf("10.0.0.5"), QrText.read(withHosts("8.8.8.8,10.0.0.5"))?.hosts?.map { it.hostAddress })
        assertEquals(1, QrText.read(withHosts("fe80::1"))?.hosts?.size)
        assertEquals(1, QrText.read(withHosts("fd00::1"))?.hosts?.size)
    }

    private fun offer(id: ByteArray): ByteArray =
        byteArrayOf(LinkWire.STATUS_OK.toByte()) + id + Vectors.bytes("PAIR_INPUT", "nameL") +
            Vectors.bytes("PAIR_INPUT", "pkL") + Vectors.bytes("PAIR_INPUT", "nL")

    private fun phone() = LinkInitiator({ Vectors.phone() }, { Vectors.bytes("PAIR_INPUT", "nP") })

    @Test
    fun aScannedCodePairsAndSendsTheProofBoundToThisTranscript() {
        val input = ByteArrayInputStream(Vectors.frame(offer(laptopId)) + Vectors.frame(qrBytes("QR", "proofL")))
        val output = ByteArrayOutputStream()

        val result = phone().pairQr(input, output, phoneId, "Phone", laptopId, secret)

        assertNotNull(result.channel)
        assertEquals(qrLine("QR")["pk"], hex(result.pairingKey))
        val reveal = LinkWire.reveal(Vectors.bytes("PAIR_INPUT", "pkP"), Vectors.bytes("PAIR_INPUT", "nP"))
        val sent = output.toByteArray()
        val tail = Vectors.frame(reveal) + Vectors.frame(qrBytes("QR", "proofP"))
        assertArrayEquals(tail, sent.copyOfRange(sent.size - tail.size, sent.size))
    }

    @Test
    fun aLaptopThatCannotProveTheSecretGetsNoChannel() {
        val forged = qrBytes("QR", "proofL").also { it[0] = (it[0].toInt() xor 1).toByte() }
        val input = ByteArrayInputStream(Vectors.frame(offer(laptopId)) + Vectors.frame(forged))

        val result =
            phone().pairQr(input, ByteArrayOutputStream(), phoneId, "Phone", laptopId, secret)

        assertNull(result.channel)
        assertEquals(0, result.pairingKey.size)
    }

    @Test
    fun aLaptopWithAnotherIdIsLeftBeforeTheReveal() {
        val other = ByteArray(LinkWire.ID_LENGTH) { 1 }
        val output = ByteArrayOutputStream()

        val result =
            phone().pairQr(
                ByteArrayInputStream(Vectors.frame(offer(other))),
                output,
                phoneId,
                "Phone",
                laptopId,
                secret,
            )

        assertNull(result.channel)
        assertArrayEquals(other, result.laptopId)
        // Only the request went out: no key, no nonce, no proof.
        val commit = LinkCrypto.commit(Vectors.bytes("PAIR_INPUT", "pkP"), Vectors.bytes("PAIR_INPUT", "nP"))
        val request = LinkWire.qrPairRequest(phoneId, "Phone", commit)
        assertArrayEquals(Vectors.frame(request), output.toByteArray())
    }

    @Test
    fun aCodeNoLongerShowingIsToldSo() {
        val input = ByteArrayInputStream(Vectors.frame(byteArrayOf(LinkWire.STATUS_QR_GONE.toByte())))

        val result =
            phone().pairQr(input, ByteArrayOutputStream(), phoneId, "Phone", laptopId, secret)

        assertEquals(LinkWire.STATUS_QR_GONE, result.status)
        assertNull(result.channel)
    }

    private fun fixture(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "protocol/qr-vectors.txt")
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("protocol/qr-vectors.txt was not found above ${File("").absolutePath}")
    }
}
