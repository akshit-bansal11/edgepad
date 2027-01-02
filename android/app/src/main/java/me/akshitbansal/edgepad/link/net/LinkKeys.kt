package me.akshitbansal.edgepad.link.net

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Seals a pairing key so the file it is saved in is useless anywhere else. [aad] binds a sealed value to the entry
 * it was saved under, so a value copied to another laptop's entry does not open. The real one is
 * [KeystoreWrapper]; tests use a fake, since the JVM they run on has no Android Keystore.
 */
interface Wrapper {
    fun wrap(
        plain: ByteArray,
        aad: ByteArray,
    ): ByteArray

    /** Throws [GeneralSecurityException] for a value this wrapper did not seal, or sealed under other [aad]. */
    fun unwrap(
        wrapped: ByteArray,
        aad: ByteArray,
    ): ByteArray
}

/**
 * AES-256-GCM under an Android Keystore key, `edgepad-link-wrap`, made on first use. Keystore keys never leave
 * the keystore, so a copy of the app's files carries no usable pairing key. Not testable on CI: no Keystore there.
 * The output is the 12-byte IV the Keystore chose, then the ciphertext and its tag.
 */
class KeystoreWrapper : Wrapper {
    override fun wrap(
        plain: ByteArray,
        aad: ByteArray,
    ): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(aad)
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun unwrap(
        wrapped: ByteArray,
        aad: ByteArray,
    ): ByteArray {
        if (wrapped.size < IV_LENGTH + TAG_BITS / 8) throw AEADBadTagException("A wrapped key too short to open")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, wrapped, 0, IV_LENGTH))
        cipher.updateAAD(aad)
        return cipher.doFinal(wrapped, IV_LENGTH, wrapped.size - IV_LENGTH)
    }

    @Synchronized
    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE)
        store.load(null)
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val spec =
            KeyGenParameterSpec
                .Builder(ALIAS, purposes)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "edgepad-link-wrap"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val TAG_BITS = 128
        const val KEY_BITS = 256
    }
}

/** What a network transport needs of [LinkKeys]; a JVM test hands it a map instead of SharedPreferences. */
interface PairingKeys {
    val phoneId: ByteArray

    fun pairingKey(laptopId: ByteArray): ByteArray?

    fun save(
        laptopId: ByteArray,
        pairingKey: ByteArray,
    )

    fun forget(laptopId: ByteArray)

    /**
     * The relay address for [laptopId], as TEXT 62 gave it, or null. It is a secret: stored as the pairing key is, and
     * never logged.
     */
    fun relayAddress(laptopId: ByteArray): String? = null

    /** Keeps [address] for [laptopId]; empty deletes it. */
    fun saveRelayAddress(
        laptopId: ByteArray,
        address: String,
    ) {}

    /** Whether this phone has a saved remote access record for [laptopId]. */
    fun hasRemote(laptopId: ByteArray): Boolean = false

    /** Deletes any saved remote access record and device key for [laptopId]. */
    fun removeRemote(laptopId: ByteArray) {}

    /**
     * This install's device id as [laptopId] is told it, 32 lowercase hex characters, sent as TEXT 43 once per network
     * link: the same every time to that laptop, a different one to every other, so no laptop can replay or track
     * another's. Null where there is none to send. Never logged.
     */
    fun deviceIdFor(laptopId: ByteArray): String? = null
}

/** This phone's remote access to one laptop: the account, and the two devices' ids in it. */
internal data class RemoteAccount(
    val accountId: String,
    val laptopDev: String,
    val myDev: String,
)

/**
 * The phone's side of the pairings it has made: its own id, 16 random bytes made once per install, and one
 * pairing key per laptop, each sealed by [wrapper] before it is written. The SharedPreferences plumbing is thin
 * and runs only on a phone; the rules are in the companion, where a JVM test reaches them.
 */
class LinkKeys(
    private val prefs: SharedPreferences,
    private val wrapper: Wrapper,
    private val androidId: String? = null,
    private val deviceKeys: DeviceKeys = KeystoreDeviceKeys(),
) : PairingKeys {
    /** This phone's link id, made and saved the first time it is asked for. */
    override val phoneId: ByteArray by lazy { idOf(prefs.getString(KEY_PHONE_ID, null)) ?: newPhoneId() }

    /** The key a pairing with [laptopId] left, or null: never paired, forgotten, or no longer openable. */
    override fun pairingKey(laptopId: ByteArray): ByteArray? =
        unseal(wrapper, laptopId, prefs.getString(entry(laptopId), null))

    override fun save(
        laptopId: ByteArray,
        pairingKey: ByteArray,
    ) = commit(prefs.edit().putString(entry(laptopId), seal(wrapper, laptopId, pairingKey)))

    override fun forget(laptopId: ByteArray) {
        commit(
            prefs
                .edit()
                .remove(entry(laptopId))
                .remove(relayEntry(laptopId))
                .remove(remoteEntry(laptopId)),
        )
        deleteDeviceKey(laptopId)
    }

    /** The remote access saved for [laptopId], or null: none, or not readable, which is the same as off. */
    internal fun remoteAccount(laptopId: ByteArray): RemoteAccount? =
        unseal(wrapper, remoteAad(laptopId), prefs.getString(remoteEntry(laptopId), null))
            ?.let { remoteOf(it.toString(Charsets.US_ASCII)) }

    internal fun saveRemote(
        laptopId: ByteArray,
        account: RemoteAccount,
    ) {
        val text = listOf(account.accountId, account.laptopDev, account.myDev).joinToString("\n")
        require(remoteOf(text) == account) { "A remote access id has the wrong shape" }
        val sealed = seal(wrapper, remoteAad(laptopId), text.toByteArray(Charsets.US_ASCII))
        commit(prefs.edit().putString(remoteEntry(laptopId), sealed))
    }

    /** Whether a readable remote access record is stored for [laptopId]; checks membership first to skip Keystore. */
    override fun hasRemote(laptopId: ByteArray): Boolean =
        prefs.contains(remoteEntry(laptopId)) && remoteAccount(laptopId) != null

    /** Turns remote access off for [laptopId]: the record and this phone's key for it are deleted. */
    override fun removeRemote(laptopId: ByteArray) {
        commit(prefs.edit().remove(remoteEntry(laptopId)))
        deleteDeviceKey(laptopId)
    }

    // The record is already gone, so a key the Keystore would not delete is one nothing will ever use.
    private fun deleteDeviceKey(laptopId: ByteArray) {
        try {
            deviceKeys.delete(laptopId)
        } catch (e: GeneralSecurityException) {
            // Left behind, as said above.
        }
    }

    override fun relayAddress(laptopId: ByteArray): String? =
        unseal(wrapper, relayAad(laptopId), prefs.getString(relayEntry(laptopId), null))?.toString(Charsets.US_ASCII)

    // Written only on a change: the laptop sends it on every connect.
    override fun saveRelayAddress(
        laptopId: ByteArray,
        address: String,
    ) {
        if (address.isEmpty()) {
            if (prefs.contains(relayEntry(laptopId))) commit(prefs.edit().remove(relayEntry(laptopId)))
        } else if (relayAddress(laptopId) != address) {
            val sealed = seal(wrapper, relayAad(laptopId), address.toByteArray(Charsets.US_ASCII))
            commit(prefs.edit().putString(relayEntry(laptopId), sealed))
        }
    }

    /**
     * The phone's ANDROID_ID: one value per phone, user and app signing key, that a reinstall or Clear data keeps
     * and only a factory reset changes. So a reinstalled phone sends each laptop the same device id as before, and the
     * laptop replaces its old pairing. When there is none, 128 random bits kept in these preferences, which backups
     * leave out (allowBackup off): that phone's old pairings then go by the laptop's 30-day sweep. Never sent: each
     * laptop gets [deviceIdFor] of it, so two laptops cannot match the phone between them.
     */
    private val deviceSecret: String by lazy {
        val stored = unseal(wrapper, DEVICE_SECRET_AAD, prefs.getString(KEY_DEVICE_ID, null))
        deviceSecretOf(androidId, stored?.toString(Charsets.US_ASCII)) ?: newDeviceId()
    }

    override fun deviceIdFor(laptopId: ByteArray): String = deviceIdFor(deviceSecret, laptopId)

    private fun newPhoneId(): ByteArray {
        val id = LinkCrypto.randomBytes(LinkWire.ID_LENGTH)
        commit(prefs.edit().putString(KEY_PHONE_ID, encode(id)))
        return id
    }

    private fun newDeviceId(): String {
        val id = hex(LinkCrypto.randomBytes(DEVICE_ID_BYTES))
        // Sealed like the pairing keys. A Keystore that will not seal it leaves it for this run only: the next run's
        // id differs, and the laptop's 30-day sweep takes the pairings the old one left.
        try {
            val sealed = seal(wrapper, DEVICE_SECRET_AAD, id.toByteArray(Charsets.US_ASCII))
            commit(prefs.edit().putString(KEY_DEVICE_ID, sealed))
        } catch (e: GeneralSecurityException) {
            // Kept for this run only, as said above.
        }
        return id
    }

    // Written at once rather than with apply(): these writes are rare, off the main thread, and a key lost to a
    // process death means pairing again.
    private fun commit(edit: SharedPreferences.Editor) {
        if (!edit.commit()) throw IOException("The pairing keys could not be saved")
    }

    companion object {
        private const val NAME = "link-keys"
        private const val KEY_PHONE_ID = "phoneId"
        private const val KEY_DEVICE_ID = "deviceId"

        // What the device secret is sealed under: no laptop id is these 9 bytes, so it opens under no other entry.
        private val DEVICE_SECRET_AAD = "device-id".toByteArray(Charsets.US_ASCII)
        private const val DEVICE_ID_BYTES = 16
        private val deviceIdShape = Regex("[0-9a-f]{32}")
        private val androidIdShape = Regex("[0-9a-f]{16,64}")

        // Some Android builds gave every app this same ANDROID_ID; two such phones would share a device id.
        private const val SHARED_ANDROID_ID = "9774d56d682e549c"

        /** The device secret: [androidId] when it is a real one (16 to 64 hex), else the saved random one. */
        internal fun deviceSecretOf(
            androidId: String?,
            stored: String?,
        ): String? {
            val real =
                androidId?.lowercase()?.takeIf {
                    androidIdShape.matches(it) && it != SHARED_ANDROID_ID && it.any { c -> c != '0' }
                }
            return real ?: deviceIdOf(stored)
        }

        /** A saved device id, or null when there is none or it is not 32 lowercase hex characters. */
        internal fun deviceIdOf(stored: String?): String? = stored?.takeIf { deviceIdShape.matches(it) }

        /** HMAC-SHA256([secret], [laptopId]) cut to 32 lowercase hex: what [laptopId] is told the device id is. */
        internal fun deviceIdFor(
            secret: String,
            laptopId: ByteArray,
        ): String = hex(LinkCrypto.hmac(secret.toByteArray(Charsets.US_ASCII), laptopId).copyOf(DEVICE_ID_BYTES))

        /** [bytes] as lowercase hex, two characters each. */
        internal fun hex(bytes: ByteArray): String =
            bytes.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

        // NOTE: HardwareIds flags ANDROID_ID as an ad identifier. Here it never leaves the phone: each laptop gets
        // only an HMAC of it keyed by its own id, so a reinstalled phone is known again and laptops cannot match it.

        /** The phone's store, its keys sealed by the Android Keystore. */
        @SuppressLint("HardwareIds")
        fun open(context: Context): LinkKeys =
            LinkKeys(
                context.getSharedPreferences(NAME, Context.MODE_PRIVATE),
                KeystoreWrapper(),
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID),
            )

        /** The preference that holds [laptopId]'s key. */
        internal fun entry(laptopId: ByteArray): String = "pk." + Base64.getUrlEncoder().encodeToString(laptopId)

        private fun relayEntry(laptopId: ByteArray): String = "relay." + Base64.getUrlEncoder().encodeToString(laptopId)

        // What the address is sealed under: it opens under no key's entry, and no other laptop's.
        private fun relayAad(laptopId: ByteArray): ByteArray = "relay".toByteArray(Charsets.US_ASCII) + laptopId

        private fun remoteEntry(laptopId: ByteArray): String =
            "remote." + Base64.getUrlEncoder().encodeToString(laptopId)

        private fun remoteAad(laptopId: ByteArray): ByteArray = "remote".toByteArray(Charsets.US_ASCII) + laptopId

        private fun remoteOf(text: String): RemoteAccount? {
            val ids = text.split('\n')
            if (ids.size != 3 || !ids.all(RemoteCrypto::isId)) return null
            return RemoteAccount(ids[0], ids[1], ids[2])
        }

        internal fun seal(
            wrapper: Wrapper,
            laptopId: ByteArray,
            pairingKey: ByteArray,
        ): String = encode(wrapper.wrap(pairingKey, laptopId))

        /**
         * The key in [stored], or null when there is none or it does not open. That fails closed: a key that
         * cannot be read makes the phone pair again, and is never guessed at.
         */
        internal fun unseal(
            wrapper: Wrapper,
            laptopId: ByteArray,
            stored: String?,
        ): ByteArray? {
            if (stored == null) return null
            return try {
                wrapper.unwrap(Base64.getDecoder().decode(stored), laptopId)
            } catch (e: GeneralSecurityException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
        }

        /** A saved phone id, or null when there is none or it is not 16 bytes of Base64. */
        internal fun idOf(stored: String?): ByteArray? {
            if (stored == null) return null
            return try {
                Base64.getDecoder().decode(stored).takeIf { it.size == LinkWire.ID_LENGTH }
            } catch (e: IllegalArgumentException) {
                null
            }
        }

        private fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    }
}
