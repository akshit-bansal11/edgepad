package me.akshitbansal.edgepad.protocol

import org.junit.Assert.assertFalse
import org.junit.Test

/** Frames are logged on a codec error, and typed text must never reach logcat that way. */
class FrameLoggingTest {
    @Test
    fun aTextFramePrintsItsLengthNeverItsCharacters() {
        val printed = Frame.Text(TextKind.TYPE.id, "hunter2-secret").toString()
        assertFalse(printed.contains("hunter2"))
        assertFalse(printed.contains("secret"))
    }

    @Test
    fun aKeyFramePrintsNoKeyCode() {
        val printed = Frame.Key(0x41, true).toString()
        assertFalse(printed.contains("65"))
        assertFalse(printed.contains("41"))
    }
}
