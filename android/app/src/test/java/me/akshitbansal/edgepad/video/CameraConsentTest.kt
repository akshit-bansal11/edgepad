package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CameraConsentTest {
    @Test
    fun onlyAStoredYesCountsAndAnOldNoIsAsIfNeverAsked() {
        assertEquals("Laptop", allowedName("1Laptop"))
        assertNull(allowedName("0Laptop"))
        assertNull(allowedName(""))
        assertNull(allowedName(null))
    }
}
