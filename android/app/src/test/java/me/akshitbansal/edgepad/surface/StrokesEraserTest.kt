package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokesEraserTest {
    private fun Strokes.drag(vararg points: Int) {
        pen(WirePoint(points[0], points[1]), Strokes.STATE_DOWN)
        for (i in 2 until points.size - 2 step 2) pen(WirePoint(points[i], points[i + 1]), Strokes.STATE_MOVE)
        pen(WirePoint(points[points.size - 2], points[points.size - 1]), Strokes.STATE_UP)
    }

    private fun Strokes.rub(vararg points: Int) {
        erase(WirePoint(points[0], points[1]), Strokes.STATE_DOWN, 1f)
        for (i in 2 until points.size - 2 step 2) erase(WirePoint(points[i], points[i + 1]), Strokes.STATE_MOVE, 1f)
        erase(WirePoint(points[points.size - 2], points[points.size - 1]), Strokes.STATE_UP, 1f)
    }

    @Test
    fun theEraserTakesOnlyTheStrokesItsPathTouches() {
        val strokes = Strokes()
        strokes.drag(1_000, 1_000, 9_000, 1_000)
        strokes.drag(1_000, 30_000, 9_000, 30_000)
        strokes.rub(5_000, 500, 5_000, 1_500)
        assertEquals(1, strokes.strokes.size)
        val points = strokes.strokes.single().points
        assertEquals(30_000, points.first().y)
    }

    @Test
    fun oneUndoBringsBackEverythingOnePassTook() {
        val strokes = Strokes()
        strokes.drag(1_000, 1_000, 9_000, 1_000)
        strokes.drag(1_000, 3_000, 9_000, 3_000)
        strokes.drag(1_000, 30_000, 9_000, 30_000)
        val before = strokes.strokes.toList()
        strokes.rub(5_000, 1_000, 5_000, 3_000)
        assertEquals(1, strokes.strokes.size)
        assertTrue(strokes.undo())
        assertEquals(before, strokes.strokes)
        // And the undo after that takes back the last stroke drawn, as before the eraser.
        assertTrue(strokes.undo())
        assertEquals(before.take(2), strokes.strokes)
    }

    @Test
    fun aPassThatTookNothingLeavesNothingToUndo() {
        val strokes = Strokes()
        strokes.drag(1_000, 1_000, 9_000, 1_000)
        strokes.rub(50_000, 50_000, 51_000, 51_000)
        assertTrue(strokes.undo())
        assertTrue(strokes.strokes.isEmpty())
        assertFalse(strokes.undo())
    }

    @Test
    fun theReachIsOnePercentOfTheHeightPastTheInk() {
        val stroke = Stroke(PenTool.PEN, 0, Strokes.MIN_WIDTH, 100).apply { points.add(WirePoint(10_000, 10_000)) }
        val ink = Strokes.widthShare(PenTool.PEN, Strokes.MIN_WIDTH) * 65535f / 2
        val inside = (10_000 + Strokes.ERASER_REACH + ink - 1).toInt()
        val outside = (10_000 + Strokes.ERASER_REACH + ink + 2).toInt()
        assertTrue(Strokes.touches(stroke, WirePoint(10_000, inside), 1f))
        assertFalse(Strokes.touches(stroke, WirePoint(10_000, outside), 1f))
    }

    @Test
    fun aRectangleIsHitOnItsEdgesNotInItsMiddle() {
        val box =
            Stroke(PenTool.RECTANGLE, 0, Strokes.MIN_WIDTH, 100).apply {
                points.add(WirePoint(10_000, 10_000))
                points.add(WirePoint(40_000, 40_000))
            }
        assertTrue(Strokes.touches(box, WirePoint(10_000, 25_000), 1f))
        assertFalse(Strokes.touches(box, WirePoint(25_000, 25_000), 1f))
    }

    @Test
    fun anEllipseIsHitOnItsOutline() {
        val ring =
            Stroke(PenTool.ELLIPSE, 0, Strokes.MIN_WIDTH, 100).apply {
                points.add(WirePoint(10_000, 10_000))
                points.add(WirePoint(30_000, 30_000))
            }
        assertTrue(Strokes.touches(ring, WirePoint(30_000, 20_000), 1f))
        assertFalse(Strokes.touches(ring, WirePoint(20_000, 20_000), 1f))
    }

    @Test
    fun theAspectStretchesAcrossNotDown() {
        val dot = Stroke(PenTool.PEN, 0, Strokes.MIN_WIDTH, 100).apply { points.add(WirePoint(10_000, 10_000)) }
        // 600 wire units across is 1 067 height units on a 16:9 screen: past the reach. Down it is inside.
        assertFalse(Strokes.touches(dot, WirePoint(10_600, 10_000), 16f / 9f))
        assertTrue(Strokes.touches(dot, WirePoint(10_000, 10_600), 16f / 9f))
    }

    @Test
    fun clearForgetsTheErasedStrokesToo() {
        val strokes = Strokes()
        strokes.drag(1_000, 1_000, 9_000, 1_000)
        strokes.rub(5_000, 500, 5_000, 1_500)
        strokes.clear()
        assertFalse(strokes.undo())
    }
}
