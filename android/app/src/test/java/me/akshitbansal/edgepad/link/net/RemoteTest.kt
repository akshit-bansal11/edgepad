package me.akshitbansal.edgepad.link.net

import android.content.SharedPreferences
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import javax.crypto.AEADBadTagException

/** Remote access on the phone: the crypto against protocol/remote-vectors.txt, and what "Forget laptop" deletes. */
class RemoteTest {
    private val pairingKey = ByteArray(LinkCrypto.KEY_LENGTH) { it.toByte() }
    private val account = "000102030405060708090a0b0c0d0e0f"
    private val phone = "101112131415161718191a1b1c1d1e1f"
    private val laptop = "202122232425262728292a2b2c2d2e2f"
    private val route = SignalRoute(account, phone, laptop, "303132333435363738393a3b3c3d3e3f")
    private val text = """{"k":"hello"}""".toByteArray()
    private val laptopId = ByteArray(LinkWire.ID_LENGTH) { 0x10 }
    private val stored = mutableMapOf<String, String>()
    private val deviceKeys = FakeDeviceKeys()
    private val keys = LinkKeys(MapPreferences(stored), FakeWrapper(), null, deviceKeys)

    @Test
    fun theVectorsHold() {
        var seen = 0
        for (line in fixture().readLines().filter { it.isNotBlank() && !it.startsWith("#") }) {
            val p = line.split(" ")
            when (p[0]) {
                "KEYS" -> {
                    val key = Vectors.hex(p[1])
                    assertArrayEquals(Vectors.hex(p[2]), RemoteCrypto.key(key, SignalDirection.PHONE_TO_LAPTOP))
                    assertArrayEquals(Vectors.hex(p[3]), RemoteCrypto.key(key, SignalDirection.LAPTOP_TO_PHONE))
                }

                "SEAL" -> {
                    val direction = SignalDirection.entries.single { it.label == p[1] }
                    val who = SignalRoute(p[2], p[3], p[4], p[5])
                    val json = Vectors.hex(p[7])
                    assertEquals(p[8], RemoteCrypto.seal(pairingKey, direction, who, json, Vectors.hex(p[6])))
                    assertArrayEquals(json, RemoteCrypto.open(pairingKey, direction, who, p[8]))
                }

                "AUTH" -> {
                    assertArrayEquals(Vectors.hex(p[5]), RemoteCrypto.authText(p[1], p[2], p[3], p[4]))
                }

                "CREATE" -> {
                    assertArrayEquals(Vectors.hex(p[6]), RemoteCrypto.createText(p[1], p[2], p[3], p[4], p[5]))
                }

                else -> {
                    throw AssertionError("Unknown vector line")
                }
            }
            seen++
        }
        assertEquals(5, seen)
    }

    @Test
    fun everyMessageHasItsOwnNonce() {
        val one = RemoteCrypto.seal(pairingKey, SignalDirection.PHONE_TO_LAPTOP, route, text)
        val two = RemoteCrypto.seal(pairingKey, SignalDirection.PHONE_TO_LAPTOP, route, text)

        assertNotEquals(one.take(16), two.take(16))
    }

    @Test
    fun aChangedBodyAnotherRouteOrTheOtherWayDoesNotOpen() {
        val way = SignalDirection.PHONE_TO_LAPTOP
        val body = RemoteCrypto.seal(pairingKey, way, route, text)
        val changed = (if (body.startsWith("A")) "B" else "A") + body.drop(1)

        assertNotNull(RemoteCrypto.open(pairingKey, way, route, body))
        assertNull(RemoteCrypto.open(pairingKey, way, route, changed))
        assertNull(RemoteCrypto.open(pairingKey.reversedArray(), way, route, body))
        assertNull(RemoteCrypto.open(pairingKey, SignalDirection.LAPTOP_TO_PHONE, route, body))
        assertNull(RemoteCrypto.open(pairingKey, way, route.copy(accountId = route.sid), body))
        assertNull(RemoteCrypto.open(pairingKey, way, route.copy(from = laptop, to = phone), body))
        assertNull(RemoteCrypto.open(pairingKey, way, route.copy(sid = account), body))
    }

    @Test
    fun whatIsTooLongOrNotBase64UrlIsRefused() {
        val way = SignalDirection.PHONE_TO_LAPTOP
        val body = RemoteCrypto.seal(pairingKey, way, route, ByteArray(RemoteCrypto.MAX_JSON_LENGTH))

        assertTrue(body.length <= RemoteCrypto.MAX_BODY_LENGTH)
        assertThrows(IllegalArgumentException::class.java) {
            RemoteCrypto.seal(pairingKey, way, route, ByteArray(RemoteCrypto.MAX_JSON_LENGTH + 1))
        }
        assertNull(RemoteCrypto.open(pairingKey, way, route, "A".repeat(RemoteCrypto.MAX_BODY_LENGTH + 1)))
        assertNull(RemoteCrypto.open(pairingKey, way, route, "AAAA"))
        assertNull(RemoteCrypto.open(pairingKey, way, route, body.dropLast(1) + "="))
        assertThrows(IllegalArgumentException::class.java) {
            RemoteCrypto.authText("host\nmore", account, phone, "A".repeat(43))
        }
    }

    @Test
    fun aDerSignatureBecomesRThenS() {
        // r with the zero DER adds to a high first bit, s one byte long.
        val r = ByteArray(32) { (0x80 + it).toByte() }
        val der = byteArrayOf(0x30, 38, 0x02, 33, 0) + r + byteArrayOf(0x02, 1, 5)

        assertArrayEquals(r + ByteArray(31) + byteArrayOf(5), RemoteCrypto.derToP1363(der))
    }

    @Test
    fun whatIsNotTwoSmallIntegersIsRefused() {
        val bad =
            listOf(
                byteArrayOf(),
                byteArrayOf(0x30, 6, 0x02, 1, 1, 0x02, 1),
                byteArrayOf(0x30, 6, 0x02, 1, 1, 0x02, 1, 1, 0),
                byteArrayOf(0x31, 6, 0x02, 1, 1, 0x02, 1, 1),
                byteArrayOf(0x30, 6, 0x03, 1, 1, 0x02, 1, 1),
                byteArrayOf(0x30, 5, 0x02, 0, 0x02, 1, 1),
                byteArrayOf(0x30, 6, 0x02, 1, -1, 0x02, 1, 1),
                byteArrayOf(0x30, 38, 0x02, 33) + ByteArray(33) { 1 } + byteArrayOf(0x02, 1, 1),
                byteArrayOf(0x30, 9, 0x02, 1, 1, 0x02, 1, 1, 0x02, 1, 1),
            )
        for (der in bad) {
            assertThrows(GeneralSecurityException::class.java) { RemoteCrypto.derToP1363(der) }
        }
    }

    @Test
    fun aRealSignatureStillVerifiesAfterTheConversion() {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val pair = generator.generateKeyPair()
        // Enough rounds to meet both a leading zero and a short number.
        repeat(600) {
            val signer = Signature.getInstance("SHA256withECDSA")
            signer.initSign(pair.private)
            signer.update(text)
            val check = Signature.getInstance("SHA256withECDSAinP1363Format")
            check.initVerify(pair.public)
            check.update(text)
            assertTrue(check.verify(RemoteCrypto.derToP1363(signer.sign())))
        }
    }

    @Test
    fun aRemoteRecordIsKeptSealedForItsLaptop() {
        val record = RemoteAccount(account, laptop, phone)
        keys.saveRemote(laptopId, record)

        assertEquals(record, keys.remoteAccount(laptopId))
        assertNull(keys.remoteAccount(ByteArray(LinkWire.ID_LENGTH) { 0x20 }))
        assertThrows(IllegalArgumentException::class.java) {
            keys.saveRemote(laptopId, record.copy(myDev = "short"))
        }
    }

    @Test
    fun aDamagedRecordReadsAsOff() {
        keys.saveRemote(laptopId, RemoteAccount(account, laptop, phone))
        val entry = stored.keys.single()

        stored[entry] = "not base64 !"

        assertNull(keys.remoteAccount(laptopId))
    }

    @Test
    fun forgettingALaptopDeletesItsRecordAndDeviceKey() {
        keys.save(laptopId, pairingKey)
        keys.saveRemote(laptopId, RemoteAccount(account, laptop, phone))

        keys.forget(laptopId)

        assertTrue(stored.isEmpty())
        assertEquals(listOf(LinkKeys.hex(laptopId)), deviceKeys.deleted)
    }

    @Test
    fun turningRemoteAccessOffKeepsThePairing() {
        keys.save(laptopId, pairingKey)
        keys.saveRemote(laptopId, RemoteAccount(account, laptop, phone))

        keys.removeRemote(laptopId)

        assertNull(keys.remoteAccount(laptopId))
        assertArrayEquals(pairingKey, keys.pairingKey(laptopId))
        assertEquals(listOf(LinkKeys.hex(laptopId)), deviceKeys.deleted)
    }

    private fun fixture(): File =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "protocol/remote-vectors.txt") }
            .first { it.isFile }

    private class FakeDeviceKeys : DeviceKeys {
        val deleted = mutableListOf<String>()

        override fun publicKey(laptopId: ByteArray): ByteArray = ByteArray(65)

        override fun sign(
            laptopId: ByteArray,
            data: ByteArray,
        ): ByteArray = ByteArray(64)

        override fun delete(laptopId: ByteArray) {
            deleted.add(LinkKeys.hex(laptopId))
        }
    }

    /** Prefixes the binding and flips every bit: not secret, but it refuses a value bound to another id. */
    private class FakeWrapper : Wrapper {
        override fun wrap(
            plain: ByteArray,
            aad: ByteArray,
        ): ByteArray = aad + flip(plain)

        override fun unwrap(
            wrapped: ByteArray,
            aad: ByteArray,
        ): ByteArray {
            val bound = wrapped.size >= aad.size && wrapped.copyOf(aad.size).contentEquals(aad)
            if (!bound) throw AEADBadTagException("Not sealed under this id")
            return flip(wrapped.copyOfRange(aad.size, wrapped.size))
        }

        private fun flip(bytes: ByteArray): ByteArray = ByteArray(bytes.size) { bytes[it].toInt().inv().toByte() }
    }

    /** SharedPreferences over a map, strings only: what [LinkKeys] uses of it. Its editor writes at once. */
    private class MapPreferences(
        private val map: MutableMap<String, String>,
    ) : SharedPreferences,
        SharedPreferences.Editor {
        override fun getString(
            key: String?,
            defValue: String?,
        ): String? = map[key] ?: defValue

        override fun contains(key: String?): Boolean = key in map

        override fun getAll(): MutableMap<String, *> = map

        override fun edit(): SharedPreferences.Editor = this

        override fun putString(
            key: String?,
            value: String?,
        ): SharedPreferences.Editor {
            if (key != null && value != null) map[key] = value
            return this
        }

        override fun remove(key: String?): SharedPreferences.Editor {
            map.remove(key)
            return this
        }

        override fun clear(): SharedPreferences.Editor {
            map.clear()
            return this
        }

        override fun commit(): Boolean = true

        override fun apply() = Unit

        override fun getStringSet(
            key: String?,
            defValues: MutableSet<String>?,
        ): MutableSet<String>? = defValues

        override fun getInt(
            key: String?,
            defValue: Int,
        ): Int = defValue

        override fun getLong(
            key: String?,
            defValue: Long,
        ): Long = defValue

        override fun getFloat(
            key: String?,
            defValue: Float,
        ): Float = defValue

        override fun getBoolean(
            key: String?,
            defValue: Boolean,
        ): Boolean = defValue

        override fun putStringSet(
            key: String?,
            values: MutableSet<String>?,
        ): SharedPreferences.Editor = this

        override fun putInt(
            key: String?,
            value: Int,
        ): SharedPreferences.Editor = this

        override fun putLong(
            key: String?,
            value: Long,
        ): SharedPreferences.Editor = this

        override fun putFloat(
            key: String?,
            value: Float,
        ): SharedPreferences.Editor = this

        override fun putBoolean(
            key: String?,
            value: Boolean,
        ): SharedPreferences.Editor = this

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit
    }
}
