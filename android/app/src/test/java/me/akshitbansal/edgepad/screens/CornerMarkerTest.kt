package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.surface.CornerSlots
import me.akshitbansal.edgepad.surface.Dial
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class CornerMarkerTest {
    private enum class Edge { LEFT, TOP, RIGHT, BOTTOM }

    private data class SlotExpectation(
        val slot: Int,
        val corner: Int,
        val edge: Edge,
        val topHalf: Boolean,
        val leftHalf: Boolean,
    )

    private val expectedSlots =
        listOf(
            SlotExpectation(0, 0, Edge.LEFT, topHalf = true, leftHalf = true),
            SlotExpectation(1, 0, Edge.TOP, topHalf = true, leftHalf = true),
            SlotExpectation(2, 1, Edge.TOP, topHalf = true, leftHalf = false),
            SlotExpectation(3, 1, Edge.RIGHT, topHalf = true, leftHalf = false),
            SlotExpectation(4, 2, Edge.RIGHT, topHalf = false, leftHalf = false),
            SlotExpectation(5, 2, Edge.BOTTOM, topHalf = false, leftHalf = false),
            SlotExpectation(6, 3, Edge.BOTTOM, topHalf = false, leftHalf = true),
            SlotExpectation(7, 3, Edge.LEFT, topHalf = false, leftHalf = true),
        )

    @Test
    fun aspectRatioClampsAndFallsBack() {
        assertEquals(CornerMarkerGeometry.MIN_ASPECT_RATIO, CornerMarkerGeometry.aspectRatio(300f, 1000f), EPS)
        assertEquals(CornerMarkerGeometry.MAX_ASPECT_RATIO, CornerMarkerGeometry.aspectRatio(900f, 1000f), EPS)
        assertEquals(0.5f, CornerMarkerGeometry.aspectRatio(500f, 1000f), EPS)
        assertEquals(CornerMarkerGeometry.DEFAULT_ASPECT_RATIO, CornerMarkerGeometry.aspectRatio(0f, 1000f), EPS)
    }

    @Test
    fun shareScalesWithDialLengthAndClamps() {
        assertEquals(CornerMarkerGeometry.MIN_SHARE, CornerMarkerGeometry.share(40f, 400f), EPS)
        assertEquals(CornerMarkerGeometry.MAX_SHARE, CornerMarkerGeometry.share(320f, 400f), EPS)
        assertEquals(0.4f, CornerMarkerGeometry.share(160f, 400f), EPS)
        assertEquals(CornerMarkerGeometry.MIN_SHARE, CornerMarkerGeometry.share(100f, 0f), EPS)
    }

    @Test
    fun outlineMatchesOrientationRatioAndInset() {
        val portrait =
            compute(landscape = false, screenW = 400f, screenH = 800f, halfLength = 100f, corner = 0, slot = Dial.WHOLE)
        assertTrue(portrait.rect.height > portrait.rect.width)
        assertEquals(0.5f, portrait.rect.width / portrait.rect.height, EPS)
        assertInsideBounds(portrait.rect)

        val sideways =
            compute(landscape = true, screenW = 800f, screenH = 400f, halfLength = 100f, corner = 0, slot = Dial.WHOLE)
        assertTrue(sideways.rect.width > sideways.rect.height)
        assertEquals(0.5f, sideways.rect.height / sideways.rect.width, EPS)
        assertInsideBounds(sideways.rect)
    }

    @Test
    fun wholeCornerTouchesBothEdgesWithContinuousArc() {
        val cornerEdges =
            listOf(
                setOf(Edge.LEFT, Edge.TOP),
                setOf(Edge.TOP, Edge.RIGHT),
                setOf(Edge.RIGHT, Edge.BOTTOM),
                setOf(Edge.BOTTOM, Edge.LEFT),
            )
        for (landscape in listOf(false, true)) {
            for (corner in 0 until 4) {
                val g = compute(landscape, corner = corner, slot = Dial.WHOLE)
                val arc = g.stretch.arc
                assertNotNull("corner $corner landscape=$landscape should have an arc", arc)
                assertEquals(2, g.stretch.lines.size)
                val (first, second) = g.stretch.lines
                val edges = setOf(edgeOf(first, g.rect), edgeOf(second, g.rect))
                assertEquals("corner $corner landscape=$landscape", cornerEdges[corner], edges)
                val startRad = arc!!.startAngleDeg * PI / 180.0
                val endRad = (arc.startAngleDeg + arc.sweepAngleDeg) * PI / 180.0
                assertEquals(arc.cx + arc.radius * cos(startRad).toFloat(), first.x2, EPS)
                assertEquals(arc.cy + arc.radius * sin(startRad).toFloat(), first.y2, EPS)
                assertEquals(arc.cx + arc.radius * cos(endRad).toFloat(), second.x1, EPS)
                assertEquals(arc.cy + arc.radius * sin(endRad).toFloat(), second.y1, EPS)
                assertEquals(90f, arc.sweepAngleDeg, EPS)
            }
        }
    }

    @Test
    fun allEightSlotsLieInRightCornerAndOnlyOwnEdge() {
        for (landscape in listOf(false, true)) {
            for (spec in expectedSlots) {
                val g = compute(landscape, corner = CornerSlots.corner(spec.slot), slot = spec.slot)
                assertNull("slot ${spec.slot} should have no arc", g.stretch.arc)
                assertEquals(1, g.stretch.lines.size)
                val line = g.stretch.lines.single()
                val rect = g.rect
                val midX = (rect.left + rect.right) / 2f
                val midY = (rect.top + rect.bottom) / 2f
                assertEquals("slot ${spec.slot} landscape=$landscape", spec.edge, edgeOf(line, rect))
                val minX = minOf(line.x1, line.x2)
                val maxX = maxOf(line.x1, line.x2)
                val minY = minOf(line.y1, line.y2)
                val maxY = maxOf(line.y1, line.y2)
                if (spec.edge == Edge.TOP || spec.edge == Edge.BOTTOM) {
                    assertTrue("slot ${spec.slot} clears left bend", minX > rect.left + rect.radius)
                    assertTrue("slot ${spec.slot} clears right bend", maxX < rect.right - rect.radius)
                    if (spec.leftHalf) {
                        assertTrue("slot ${spec.slot} stays left", maxX < midX)
                    } else {
                        assertTrue("slot ${spec.slot} stays right", minX > midX)
                    }
                    val expectedY = if (spec.topHalf) rect.top else rect.bottom
                    assertEquals(expectedY, minY, EPS)
                    assertEquals(expectedY, maxY, EPS)
                } else {
                    assertTrue("slot ${spec.slot} clears top bend", minY > rect.top + rect.radius)
                    assertTrue("slot ${spec.slot} clears bottom bend", maxY < rect.bottom - rect.radius)
                    if (spec.topHalf) {
                        assertTrue("slot ${spec.slot} stays top", maxY < midY)
                    } else {
                        assertTrue("slot ${spec.slot} stays bottom", minY > midY)
                    }
                    val expectedX = if (spec.leftHalf) rect.left else rect.right
                    assertEquals(expectedX, minX, EPS)
                    assertEquals(expectedX, maxX, EPS)
                }
            }
        }
    }

    @Test
    fun neighbouringCornersDoNotOverlap() {
        for (landscape in listOf(false, true)) {
            for (halfLength in listOf(100f, 320f)) {
                val whole =
                    (0 until 4).map {
                        compute(landscape, halfLength = halfLength, corner = it, slot = Dial.WHOLE)
                    }
                assertHorizontalApart(whole[0].stretch.lines[1], whole[1].stretch.lines[0])
                assertVerticalApart(whole[1].stretch.lines[1], whole[2].stretch.lines[0])
                assertHorizontalApart(whole[3].stretch.lines[0], whole[2].stretch.lines[1])
                assertVerticalApart(whole[0].stretch.lines[0], whole[3].stretch.lines[1])

                val halves =
                    (0 until 8).map {
                        compute(landscape, halfLength = halfLength, corner = CornerSlots.corner(it), slot = it)
                    }
                assertHorizontalApart(halves[1].stretch.lines.single(), halves[2].stretch.lines.single())
                assertVerticalApart(halves[3].stretch.lines.single(), halves[4].stretch.lines.single())
                assertHorizontalApart(halves[6].stretch.lines.single(), halves[5].stretch.lines.single())
                assertVerticalApart(halves[0].stretch.lines.single(), halves[7].stretch.lines.single())
            }
        }
    }

    private fun compute(
        landscape: Boolean,
        screenW: Float = 412f,
        screenH: Float = 915f,
        halfLength: Float = 100f,
        corner: Int,
        slot: Int,
    ): MarkerGeometry =
        CornerMarkerGeometry.compute(
            left = 0f,
            top = 0f,
            width = SIZE,
            height = SIZE,
            inset = INSET,
            landscape = landscape,
            screenWidthDp = if (landscape) maxOf(screenW, screenH) else minOf(screenW, screenH),
            screenHeightDp = if (landscape) minOf(screenW, screenH) else maxOf(screenW, screenH),
            halfLengthDp = halfLength,
            corner = corner,
            slot = slot,
        )!!

    private fun assertInsideBounds(rect: MarkerRect) {
        assertTrue(rect.left >= INSET - EPS)
        assertTrue(rect.top >= INSET - EPS)
        assertTrue(rect.right <= SIZE - INSET + EPS)
        assertTrue(rect.bottom <= SIZE - INSET + EPS)
    }

    private fun assertHorizontalApart(
        leftLine: MarkerLine,
        rightLine: MarkerLine,
    ) {
        assertTrue(maxOf(leftLine.x1, leftLine.x2) < minOf(rightLine.x1, rightLine.x2))
    }

    private fun assertVerticalApart(
        topLine: MarkerLine,
        bottomLine: MarkerLine,
    ) {
        assertTrue(maxOf(topLine.y1, topLine.y2) < minOf(bottomLine.y1, bottomLine.y2))
    }

    private fun edgeOf(
        line: MarkerLine,
        rect: MarkerRect,
    ): Edge =
        when {
            abs(line.x1 - rect.left) < EPS && abs(line.x2 - rect.left) < EPS -> Edge.LEFT
            abs(line.x1 - rect.right) < EPS && abs(line.x2 - rect.right) < EPS -> Edge.RIGHT
            abs(line.y1 - rect.top) < EPS && abs(line.y2 - rect.top) < EPS -> Edge.TOP
            abs(line.y1 - rect.bottom) < EPS && abs(line.y2 - rect.bottom) < EPS -> Edge.BOTTOM
            else -> throw AssertionError("Line $line does not lie on any edge of $rect")
        }

    private companion object {
        const val SIZE = 28f
        const val INSET = 1.5f
        const val EPS = 1e-4f
    }
}
