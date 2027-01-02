package me.akshitbansal.edgepad.link.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.Socket
import java.net.URI
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/** Unit tests for [RemoteDialer] over injected fakes: no native library and no network. */
class RemoteDialerTest {
    private val server = URI("wss://signal.example.com")
    private val laptopId = ByteArray(16) { (it + 1).toByte() }
    private val pairingKey = ByteArray(LinkCrypto.KEY_LENGTH) { (it + 7).toByte() }
    private val otherKey = ByteArray(LinkCrypto.KEY_LENGTH) { (it + 9).toByte() }
    private val account =
        RemoteAccount(
            accountId = "000102030405060708090a0b0c0d0e0f",
            laptopDev = "101112131415161718191a1b1c1d1e1f",
            myDev = "202122232425262728292a2b2c2d2e2f",
        )
    private val nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32) { 0x42 })
    private val sid = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    private val np = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
    private val nl = "cccccccccccccccccccccccccccccccc"
    private val offerSdp = "v=0\r\no=- 1 1 IN IP4 127.0.0.1\r\n"
    private val answerSdp = "v=0\r\no=- 2 2 IN IP4 127.0.0.1\r\n"

    @Test
    fun dialReturnsNullWhenOffNoServerNoRecordOrLibraryMissing() {
        val availableCalls = AtomicInteger()
        val off = makeDialer(enabled = false, available = { availableCalls.incrementAndGet() > 0 })
        assertNull(off.dial(laptopId))
        assertEquals(0, availableCalls.get())

        val noServer = makeDialer(uri = null, available = { availableCalls.incrementAndGet() > 0 })
        assertNull(noServer.dial(laptopId))
        assertEquals(0, availableCalls.get())

        val noRecord = makeDialer(record = null, available = { availableCalls.incrementAndGet() > 0 })
        assertNull(noRecord.dial(laptopId))
        assertEquals(0, availableCalls.get())

        val noLib = makeDialer(available = { false })
        assertNull(noLib.dial(laptopId))
    }

    @Test
    fun fullDialSignsInClosesWebSocketReusesPeerAndClosingMainClosesPeer() {
        val signal = FakeSignal("signal.example.com")
        val peer = FakePeer(offerSdp)
        val deviceKeys = FakeDeviceKeys()
        val signalOpens = AtomicInteger()
        val peerOpens = AtomicInteger()
        val ids = ArrayDeque(listOf(sid, np))
        val dialer =
            makeDialer(
                deviceKeys = deviceKeys,
                openSignal = { _, _, _ ->
                    signalOpens.incrementAndGet()
                    signal
                },
                openPeer = {
                    peerOpens.incrementAndGet()
                    peer
                },
                newId = { ids.removeFirst() },
            )
        signal.enqueue(helloFrame())
        signal.enqueue(okFrame(laptopOnline = true))
        signal.enqueue(msgFromLaptop(sid, """{"k":"ready","np":"$np","nl":"$nl"}"""))
        signal.enqueue(msgFromLaptop(sid, encodeAnswerJson(np, nl, answerSdp)))

        val dial = checkNotNull(dialer.dial(laptopId))
        val main = dial("main") {}

        assertEquals(1, signalOpens.get())
        assertEquals(1, peerOpens.get())
        assertTrue(signal.closed)
        assertArrayEquals(
            RemoteCrypto.authText("signal.example.com", account.accountId, account.myDev, nonce),
            deviceKeys.lastSigned,
        )
        assertEquals(listOf("main"), peer.createdLabels)
        assertEquals(answerSdp, peer.acceptedAnswer)

        val bulk = dial("bulk") {}
        val media = dial("media") {}
        assertEquals(1, signalOpens.get())
        assertEquals(1, peerOpens.get())
        assertEquals(listOf("main", "bulk", "media"), peer.createdLabels)
        assertThrows(IOException::class.java) { dial("video") {} }

        bulk.close()
        assertFalse(peer.closed)
        assertFalse(media.isClosed)

        main.close()
        assertTrue(peer.closed)
        assertTrue(checkNotNull(peer.channels["media"]).closed)
        assertThrows(IOException::class.java) { dial("bulk") {} }
    }

    @Test
    fun answerOnlyAcceptedForOwnNpNlSidExpectedLaptopAndPairingKey() {
        val signal = FakeSignal("signal.example.com")
        val peer = FakePeer(offerSdp)
        val ids = ArrayDeque(listOf(sid, np))
        val otherSid = "dddddddddddddddddddddddddddddddd"
        val otherNp = "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee"
        val otherNl = "ffffffffffffffffffffffffffffffff"
        val otherDev = "99999999999999999999999999999999"
        val dialer = makeDialer(openSignal = { _, _, _ -> signal }, openPeer = { peer }, newId = { ids.removeFirst() })

        signal.enqueue(helloFrame())
        signal.enqueue(okFrame(laptopOnline = true))
        signal.enqueue(msgFromLaptop(sid, """{"k":"ready","np":"$np","nl":"$nl"}"""))
        // Wrong sender, wrong sid, wrong key, wrong direction, wrong np, wrong nl, extra field, duplicate key.
        signal.enqueue(msgFrom(otherDev, sid, encodeAnswerJson(np, nl, "bad-sender"), pairingKey))
        signal.enqueue(msgFromLaptop(otherSid, encodeAnswerJson(np, nl, "bad-sid")))
        signal.enqueue(msgFromLaptop(sid, encodeAnswerJson(np, nl, "bad-key"), key = otherKey))
        signal.enqueue(msgWrongDirection(sid, encodeAnswerJson(np, nl, "bad-dir")))
        signal.enqueue(msgFromLaptop(sid, encodeAnswerJson(otherNp, nl, "bad-np")))
        signal.enqueue(msgFromLaptop(sid, encodeAnswerJson(np, otherNl, "bad-nl")))
        signal.enqueue(
            msgFromLaptop(sid, """{"k":"answer","np":"$np","nl":"$nl","sdp":"extra","x":"1"}"""),
        )
        signal.enqueue(
            msgFromLaptop(sid, """{"k":"answer","k":"answer","np":"$np","nl":"$nl","sdp":"dup"}"""),
        )
        signal.enqueue(msgFromLaptop(sid, encodeAnswerJson(np, nl, answerSdp)))

        val dial = checkNotNull(dialer.dial(laptopId))
        val main = dial("main") {}
        assertEquals(answerSdp, peer.acceptedAnswer)
        main.close()
    }

    @Test
    fun laptopOfflineFromOkOrErrThrowsAndClosesWebSocket() {
        val offlineOk = FakeSignal("signal.example.com")
        offlineOk.enqueue(helloFrame())
        offlineOk.enqueue(okFrame(laptopOnline = false))
        val dialer1 = makeDialer(openSignal = { _, _, _ -> offlineOk })
        assertThrows(LaptopOffline::class.java) { checkNotNull(dialer1.dial(laptopId))("main") {} }
        assertTrue(offlineOk.closed)

        val offlineErr = FakeSignal("signal.example.com")
        val ids = ArrayDeque(listOf(sid, np))
        offlineErr.enqueue(helloFrame())
        offlineErr.enqueue(okFrame(laptopOnline = true))
        offlineErr.enqueue("""{"t":"err","code":"offline"}""")
        val dialer2 = makeDialer(openSignal = { _, _, _ -> offlineErr }, newId = { ids.removeFirst() })
        assertThrows(LaptopOffline::class.java) { checkNotNull(dialer2.dial(laptopId))("main") {} }
        assertTrue(offlineErr.closed)
    }

    @Test
    fun removedOrDeniedDeletesRecordThrowsRemoteRemovedAndClosesWebSocket() {
        val removed = AtomicInteger()
        val cases =
            listOf(
                { s: FakeSignal -> s.enqueue("""{"t":"err","code":"denied"}""") },
                { s: FakeSignal -> s.closeCode = SignalSocket.CLOSE_DENIED },
                { s: FakeSignal -> s.closeCode = SignalSocket.CLOSE_REMOVED },
            )
        for (setup in cases) {
            val signal = FakeSignal("signal.example.com")
            signal.enqueue(helloFrame())
            setup(signal)
            val dialer = makeDialer(openSignal = { _, _, _ -> signal }, onRemove = { removed.incrementAndGet() })
            assertThrows(RemoteRemoved::class.java) { checkNotNull(dialer.dial(laptopId))("main") {} }
            assertTrue(signal.closed)
        }
        assertEquals(cases.size, removed.get())
    }

    @Test
    fun failedIceOrOfferClosesWebSocketChannelAndPeer() {
        val signal = FakeSignal("signal.example.com")
        val peer = FakePeer(offerSdp, failWaitOpen = true)
        val ids = ArrayDeque(listOf(sid, np))
        signal.enqueue(helloFrame())
        signal.enqueue(okFrame(laptopOnline = true))
        signal.enqueue(msgFromLaptop(sid, """{"k":"ready","np":"$np","nl":"$nl"}"""))
        signal.enqueue(msgFromLaptop(sid, encodeAnswerJson(np, nl, answerSdp)))
        val dialer = makeDialer(openSignal = { _, _, _ -> signal }, openPeer = { peer }, newId = { ids.removeFirst() })

        assertThrows(NoDirectPath::class.java) { checkNotNull(dialer.dial(laptopId))("main") {} }
        assertTrue(signal.closed)
        assertTrue(peer.closed)
        assertTrue(checkNotNull(peer.pending["main"]).closed)
    }

    @Test
    fun cancelledDialClosesWebSocketChannelAndPeer() {
        val signal = FakeSignal("signal.example.com", blockAfter = 3)
        val peer = FakePeer(offerSdp)
        val ids = ArrayDeque(listOf(sid, np))
        signal.enqueue(helloFrame())
        signal.enqueue(okFrame(laptopOnline = true))
        signal.enqueue(msgFromLaptop(sid, """{"k":"ready","np":"$np","nl":"$nl"}"""))
        val dialer = makeDialer(openSignal = { _, _, _ -> signal }, openPeer = { peer }, newId = { ids.removeFirst() })

        val handleReady = CountDownLatch(1)
        var handle: Socket? = null
        var failure: Throwable? = null
        val worker =
            thread {
                try {
                    checkNotNull(dialer.dial(laptopId))("main") {
                        handle = it
                        handleReady.countDown()
                    }
                } catch (e: Throwable) {
                    failure = e
                }
            }
        assertTrue(handleReady.await(2, TimeUnit.SECONDS))
        assertTrue(signal.waiting.await(2, TimeUnit.SECONDS))
        handle?.close()
        worker.join(2_000)

        assertFalse(worker.isAlive)
        assertTrue(failure is IOException)
        assertTrue(signal.closed)
        assertTrue(peer.closed)
        assertTrue(checkNotNull(peer.pending["main"]).closed)
    }

    @Test
    fun busyRefusalLogsExceptionClassNameOnlyAndTimeoutThrowsNoDirectPath() {
        val logs = mutableListOf<String>()
        val busySignal = FakeSignal("signal.example.com")
        val busyIds = ArrayDeque(listOf(sid, np))
        busySignal.enqueue(helloFrame())
        busySignal.enqueue(okFrame(laptopOnline = true))
        busySignal.enqueue(msgFromLaptop(sid, """{"k":"no","np":"$np","why":"busy"}"""))
        val busyDialer =
            makeDialer(
                openSignal = { _, _, _ -> busySignal },
                newId = { busyIds.removeFirst() },
                onLog = { logs.add(it) },
            )
        assertThrows(IOException::class.java) { checkNotNull(busyDialer.dial(laptopId))("main") {} }
        assertTrue(busySignal.closed)
        assertEquals(listOf("Remote dial failed (IOException)"), logs)

        val clock = AtomicLong(0L)
        val quietSignal = FakeSignal("signal.example.com")
        val quietIds = ArrayDeque(listOf(sid, np))
        quietSignal.enqueue(helloFrame())
        quietSignal.enqueue(okFrame(laptopOnline = true))
        val quietDialer =
            makeDialer(
                openSignal = { _, _, _ -> quietSignal },
                newId = { quietIds.removeFirst() },
                clockNs = { clock.addAndGet(20_000_000_000L) },
            )
        assertThrows(NoDirectPath::class.java) { checkNotNull(quietDialer.dial(laptopId))("main") {} }
        assertTrue(quietSignal.closed)
    }

    @Test
    fun removeSendsRemoveEvenWhenLaptopIsOfflineAndSkipsWhenOffOrUnconfigured() {
        val noCall: (URI, String, (Socket) -> Unit) -> SignalConnection = { _, _, _ -> error("unexpected") }
        assertFalse(makeDialer(enabled = false, openSignal = noCall).remove(laptopId))
        assertFalse(makeDialer(uri = null, openSignal = noCall).remove(laptopId))
        assertFalse(makeDialer(record = null, openSignal = noCall).remove(laptopId))
        assertFalse(makeDialer(available = { false }, openSignal = noCall).remove(laptopId))

        val offlineLaptop = FakeSignal("signal.example.com")
        offlineLaptop.enqueue(helloFrame())
        offlineLaptop.enqueue(okFrame(laptopOnline = false))
        val dialer = makeDialer(openSignal = { _, _, _ -> offlineLaptop })
        assertTrue(dialer.remove(laptopId))
        assertEquals(RemoteJson.encodeRemove(account.myDev), offlineLaptop.sent.last())
        assertTrue(offlineLaptop.closed)

        val alreadyGone = FakeSignal("signal.example.com")
        alreadyGone.enqueue(helloFrame())
        alreadyGone.enqueue("""{"t":"err","code":"denied"}""")
        assertTrue(makeDialer(openSignal = { _, _, _ -> alreadyGone }).remove(laptopId))
        assertTrue(alreadyGone.closed)

        val logs = mutableListOf<String>()
        val broken =
            makeDialer(
                openSignal = { _, _, _ -> throw IOException("down") },
                onLog = { logs.add(it) },
            )
        assertFalse(broken.remove(laptopId))
        assertEquals(listOf("Remote remove failed (IOException)"), logs)
    }

    private fun makeDialer(
        enabled: Boolean = true,
        uri: URI? = server,
        record: RemoteAccount? = account,
        available: () -> Boolean = { true },
        deviceKeys: DeviceKeys = FakeDeviceKeys(),
        openSignal: (URI, String, (Socket) -> Unit) -> SignalConnection = { _, _, _ ->
            throw IOException("unused")
        },
        openPeer: (String) -> RtcPeerHandle = { FakePeer(offerSdp) },
        newId: () -> String = RemoteCrypto::newId,
        clockNs: () -> Long = System::nanoTime,
        onRemove: () -> Unit = {},
        onLog: (String) -> Unit = {},
    ) = RemoteDialer(
        enabled = { enabled },
        server = uri,
        pairingKey = { pairingKey.copyOf() },
        remoteAccount = { record },
        removeRemote = { onRemove() },
        deviceKeys = deviceKeys,
        available = available,
        openSignal = openSignal,
        openPeer = openPeer,
        newId = newId,
        clockNs = clockNs,
        onLog = onLog,
    )

    private fun helloFrame(): String = """{"t":"hello","v":1,"nonce":"$nonce"}"""

    private fun okFrame(laptopOnline: Boolean): String =
        """{"t":"ok","devices":[""" +
            """{"dev":"${account.laptopDev}","role":"laptop","added":1,"seen":1,"online":$laptopOnline},""" +
            """{"dev":"${account.myDev}","role":"phone","added":1,"seen":1,"online":true}]}"""

    private fun msgFromLaptop(
        msgSid: String,
        plain: String,
        key: ByteArray = pairingKey,
    ): String = msgFrom(account.laptopDev, msgSid, plain, key)

    private fun msgFrom(
        from: String,
        msgSid: String,
        plain: String,
        key: ByteArray,
    ): String {
        val route = SignalRoute(account.accountId, from, account.myDev, msgSid)
        val body = RemoteCrypto.seal(key, SignalDirection.LAPTOP_TO_PHONE, route, plain.toByteArray(Charsets.UTF_8))
        return """{"t":"msg","from":"$from","sid":"$msgSid","body":"$body"}"""
    }

    private fun msgWrongDirection(
        msgSid: String,
        plain: String,
    ): String {
        val route = SignalRoute(account.accountId, account.laptopDev, account.myDev, msgSid)
        val body =
            RemoteCrypto.seal(pairingKey, SignalDirection.PHONE_TO_LAPTOP, route, plain.toByteArray(Charsets.UTF_8))
        return """{"t":"msg","from":"${account.laptopDev}","sid":"$msgSid","body":"$body"}"""
    }

    private fun encodeAnswerJson(
        npValue: String,
        nlValue: String,
        sdpValue: String,
    ): String {
        val escaped = sdpValue.replace("\r", "\\r").replace("\n", "\\n")
        return """{"k":"answer","np":"$npValue","nl":"$nlValue","sdp":"$escaped"}"""
    }
}
