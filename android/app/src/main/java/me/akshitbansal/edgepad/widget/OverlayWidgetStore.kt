package me.akshitbansal.edgepad.widget

import android.content.Context
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.overlayLook
import me.akshitbansal.edgepad.surface.KeyValues
import me.akshitbansal.edgepad.surface.LookCodec
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.OverlayLook
import me.akshitbansal.edgepad.surface.OverlayRules

/**
 * Each placed home-screen widget's own look, in a preferences file of its own, under `w.<id>.`: which overlay it
 * shows, its size and the same look keys the trackpad overlay stores. A widget never reads or writes the trackpad
 * overlay's settings, except that one with no look stored yet starts as a copy of them.
 */
class OverlayWidgetStore(
    private val context: Context,
) {
    private val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    private val values =
        object : KeyValues {
            override fun has(k: String): Boolean = prefs.contains(k)

            override fun int(
                k: String,
                d: Int,
            ): Int = prefs.getInt(k, d)

            override fun float(
                k: String,
                d: Float,
            ): Float = prefs.getFloat(k, d)
        }

    /** The overlay widget [id] shows, or null when nothing is stored for it. */
    fun overlayOf(id: Int): Overlay? {
        val name = prefs.getString(prefix(id) + OVERLAY, null) ?: return null
        return Overlay.entries.firstOrNull { it.name == name }
    }

    /** Widget [id]'s look of [o]; with none stored yet, a copy of the trackpad overlay's current look. */
    fun look(
        id: Int,
        o: Overlay,
    ): OverlayLook {
        val p = prefix(id)
        if (!prefs.contains(p + STYLE)) return Settings(context).overlayLook(o)
        val size = OverlayRules.scale(prefs.getFloat(p + SIZE, OverlayRules.DEFAULT_SCALE))
        return LookCodec.read(o, p, size, values)
    }

    /** Stores [look] as widget [id]'s, with its overlay and its size. */
    fun save(
        id: Int,
        look: OverlayLook,
    ) {
        val p = prefix(id)
        val edit = prefs.edit()
        for ((key, value) in LookCodec.writes(look, p)) {
            when (value) {
                is Int -> edit.putInt(key, value)
                is Float -> edit.putFloat(key, value)
                else -> edit.remove(key)
            }
        }
        edit.putString(p + OVERLAY, look.overlay.name)
        edit.putFloat(p + SIZE, OverlayRules.scale(look.scale))
        edit.apply()
    }

    /** Forgets widget [id]: every key under its prefix. */
    fun delete(id: Int) {
        val edit = prefs.edit()
        for (key in keysOf(id, prefs.all.keys)) edit.remove(key)
        edit.apply()
    }

    companion object {
        private const val NAME = "overlay_widgets"
        private const val OVERLAY = "overlay"
        private const val STYLE = "style"
        private const val SIZE = "size"

        /** The key prefix of widget [id]. */
        fun prefix(id: Int): String = "w.$id."

        /** The keys of [keys] that belong to widget [id], and to no other. */
        internal fun keysOf(
            id: Int,
            keys: Collection<String>,
        ): List<String> {
            val p = prefix(id)
            return keys.filter { it.startsWith(p) }
        }
    }
}
