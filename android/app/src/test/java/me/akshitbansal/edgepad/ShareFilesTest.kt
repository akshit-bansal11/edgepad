package me.akshitbansal.edgepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareFilesTest {
    private fun shared(
        scheme: String? = "content",
        authority: String? = "media",
        granted: Boolean = true,
    ) = isShareable(scheme, authority, "me.app", granted)

    @Test
    fun onlyContentStreamsAreOpened() {
        assertTrue(shared())
        assertFalse(shared(scheme = "file"))
        assertFalse(shared(scheme = "android.resource"))
        assertFalse(shared(scheme = null))
        assertFalse(shared(authority = null))
    }

    @Test
    fun onlyWhatTheSenderGrantedIsOpened() {
        assertFalse(shared(granted = false))
    }

    @Test
    fun edgepadsOwnFilesAreNeverOpened() {
        assertFalse(shared(authority = "me.app"))
        assertFalse(shared(authority = "me.app.clip"))
        assertFalse(shared(authority = "0@me.app.clip"))
        assertTrue(shared(authority = "me.apple.files"))
    }

    @Test
    fun aCollectionIsNeverOneItem() {
        assertTrue(isOneItem("media", "12", "image/jpeg"))
        assertTrue(isOneItem("com.example.files", "report.pdf", "application/pdf"))
        assertTrue(isOneItem("com.example.files", "x", null))
        assertFalse(isOneItem("media", "file", null))
        assertFalse(isOneItem("10@media", "media", "image/jpeg"))
        assertFalse(isOneItem("media", "12", "vnd.android.cursor.dir/image"))
        assertFalse(isOneItem("com.android.externalstorage.documents", "primary:", "vnd.android.document/directory"))
    }

    @Test
    fun nothingSharedIsEmpty() {
        assertEquals(emptyList<String>(), limitShared<String>(null))
        assertEquals(emptyList<String>(), limitShared(emptyList<String>()))
    }

    @Test
    fun duplicatesAreDroppedKeepingTheFirst() {
        assertEquals(listOf("a", "b", "c"), limitShared(listOf("a", "b", "a", "c", "b")))
    }

    @Test
    fun capKeepsTheOrder() {
        val many = List(250) { "f$it" }
        assertEquals(many.take(100), limitShared(many))
        assertEquals(listOf("f0", "f1"), limitShared(many, max = 2))
    }
}
