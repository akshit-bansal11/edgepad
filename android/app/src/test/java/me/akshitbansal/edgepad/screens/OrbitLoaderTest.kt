package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class OrbitLoaderTest {
    @Test
    fun `only a page on screen that is trying moves`() {
        assertEquals(LoaderMode.TURNING, loaderMode(trying = true, attached = true, motion = true))
        assertEquals(LoaderMode.BREATHING, loaderMode(trying = true, attached = true, motion = false))
        assertEquals(LoaderMode.STILL, loaderMode(trying = false, attached = true, motion = true))
        assertEquals(LoaderMode.STILL, loaderMode(trying = true, attached = false, motion = false))
    }

    @Test
    fun `the reduced version dims to its low point halfway and comes back`() {
        assertEquals(1f, breathAlpha(0), TOLERANCE)
        assertEquals(BREATH_LOW, breathAlpha(BREATH_MS / 2), TOLERANCE)
        assertEquals(1f, breathAlpha(BREATH_MS), TOLERANCE)
    }

    private companion object {
        const val TOLERANCE = 0.001f
    }
}
