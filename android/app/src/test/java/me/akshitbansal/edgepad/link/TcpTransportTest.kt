package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.link.net.LaptopOffline
import me.akshitbansal.edgepad.link.net.LinkInitiator
import me.akshitbansal.edgepad.link.net.LinkWire
import me.akshitbansal.edgepad.link.net.NoDirectPath
import me.akshitbansal.edgepad.link.net.PairingKeys
import me.akshitbansal.edgepad.link.net.RelayDial
import me.akshitbansal.edgepad.link.net.Sas
import me.akshitbansal.edgepad.link.net.SecureChannel
import me.akshitbansal.edgepad.link.net.Vectors
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import kotlin.concurrent.thread

/**
 * The network transport against a laptop on a loopback socket that replays protocol/link-vectors.txt: what the
 * phone sends is checked byte for byte, and what the laptop sends is fixed in advance.
 */
class TcpTransportTest {
    private val phone = Vectors.phone()
    private val laptop = Vectors.laptop()
    private val phoneId = Vectors.bytes("PAIR_INPUT", "phoneId")
    private val laptopId = Vectors.bytes("PAIR_INPUT", "laptopId")
    private val nameP = Vectors.bytes("PAIR_INPUT", "nameP")
    private val nameL = Vectors.bytes("PAIR_INPUT", "nameL")
    private val magic = "EDGL".toByteArray()
    private val plain = "EDGL1 record".toByteArray()
    private val loopback = InetAddress.getLoopbackAddress()

    @Test(timeout = TIMEOUT_MS)
    fun infoThenAResumeReachTheEncryptedChannel() {
        val keys = FakeKeys().apply { save(laptopId, Vectors.bytes("RESUME_INPUT", "pk")) }
        ServerSocket(0, 2, loopback).use { server ->
            val laptopDone =
                respond {
                    // First a probe's INFO, which carries no secret.
                    server.accept().use { s ->
                        val input = DataInputStream(s.getInputStream())
                        assertArrayEquals(Vectors.frame(magic + byteArrayOf(1, 0)), readFrame(input))
                        s.getOutputStream().write(Vectors.frame(byteArrayOf(0) + laptopId + byteArrayOf(5) + nameL))
                    }
                    // Then the resume.
                    server.accept().use(::answerResume)
                }

            Socket(loopback, server.localPort).use { s ->
                val info = LinkInitiator().info(s.getInputStream(), s.getOutputStream())
                assertArrayEquals(laptopId, info.laptopId)
                assertEquals("Laptop", info.name)
            }
            resumeAndExchange(server.localPort, keys, listOf(loopback))
            laptopDone()
        }
    }

    @Test(timeout = TIMEOUT_MS)
    fun anAddressThatCannotProveItIsTheLaptopIsPassedOverForTheNext() {
        val keys = FakeKeys().apply { save(laptopId, Vectors.bytes("RESUME_INPUT", "pk")) }
        ServerSocket(0, 2, loopback).use { server ->
            val laptopDone =
                respond {
                    // An impostor at the first address: it answers the resume with a tag it cannot make.
                    server.accept().use { s ->
                        val input = DataInputStream(s.getInputStream())
                        readFrame(input)
                        s.getOutputStream().write(Vectors.frame(wrongTagReply()))
                        assertEquals(-1, input.read())
                    }
                    // The laptop at the second.
                    server.accept().use(::answerResume)
                }
            resumeAndExchange(server.localPort, keys, listOf(loopback, loopback))
            laptopDone()
        }
    }

    @Test(timeout = TIMEOUT_MS)
    fun aPairingShowsTheCodeAndKeepsTheKeyOnlyOnTheOwnersYes() {
        val keys = FakeKeys()
        val shown = ArrayList<String>()
        pairing(keys, ownerSaysYes = true) { shown.add(it.display()) }
        assertEquals(listOf("009 019"), shown)
        assertArrayEquals(Vectors.bytes("PAIR_KEYS", "pk"), keys.pairingKey(laptopId))
    }

    @Test(timeout = TIMEOUT_MS)
    fun anOwnersNoSendsNoConfirmationAndKeepsNothing() {
        // The laptop's confirmation checks out, which a device in the middle could send just the same.
        val keys = FakeKeys()
        val failure = assertThrows(LinkFailure::class.java) { pairing(keys, ownerSaysYes = false) }
        assertEquals(LaptopLink.Cause.PAIRING_FAILED, failure.closure.cause)
        assertNull(keys.pairingKey(laptopId))
    }

    @Test(timeout = TIMEOUT_MS)
    fun pairingAgainReplacesTheStoredKeyOnlyOnTheOwnersYes() {
        val old = ByteArray(Vectors.bytes("PAIR_KEYS", "pk").size) { 7 }
        val refused = FakeKeys().apply { save(laptopId, old) }
        assertThrows(LinkFailure::class.java) { pairing(refused, ownerSaysYes = false, forcePair = true) }
        assertArrayEquals(old, refused.pairingKey(laptopId))

        val accepted = FakeKeys().apply { save(laptopId, old) }
        pairing(accepted, ownerSaysYes = true, forcePair = true)
        assertArrayEquals(Vectors.bytes("PAIR_KEYS", "pk"), accepted.pairingKey(laptopId))
    }

    @Test(timeout = TIMEOUT_MS)
    fun aPairingAnsweredByAnotherLaptopEndsBeforeAnyCodeIsShown() {
        val other = laptopId.copyOf()
        other[0] = (other[0].toInt() xor 1).toByte()
        val keys = FakeKeys()
        val shown = ArrayList<Sas>()
        ServerSocket(0, 1, loopback).use { server ->
            val laptopDone =
                respond {
                    server.accept().use { s ->
                        val input = DataInputStream(s.getInputStream())
                        readFrame(input)
                        s.getOutputStream().write(Vectors.frame(offer()))
                        // No reveal: the phone hangs up.
                        assertEquals(-1, input.read())
                    }
                }
            val transport = transport(server.localPort, keys, pairingInitiator(), expected = other)
            val failure =
                assertThrows(LinkFailure::class.java) {
                    transport.open(showCode = { shown.add(it) }, confirmed = { true })
                }
            laptopDone()
            assertEquals(LaptopLink.Cause.PAIRING_FAILED, failure.closure.cause)
        }
        assertEquals(0, shown.size)
        assertNull(keys.pairingKey(other))
    }

    @Test(timeout = TIMEOUT_MS)
    fun aLaptopThatSaysItDoesNotKnowThePhoneCostsNoKey() {
        val key = Vectors.bytes("RESUME_INPUT", "pk")
        val keys = FakeKeys().apply { save(laptopId, key) }
        val failure = refusedWith(byteArrayOf(LinkWire.STATUS_UNKNOWN_PHONE.toByte()), keys)
        assertEquals(LaptopLink.Cause.NOT_PAIRED, failure.closure.cause)
        assertArrayEquals(key, keys.pairingKey(laptopId))
    }

    @Test(timeout = TIMEOUT_MS)
    fun aResumeNoAddressCanConfirmIsNotThisLaptopAndCostsNoKey() {
        val key = Vectors.bytes("RESUME_INPUT", "pk")
        val keys = FakeKeys().apply { save(laptopId, key) }
        val failure = refusedWith(wrongTagReply(), keys, answers = 2)
        assertEquals(LaptopLink.Cause.NOT_THIS_LAPTOP, failure.closure.cause)
        assertArrayEquals(key, keys.pairingKey(laptopId))
    }

    @Test(timeout = TIMEOUT_MS)
    fun aBusyLaptopIsPairingLocked() {
        val failure = refusedWith(byteArrayOf(LinkWire.STATUS_BUSY.toByte()), FakeKeys())
        assertEquals(LaptopLink.Cause.PAIRING_LOCKED, failure.closure.cause)
    }

    @Test(timeout = TIMEOUT_MS)
    fun aLaptopNotListeningIsUnreachable() {
        val port = ServerSocket(0, 1, loopback).use { it.localPort }
        val transport = transport(port, FakeKeys(), LinkInitiator())
        val e = assertThrows(IOException::class.java) { transport.open(showCode = {}, confirmed = { true }) }
        assertFalse(e is LinkFailure)
        assertEquals(LaptopLink.Cause.UNREACHABLE, closureOf(e, connectReturned = false, handshakeDone = false).cause)
    }

    @Test
    fun aTransportsOwnReasonOutranksHowFarTheLinkGot() {
        val failure = LinkFailure(LaptopLink.Closure(LaptopLink.Cause.PAIRING_FAILED))
        val reason = closureOf(failure, connectReturned = false, handshakeDone = false)
        assertEquals(LaptopLink.Cause.PAIRING_FAILED, reason.cause)
        val dropped = closureOf(IOException(), connectReturned = true, handshakeDone = true)
        assertEquals(LaptopLink.Cause.LOST, dropped.cause)
    }

    @Test
    fun aLaptopThatGoesQuietDuringTheHandshakeIsLostNotRefused() {
        val quiet = closureOf(SocketTimeoutException(), connectReturned = true, handshakeDone = false)
        assertEquals(LaptopLink.Cause.LOST, quiet.cause)
        val hungUp = closureOf(EOFException(), connectReturned = true, handshakeDone = false)
        assertEquals(LaptopLink.Cause.REFUSED, hungUp.cause)
    }

    @Test
    fun aConnectThatTimesOutStaysUnreachable() {
        val missed = closureOf(SocketTimeoutException(), connectReturned = false, handshakeDone = false)
        assertEquals(LaptopLink.Cause.UNREACHABLE, missed.cause)
    }

    @Test
    fun eachStatusClosesWithItsCause() {
        assertNull(closureForStatus(0))
        assertEquals(LaptopLink.Cause.PAIRING_LOCKED, closureForStatus(1)?.cause)
        assertEquals(LaptopLink.Cause.UNEXPECTED, closureForStatus(2)?.cause)
        assertEquals(LaptopLink.Cause.NOT_PAIRED, closureForStatus(3)?.cause)
    }

    @Test
    fun theSameSlash24ComesFirstThenIpv4ThenIpv6() {
        val v6 = InetAddress.getByName("fe80::1")
        val other = InetAddress.getByName("10.0.0.5")
        val same = InetAddress.getByName("192.168.1.20")
        val own = listOf("wlan0" to InetAddress.getByName("192.168.1.7"), "wlan0" to InetAddress.getByName("fe80::2"))
        assertEquals(listOf(same, other, v6), orderHosts(listOf(v6, other, same), own))
        assertEquals(listOf(other, same, v6), orderHosts(listOf(v6, other, same), emptyList()))
    }

    @Test
    fun preferredTransportLeadsSharedSubnetsAndOthersStayAsFallback() {
        val wifiLaptop = InetAddress.getByName("192.168.1.20")
        val usbLaptop = InetAddress.getByName("192.168.42.50")
        val own =
            listOf(
                "wlan0" to InetAddress.getByName("192.168.1.5"),
                "rndis0" to InetAddress.getByName("192.168.42.129"),
            )
        val wifiFirst = listOf(wifiLaptop, usbLaptop)
        val usbFirst = listOf(usbLaptop, wifiLaptop)
        assertEquals(listOf(wifiLaptop, usbLaptop), orderHosts(wifiFirst, own, Transport.WIFI))
        assertEquals(listOf(wifiLaptop, usbLaptop), orderHosts(usbFirst, own, Transport.WIFI))
        assertEquals(listOf(usbLaptop, wifiLaptop), orderHosts(wifiFirst, own, Transport.USB))
        assertEquals(listOf(usbLaptop, wifiLaptop), orderHosts(usbFirst, own, Transport.USB))
        assertEquals(wifiFirst, orderHosts(wifiFirst, own, null))
        assertEquals(usbFirst, orderHosts(usbFirst, own, null))
    }

    /**
     * A whole pairing against the vector laptop, which confirms as if its owner typed the code. The laptop gets the
     * phone's confirmation and sends a record only when [ownerSaysYes]; otherwise it sees the phone hang up.
     */
    private val relayUrl = "https://relay.example.com/abcdefghijklmnopqrstuvwxyz012345"

    @Test(timeout = TIMEOUT_MS)
    fun theHomeNetworkComesFirstAndTheRelayIsThenLeftAlone() {
        val keys = relayed()
        ServerSocket(0, 1, loopback).use { server ->
            val laptopDone = respond { server.accept().use(::answerResume) }
            var dialled = 0
            resumeAndExchange(server.localPort, keys, listOf(loopback)) { _, _, _, _ ->
                dialled++
                throw IOException("Not this time")
            }
            laptopDone()
            assertEquals(0, dialled)
        }
    }

    @Test(timeout = TIMEOUT_MS)
    fun withNoAnswerAtHomeThePairingResumesThroughTheRelay() {
        val keys = relayed()
        val closedPort = ServerSocket(0, 1, loopback).use { it.localPort }
        ServerSocket(0, 1, loopback).use { server ->
            val laptopDone = respond { server.accept().use(::answerResume) }
            resumeAndExchange(closedPort, keys, listOf(loopback)) { address, _, kind, opened ->
                assertEquals(relayUrl, address)
                assertEquals("main", kind)
                Socket(loopback, server.localPort).also(opened)
            }
            laptopDone()
        }
    }

    @Test(timeout = TIMEOUT_MS)
    fun aSilentHomeAddressGivesWayToTheRelayInAboutFiveSeconds() {
        val keys = relayed()
        // The kernel takes the connection; nothing ever answers it.
        ServerSocket(0, 1, loopback).use { server ->
            var dialled = 0
            val transport =
                transport(server.localPort, keys, LinkInitiator()) { _, _, _, _ ->
                    dialled++
                    throw IOException("No relay here")
                }
            val started = System.nanoTime()
            assertThrows(IOException::class.java) { transport.open(showCode = {}, confirmed = { true }) }
            assertEquals(1, dialled)
            assertTrue((System.nanoTime() - started) / 1_000_000 < 8_000)
        }
    }

    @Test(timeout = TIMEOUT_MS)
    fun homeAddressesTheBudgetSkippedAreTriedInFullOnceTheRelayFails() {
        val keys = relayed()
        ServerSocket(0, 1, loopback).use { server ->
            val laptopDone = respond { server.accept().use(::answerResume) }
            var dialled = 0
            // A budget already spent stands in for silent addresses that used it all up.
            resumeAndExchange(server.localPort, keys, listOf(loopback), budgetMs = 0) { _, _, _, _ ->
                dialled++
                throw IOException("No relay here")
            }
            laptopDone()
            assertEquals(1, dialled)
        }
    }

    @Test(timeout = TIMEOUT_MS)
    fun withNoRelayAddressNothingElseIsDialled() {
        val keys = FakeKeys().apply { save(laptopId, Vectors.bytes("RESUME_INPUT", "pk")) }
        val closedPort = ServerSocket(0, 1, loopback).use { it.localPort }
        var dialled = 0
        val transport =
            transport(closedPort, keys, LinkInitiator()) { _, _, _, _ ->
                dialled++
                throw IOException("No address")
            }
        assertThrows(IOException::class.java) { transport.open(showCode = {}, confirmed = { true }) }
        assertEquals(0, dialled)
    }

    @Test(timeout = TIMEOUT_MS)
    fun homeComesFirstAndRemoteIsLeftAlone() {
        val keys = withRemote()
        ServerSocket(0, 1, loopback).use { server ->
            val laptopDone = respond { server.accept().use(::answerResume) }
            var remoteDialled = 0
            val transport =
                transport(
                    server.localPort,
                    keys,
                    LinkInitiator({ phone }, { Vectors.bytes("RESUME_INPUT", "nP") }),
                    remote = {
                        remoteDialled++
                        null
                    },
                )
            val streams = transport.open(showCode = {}, confirmed = { true })
            streams.output.write(plain)
            streams.output.write(plain)
            streams.output.flush()
            assertArrayEquals(plain, readBytes(DataInputStream(streams.input), plain.size))
            transport.close()
            laptopDone()
            assertEquals(0, remoteDialled)
        }
    }

    @Test(timeout = TIMEOUT_MS)
    fun withNoAnswerAtHomeRemoteIsDialledInsteadOfRelayAndRelayDialReturnsIt() {
        val keys =
            withRemote().apply {
                saveRelayAddress(laptopId, relayUrl)
            }
        val closedPort = ServerSocket(0, 1, loopback).use { it.localPort }
        ServerSocket(0, 1, loopback).use { server ->
            val laptopDone = respond { server.accept().use(::answerResume) }
            var relayCalls = 0
            var remoteCalls = 0
            val directDial: RelayDial = { kind, opened ->
                remoteCalls++
                assertEquals("main", kind)
                Socket(loopback, server.localPort).also(opened)
            }
            val transport =
                transport(
                    closedPort,
                    keys,
                    LinkInitiator({ phone }, { Vectors.bytes("RESUME_INPUT", "nP") }),
                    relay = { _, _, _, _ ->
                        relayCalls++
                        throw IOException("Should not use relay")
                    },
                    remote = { directDial },
                )
            val streams = transport.open(showCode = {}, confirmed = { true })
            assertEquals(1, remoteCalls)
            assertEquals(0, relayCalls)
            assertTrue(transport.relayDial === directDial)
            assertTrue(transport.isRemote)
            assertNull(transport.remoteJoin("1\n000102030405060708090a0b0c0d0e0f\n101112131415161718191a1b1c1d1e1f"))
            assertNull(transport.remoteJoin(""))
            assertTrue(keys.hasRemote(laptopId))
            streams.output.write(plain)
            streams.output.write(plain)
            streams.output.flush()
            assertArrayEquals(plain, readBytes(DataInputStream(streams.input), plain.size))
            transport.close()
            laptopDone()
        }
    }

    @Test(timeout = TIMEOUT_MS)
    fun remoteIsNeverDialledDuringPairingOrQrPairing() {
        val keys = withRemote()
        val closedPort = ServerSocket(0, 1, loopback).use { it.localPort }
        var remoteCalls = 0
        val pairing =
            transport(
                closedPort,
                keys,
                LinkInitiator(),
                forcePair = true,
                remote = {
                    remoteCalls++
                    null
                },
            )
        assertThrows(IOException::class.java) { pairing.open(showCode = {}, confirmed = { true }) }
        val qr =
            TcpTransport(
                listOf(loopback),
                closedPort,
                laptopId,
                { keys },
                { "Phone" },
                forcePair = false,
                qrSecret = ByteArray(16) { 3 },
                initiator = LinkInitiator(),
                tuneSocket = {},
                relayOpen = noRelay,
                ownAddresses = { emptyList() },
                homeBudgetMs = 5_000,
                remote = {
                    remoteCalls++
                    null
                },
            )
        assertThrows(IOException::class.java) { qr.open(showCode = {}, confirmed = { true }) }
        assertEquals(0, remoteCalls)
    }

    @Test(timeout = TIMEOUT_MS)
    fun withNoRemoteRecordNothingIsDialled() {
        val keys = FakeKeys().apply { save(laptopId, Vectors.bytes("RESUME_INPUT", "pk")) }
        val closedPort = ServerSocket(0, 1, loopback).use { it.localPort }
        var remoteCalls = 0
        val transport =
            transport(
                closedPort,
                keys,
                LinkInitiator(),
                remote = { id ->
                    if (keys.hasRemote(id)) {
                        remoteCalls++
                        { _, _ -> throw IOException("unused") }
                    } else {
                        null
                    }
                },
            )
        assertThrows(IOException::class.java) { transport.open(showCode = {}, confirmed = { true }) }
        assertEquals(0, remoteCalls)
    }

    @Test(timeout = TIMEOUT_MS)
    fun aSilentHomeAddressGivesWayToRemoteWithShortBudget() {
        val keys = withRemote()
        ServerSocket(0, 1, loopback).use { server ->
            var dialled = 0
            val transport =
                transport(
                    server.localPort,
                    keys,
                    LinkInitiator(),
                    remote = {
                        { _, _ ->
                            dialled++
                            throw IOException("No direct path")
                        }
                    },
                )
            val started = System.nanoTime()
            assertThrows(IOException::class.java) { transport.open(showCode = {}, confirmed = { true }) }
            assertEquals(1, dialled)
            assertTrue((System.nanoTime() - started) / 1_000_000 < 8_000)
        }
    }

    @Test(timeout = TIMEOUT_MS)
    fun remoteJoinOnlyRunsOnProvedLocalLinkAndEmptyRemovesRecord() {
        val keys = withRemote()
        val accountId = "000102030405060708090a0b0c0d0e0f"
        val laptopDev = "101112131415161718191a1b1c1d1e1f"
        ServerSocket(0, 1, loopback).use { server ->
            val laptopDone = respond { server.accept().use(::answerResume) }
            val transport =
                transport(
                    server.localPort,
                    keys,
                    LinkInitiator({ phone }, { Vectors.bytes("RESUME_INPUT", "nP") }),
                )
            assertNull(transport.remoteJoin("1\n$accountId\n$laptopDev"))
            assertTrue(keys.hasRemote(laptopId))

            val streams = transport.open(showCode = {}, confirmed = { true })
            assertEquals(accountId to laptopDev, transport.remoteJoin("1\n$accountId\n$laptopDev"))
            assertNull(transport.remoteJoin(""))
            assertFalse(keys.hasRemote(laptopId))

            streams.output.write(plain)
            streams.output.write(plain)
            streams.output.flush()
            assertArrayEquals(plain, readBytes(DataInputStream(streams.input), plain.size))
            transport.close()
            laptopDone()
        }
    }

    @Test(timeout = TIMEOUT_MS)
    fun directRemoteErrorsPropagateAsNoDirectPathAndLaptopOffline() {
        val keys = withRemote()
        val closedPort = ServerSocket(0, 1, loopback).use { it.localPort }
        val noPath =
            transport(
                closedPort,
                keys,
                LinkInitiator(),
                remote = {
                    { _, _ -> throw NoDirectPath() }
                },
            )
        val noPathFailure = assertThrows(LinkFailure::class.java) { noPath.open(showCode = {}, confirmed = { true }) }
        assertEquals(LaptopLink.Cause.NO_DIRECT_PATH, noPathFailure.closure.cause)

        val offline =
            transport(
                closedPort,
                keys,
                LinkInitiator(),
                remote = {
                    { _, _ -> throw LaptopOffline() }
                },
            )
        val offlineFailure = assertThrows(LinkFailure::class.java) { offline.open(showCode = {}, confirmed = { true }) }
        assertEquals(LaptopLink.Cause.LAPTOP_OFFLINE, offlineFailure.closure.cause)
    }

    @Test(timeout = TIMEOUT_MS)
    fun directRemoteErrorStillTriesCutHomeAddressesFirst() {
        val keys = withRemote()
        ServerSocket(0, 1, loopback).use { server ->
            val laptopDone = respond { server.accept().use(::answerResume) }
            var dialled = 0
            val transport =
                transport(
                    server.localPort,
                    keys,
                    LinkInitiator({ phone }, { Vectors.bytes("RESUME_INPUT", "nP") }),
                    budgetMs = 0,
                    remote = {
                        { _, _ ->
                            dialled++
                            throw NoDirectPath()
                        }
                    },
                )
            val streams = transport.open(showCode = {}, confirmed = { true })
            assertEquals(1, dialled)
            assertFalse(transport.isRemote)
            streams.output.write(plain)
            streams.output.write(plain)
            streams.output.flush()
            assertArrayEquals(plain, readBytes(DataInputStream(streams.input), plain.size))
            transport.close()
            laptopDone()
        }
    }

    @Test(timeout = TIMEOUT_MS)
    fun aRelayAddressIsKeptOnlyFromALaptopThatProvedItself() {
        val keys = FakeKeys().apply { save(laptopId, Vectors.bytes("RESUME_INPUT", "pk")) }
        ServerSocket(0, 1, loopback).use { server ->
            val laptopDone = respond { server.accept().use(::answerResume) }
            val resumer = LinkInitiator({ phone }, { Vectors.bytes("RESUME_INPUT", "nP") })
            val transport = transport(server.localPort, keys, resumer)

            transport.relayAddress(relayUrl)
            assertNull(keys.relayAddress(laptopId))

            val streams = transport.open(showCode = {}, confirmed = { true })
            transport.relayAddress("http://relay.example.com")
            assertNull(keys.relayAddress(laptopId))
            transport.relayAddress(relayUrl)
            assertEquals(relayUrl, keys.relayAddress(laptopId))
            transport.relayAddress("")
            assertNull(keys.relayAddress(laptopId))

            streams.output.write(plain)
            streams.output.write(plain)
            streams.output.flush()
            assertArrayEquals(plain, readBytes(DataInputStream(streams.input), plain.size))
            transport.close()
            laptopDone()
        }
    }

    private fun relayed() =
        FakeKeys().apply {
            save(laptopId, Vectors.bytes("RESUME_INPUT", "pk"))
            saveRelayAddress(laptopId, relayUrl)
        }

    private fun withRemote() =
        FakeKeys().apply {
            save(laptopId, Vectors.bytes("RESUME_INPUT", "pk"))
            remoteSaved.add(laptopId.toList())
        }

    private fun pairing(
        keys: FakeKeys,
        ownerSaysYes: Boolean,
        forcePair: Boolean = false,
        showCode: (Sas) -> Unit = {},
    ) {
        ServerSocket(0, 1, loopback).use { server ->
            val laptopDone =
                respond {
                    server.accept().use { s ->
                        val input = DataInputStream(s.getInputStream())
                        val output = s.getOutputStream()
                        val request = magic + byteArrayOf(1, 1) + phoneId + nameP + Vectors.bytes("PAIR", "commit")
                        assertArrayEquals(Vectors.frame(request), readFrame(input))
                        output.write(Vectors.frame(offer()))
                        val reveal = phone.publicKey + Vectors.bytes("PAIR_INPUT", "nP")
                        assertArrayEquals(Vectors.frame(reveal), readFrame(input))
                        output.write(Vectors.frame(Vectors.bytes("PAIR_KEYS", "tagL")))
                        if (ownerSaysYes) {
                            assertArrayEquals(Vectors.frame(Vectors.bytes("PAIR_KEYS", "tagP")), readFrame(input))
                            laptopChannel(input, output, Vectors.bytes("PAIR_KEYS", "prk")).output.write(plain)
                        } else {
                            assertEquals(-1, input.read())
                        }
                    }
                }
            val transport = transport(server.localPort, keys, pairingInitiator(), forcePair = forcePair)
            try {
                val streams = transport.open(showCode = showCode, confirmed = { ownerSaysYes })
                assertArrayEquals(plain, readBytes(DataInputStream(streams.input), plain.size))
            } finally {
                transport.close()
                laptopDone()
            }
        }
    }

    private fun offer(): ByteArray =
        byteArrayOf(0) + laptopId + nameL + laptop.publicKey + Vectors.bytes("PAIR_INPUT", "nL")

    private fun pairingInitiator() = LinkInitiator({ phone }, { Vectors.bytes("PAIR_INPUT", "nP") })

    private fun wrongTagReply(): ByteArray =
        byteArrayOf(0) + laptop.publicKey + Vectors.bytes("RESUME_INPUT", "nL") +
            ByteArray(Vectors.bytes("RESUME", "tagL").size)

    /** The laptop's side of a whole resume with the vector keys, ending with one record of [plain]. */
    private fun answerResume(s: Socket) {
        val input = DataInputStream(s.getInputStream())
        val output = s.getOutputStream()
        val request = magic + byteArrayOf(1, 2) + phoneId + phone.publicKey + Vectors.bytes("RESUME_INPUT", "nP")
        assertArrayEquals(Vectors.frame(request), readFrame(input))
        val reply =
            byteArrayOf(0) + laptop.publicKey + Vectors.bytes("RESUME_INPUT", "nL") + Vectors.bytes("RESUME", "tagL")
        output.write(Vectors.frame(reply))
        assertArrayEquals(Vectors.frame(Vectors.bytes("RESUME", "tagP")), readFrame(input))
        val records = Vectors.records("RESUME_RECORD")
        val sealed = records[0] + records[1]
        assertArrayEquals(sealed, readBytes(input, sealed.size))
        laptopChannel(input, output, Vectors.bytes("RESUME", "prk")).output.write(plain)
    }

    /** The phone's side of [answerResume]: it resumes over [hosts], sends [plain] twice and reads it once. */
    private fun resumeAndExchange(
        port: Int,
        keys: FakeKeys,
        hosts: List<InetAddress>,
        budgetMs: Int = 5_000,
        relay: (String, ByteArray, String, (Socket) -> Unit) -> Socket = noRelay,
    ) {
        val resumer = LinkInitiator({ phone }, { Vectors.bytes("RESUME_INPUT", "nP") })
        val transport = transport(port, keys, resumer, hosts = hosts, relay = relay, budgetMs = budgetMs)
        val streams =
            transport.open(
                showCode = { fail("A resume shows no code") },
                confirmed = {
                    fail("Nor asks")
                    false
                },
            )
        streams.output.write(plain)
        streams.output.write(plain)
        streams.output.flush()
        assertArrayEquals(plain, readBytes(DataInputStream(streams.input), plain.size))
        transport.close()
    }

    /** Every one of [answers] connections gets [reply]; the transport is given that many addresses. */
    private fun refusedWith(
        reply: ByteArray,
        keys: FakeKeys,
        answers: Int = 1,
    ): LinkFailure =
        ServerSocket(0, answers, loopback).use { server ->
            val laptopDone =
                respond {
                    repeat(answers) {
                        server.accept().use { s ->
                            readFrame(DataInputStream(s.getInputStream()))
                            s.getOutputStream().write(Vectors.frame(reply))
                        }
                    }
                }
            val transport = transport(server.localPort, keys, LinkInitiator(), hosts = List(answers) { loopback })
            val failure =
                assertThrows(LinkFailure::class.java) { transport.open(showCode = {}, confirmed = { true }) }
            laptopDone()
            failure
        }

    private fun transport(
        port: Int,
        keys: PairingKeys,
        initiator: LinkInitiator,
        expected: ByteArray = laptopId,
        forcePair: Boolean = false,
        hosts: List<InetAddress> = listOf(loopback),
        budgetMs: Int = 5_000,
        remote: (ByteArray) -> RelayDial? = { null },
        relay: (String, ByteArray, String, (Socket) -> Unit) -> Socket = noRelay,
    ) = TcpTransport(
        hosts,
        port,
        expected,
        { keys },
        { "Phone" },
        forcePair,
        null,
        initiator,
        {},
        relay,
        { emptyList() },
        budgetMs,
        remote = remote,
    )

    private fun laptopChannel(
        input: DataInputStream,
        output: OutputStream,
        prk: ByteArray,
    ) = SecureChannel(input, output, prk, isPhone = false)

    /** Runs the laptop's side on a thread of its own; the returned call waits for it and rethrows what it threw. */
    private fun respond(body: () -> Unit): () -> Unit {
        var failure: Throwable? = null
        val laptopThread =
            thread {
                try {
                    body()
                } catch (e: Throwable) {
                    failure = e
                }
            }
        return {
            laptopThread.join()
            failure?.let { throw it }
        }
    }

    private fun readFrame(input: DataInputStream): ByteArray {
        val low = input.readUnsignedByte()
        val high = input.readUnsignedByte()
        return Vectors.frame(readBytes(input, low or (high shl 8)))
    }

    private fun readBytes(
        input: DataInputStream,
        count: Int,
    ): ByteArray = ByteArray(count).also { input.readFully(it) }

    private class FakeKeys : PairingKeys {
        private val saved = HashMap<List<Byte>, ByteArray>()

        private val relays = HashMap<List<Byte>, String>()

        val remoteSaved = HashSet<List<Byte>>()

        override fun hasRemote(laptopId: ByteArray): Boolean = laptopId.toList() in remoteSaved

        override fun removeRemote(laptopId: ByteArray) {
            remoteSaved.remove(laptopId.toList())
        }

        override fun relayAddress(laptopId: ByteArray): String? = relays[laptopId.toList()]

        override fun saveRelayAddress(
            laptopId: ByteArray,
            address: String,
        ) {
            if (address.isEmpty()) relays.remove(laptopId.toList()) else relays[laptopId.toList()] = address
        }

        override val phoneId: ByteArray = Vectors.bytes("PAIR_INPUT", "phoneId")

        override fun pairingKey(laptopId: ByteArray): ByteArray? = saved[laptopId.toList()]?.copyOf()

        override fun save(
            laptopId: ByteArray,
            pairingKey: ByteArray,
        ) {
            saved[laptopId.toList()] = pairingKey.copyOf()
        }

        override fun forget(laptopId: ByteArray) {
            saved.remove(laptopId.toList())
        }
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L

        val noRelay: (String, ByteArray, String, (Socket) -> Unit) -> Socket = { _, _, _, _ -> throw IOException() }
    }
}
