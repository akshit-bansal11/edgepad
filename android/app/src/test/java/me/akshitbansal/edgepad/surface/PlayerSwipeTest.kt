package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerSwipeTest {
    private val threshold = 48f

    @Test
    fun aSlideLeftPastTheThresholdIsTheNextPlayer() {
        assertEquals(NEXT_PLAYER, playerSwipe(-60f, 5f, threshold))
    }

    @Test
    fun aSlideRightPastTheThresholdIsThePreviousPlayer() {
        assertEquals(PREVIOUS_PLAYER, playerSwipe(60f, -5f, threshold))
    }

    @Test
    fun aTapOrAShortSlideIsNothing() {
        assertNull(playerSwipe(0f, 0f, threshold))
        assertNull(playerSwipe(47f, 0f, threshold))
    }

    @Test
    fun aMostlyVerticalMoveIsNothing() {
        assertNull(playerSwipe(60f, 80f, threshold))
        assertNull(playerSwipe(-60f, -60f, threshold))
    }

    @Test
    fun theFramesAreThePlusAndMinusTheLaptopReads() {
        assertEquals("+", NEXT_PLAYER)
        assertEquals("-", PREVIOUS_PLAYER)
    }
}
