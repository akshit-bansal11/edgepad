package me.akshitbansal.edgepad.link.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64
import javax.crypto.AEADBadTagException

/**
 * The rules [LinkKeys] keeps around its SharedPreferences: each key sealed under its own laptop's id, and a value
 * that does not open read as no key at all. The real [KeystoreWrapper] needs the Android Keystore, which the JVM
 * these tests run on does not have, so a fake that checks the binding the same way stands in for it.
 */
class LinkKeysTest {
    private val wrapper = FakeWrapper()
    private val laptopA = ByteArray(LinkWire.ID_LENGTH) { 0x10 }
    private val laptopB = ByteArray(LinkWire.ID_LENGTH) { 0x20 }
    private val key = ByteArray(LinkCrypto.KEY_LENGTH) { it.toByte() }

    @Test
    fun aSealedKeyOpensUnderItsOwnLaptop() {
        val stored = LinkKeys.seal(wrapper, laptopA, key)
        assertArrayEquals(key, LinkKeys.unseal(wrapper, laptopA, stored))
    }

    @Test
    fun aKeyCopiedToAnotherLaptopsEntryDoesNotOpen() {
        val stored = LinkKeys.seal(wrapper, laptopA, key)
        assertNull(LinkKeys.unseal(wrapper, laptopB, stored))
    }

    @Test
    fun nothingStoredOrSomethingUnreadableIsNoKey() {
        assertNull(LinkKeys.unseal(wrapper, laptopA, null))
        assertNull(LinkKeys.unseal(wrapper, laptopA, "not base64 !"))
        assertNull(LinkKeys.unseal(wrapper, laptopA, Base64.getEncoder().encodeToString(byteArrayOf(1, 2))))
    }

    @Test
    fun eachLaptopHasItsOwnEntry() {
        assertNotEquals(LinkKeys.entry(laptopA), LinkKeys.entry(laptopB))
        assertEquals(LinkKeys.entry(laptopA), LinkKeys.entry(laptopA.copyOf()))
    }

    @Test
    fun aSavedPhoneIdIsReadBackOnlyWhenItIsSixteenBytes() {
        val id = ByteArray(LinkWire.ID_LENGTH) { (it + 1).toByte() }
        assertArrayEquals(id, LinkKeys.idOf(Base64.getEncoder().encodeToString(id)))
        assertNull(LinkKeys.idOf(Base64.getEncoder().encodeToString(id.copyOf(15))))
        assertNull(LinkKeys.idOf("not base64 !"))
        assertNull(LinkKeys.idOf(null))
    }

    @Test
    fun theDeviceSecretIsTheAndroidIdSoItOutlivesAReinstall() {
        val saved = "0123456789abcdef0123456789abcdef"
        assertEquals("9a3f00c1d2e4b5a6", LinkKeys.deviceSecretOf("9A3F00C1D2E4B5A6", saved))
        assertEquals(saved, LinkKeys.deviceSecretOf(null, saved))
        assertEquals(saved, LinkKeys.deviceSecretOf("0000000000000000", saved))
        assertEquals(saved, LinkKeys.deviceSecretOf("short", saved))
        // The ANDROID_ID some builds gave every app: shared, so not a secret.
        assertEquals(saved, LinkKeys.deviceSecretOf("9774d56d682e549c", saved))
        assertNull(LinkKeys.deviceSecretOf(null, null))
    }

    @Test
    fun aSavedDeviceIdIsReadBackOnlyWhenItIs32LowercaseHex() {
        val id = "0123456789abcdef0123456789abcdef"
        assertEquals(id, LinkKeys.deviceIdOf(id))
        assertNull(LinkKeys.deviceIdOf(id.uppercase()))
        assertNull(LinkKeys.deviceIdOf(id.drop(1)))
        assertNull(LinkKeys.deviceIdOf(id + "0"))
        assertNull(LinkKeys.deviceIdOf(null))
    }

    @Test
    fun sixteenRandomBytesMakeADeviceIdTheLaptopAccepts() {
        val bytes = ByteArray(16) { (it * 17 - 128).toByte() }
        val id = LinkKeys.hex(bytes)
        assertEquals("8091a2b3c4d5e6f708192a3b4c5d6e7f", id)
        assertEquals(id, LinkKeys.deviceIdOf(id))
    }

    @Test
    fun eachLaptopIsToldItsOwnDeviceIdAndAlwaysTheSameOne() {
        val secret = "0123456789abcdef0123456789abcdef"
        val one = ByteArray(16) { 1 }
        val two = ByteArray(16) { 2 }
        val toOne = LinkKeys.deviceIdFor(secret, one)

        assertEquals(toOne, LinkKeys.deviceIdFor(secret, one.copyOf()))
        assertNotEquals(toOne, LinkKeys.deviceIdFor(secret, two))
        assertNotEquals(secret, toOne)
        assertNotEquals(toOne, LinkKeys.deviceIdFor("fedcba9876543210fedcba9876543210", one))
        assertEquals(toOne, LinkKeys.deviceIdOf(toOne))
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
}
