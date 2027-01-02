package me.akshitbansal.edgepad.link.net

import java.security.GeneralSecurityException
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Which way a sealed signalling message goes; each way has its own key. */
internal enum class SignalDirection(
    val label: String,
) {
    PHONE_TO_LAPTOP("p2l"),
    LAPTOP_TO_PHONE("l2p"),
}

/** Who a sealed message is between, each an id of 32 hex characters; all of it is bound into the message. */
internal data class SignalRoute(
    val accountId: String,
    val from: String,
    val to: String,
    val sid: String,
)

/**
 * The texts a device signs to the signalling server and the sealing of what the two devices say through it
 * (PROTOCOL.md, "Remote access (direct)"). Checked against protocol/remote-vectors.txt here and on the laptop.
 * Nothing here logs, and no exception carries a value.
 */
internal object RemoteCrypto {
    /** The longest `body` the server passes on, in characters. */
    const val MAX_BODY_LENGTH = 8192

    private const val NONCE_LENGTH = 12
    private const val TAG_BYTES = 16
    private const val TAG_BITS = 128
    private const val ID_BYTES = 16

    /** The longest text [seal] takes: what still fits in [MAX_BODY_LENGTH]. */
    const val MAX_JSON_LENGTH = MAX_BODY_LENGTH * 3 / 4 - NONCE_LENGTH - TAG_BYTES

    // A nonce, a tag and at least one byte of text.
    private const val MIN_BODY_LENGTH = 39

    private const val COORDINATE_LENGTH = 32
    private const val DER_SEQUENCE: Byte = 0x30
    private const val DER_INTEGER: Byte = 0x02
    private const val DER_ZERO: Byte = 0x00

    private val idShape = Regex("[0-9a-f]{32}")
    private val base64UrlShape = Regex("[A-Za-z0-9_-]*")

    // base64url of 65 and of 32 bytes.
    private val publicKeyShape = Regex("[A-Za-z0-9_-]{87}")
    private val serverNonceShape = Regex("[A-Za-z0-9_-]{43}")

    /** 16 random bytes as 32 lowercase hex digits: an account, device or session id. */
    fun newId(): String = LinkKeys.hex(LinkCrypto.randomBytes(ID_BYTES))

    fun isId(text: String): Boolean = idShape.matches(text)

    /** What a listed device signs to sign in. */
    fun authText(
        host: String,
        accountId: String,
        dev: String,
        nonce: String,
    ): ByteArray {
        require(isHost(host) && isId(accountId) && isId(dev) && serverNonceShape.matches(nonce)) { BAD_VALUE }
        return lines("edgepad-auth-v1", host, accountId, dev, nonce)
    }

    /** What a laptop signs to create its account. */
    fun createText(
        host: String,
        accountId: String,
        dev: String,
        nonce: String,
        pk: String,
    ): ByteArray {
        require(isHost(host) && isId(accountId) && isId(dev)) { BAD_VALUE }
        require(serverNonceShape.matches(nonce) && publicKeyShape.matches(pk)) { BAD_VALUE }
        return lines("edgepad-create-v1", host, accountId, dev, nonce, pk)
    }

    /**
     * The `body` of one message: a nonce, then [json] under AES-256-GCM. [nonce] is random for every message; only
     * the vectors pass their own, since a nonce used twice under one key gives the key's secrets away.
     */
    fun seal(
        pairingKey: ByteArray,
        direction: SignalDirection,
        route: SignalRoute,
        json: ByteArray,
        nonce: ByteArray = LinkCrypto.randomBytes(NONCE_LENGTH),
    ): String {
        require(pairingKey.size == LinkCrypto.KEY_LENGTH && nonce.size == NONCE_LENGTH && isRoute(route)) { BAD_VALUE }
        require(json.size in 1..MAX_JSON_LENGTH) { BAD_VALUE }
        val cipher = cipher(Cipher.ENCRYPT_MODE, pairingKey, direction, route, nonce)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(nonce + cipher.doFinal(json))
    }

    /**
     * Null, with nothing to tell apart why, for a body that is too long or short, not base64url, changed, sealed the
     * other way or for another route: the caller drops it silently.
     */
    fun open(
        pairingKey: ByteArray,
        direction: SignalDirection,
        route: SignalRoute,
        body: String,
    ): ByteArray? {
        if (pairingKey.size != LinkCrypto.KEY_LENGTH || !isRoute(route)) return null
        if (body.length !in MIN_BODY_LENGTH..MAX_BODY_LENGTH || !base64UrlShape.matches(body)) return null
        return try {
            val sealed = Base64.getUrlDecoder().decode(body)
            val nonce = sealed.copyOf(NONCE_LENGTH)
            val cipher = cipher(Cipher.DECRYPT_MODE, pairingKey, direction, route, nonce)
            cipher.doFinal(sealed, NONCE_LENGTH, sealed.size - NONCE_LENGTH)
        } catch (e: GeneralSecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    fun key(
        pairingKey: ByteArray,
        direction: SignalDirection,
    ): ByteArray {
        val prk = LinkCrypto.extract(ByteArray(0), pairingKey)
        val info = "edgepad remote signal v1 ${direction.label}".toByteArray(Charsets.US_ASCII)
        return LinkCrypto.expand(prk, info, LinkCrypto.KEY_LENGTH)
    }

    /**
     * The Keystore's DER signature, `SEQUENCE { INTEGER r, INTEGER s }`, as the 64 bytes `r || s` the server takes.
     * Anything else is a [GeneralSecurityException].
     */
    fun derToP1363(der: ByteArray): ByteArray {
        // A P-256 signature is under 128 bytes, so its length is one byte.
        if (der.size < 2 || der[0] != DER_SEQUENCE || der[1].toInt() != der.size - 2) throw badSignature()
        val out = ByteArray(2 * COORDINATE_LENGTH)
        var at = 2
        for (half in 0..1) {
            if (at + 2 > der.size || der[at] != DER_INTEGER) throw badSignature()
            val length = der[at + 1].toInt()
            var from = at + 2
            if (length !in 1..COORDINATE_LENGTH + 1 || from + length > der.size) throw badSignature()
            at = from + length
            // Negative is no part of a signature; 33 bytes only for the zero that keeps a 32 byte number positive.
            if (der[from] < 0 || (length > COORDINATE_LENGTH && der[from] != DER_ZERO)) throw badSignature()
            if (length > COORDINATE_LENGTH) from++
            der.copyInto(out, (half + 1) * COORDINATE_LENGTH - (at - from), from, at)
        }
        if (at != der.size) throw badSignature()
        return out
    }

    private fun badSignature() = GeneralSecurityException("Not a DER P-256 signature")

    private fun cipher(
        mode: Int,
        pairingKey: ByteArray,
        direction: SignalDirection,
        route: SignalRoute,
        nonce: ByteArray,
    ): Cipher {
        val key = key(pairingKey, direction)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(lines("edgepad-signal-v1", route.accountId, route.from, route.to, route.sid))
            return cipher
        } finally {
            key.fill(0)
        }
    }

    // Ids only, so no part can hold the line feed that separates them.
    private fun isRoute(route: SignalRoute): Boolean =
        isId(route.accountId) && isId(route.from) && isId(route.to) && isId(route.sid)

    private fun isHost(host: String): Boolean = host.length in 1..255 && '\n' !in host

    private fun lines(vararg parts: String): ByteArray = parts.joinToString("\n").toByteArray(Charsets.UTF_8)

    private const val BAD_VALUE = "A remote access value has the wrong shape or size"
}
