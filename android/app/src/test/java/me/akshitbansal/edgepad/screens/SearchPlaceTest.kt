package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchPlaceTest {
    private val join = { page: String, group: String -> "$page · $group" }

    @Test
    fun aPageNamedAsItsGroupIsSaidOnce() {
        assertEquals("Connection", SettingsSearch.place("Connection", "Connection", join))
        assertEquals("Trackpad · Touch", SettingsSearch.place("Trackpad", "Touch", join))
        assertEquals("Look", SettingsSearch.place(null, "Look", join))
    }
}
