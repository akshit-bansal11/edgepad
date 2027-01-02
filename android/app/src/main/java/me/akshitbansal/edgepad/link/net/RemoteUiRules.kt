package me.akshitbansal.edgepad.link.net

import me.akshitbansal.edgepad.link.LaptopLink
import java.io.IOException
import java.util.Base64

/** What the phone should do when a proved local network laptop sends TEXT 69 `REMOTE_JOIN`. */
internal enum class RemoteJoinAction {
    IGNORE,
    ANSWER_EXISTING,
    ASK,
}

/**
 * Pure rules for remote access UI and messages (`docs/PROTOCOL.md`, "Remote access (direct)"), kept free of Android
 * classes so JVM unit tests cover every decision.
 */
internal object RemoteUiRules {
    private const val PUBLIC_KEY_BYTES = 65
    private const val UNCOMPRESSED_PREFIX: Byte = 0x04

    /** TEXT 70 `REMOTE_JOINED` affirmative answer: `<accountId>\n<phoneDev>\n<b64url(pk)>`. */
    fun remoteJoinedText(
        accountId: String,
        phoneDev: String,
        publicKey: ByteArray,
    ): String {
        require(RemoteCrypto.isId(accountId) && RemoteCrypto.isId(phoneDev)) { "Invalid remote id" }
        require(publicKey.size == PUBLIC_KEY_BYTES && publicKey[0] == UNCOMPRESSED_PREFIX) {
            "Invalid remote public key"
        }
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(publicKey)
        return "$accountId\n$phoneDev\n$encoded"
    }

    /** TEXT 70 `REMOTE_JOINED` refusal answer: `no\n<accountId>`. */
    fun remoteJoinNoText(accountId: String): String {
        require(RemoteCrypto.isId(accountId)) { "Invalid remote id" }
        return "no\n$accountId"
    }

    /**
     * Decides how to handle a non-empty TEXT 69 `REMOTE_JOIN`: ignore when off or guest, reply silently when the
     * same account id is already stored, otherwise ask the owner once.
     */
    fun remoteJoinAction(
        enabled: Boolean,
        guest: Boolean,
        existing: RemoteAccount?,
        accountId: String,
    ): RemoteJoinAction =
        when {
            !enabled || guest -> RemoteJoinAction.IGNORE
            existing != null && existing.accountId == accountId -> RemoteJoinAction.ANSWER_EXISTING
            else -> RemoteJoinAction.ASK
        }

    /** Whether to show the remote header/notice indicator for the live link. */
    fun remoteHeaderLabel(
        enabled: Boolean,
        isRemote: Boolean,
    ): Boolean = enabled && isRemote

    /** Whether to warn about video data use before the first remote screen view on a metered network. */
    fun shouldAskMeteredRemote(
        enabled: Boolean,
        isRemote: Boolean,
        metered: Boolean,
        warned: Boolean,
    ): Boolean = enabled && isRemote && metered && !warned

    /** Maps direct remote dial failures to their user-facing link closure cause, or null for other errors. */
    fun remoteErrorCause(error: IOException): LaptopLink.Cause? =
        when (error) {
            is NoDirectPath -> LaptopLink.Cause.NO_DIRECT_PATH
            is LaptopOffline -> LaptopLink.Cause.LAPTOP_OFFLINE
            else -> null
        }
}
