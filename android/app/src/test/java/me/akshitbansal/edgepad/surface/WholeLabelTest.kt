package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertTrue
import org.junit.Test

private const val LABEL_GAP = 40f
private const val GAP = 8f
private const val SIZE_GAP = 4f
private const val NUMBER = 34f
private const val LABEL = 12f
private const val NUMBER_LEAST = 14f / NUMBER
private const val LABEL_LEAST = 10f / LABEL
private const val ICON = 12f
private const val SLACK = 0.01f

// Lato's widths in ems: "100" and "-100" in Black, "SCROLL" in Bold with its tracking.
private val NUMBERS = floatArrayOf(1.74f, 2.14f)
private const val WORD = 4.3f

/** The dp of a screen at density 1, so pixels and dp are one. */
class WholeLabelTest {
    private class Row(
        val start: Float,
        val top: Float,
        val bottom: Float,
    )

    private class Corner(
        val x: Float,
        val y: Float,
        val number: Float,
        val label: Float,
        val tall: Float,
        val marks: Float,
        val row: Row,
        val down: Boolean,
    ) {
        /** Whether a block centred at [cx], [cy] and drawn at [scale] is clear of the side marks and the row. */
        fun clear(
            cx: Float,
            cy: Float,
            scale: Float,
            width: Float,
        ): Boolean {
            val wide = maxOf(number * maxOf(scale, NUMBER_LEAST), label * maxOf(scale, LABEL_LEAST))
            val onScreen = cx - wide / 2 >= marks - SLACK && cx + wide / 2 <= width - marks + SLACK
            val meets = cy + tall / 2 > row.top && cy - tall / 2 < row.bottom
            return onScreen && (!meets || cx + wide / 2 <= row.start - GAP + SLACK)
        }
    }

    // The block as the painter places it at a top-left or, mirrored, a bottom-left corner.
    private fun corner(
        width: Float,
        length: Float,
        height: Float,
        font: Float,
        number: Float,
        row: Row,
        top: Boolean,
    ): Corner {
        val perimeter = Perimeter(width, length, RulerGeometry.bend(0f, 1f))
        val pt = FloatArray(4)
        perimeter.point(perimeter.lengthAt(if (top) 0f else 3f), pt)
        val depth = RulerGeometry.reach(height) + LABEL_GAP
        return Corner(
            pt[0] + pt[2] * depth,
            pt[1] + pt[3] * depth,
            number * NUMBER * font,
            WORD * LABEL * font,
            LABEL * font + SIZE_GAP + NUMBER * font,
            RulerGeometry.majorEnd(height, armed = true),
            row,
            top,
        )
    }

    private fun buttons(
        width: Float,
        length: Float,
        shift: Float,
    ): Row {
        val step = if (width > length) 56f else 48f
        return Row(width / 2 - 1.5f * step - ICON, 60f + shift - ICON, 60f + shift + ICON)
    }

    private fun cases(): List<Pair<String, Pair<Corner, Float>>> {
        val cases = ArrayList<Pair<String, Pair<Corner, Float>>>()
        for (narrow in floatArrayOf(320f, 360f, 385f, 411f, 480f)) {
            for (upright in booleanArrayOf(true, false)) {
                val width = if (upright) narrow else narrow * 2.1f
                val length = if (upright) narrow * 2.1f else narrow
                for (height in floatArrayOf(0.4f, 0.6f, 1.8f)) {
                    for (font in floatArrayOf(1f, 1.3f, 2f)) {
                        for (number in NUMBERS) {
                            for (shift in floatArrayOf(0f, 30f)) {
                                val named = "$width x $length, height $height, font $font, $number, shift $shift"
                                val top = buttons(width, length, shift)
                                cases.add(named to (corner(width, length, height, font, number, top, true) to width))
                            }
                            // The media row at its widest, five buttons of 48, lying low enough to meet a corner.
                            val media = Row(maxOf(0f, width / 2 - 120f), length - 134f, length - 86f)
                            val named = "$width x $length, height $height, font $font, $number, media row"
                            cases.add(named to (corner(width, length, height, font, number, media, false) to width))
                        }
                    }
                }
            }
        }
        return cases
    }

    @Test
    fun everyCornerKeepsClearOfTheRowsTheMarksAndTheScreenEdge() {
        val out = FloatArray(3)
        for ((named, case) in cases()) {
            val (c, width) = case
            WholeLabel.place(
                c.x,
                c.y,
                c.number,
                c.label,
                c.tall,
                c.row.start,
                c.row.top,
                c.row.bottom,
                c.marks,
                GAP,
                NUMBER_LEAST,
                LABEL_LEAST,
                c.down,
                out,
            )
            assertTrue("$named: ${out.toList()}", c.clear(out[0], out[1], out[2], width))
        }
    }

    // What a Vertical or Horizontal surface draws besides its dials, at its tightest: the buttons, the player card
    // high up, the transport low down, a widget in the middle and the cutout on the top or the left edge.
    private fun blocks(
        width: Float,
        length: Float,
    ): FloatArray {
        val buttons = buttons(width, length, 0f)
        val upright = length > width
        val cutout =
            if (upright) {
                floatArrayOf(width / 2 - 40f, 0f, width / 2 + 40f, 48f)
            } else {
                floatArrayOf(0f, length / 2 - 40f, 48f, length / 2 + 40f)
            }
        val top = floatArrayOf(buttons.start, 36f, width - buttons.start, 84f)
        val card = floatArrayOf(width / 2 - 140f, length * 0.32f - 24f, width / 2 + 140f, length * 0.32f + 24f)
        val transport = floatArrayOf(width / 2 - 120f, length * 0.75f - 28f, width / 2 + 120f, length * 0.75f + 28f)
        val widget = floatArrayOf(width / 2 - 50f, length / 2 - 30f, width / 2 + 50f, length / 2 + 30f)
        return top + card + transport + widget + cutout
    }

    // Vertical and Horizontal text, at the smallest size the painter falls back on, has a place in its own quarter
    // on every screen, upright and sideways, with the navigation bar's 48 taken off and not.
    @Test
    fun everySideDialHasAPlaceClearOfEverything() {
        val area = FloatArray(4)
        val out = FloatArray(2)
        for (narrow in floatArrayOf(320f, 360f, 411f, 600f, 840f)) {
            for (upright in booleanArrayOf(true, false)) {
                for (bar in floatArrayOf(0f, 48f)) {
                    val width = if (upright) narrow else narrow * 2.1f - bar
                    val length = if (upright) narrow * 2.1f - bar else narrow
                    val blocks = blocks(width, length)
                    for (height in floatArrayOf(0.4f, 0.6f, 1.8f)) {
                        for (font in floatArrayOf(1f, 1.3f, 2f)) {
                            for (corner in 0 until Perimeter.CORNERS) {
                                val left = corner == 0 || corner == 3
                                val top = corner < 2
                                val depth = RulerGeometry.reach(height) + 5f
                                SideLabels.area(width, length, left, top, depth, GAP, area)
                                // The split label over its number held, cut to the quarter as the painter cuts it.
                                val wide = minOf(WORD * 10f * font, area[2] - area[0])
                                val tall = 10f * font + 2f + 22f * font
                                val x = if (left) area[0] else area[2] - wide
                                val y = if (top) area[1] else area[3] - tall
                                val where = "$corner at $width x $length, height $height, font $font"
                                assertTrue(where, SideLabels.find(x, y, wide, tall, area, GAP, blocks, out))
                                val right = out[0] + wide
                                val bottom = out[1] + tall
                                assertTrue(where, !SideLabels.meets(out[0], out[1], right, bottom, GAP - SLACK, blocks))
                                assertTrue(where, out[0] >= area[0] && right <= area[2] + SLACK)
                                assertTrue(where, out[1] >= area[1] && bottom <= area[3] + SLACK)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun aRulerStopsShortOfWhatLiesOverIt() {
        val perimeter = Perimeter(360f, 760f, 24f)
        val centre = perimeter.lengthAtSlot(0, 50f)
        val pt = FloatArray(4)
        perimeter.point(centre, pt)
        // A piece over the left edge, 30 below the dial's centre.
        val blocks = floatArrayOf(0f, pt[1] + 30f, 100f, pt[1] + 80f)
        val back = SideLabels.reach(perimeter, centre, -1f, 100f, 40f, 4f, blocks, pt)
        val ahead = SideLabels.reach(perimeter, centre, 1f, 100f, 40f, 4f, blocks, pt)
        // The left edge runs upwards along the clockwise path, so the piece below is behind.
        assertTrue("$back", back < 30f && back >= 20f)
        assertTrue("$ahead", ahead == 100f)
    }

    @Test
    fun whereTheTextStoodItRanIntoTheButtons() {
        // A 385 dp phone with tall dials and a cutout, as reported.
        val row = buttons(385f, 808f, 30f)
        val c = corner(385f, 808f, 1.8f, 1f, NUMBERS[0], row, true)
        assertTrue(!c.clear(c.x, c.y, 1f, 385f))
    }
}
