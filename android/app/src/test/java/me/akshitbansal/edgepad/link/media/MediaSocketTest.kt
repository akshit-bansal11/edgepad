package me.akshitbansal.edgepad.link.media

import me.akshitbansal.edgepad.link.net.LinkCrypto
import me.akshitbansal.edgepad.link.net.LinkWire
import me.akshitbansal.edgepad.link.net.PairingKeys
import me.akshitbansal.edgepad.link.net.SecureChannel
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.FrameCodec
import me.akshitbansal.edgepad.protocol.MediaWire
import me.akshitbansal.edgepad.protocol.ProtocolConstants
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

class MediaSocketTest {
    private val phoneId = ByteArray(LinkWire.ID_LENGTH) { 1 }
    private val laptopId = ByteArray(LinkWire.ID_LENGTH) { 2 }
    private val pairingKey = ByteArray(LinkWire.HASH_LENGTH) { 3 }

    private val keys =
        object : PairingKeys {
            override val phoneId: ByteArray = this@MediaSocketTest.phoneId

            override fun pairingKey(laptopId: ByteArray): ByteArray = this@MediaSocketTest.pairingKey.copyOf()

            override fun save(
                laptopId: ByteArray,
                pairingKey: ByteArray,
            ) = error("never paired here")

            override fun forget(laptopId: ByteArray) = error("never forgotten here")
        }

    @Test
    fun opensSaysWhichStreamAndCarriesRecordsBothWays() {
        var first: Frame? = null
        var asked: MediaWire.Record? = null
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val laptop =
                thread {
                    server.accept().use { far ->
                        val channel = resume(far)
                        val input = DataInputStream(channel.input)
                        first = FrameCodec.read(input, "closed")
                        channel.output.write(FrameCodec.encode(Frame.HelloAck(ProtocolConstants.VERSION)))
                        channel.output.flush()
                        asked = MediaWire.read(input, true)
                        channel.output.write(MediaWire.encode(MediaWire.ALIVE))
                        channel.output.flush()
                    }
                }
            socket(server).use { media ->
                assertTrue(media.open())
                media.send(MediaWire.REQUEST, byteArrayOf(0x80.toByte(), 7, 0x38, 4))
                assertEquals(MediaWire.ALIVE, media.read(false).type)
            }
            laptop.join(JOIN_MS)
        }
        assertEquals(Frame.MediaHello(ProtocolConstants.VERSION, 1), first)
        assertEquals(MediaWire.REQUEST, asked?.type)
        assertArrayEquals(byteArrayOf(0x80.toByte(), 7, 0x38, 4), asked?.payload)
    }

    @Test
    fun aLaptopThatClosesWithoutHelloAckIsNotOpen() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val laptop =
                thread {
                    server.accept().use { far ->
                        FrameCodec.read(DataInputStream(resume(far).input), "closed")
                    }
                }
            socket(server).use { assertFalse(it.open()) }
            laptop.join(JOIN_MS)
        }
    }

    private fun socket(server: ServerSocket) =
        MediaSocket(laptopId, { keys }, 1, { Socket(server.inetAddress, server.localPort) })

    // The laptop's half of an EDGL1 resume.
    private fun resume(far: Socket): SecureChannel {
        val input = far.getInputStream()
        val output = far.getOutputStream()
        val request = LinkWire.read(input)
        val publicAt = request.size - LinkWire.NONCE_LENGTH - LinkWire.PUBLIC_KEY_LENGTH
        val phonePublic = request.copyOfRange(publicAt, publicAt + LinkWire.PUBLIC_KEY_LENGTH)
        val phoneNonce = request.copyOfRange(publicAt + LinkWire.PUBLIC_KEY_LENGTH, request.size)
        val own = LinkCrypto.newKeyPair()
        val nonce = ByteArray(LinkWire.NONCE_LENGTH) { 4 }
        val transcript =
            LinkCrypto.resumeTranscript(phoneId, laptopId, phonePublic, phoneNonce, own.publicKey, nonce)
        val prk = LinkCrypto.resumePrk(transcript, LinkCrypto.agree(own, phonePublic), pairingKey)
        val tag = LinkCrypto.laptopTag(prk, transcript, pairing = false)
        LinkWire.write(output, byteArrayOf(0) + own.publicKey + nonce + tag)
        LinkWire.read(input)
        return SecureChannel(input, output, prk, isPhone = false)
    }

    private companion object {
        const val JOIN_MS = 5_000L
    }
}
