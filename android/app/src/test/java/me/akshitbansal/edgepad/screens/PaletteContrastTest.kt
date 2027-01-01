package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.ALPHA_SHIFT
import me.akshitbansal.edgepad.DIM_ALPHA
import me.akshitbansal.edgepad.ThemeColours
import me.akshitbansal.edgepad.blackOrWhite
import me.akshitbansal.edgepad.contrast
import me.akshitbansal.edgepad.over
import me.akshitbansal.edgepad.readsOn
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

class PaletteContrastTest {
    private fun colour(
        file: String,
        name: String,
        source: String = "colors",
    ): Int {
        val text = File("src/main/res/$file/$source.xml").readText()
        val hex = Regex("""<color name="$name">#([0-9A-Fa-f]{6})</color>""").find(text)!!.groupValues[1]
        return hex.toInt(16)
    }

    private fun luminance(rgb: Int): Double {
        fun channel(shift: Int): Double {
            val c = ((rgb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun ratio(
        a: Int,
        b: Int,
    ): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    @Test
    fun everyLevelColourPassesOnEverySurfaceInBothThemes() {
        for (folder in listOf("values", "values-night")) {
            for (ground in listOf("card", "panel", "faint", "accent_soft")) {
                val fill = colour(folder, ground)
                for (name in listOf("level_green", "level_yellow", "level_orange", "level_red")) {
                    val r = ratio(colour(folder, name), fill)
                    assertTrue("$folder $name on $ground $r", r >= 4.5)
                }
            }
        }
    }

    @Test
    fun everyStatColourPassesAsTextOnTheCardAndGroundInBothThemes() {
        for (folder in listOf("values", "values-night")) {
            for (name in listOf("cpu", "gpu", "ram", "vram", "net", "up")) {
                val hue = colour(folder, "stat_$name", "colors_widgets")
                for (ground in listOf("panel", "card")) {
                    val r = ratio(hue, colour(folder, ground))
                    assertTrue("$folder stat_$name on $ground $r", r >= 4.5)
                }
            }
        }
    }

    @Test
    fun dimTextPassesOnEveryNeutralFillInBothThemes() {
        for (folder in listOf("values", "values-night")) {
            for (ground in listOf("panel", "card", "faint")) {
                val r = ratio(colour(folder, "dim"), colour(folder, ground))
                assertTrue("  ", r >= 4.5)
            }
        }
    }

    @Test
    fun everySettingsIconColourPassesOnTheCardInBothThemes() {
        for (folder in listOf("values", "values-night")) {
            val card = colour(folder, "card")
            for (name in listOf("blue", "green", "purple", "orange", "teal", "amber", "grey")) {
                val r = ratio(colour(folder, "tile_$name"), card)
                assertTrue("$folder $name $r", r >= 3.0)
            }
        }
    }

    @Test
    fun theGamepadsKeysStandOutAndTheirLettersReadInBothThemes() {
        for (folder in listOf("values", "values-night")) {
            val key = colour(folder, "pad_solid", "colors_gamepad")
            val ground = ratio(key, colour(folder, "panel"))
            assertTrue("$folder key $ground", ground >= 3.0)
            val letters = ratio(colour(folder, "pad_on_solid", "colors_gamepad"), key)
            assertTrue("$folder letters $letters", letters >= 4.5)
        }
    }

    /** [ink] with [alpha] of its own, as it shows on [ground]. */
    private fun faded(
        ink: Int,
        alpha: Int,
        ground: Int,
    ): Int = over(ink or (alpha shl ALPHA_SHIFT), ground)

    private fun check(
        name: String,
        mark: Int,
        ground: Int,
        least: Double,
    ) {
        val r = contrast(mark, ground)
        assertTrue("$name $r", r >= least)
    }

    @Test
    fun aChosenColourUnderThreeToOneIsNotUsed() {
        for (folder in listOf("values", "values-night")) {
            val ground = intArrayOf(colour(folder, "panel"))
            assertFalse(folder, readsOn(colour(folder, "panel"), ground))
            assertTrue(folder, readsOn(colour(folder, "ink"), ground))
        }
        // A gradient is judged at both ends.
        assertFalse(readsOn(0xFFFFFF, intArrayOf(0x000000, 0xFFFFFF)))
    }

    @Test
    fun faintTextAndMarksPassInBothThemes() {
        for (folder in listOf("values", "values-night")) {
            val ink = colour(folder, "ink")
            // The resting dot of a ruler, as RulerPainter picks it for a dark or a light ink.
            val dot = if (folder == "values") 128 else 107
            for (name in listOf("panel", "card")) {
                val ground = colour(folder, name)
                check("$folder dot on $name", faded(ink, dot, ground), ground, 3.0)
                check("$folder dim on $name", faded(ink, DIM_ALPHA ushr ALPHA_SHIFT, ground), ground, 4.5)
                // Now playing's second line: the ink at .74.
                check("$folder caption line on $name", faded(ink, 189, ground), ground, 4.5)
                check("$folder tick on $name", colour(folder, "pad_tick", "colors_gamepad"), ground, 3.0)
                check("$folder edge on $name", colour(folder, "pad_edge", "colors_gamepad"), ground, 3.0)
            }
            // The mode caption's pill: the accent at .04 behind the accent.
            val accent = colour(folder, "accent")
            val panel = colour(folder, "panel")
            check("$folder caption", accent, faded(accent, 10, panel), 4.5)
        }
    }

    @Test
    fun dotsTracksAndTheChosenSegmentPassInBothThemes() {
        for (folder in listOf("values", "values-night")) {
            val track = colour(folder, "track")
            for (name in listOf("panel", "card")) check("$folder track on $name", track, colour(folder, name), 3.0)
        }
    }

    @Test
    fun inkAndLowBatteryRedSuitAnyBackground() {
        for (ground in listOf(0x000000, 0x777777, 0xFF0000, 0x0068D6, 0xFFFFFF)) {
            check("ink on $ground", blackOrWhite(intArrayOf(ground)), ground, 4.5)
        }
        check("dark red", ThemeColours.DARK_DANGER, 0x000000, 4.5)
        check("light red", ThemeColours.LIGHT_DANGER, 0xFFFFFF, 4.5)
    }

    // A bar's level is read against its empty part: the faint fill on the app's pages, ink at 0x30 on a widget.
    @Test
    fun aBarsLevelStandsOutFromItsEmptyPartInBothThemes() {
        for (folder in listOf("values", "values-night")) {
            val accent = colour(folder, "accent")
            check("$folder level on faint", accent, colour(folder, "faint"), 3.0)
            for (name in listOf("panel", "card")) {
                val empty = faded(colour(folder, "ink"), 0x30, colour(folder, name))
                check("$folder level on widget $name", accent, empty, 3.0)
            }
        }
    }

    // The current page dot and a filled PIN dot differ from the others by shape too (longer; disc against ring), since
    // accent and track are under 3:1 against each other. Both of each pair show on their ground.
    @Test
    fun theCurrentDotAndTheOthersBothShowInBothThemes() {
        for (folder in listOf("values", "values-night")) {
            for (name in listOf("panel", "card")) {
                val ground = colour(folder, name)
                check("$folder current on $name", colour(folder, "accent"), ground, 3.0)
                check("$folder other on $name", colour(folder, "track"), ground, 3.0)
            }
        }
    }
}
