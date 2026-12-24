package me.akshitbansal.edgepad.link.notify

import android.app.Notification
import me.akshitbansal.edgepad.link.PhoneFeatures
import me.akshitbansal.edgepad.link.notify.PhoneNotificationRelay.Wire
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** BLOB 9 out and TEXT 52 back, with fake laptops: the same cases as the laptop's PhoneNotificationTests. */
class PhoneNotificationRelayTest {
    private class Sent(
        val label: String,
        val data: ByteArray,
    )

    private val sent = ArrayList<Sent>()
    private var connected = true

    private fun relay(): PhoneNotificationRelay {
        val relay = PhoneNotificationRelay({ it() }, NotifyLimiter { 0L })
        val laptop = PhoneNotificationRelay.Target({ connected }) { label, data -> sent.add(Sent(label, data)) }
        relay.targets = listOf(laptop)
        return relay
    }

    @After
    fun featuresOff() {
        PhoneFeatures.phoneNotify = false
    }

    @Test
    fun whatTheLaptopDecodesIsSentWithTheReplyFlag() {
        val relay = relay()
        relay.posted("k", "Chat", "Asha", "See you at 6") {}
        relay.posted("j", "Mail", "Bill", "Due") {}
        relay.posted("i", "Clock", "Alarm", "7:00", null)

        assertArrayEquals("Chat\nAsha\nSee you at 6".toByteArray(), sent[0].data)
        assertTrue(sent[0].label.endsWith("/r"))
        assertTrue(sent[2].label.endsWith("/"))
        val ids = sent.map { it.label.substringBefore('/') }
        assertEquals("every id differs", ids.size, ids.toSet().size)
        assertTrue(ids.all { Regex("[A-Za-z0-9_-]{1,32}").matches(it) })
    }

    @Test
    fun theSwitchOffOrNoLaptopSendsNothing() {
        val relay = relay()
        relay.targets = emptyList()

        relay.posted("k", "Chat", "Asha", "Hi") {}

        assertFalse(relay.active)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun phonenotifyIsNamedOnlyWithTheSwitchAndInForceOnlyWhenTheLaptopNamesItToo() {
        assertEquals(
            Frame.Text(TextKind.PHONE_FEATURES.id, "bigfiles/macrolist/folders/autolock/wake/xferstop"),
            PhoneFeatures.frame(),
        )
        assertFalse(PhoneFeatures.on(Feature.PHONE_NOTIFY, setOf(Feature.PHONE_NOTIFY)))

        PhoneFeatures.phoneNotify = true

        val named = "bigfiles/macrolist/folders/autolock/wake/xferstop/phonenotify"
        assertEquals(Frame.Text(TextKind.PHONE_FEATURES.id, named), PhoneFeatures.frame())
        assertTrue(PhoneFeatures.on(Feature.PHONE_NOTIFY, setOf(Feature.PHONE_NOTIFY)))
        assertFalse("a laptop that does not advertise gets nothing", PhoneFeatures.on(Feature.PHONE_NOTIFY, emptySet()))
    }

    @Test
    fun aReplyAnswersItsIdOnceWithTheCutText() {
        val relay = relay()
        val answers = ArrayList<String>()
        relay.posted("k", "Chat", "Asha", "Hi") { answers.add(it) }
        val id = sent.single().label.substringBefore('/')

        relay.reply("$id\tok\tsee\nyou")
        relay.reply("$id\tagain")

        assertEquals(listOf("ok see you"), answers)
    }

    @Test
    fun aReplyIsCutToTheBodyCap() {
        val relay = relay()
        val answers = ArrayList<String>()
        relay.posted("k", "Chat", "Asha", "Hi") { answers.add(it) }
        val id = sent.single().label.substringBefore('/')

        relay.reply("$id\t" + "x".repeat(300))

        assertEquals("x".repeat(Wire.MAX_BODY), answers.single())
    }

    @Test
    fun aReplyWithAnUnknownOrMissingIdIsDropped() {
        val relay = relay()
        val answers = ArrayList<String>()
        relay.posted("k", "Chat", "Asha", "Hi") { answers.add(it) }

        relay.reply("zz\thello")
        relay.reply("\thello")
        relay.reply("no tab")

        assertTrue(answers.isEmpty())
    }

    @Test
    fun aRemovedNotificationCannotBeAnswered() {
        val relay = relay()
        val answers = ArrayList<String>()
        relay.posted("k", "Chat", "Asha", "Hi") { answers.add(it) }
        val id = sent.single().label.substringBefore('/')

        relay.removed("k")
        relay.reply("$id\thello")

        assertTrue(answers.isEmpty())
    }

    @Test
    fun aDisconnectClearsTheReplies() {
        val relay = relay()
        val answers = ArrayList<String>()
        relay.posted("k", "Chat", "Asha", "Hi") { answers.add(it) }
        val id = sent.single().label.substringBefore('/')

        relay.targets = emptyList()
        relay.reply("$id\thello")

        assertTrue(answers.isEmpty())
    }

    @Test
    fun aLostLinkSendsNothingAndClearsTheReplies() {
        val relay = relay()
        val answers = ArrayList<String>()
        relay.posted("k", "Chat", "Asha", "Hi") { answers.add(it) }
        val id = sent.single().label.substringBefore('/')
        connected = false

        relay.posted("j", "Mail", "Bill", "Due") {}
        relay.reply("$id\thello")

        assertEquals(1, sent.size)
        assertTrue(answers.isEmpty())
    }

    @Test
    fun theRateLimitHolds() {
        val relay = relay()

        repeat(NotifyLimiter.PER_MINUTE + 5) { relay.posted("k$it", "App", "Title $it", "Body", null) }

        assertEquals(NotifyLimiter.PER_MINUTE, sent.size)
    }

    @Test
    fun theRepliesHoldTwentyAndDropTheOldest() {
        val replies = PendingReplies()
        val answered = ArrayList<Int>()
        for (i in 0..PendingReplies.CAPACITY) replies.put("$i", "key$i") { answered.add(i) }

        assertEquals(PendingReplies.CAPACITY, replies.size)
        assertNull(replies.take("0"))
        replies.take("1")?.invoke("x")
        replies.take("${PendingReplies.CAPACITY}")?.invoke("x")
        assertEquals(listOf(1, PendingReplies.CAPACITY), answered)
    }

    @Test
    fun aNotificationPostedAgainKeepsOnlyItsNewestReply() {
        val replies = PendingReplies()
        replies.put("1", "k") {}
        replies.put("2", "k") {}

        assertEquals(1, replies.size)
        assertNull(replies.take("1"))
    }

    @Test
    fun ongoingSummariesOwnAndSecretAreNotSent() {
        val shown = Notification.VISIBILITY_PUBLIC
        assertTrue(PhoneNotificationRelay.relayable(ongoing = false, own = false, flags = 0, visibility = shown))
        assertFalse(PhoneNotificationRelay.relayable(ongoing = true, own = false, flags = 0, visibility = shown))
        assertFalse(PhoneNotificationRelay.relayable(ongoing = false, own = true, flags = 0, visibility = shown))
        val summary = Notification.FLAG_GROUP_SUMMARY
        assertFalse(PhoneNotificationRelay.relayable(ongoing = false, own = false, flags = summary, visibility = 0))
        val local = Notification.FLAG_LOCAL_ONLY
        assertFalse(PhoneNotificationRelay.relayable(ongoing = false, own = false, flags = local, visibility = shown))
        val secret = Notification.VISIBILITY_SECRET
        assertFalse(PhoneNotificationRelay.relayable(ongoing = false, own = false, flags = 0, visibility = secret))
    }

    @Test
    fun fieldsOverTheirCapsAreCut() {
        val data = Wire.encode("a".repeat(50), "t".repeat(70), "b".repeat(250))!!

        val expected = "a".repeat(Wire.MAX_APP) + "\n" + "t".repeat(Wire.MAX_TITLE) + "\n" + "b".repeat(Wire.MAX_BODY)
        assertEquals(expected, data.toString(Charsets.UTF_8))
    }

    @Test
    fun controlCharactersAndLineFeedsBecomeSpaces() {
        val data = Wire.encode("A\u0007pp", "T\u001Bitle", "line one\nline\rtwo\u0000")!!

        assertEquals("A pp\nT itle\nline one line two ", data.toString(Charsets.UTF_8))
    }

    @Test
    fun nothingToShowIsNotSent() {
        assertNull(Wire.encode("App", " ", "\u0001"))
    }

    @Test
    fun theWholeStaysUnderTheByteCap() {
        val wide = "\uD83D\uDE00"
        val data = Wire.encode(wide.repeat(40), wide.repeat(60), wide.repeat(200))!!

        assertTrue(data.size < Wire.MAX_BYTES)
        assertEquals(2, data.count { it == '\n'.code.toByte() })
    }

    @Test
    fun theLabelCarriesTheReplyFlag() {
        assertEquals("a7/r", Wire.label("a7", true))
        assertEquals("12/", Wire.label("12", false))
    }
}
