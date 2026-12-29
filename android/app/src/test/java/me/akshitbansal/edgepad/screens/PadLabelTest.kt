package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.gamepad.GamepadLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.max

class PadLabelTest {
    @Test
    fun everyPresetNameIsWrittenWhole() {
        // The phone's density; sp is dp at the system's usual text size.
        val density = 1.75f
        for ((w, h) in listOf(914f to 411f, 640f to 360f)) {
            for (layout in GamepadLayout.presets) {
                for (control in layout.fitted(w, h).controls) {
                    val spot = labelSpot(control, density) ?: continue
                    val wanted = max(spot.size, Type.MICRO * density)
                    val fitted =
                        padLabel(
                            control.label,
                            spot.halfW,
                            spot.halfH,
                            wanted,
                            LABEL_FLOOR_SP * density,
                            Space.XS * density,
                            ::width,
                        )
                    val where = "${layout.name} $w x $h ${control.id}"
                    assertEquals(where, control.label, fitted.text)
                    // A letter or two keeps the size it has always had.
                    if (control.label.length <= 2) assertEquals(where, wanted, fitted.size, 0f)
                }
            }
        }
    }

    @Test
    fun theLookStickShowsNoNameLikeTheOtherSticks() {
        val shooter = GamepadLayout.presets.first { it.name == GamepadLayout.SHOOTER }
        assertNull(labelSpot(shooter.controls.first { it.id == "look" }, 1f))
    }

    /** [label]'s width in the pad's own font, each glyph rounded up to a whole pixel as a screen may. */
    private fun width(
        label: String,
        size: Float,
    ): Float = label.sumOf { ceil(font.advance(it) * size / font.unitsPerEm).toInt() }.toFloat()

    private val font = Font(File("src/main/res/font/lato_black.ttf").readBytes())

    /** As much of a TrueType file as a line's width needs: `head`, `hhea`, `hmtx` and a format 4 `cmap`. */
    private class Font(
        bytes: ByteArray,
    ) {
        private val data = ByteBuffer.wrap(bytes)
        private val tables =
            (0 until u16(4)).associate { i ->
                val at = 12 + 16 * i
                String(bytes, at, 4) to data.getInt(at + 8)
            }
        val unitsPerEm = u16(tables.getValue("head") + 18)
        private val metricCount = u16(tables.getValue("hhea") + 34)
        private val map =
            tables.getValue("cmap").let { cmap ->
                val record =
                    (0 until u16(cmap + 2))
                        .map { cmap + 4 + 8 * it }
                        .first { u16(it) == 3 && u16(it + 2) == 1 }
                cmap + data.getInt(record + 4)
            }

        private fun u16(at: Int): Int = data.getShort(at).toInt() and 0xFFFF

        private fun glyph(code: Int): Int {
            val segments = u16(map + 6)
            val ends = map + 14
            val i = (0 until segments / 2).first { u16(ends + 2 * it) >= code }
            val start = u16(ends + segments + 2 + 2 * i)
            if (code < start) return 0
            val delta = u16(ends + 2 * segments + 2 + 2 * i)
            val at = ends + 3 * segments + 2 + 2 * i
            val offset = u16(at)
            if (offset == 0) return (code + delta) and 0xFFFF
            val found = u16(at + offset + 2 * (code - start))
            return if (found == 0) 0 else (found + delta) and 0xFFFF
        }

        fun advance(char: Char): Int = u16(tables.getValue("hmtx") + 4 * minOf(glyph(char.code), metricCount - 1))
    }
}
