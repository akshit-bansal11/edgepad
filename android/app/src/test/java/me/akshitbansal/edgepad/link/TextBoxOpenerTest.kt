package me.akshitbansal.edgepad.link

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextBoxOpenerTest {
    private val opener = TextBoxOpener()

    private fun yes(
        front: Boolean = true,
        unlocked: Boolean = true,
        on: Boolean = true,
    ) = opener.yes(front, unlocked, on)

    @Test
    fun `a yes with no click of this phone does nothing`() {
        assertFalse(yes())
    }

    @Test
    fun `it opens only over the surface, unlocked, with the setting on, once a click`() {
        val refused = listOf(Triple(false, true, true), Triple(true, false, true), Triple(true, true, false))
        for ((front, unlocked, on) in refused) {
            opener.clicked()
            assertFalse(yes(front, unlocked, on))
        }
        opener.clicked()
        assertTrue(yes())
        assertFalse(yes())
    }

    @Test
    fun `only a keyboard that opened by itself closes on a click outside a text box`() {
        opener.clicked()
        assertFalse(opener.silent())

        opener.opened = true
        opener.clicked()
        assertTrue(opener.silent())
        assertFalse(opener.opened)
    }

    @Test
    fun `once left, it stays closed until the next click`() {
        opener.opened = true
        opener.clicked()
        opener.left()
        assertFalse(yes())
        assertFalse(opener.silent())
        opener.clicked()
        assertTrue(yes())
    }
}
