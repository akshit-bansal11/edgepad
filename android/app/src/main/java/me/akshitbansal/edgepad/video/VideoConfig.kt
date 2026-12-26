package me.akshitbansal.edgepad.video

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A CONFIG record's picture, checked before any of it reaches the decoder: the media wire itself checks only the
 * record's type and length.
 */
class VideoConfig private constructor(
    val width: Int,
    val height: Int,
    val fps: Int,
) {
    companion object {
        const val MIN_SIDE = 160
        const val MAX_SIDE = 4096
        private const val MAX_FPS = 120
        private const val LENGTH = 5
        private const val U16 = 0xFFFF
        private const val U8 = 0xFF

        /** Null unless both sides are even and 160..4096 and the rate is 1..120. */
        fun parse(payload: ByteArray): VideoConfig? {
            if (payload.size != LENGTH) return null
            val bytes = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
            val width = bytes.short.toInt() and U16
            val height = bytes.short.toInt() and U16
            val fps = bytes.get().toInt() and U8
            val fits = side(width) && side(height) && fps in 1..MAX_FPS
            return if (fits) VideoConfig(width, height, fps) else null
        }

        private fun side(length: Int): Boolean = length in MIN_SIDE..MAX_SIDE && length % 2 == 0
    }
}
