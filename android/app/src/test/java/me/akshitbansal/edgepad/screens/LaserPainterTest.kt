package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class LaserPainterTest {
    @Test
    fun aLaserPenLineHoldsFor600MsThenFadesOver400Ms() {
        assertEquals(1f, LaserPainter.penAlpha(0L), 0f)
        assertEquals(1f, LaserPainter.penAlpha(600L), 0f)
        assertEquals(0.5f, LaserPainter.penAlpha(800L), 0.0001f)
        assertEquals(0.25f, LaserPainter.penAlpha(900L), 0.0001f)
        assertEquals(0f, LaserPainter.penAlpha(1_000L), 0f)
        assertEquals(0f, LaserPainter.penAlpha(5_000L), 0f)
    }

    @Test
    fun theGlowStopsAreTheSharedTable() {
        assertEquals(
            listOf(0f, 0.09f, 0.13f, 0.24f, 0.34f, 0.50f, 0.66f, 0.80f, 1f),
            LaserPainter.GLOW_STOPS.toList(),
        )
        assertEquals(
            listOf(
                "FFFFFFFF",
                "FFFFFFFF",
                "FFFFE3E3",
                "FFFF4A4A",
                "C7FF2828",
                "5CFF1E1E",
                "1FFF1414",
                "00FF0000",
                "00FF0000",
            ),
            LaserPainter.GLOW_COLOURS.map { "%08X".format(it) },
        )
        assertEquals(2.5f, LaserPainter.GLOW, 0f)
    }

    @Test
    fun theLaserPenLayersAreTheSharedNumbers() {
        assertEquals("73FF2020", "%08X".format(LaserPainter.PEN_HALO))
        assertEquals("FFFF3A3A", "%08X".format(LaserPainter.PEN_CORE))
        assertEquals("E6FFFFFF", "%08X".format(LaserPainter.PEN_CENTRE))
        assertEquals(2.6f, LaserPainter.PEN_HALO_WIDTH, 0f)
        assertEquals(0.8f, LaserPainter.PEN_CORE_WIDTH, 0f)
        assertEquals(0.3f, LaserPainter.PEN_CENTRE_WIDTH, 0f)
    }
}
