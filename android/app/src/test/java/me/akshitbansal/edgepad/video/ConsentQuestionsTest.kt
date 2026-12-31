package me.akshitbansal.edgepad.video

import me.akshitbansal.edgepad.link.SaveQuestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ConsentQuestionsTest {
    private var blocked = false
    private var shown = 0
    private var noticed = 0
    private val save =
        SaveQuestion(
            post = { it() },
            blocked = { blocked || Consents.showing() },
            show = { shown++ },
            notice = { noticed++ },
        )

    @Before
    fun reset() = Consents.reset()

    @Test
    fun answeringOneOfTwoQuestionsLeavesTheOtherInEitherOrder() {
        for ((first, second) in listOf("one" to "two", "two" to "one")) {
            Consents.systemAsked("one")
            Consents.systemAsked("two")
            Consents.systemAnswered(first)
            assertTrue(Consents.showing())
            // An answer that comes twice ends nothing more.
            Consents.systemAnswered(first)
            assertTrue(Consents.showing())
            Consents.systemAnswered(second)
            assertFalse(Consents.showing())
        }
    }

    @Test
    fun aRefusedStorageQuestionEndsAlone() {
        Consents.systemAsked("other")
        save.ask(tapped = true)
        save.opened()
        save.opened()
        save.ended(false)
        assertTrue(Consents.showing())
        Consents.systemAnswered("other")
        assertFalse(Consents.showing())
        // A file does not ask again after a no; a tap does.
        save.ask(tapped = false)
        assertEquals(1, shown)
        assertNull(save.pending())
        save.ask(tapped = true)
        assertEquals(2, shown)
    }

    @Test
    fun anActivityGoneWithoutAnAnswerLeavesNoGuardAndNoWaiter() {
        save.ask(tapped = false)
        save.opened()
        val waiting = save.pending()
        assertNotNull(waiting)
        save.ended(null)
        assertFalse(Consents.showing())
        assertEquals(0L, waiting?.count)
        // Not a refusal: the next file asks.
        save.ask(tapped = false)
        assertEquals(2, shown)
    }

    @Test
    fun aFileDuringAnotherQuestionGetsANoticeAndNoQuestion() {
        Consents.systemAsked("other")
        save.ask(tapped = false)
        assertEquals(0, shown)
        assertEquals(1, noticed)
        assertNull(save.pending())
        Consents.systemAnswered("other")
        blocked = true
        save.ask(tapped = false)
        assertEquals(0, shown)
        assertEquals(2, noticed)
        blocked = false
        save.ask(tapped = false)
        assertEquals(1, shown)
    }
}
