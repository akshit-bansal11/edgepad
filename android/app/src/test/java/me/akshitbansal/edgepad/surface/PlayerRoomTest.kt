package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerRoomTest {
    private fun room(centre: Float = 500f) = PlayerRoom(centre, 100f, 200f, half = 150f, width = 1000f, margin = 10f)

    @Test
    fun shortTextLeavesTheCardAsDesigned() {
        assertEquals(150f, room().half(120f), 0f)
    }

    @Test
    fun longTextGrowsTheCardUpToTheEdges() {
        assertEquals(300f, room().half(300f), 0f)
        assertEquals(490f, room().half(900f), 0f)
    }

    @Test
    fun whatStandsBesideItLimitsBothSides() {
        val room = room()
        room.block(760f, 150f, 900f, 300f)
        assertEquals(250f, room.half(900f), 0f)
    }

    @Test
    fun whatStandsAboveOrBelowItDoesNot() {
        val room = room()
        room.block(0f, 0f, 1000f, 100f)
        room.block(0f, 200f, 1000f, 300f)
        assertEquals(490f, room.half(900f), 0f)
    }

    @Test
    fun aCardPlacedByAnEdgeKeepsItsSize() {
        assertEquals(150f, room(centre = 160f).half(900f), 0f)
    }
}
