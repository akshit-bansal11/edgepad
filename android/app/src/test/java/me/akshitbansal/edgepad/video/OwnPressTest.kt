package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnPressTest {
    private val sent = mutableListOf<Press>()
    private var dial = true
    private var reaches = true
    private var there = true
    private var open = true
    private val press =
        OwnPress {
            if (!dial) {
                null
            } else {
                object : OwnTarget {
                    override fun there() = this@OwnPressTest.there

                    override fun send(
                        press: Press,
                        at: Dot,
                    ): Boolean {
                        sent.add(press)
                        return reaches
                    }
                }
            }
        }
    private val a = Dot(1f, 1f)

    private fun take(what: Press) = press.take(what, a) { open }

    @Test
    fun aPressOnADialIsTakenFromDownToUp() {
        assertTrue(take(Press.DOWN))
        assertTrue(take(Press.MOVE))
        assertTrue(press.down)
        assertTrue(take(Press.UP))
        assertFalse(press.down)
        assertEquals(listOf(Press.DOWN, Press.MOVE, Press.UP), sent)
    }

    @Test
    fun anyOtherPressIsLeftAlone() {
        dial = false
        assertFalse(take(Press.DOWN))
        assertFalse(take(Press.MOVE))
        assertFalse(take(Press.UP))
        dial = true
        open = false
        assertFalse(take(Press.DOWN))
        assertTrue(sent.isEmpty())
    }

    @Test
    fun itAlwaysEndsInACancelWhenNotLifted() {
        val ways =
            listOf<() -> Unit>(
                { take(Press.CANCEL) },
                { press.end() },
                {
                    open = false
                    take(Press.UP)
                },
                {
                    there = false
                    take(Press.MOVE)
                },
                { take(Press.DOWN) },
            )
        for (way in ways) {
            open = true
            there = true
            press.end()
            sent.clear()
            take(Press.DOWN)
            way()
            assertEquals(Press.CANCEL, sent[1])
            assertFalse(Press.UP in sent)
        }
    }

    @Test
    fun aDownThatDoesNotReachItIsCancelledAndLeft() {
        reaches = false
        assertFalse(take(Press.DOWN))
        assertFalse(press.down)
        assertEquals(listOf(Press.DOWN, Press.CANCEL), sent)
    }
}
