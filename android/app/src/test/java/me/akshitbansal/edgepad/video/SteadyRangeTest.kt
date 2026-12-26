package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SteadyRangeTest {
    @Test
    fun aFixedThirtyIsTaken() {
        assertEquals(30 to 30, steadyRange(listOf(15 to 30, 30 to 30, 60 to 60)))
    }

    @Test
    fun withoutOneTheHighestFloorIsTaken() {
        assertEquals(15 to 30, steadyRange(listOf(7 to 30, 15 to 30)))
    }

    @Test
    fun oldPhonesSayItInThousandsAndAreAnsweredInKind() {
        assertEquals(30000 to 30000, steadyRange(listOf(15000 to 30000, 30000 to 30000)))
    }

    @Test
    fun nothingAtThirtyLeavesTheDefault() {
        assertNull(steadyRange(listOf(15 to 24)))
        assertNull(steadyRange(emptyList()))
    }
}
