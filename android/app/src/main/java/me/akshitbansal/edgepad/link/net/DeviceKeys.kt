package me.akshitbansal.edgepad.link.net

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec

/**
 * The keys this phone signs in to remote access with, one per laptop, so no two laptops can match the phone. The real
 * one is [KeystoreDeviceKeys]; tests use a fake, since the JVM they run on has no Android Keystore.
 */
interface DeviceKeys {
    /** The public half as 65 bytes, `04 || X || Y`; the key is made on first use. */
    fun publicKey(laptopId: ByteArray): ByteArray

    /**
     * The 64 byte IEEE P1363 signature of [data], hashed with SHA-256. Throws [GeneralSecurityException] when there
     * is no key: one is never made to sign with.
     */
    fun sign(
        laptopId: ByteArray,
        data: ByteArray,
    ): ByteArray

    fun delete(laptopId: ByteArray)
}

/**
 * ECDSA P-256 keys in the Android Keystore, `edgepad-remote-<laptop>`, which never leave it. Not testable on CI:
 * no Keystore there.
 */
class KeystoreDeviceKeys : DeviceKeys {
    override fun publicKey(laptopId: ByteArray): ByteArray {
        val alias = alias(laptopId)
        val public = store().getCertificate(alias)?.publicKey ?: generate(alias)
        val point = (public as ECPublicKey).w
        return byteArrayOf(0x04) + LinkCrypto.coordinate(point.affineX) + LinkCrypto.coordinate(point.affineY)
    }

    override fun sign(
        laptopId: ByteArray,
        data: ByteArray,
    ): ByteArray {
        val key =
            store().getKey(alias(laptopId), null) as? PrivateKey ?: throw GeneralSecurityException("No device key")
        val signature = Signature.getInstance("SHA256withECDSA")
        signature.initSign(key)
        signature.update(data)
        return RemoteCrypto.derToP1363(signature.sign())
    }

    override fun delete(laptopId: ByteArray) = store().deleteEntry(alias(laptopId))

    private fun generate(alias: String): PublicKey {
        val spec =
            KeyGenParameterSpec
                .Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE)
        generator.initialize(spec)
        return generator.generateKeyPair().public
    }

    private fun store(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun alias(laptopId: ByteArray): String = "edgepad-remote-" + LinkKeys.hex(laptopId)

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
    }
}
