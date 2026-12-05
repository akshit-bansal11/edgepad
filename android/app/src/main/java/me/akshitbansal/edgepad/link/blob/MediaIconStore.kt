package me.akshitbansal.edgepad.link.blob

import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * The media icons of one laptop, decoded once on arrival: at most [CAPACITY] by app name, least recently used out
 * first, and at most [ART_CAPACITY] artworks, each filed under the player and track it came with, so switching
 * back to a player shows its cover at once instead of waiting for the laptop to send it again. Nothing is decoded
 * when something draws, and there is no timer.
 *
 * [put] runs on the link's reading thread and [get] on the UI thread, hence the lock.
 *
 * @param decode The PNG's picture, or null for bytes that are not an icon after all. A seam for tests.
 */
class MediaIconStore<T : Any>(
    private val decode: (ByteArray) -> T?,
) {
    private val icons =
        object : LinkedHashMap<String, T>(CAPACITY, 1f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, T>): Boolean = size > CAPACITY
        }
    private val artworks =
        object : LinkedHashMap<String, T>(ART_CAPACITY, 1f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, T>): Boolean = size > ART_CAPACITY
        }

    // The player and track on the card now: what an arriving artwork is filed under and [get] of [ARTWORK] reads.
    private var playing = ""

    // The last app icon to arrive, bound to the app playing now rather than to a name: a laptop files an icon under its
    // own spelling of the player, which the phone must not have to guess ("VLC" against "VLC media player").
    private var current: T? = null

    /** How many blobs were dropped for not being a PNG icon of a sane size. */
    @get:Synchronized
    var dropped = 0
        private set

    /** Decodes and keeps the icon under [label]. A bad one is dropped and counted, and the old icon stays. */
    fun put(
        label: String,
        png: ByteArray,
    ) {
        val picture = if (isPng(png)) decode(png) else null
        synchronized(this) {
            if (picture == null) {
                dropped++
            } else if (label == ARTWORK) {
                if (playing.isNotEmpty()) artworks[playing] = picture
            } else {
                icons[label] = picture
                current = picture
            }
        }
    }

    /** The icon of [label], or null; [ARTWORK] is the cover playing now. Reading makes it the most recently used. */
    @Synchronized
    fun get(label: String): T? = if (label == ARTWORK) artworks[playing] else icons[label]

    /** The cover filed under [key], a [playingKey] taken earlier, or null. */
    @Synchronized
    fun artwork(key: String): T? = artworks[key]

    /** The key the cover of what plays now is filed under. */
    @get:Synchronized
    val playingKey: String get() = playing

    /** The card now shows [track] of [app]: an artwork that arrives belongs to them. */
    @Synchronized
    fun nowPlaying(
        app: String,
        track: String,
    ) {
        playing = if (app.isEmpty() || track.isEmpty()) "" else "$app\n$track"
    }

    /** The icon filed under [label], else the one that arrived for the app playing now, or null. */
    @Synchronized
    fun forApp(label: String): T? = icons[label] ?: current

    /** The app playing changed: the last app icon was the old one's, and the laptop sends the new one. Covers stay. */
    @Synchronized
    fun appChanged() {
        current = null
    }

    /** Forgets every icon: the laptop is gone. */
    @Synchronized
    fun clear() {
        icons.clear()
        artworks.clear()
        playing = ""
        current = null
    }

    companion object {
        const val CAPACITY = 8

        /** Covers kept: one per open player is enough to swipe between them, and the laptop sends 64 px ones. */
        const val ART_CAPACITY = 8

        /** The label of a browser's media artwork. */
        const val ARTWORK = "artwork"

        /** The most a decoded side may be: the laptop sends 64 px, and a claim past this is not an icon. */
        const val MAX_SIDE_PX = 128

        private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)

        private fun isPng(bytes: ByteArray): Boolean =
            bytes.size > PNG_SIGNATURE.size && PNG_SIGNATURE.indices.all { bytes[it] == PNG_SIGNATURE[it] }

        /** The production decoder: the header first, so a few bytes claiming a huge size are never decoded. */
        fun decodeBitmap(png: ByteArray): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(png, 0, png.size, bounds)
            if (bounds.outWidth !in 1..MAX_SIDE_PX || bounds.outHeight !in 1..MAX_SIDE_PX) return null
            return BitmapFactory.decodeByteArray(png, 0, png.size)
        }
    }
}
