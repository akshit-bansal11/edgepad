package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class ViewfinderTest {
    @Test
    fun squareIsCentredOnTheShorterSide() {
        val box = Viewfinder.box(1000, 1600)
        assertEquals(680, box.side)
        assertEquals(160, box.left)
        assertEquals(460, box.top)
    }

    @Test
    fun landscapeUsesTheHeight() {
        val box = Viewfinder.box(1600, 1000)
        assertEquals(680, box.side)
        assertEquals(460, box.left)
        assertEquals(160, box.top)
    }

    @Test
    fun armsAreAFixedShareOfTheSide() {
        assertEquals(100, Viewfinder.arm(625))
    }
}
