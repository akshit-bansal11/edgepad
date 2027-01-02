package me.akshitbansal.edgepad.gamepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class GamepadPlacesTest {
    private val round = setOf(ControlKind.BUTTON, ControlKind.STICK)

    /** Sideways phones from 16:9 to 21:9, then tablets, in dp. */
    private val screens =
        listOf(640f to 360f, 720f to 360f, 780f to 360f, 840f to 360f, 914f to 411f, 960f to 411f) +
            listOf(960f to 600f, 1280f to 800f, 1333f to 800f)

    @Test
    fun theControllerAndShooterLayoutsStayOnTheScreenWithoutOverlaps() {
        val layouts = GamepadLayout.presets.take(2) + GamepadLayout.presets.first { it.name == GamepadLayout.SHOOTER }
        for ((w, h) in screens) {
            for (layout in layouts) {
                val controls = layout.fitted(w, h).controls
                controls.forEachIndexed { i, a ->
                    val halfW = ControlGeometry.width(a) / 2
                    val halfH = ControlGeometry.height(a) / 2
                    val where = "${layout.name} $w x $h ${a.id}"
                    assertTrue(where, halfW >= 24f)
                    assertTrue(where, a.x * w - halfW >= 0f && a.x * w + halfW <= w)
                    assertTrue(where, a.y * h - halfH >= 0f && a.y * h + halfH <= h)
                    for (b in controls.drop(i + 1)) {
                        val apartX = abs(a.x - b.x) * w >= halfW + ControlGeometry.width(b) / 2
                        val apartY = abs(a.y - b.y) * h >= halfH + ControlGeometry.height(b) / 2
                        // Two round controls only need their circles apart.
                        val circles = a.kind in round && b.kind in round
                        val between = hypot((a.x - b.x) * w, (a.y - b.y) * h)
                        val apartRound = circles && between >= halfW + ControlGeometry.width(b) / 2
                        assertTrue("$where ${b.id}", apartX || apartY || apartRound)
                    }
                }
            }
        }
    }

    @Test
    fun theDefaultPlacesLeaveTheTopMiddleToTheHeader() {
        // The header of the pad and of its editor: at most 328 dp across and 56 dp down.
        for ((w, h) in screens) {
            for (layout in GamepadLayout.presets.take(2)) {
                for (control in layout.fitted(w, h).controls) {
                    if (control.y * h - ControlGeometry.height(control) / 2 >= 56f) continue
                    val clear = abs(control.x - 0.5f) * w - ControlGeometry.width(control) / 2
                    assertTrue("${layout.name} $w x $h ${control.id}", clear >= 163.9f)
                }
            }
        }
    }

    @Test
    fun aChangedLayoutKeepsItsPlacesAndSizes() {
        val xbox = GamepadLayout.presets.first()
        val moved = xbox.copy(controls = xbox.controls.map { it.copy(x = 0.5f) })
        assertSame(moved, moved.fitted(640f, 360f))
    }

    @Test
    fun aStandingRulerSurvivesBeingStored() {
        val xbox = GamepadLayout.presets.first()
        assertEquals(xbox, GamepadLayout.decode(xbox.encode()))
        assertTrue(xbox.controls.first { it.id == "lt" }.tall)
    }
}
