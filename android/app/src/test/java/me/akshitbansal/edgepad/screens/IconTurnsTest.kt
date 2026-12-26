package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class IconTurnsTest {
    @Test
    fun theBellAndTheLidEndWhereTheyBegan() {
        for (at in listOf(0f, 1f)) {
            assertEquals(0f, IconTurns.bell(at), 0f)
            assertEquals(0f, IconTurns.lid(at), 0f)
        }
    }

    @Test
    fun theLidStaysOpenInTheMiddle() {
        assertEquals(-24f, IconTurns.lid(0.5f), 0f)
    }
}
