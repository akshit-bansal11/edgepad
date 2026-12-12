package me.akshitbansal.edgepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {
    @Test
    fun keepsHeadAndTrace() {
        val text = crashReport("Edgepad 9.9.9\n\n", IllegalStateException("child already has a parent"))
        assertTrue(text.startsWith("Edgepad 9.9.9\n\n"))
        assertTrue(text.contains("java.lang.IllegalStateException: child already has a parent"))
        assertTrue(text.contains("at me.akshitbansal.edgepad.CrashLogTest"))
    }

    @Test
    fun keepsTheCause() {
        val text = crashReport("", RuntimeException("outer", ArithmeticException("inner")))
        assertTrue(text.contains("Caused by: java.lang.ArithmeticException: inner"))
    }

    @Test
    fun capsADeepTrace() {
        fun dive(depth: Int): Nothing = if (depth == 0) error("bottom") else dive(depth - 1)
        val deep = checkNotNull(runCatching { dive(3_000) }.exceptionOrNull())
        assertEquals(CRASH_MAX_CHARS, crashReport("", deep).length)
    }
}
