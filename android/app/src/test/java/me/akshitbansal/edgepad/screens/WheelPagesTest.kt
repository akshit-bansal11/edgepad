package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class WheelPagesTest {
    private var time = 0L
    private val wheel = WheelPages { time }

    @Test
    fun aNotchTurnsOnePageAndSmallStepsAddUp() {
        assertEquals(1, wheel.add(1f))
        time = 400
        assertEquals(0, wheel.add(-0.4f))
        assertEquals(0, wheel.add(-0.4f))
        assertEquals(-1, wheel.add(-0.4f))
    }

    @Test
    fun aFastWheelTurnsOnePageInAWhile() {
        assertEquals(1, wheel.add(3f))
        time = 299
        assertEquals(0, wheel.add(3f))
        time = 300
        assertEquals(1, wheel.add(1f))
    }
}
