package me.akshitbansal.edgepad.link.net

import me.akshitbansal.edgepad.link.LaptopLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.Base64

/** Pure JVM tests for [RemoteUiRules]: TEXT 70 answers, join decisions, indicators, metered prompt, error causes. */
class RemoteUiRulesTest {
    private val accountId = "000102030405060708090a0b0c0d0e0f"
    private val otherAccountId = "0f0e0d0c0b0a09080706050403020100"
    private val laptopDev = "101112131415161718191a1b1c1d1e1f"
    private val phoneDev = "202122232425262728292a2b2c2d2e2f"
    private val publicKey = ByteArray(65) { i -> if (i == 0) 0x04 else i.toByte() }
    private val existing = RemoteAccount(accountId, laptopDev, phoneDev)

    @Test
    fun remoteJoinedTextEncodesIdsAndUnpaddedBase64UrlKeyWithinTextLimit() {
        val encodedKey = Base64.getUrlEncoder().withoutPadding().encodeToString(publicKey)
        val text = RemoteUiRules.remoteJoinedText(accountId, phoneDev, publicKey)
        assertEquals("$accountId\n$phoneDev\n$encodedKey", text)
        assertTrue(text.toByteArray(Charsets.UTF_8).size <= 255)
    }

    @Test
    fun remoteJoinedTextRejectsBadIdsOrPublicKey() {
        assertThrows(IllegalArgumentException::class.java) {
            RemoteUiRules.remoteJoinedText("bad", phoneDev, publicKey)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteUiRules.remoteJoinedText(accountId, "BAD", publicKey)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteUiRules.remoteJoinedText(accountId, phoneDev, ByteArray(64) { 0x04 })
        }
        val compressed = publicKey.copyOf().also { it[0] = 0x02 }
        assertThrows(IllegalArgumentException::class.java) {
            RemoteUiRules.remoteJoinedText(accountId, phoneDev, compressed)
        }
    }

    @Test
    fun remoteJoinNoTextEncodesRefusalAndValidatesAccountId() {
        assertEquals("no\n$accountId", RemoteUiRules.remoteJoinNoText(accountId))
        assertThrows(IllegalArgumentException::class.java) { RemoteUiRules.remoteJoinNoText("bad") }
    }

    @Test
    fun remoteJoinActionIgnoresWhenOffOrGuestAnswersExistingAndAsksOtherwise() {
        assertEquals(
            RemoteJoinAction.IGNORE,
            RemoteUiRules.remoteJoinAction(enabled = false, guest = false, existing = null, accountId = accountId),
        )
        assertEquals(
            RemoteJoinAction.IGNORE,
            RemoteUiRules.remoteJoinAction(enabled = true, guest = true, existing = null, accountId = accountId),
        )
        assertEquals(
            RemoteJoinAction.ANSWER_EXISTING,
            RemoteUiRules.remoteJoinAction(enabled = true, guest = false, existing = existing, accountId = accountId),
        )
        assertEquals(
            RemoteJoinAction.ASK,
            RemoteUiRules.remoteJoinAction(enabled = true, guest = false, existing = null, accountId = accountId),
        )
        assertEquals(
            RemoteJoinAction.ASK,
            RemoteUiRules.remoteJoinAction(
                enabled = true,
                guest = false,
                existing = existing,
                accountId = otherAccountId,
            ),
        )
    }

    @Test
    fun remoteHeaderLabelOnlyShowsWhenEnabledAndRemote() {
        assertTrue(RemoteUiRules.remoteHeaderLabel(enabled = true, isRemote = true))
        assertFalse(RemoteUiRules.remoteHeaderLabel(enabled = false, isRemote = true))
        assertFalse(RemoteUiRules.remoteHeaderLabel(enabled = true, isRemote = false))
        assertFalse(RemoteUiRules.remoteHeaderLabel(enabled = false, isRemote = false))
    }

    @Test
    fun meteredWarningOnlyAsksOnceBeforeFirstRemoteScreenViewOnMeteredNetwork() {
        assertTrue(
            RemoteUiRules.shouldAskMeteredRemote(enabled = true, isRemote = true, metered = true, warned = false),
        )
        assertFalse(
            RemoteUiRules.shouldAskMeteredRemote(enabled = false, isRemote = true, metered = true, warned = false),
        )
        assertFalse(
            RemoteUiRules.shouldAskMeteredRemote(enabled = true, isRemote = false, metered = true, warned = false),
        )
        assertFalse(
            RemoteUiRules.shouldAskMeteredRemote(enabled = true, isRemote = true, metered = false, warned = false),
        )
        assertFalse(
            RemoteUiRules.shouldAskMeteredRemote(enabled = true, isRemote = true, metered = true, warned = true),
        )
    }

    @Test
    fun remoteErrorCauseMapsOnlyTheTwoUserFacingErrors() {
        assertEquals(LaptopLink.Cause.NO_DIRECT_PATH, RemoteUiRules.remoteErrorCause(NoDirectPath()))
        assertEquals(LaptopLink.Cause.LAPTOP_OFFLINE, RemoteUiRules.remoteErrorCause(LaptopOffline()))
        assertNull(RemoteUiRules.remoteErrorCause(RemoteRemoved()))
        assertNull(RemoteUiRules.remoteErrorCause(IOException("other")))
    }
}
