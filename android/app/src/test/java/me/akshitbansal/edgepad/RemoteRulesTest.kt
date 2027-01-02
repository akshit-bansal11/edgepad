package me.akshitbansal.edgepad

import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.Frame
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the remote panel may send. */
class RemoteRulesTest {
    private val move = Frame.Move(1, 1)

    @Test
    fun anUnlockedPhoneNobodyControlsSends() {
        assertTrue(remoteAllows(move, locked = false, laptopTouching = false))
        assertTrue(remoteAllows(ActionId.PLAY_PAUSE.frame(), locked = false, laptopTouching = false))
    }

    @Test
    fun nothingGoesFromALockedPhoneOrUnderTheLaptopsPress() {
        for (frame in listOf(move, ActionId.PLAY_PAUSE.frame(), Frame.PointerButton(0, true))) {
            assertFalse(remoteAllows(frame, locked = true, laptopTouching = false))
            assertFalse(remoteAllows(frame, locked = false, laptopTouching = true))
        }
    }

    @Test
    fun whatIsHeldOnTheLaptopIsAlwaysLetGo() {
        for (frame in listOf(Frame.PointerButton(0, false), ActionId.APP_SWITCH_END.frame())) {
            assertTrue(remoteAllows(frame, locked = true, laptopTouching = true))
        }
    }
}
