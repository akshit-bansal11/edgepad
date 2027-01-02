package me.akshitbansal.edgepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogoMotionTest {
    @Test
    fun everyLineEndsWithItsOutlineClosed() {
        repeat(LogoMotion.LINES) { line ->
            val progress = LogoMotion.line(line, LogoMotion.FILL_AT_MS)
            assertEquals(100f, LogoMotion.tail(progress, 100f), 0.001f)
            assertEquals(400f, LogoMotion.head(progress, 100f, 300f), 0.001f)
        }
    }

    @Test
    fun linesThenFillThenDial() {
        assertTrue(LogoMotion.FILL_AT_MS <= 1200f)
        assertTrue(LogoMotion.FILL_MS <= 300f)
        assertEquals(0f, LogoMotion.tileFill(LogoMotion.FILL_AT_MS), 0f)
        assertEquals(1f, LogoMotion.tileFill(LogoMotion.DIAL_AT_MS), 0f)
        assertEquals(1f, LogoMotion.markFill(LogoMotion.DIAL_AT_MS), 0f)
        assertEquals(false, LogoMotion.scrolling(LogoMotion.DIAL_AT_MS))
    }

    @Test
    fun theLastFrameIsTheLogo() {
        val end = LogoMotion.TOTAL_MS
        assertEquals(LogoMotion.STROKE, LogoMotion.width(end), 0f)
        val shown =
            (LogoMotion.RULER_FROM..LogoMotion.RULER_TO).filter {
                LogoMotion.rulerOpacity(LogoMotion.rulerAngle(it, end)) > 0f
            }
        assertEquals(LogoMotion.marks, shown.map { LogoMotion.rulerAngle(it, end) })
        assertEquals(
            listOf(false, false, true, false, false),
            shown.map { LogoMotion.rulerAccent(it) },
        )
        shown.forEach { assertEquals(1f, LogoMotion.rulerOpacity(LogoMotion.rulerAngle(it, end)), 0f) }
    }
}
