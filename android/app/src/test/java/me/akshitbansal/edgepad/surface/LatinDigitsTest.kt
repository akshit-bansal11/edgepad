package me.akshitbansal.edgepad.surface

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class LatinDigitsTest {
    @Test
    fun numbersAreZeroToNineInAnArabicPhone() {
        val was = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("ar-EG"))
        try {
            assertEquals("98%", latinDigits("%1\$d%%", 98))
            assertEquals("+1", latinDigits("+%1\$d", 1))
        } finally {
            Locale.setDefault(was)
        }
    }
}
