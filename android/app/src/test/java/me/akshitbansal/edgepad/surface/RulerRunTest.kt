package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Test

class RulerRunTest {
    private val notch = Dial.NOTCH_DP
    private val length = 10 * notch

    @Test
    fun atLevelZeroTheNotchesRunOnlyOneWay() {
        assertEquals(0f, RulerGeometry.runAfter(0f, length, mirror = false), 0f)
        assertEquals(length, RulerGeometry.runBefore(0f, length, mirror = false), 0.001f)
    }

    @Test
    fun atMaximumTheNotchesRunOnlyTheOtherWay() {
        assertEquals(length, RulerGeometry.runAfter(length, length, mirror = false), 0.001f)
        assertEquals(0f, RulerGeometry.runBefore(length, length, mirror = false), 0f)
    }

    @Test
    fun midwayTheRunSplitsAroundTheIndicator() {
        val mid = 4 * notch
        assertEquals(mid, RulerGeometry.runAfter(mid, length, mirror = false), 0.001f)
        assertEquals(length - mid, RulerGeometry.runBefore(mid, length, mirror = false), 0.001f)
    }

    @Test
    fun aMirroredDialSwapsTheSides() {
        val mid = 4 * notch
        val after = RulerGeometry.runAfter(mid, length, mirror = false)
        val before = RulerGeometry.runBefore(mid, length, mirror = false)
        assertEquals(before, RulerGeometry.runAfter(mid, length, mirror = true), 0.001f)
        assertEquals(after, RulerGeometry.runBefore(mid, length, mirror = true), 0.001f)
    }

    @Test
    fun aRunShorterThanBothSidesIsWhatTheTouchGetsWhenRoomIsLarger() {
        val room = 500f
        val run = RulerGeometry.runAfter(2 * notch, length, mirror = false)
        assertEquals(run, minOf(room, run), 0f)
    }

    @Test
    fun thePainterAndTheTouchAgreeOnTheLowestNotch() {
        assertEquals(-10, RulerGeometry.lowestNotch(length))
        assertEquals(length, -RulerGeometry.lowestNotch(length) * notch, 0.001f)
    }
}
