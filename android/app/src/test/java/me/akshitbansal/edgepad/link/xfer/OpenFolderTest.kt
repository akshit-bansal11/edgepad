package me.akshitbansal.edgepad.link.xfer

import org.junit.Assert.assertEquals
import org.junit.Test

class OpenFolderTest {
    @Test
    fun onlyOnePlainFolderNameIsAddedToTheSaveFolder() {
        assertEquals("primary:Download/Edgepad/Trip", receivedDocumentId("Trip"))
        for (top in listOf("", ".", "..", "a/b")) {
            assertEquals("primary:Download/Edgepad", receivedDocumentId(top))
        }
    }
}
