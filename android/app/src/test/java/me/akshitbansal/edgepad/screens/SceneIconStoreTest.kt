package me.akshitbansal.edgepad.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SceneIconStoreTest {
    private val map = HashMap<String, String>()
    private val store =
        SceneIconStore(
            get = { map[it] },
            put = { key, value -> if (value == null) map.remove(key) else map[key] = value },
            keys = { map.keys.toSet() },
        )

    @Test
    fun `a chosen icon is read back`() {
        store.set("net:aa", "Work", SceneIcon.CODE.key)
        assertEquals(SceneIcon.CODE, SceneIcon.of(store.of("net:aa", "Work")))
    }

    @Test
    fun `choosing the default removes the entry`() {
        store.set("net:aa", "Work", SceneIcon.CODE.key)
        store.set("net:aa", "Work", null)
        assertEquals(0, map.size)
    }

    @Test
    fun `an unknown or missing key is the default`() {
        assertNull(SceneIcon.of("rocket"))
        assertNull(SceneIcon.of(store.of("net:aa", "Work")))
    }

    @Test
    fun `laptops and scenes stay apart, and forgetting one laptop leaves the other`() {
        store.set("net:aa", "Work", "code")
        store.set("net:aa", "Play", "gamepad")
        store.set("net:bb", "Work", "mail")
        assertEquals("code", store.of("net:aa", "Work"))
        assertEquals("gamepad", store.of("net:aa", "Play"))
        store.forget("net:aa")
        assertNull(store.of("net:aa", "Work"))
        assertNull(store.of("net:aa", "Play"))
        assertEquals("mail", store.of("net:bb", "Work"))
    }

    @Test
    fun `stored keys are all different`() {
        val keys = HashSet(SceneIcon.entries.map { it.key })
        assertEquals(SceneIcon.entries.size, keys.size)
    }
}
