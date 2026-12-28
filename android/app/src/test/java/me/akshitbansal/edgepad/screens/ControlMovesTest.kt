package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CLOSE = 0.001f

class ControlMovesTest {
    private val linear = Ease { _, fraction -> fraction }

    private fun move(art: ControlArt) = controlMove(art, 0.4f, floatArrayOf(6f, 11f, 18f), floatArrayOf(15f, 12f, 9f))

    private fun tracks(part: Part) = listOfNotNull(part.dx, part.dy, part.sx, part.sy, part.turn, part.alpha, part.dash)

    private fun alpha(
        art: ControlArt,
        name: String,
        ms: Float,
    ) = move(art).getValue(name).alpha?.at(ms, linear) ?: 1f

    @Test
    fun timesRiseWithinTheMoveAndOpacityStaysAShare() {
        for (art in ControlArt.entries) {
            for ((name, part) in move(art)) {
                for (track in tracks(part)) {
                    val times = track.keys.map { it.ms }
                    assertTrue("$art $name", times.all { it in 0f..ACT_LENGTH })
                    assertTrue("$art $name", times.zipWithNext().all { (a, b) -> a < b })
                }
                assertTrue("$art $name", part.alpha?.keys?.all { it.value in 0f..1f } ?: true)
            }
        }
    }

    @Test
    fun everyMoveEndsAtRest() {
        for (art in ControlArt.entries) {
            for ((name, part) in move(art)) {
                // The pen, the dot and the wave end out of sight, and the slides' stand-ins where the resting slides are.
                if (name in setOf("pen", "dot", "f1", "f2", "f3", "w1", "w2", "wave")) continue
                if (art == ControlArt.PRESENTER && name != "next") continue
                // The pulse's old line ends erased, pushed past its own end.
                if (art == ControlArt.SYSTEM && name == "old") continue
                val offsets = listOf(part.dx, part.dy, part.turn, part.dash)
                for (track in offsets) assertEquals("$art $name", 0f, track?.at(ACT_LENGTH, linear) ?: 0f, CLOSE)
                for (track in listOf(part.sx, part.sy)) {
                    assertEquals("$art $name", 1f, track?.at(ACT_LENGTH, linear) ?: 1f, CLOSE)
                }
            }
        }
    }

    @Test
    fun theSlidesStandInEndOnTheRestingOnes() {
        val parts = move(ControlArt.PRESENTER)
        val middle = parts.getValue("mid")
        // The middle line has become the back one: x 6 to 2, and 14 long to 10.
        assertEquals(-4f, middle.dx?.at(ACT_LENGTH, linear) ?: 0f, CLOSE)
        assertEquals(10f / 14f, middle.sy?.at(ACT_LENGTH, linear) ?: 1f, CLOSE)
        for (name in listOf("midb", "newmid", "next")) {
            assertEquals(name, 1f, alpha(ControlArt.PRESENTER, name, ACT_LENGTH), 0f)
        }
    }

    @Test
    fun helpersAreOutOfSightAtBothEnds() {
        val helpers =
            mapOf(
                ControlArt.KEYBOARD to listOf("d1b", "d2b", "d3b"),
                ControlArt.CAPTURE to listOf("f1", "f2", "f3"),
                ControlArt.ANNOTATE to listOf("pen"),
                ControlArt.SEND to listOf("w1", "w2"),
                ControlArt.SYSTEM to listOf("dot"),
                ControlArt.POWER to listOf("wave"),
            )
        for ((art, names) in helpers) {
            for (name in names) {
                assertEquals("$art $name", 0f, alpha(art, name, 0f), 0f)
                assertEquals("$art $name", 0f, alpha(art, name, ACT_LENGTH), 0f)
            }
        }
        // These are part of the first picture and gone from the last.
        assertEquals(0f, alpha(ControlArt.PRESENTER, "far", ACT_LENGTH), 0f)
        assertEquals(0f, alpha(ControlArt.PRESENTER, "old", ACT_LENGTH), 0f)
        assertEquals(0f, alpha(ControlArt.DISPLAY, "gap", ACT_LENGTH), 0f)
        assertEquals(0f, alpha(ControlArt.SYSTEM, "old", ACT_LENGTH), 0f)
    }

    @Test
    fun aSmallArcKeepsToItsOwnCircle() {
        var circle = emptyList<Float>()
        svgPath(
            "M8.5 13a3.5 3.5 0 1 0 7 0",
            object : PathSink {
                override fun move(
                    x: Float,
                    y: Float,
                ) = Unit

                override fun line(
                    x: Float,
                    y: Float,
                ) = Unit

                override fun cubic(
                    x1: Float,
                    y1: Float,
                    x2: Float,
                    y2: Float,
                    x: Float,
                    y: Float,
                ) = Unit

                override fun arc(
                    cx: Float,
                    cy: Float,
                    r: Float,
                    start: Float,
                    sweep: Float,
                ) {
                    circle = listOf(cx, cy, r, start, sweep)
                }

                override fun close() = Unit
            },
        )
        listOf(12f, 13f, 3.5f, 180f, -180f).zip(circle).forEach { (want, got) -> assertEquals(want, got, CLOSE) }
        assertEquals(5, circle.size)
    }
}
