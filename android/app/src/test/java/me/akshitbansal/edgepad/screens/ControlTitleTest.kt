package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class ControlTitleTest {
    private val both = "%1\$s · %2\$s"

    @Test
    fun aControlNamedAfterItsBindingIsNamedOnce() {
        assertEquals("Y", ControlTitle.of("Y", "Y", both))
        assertEquals("lt", ControlTitle.of("lt", "LT", both))
    }

    @Test
    fun aDifferentBindingIsSaidAfterTheName() {
        assertEquals("Jump · A", ControlTitle.of("Jump", "A", both))
    }
}
