package me.akshitbansal.edgepad.video

/**
 * The one picture waiting for the decoder. A second one arriving before the first is taken means the decoder is
 * behind: both are dropped, a keyframe is asked for, and everything up to it is dropped too. Every dropped sequence
 * number is acknowledged, as the source counts them. Not thread-safe: the video thread alone uses it.
 */
class LatestFrame(
    private val ack: (Int) -> Unit,
    private val askKeyframe: () -> Unit,
) {
    /** A FRAME record's sequence number and keyframe flag, with its whole payload so the video is not copied. */
    class Picture(
        val seq: Int,
        val key: Boolean,
        val payload: ByteArray,
    )

    private var held: Picture? = null
    private var needKey = true

    fun offer(picture: Picture) {
        val old = held
        when {
            picture.key -> {
                held = picture
                needKey = false
                old?.let { ack(it.seq) }
            }

            needKey -> {
                ack(picture.seq)
            }

            old != null -> {
                reset()
                ack(picture.seq)
                askKeyframe()
            }

            else -> {
                held = picture
            }
        }
    }

    fun take(): Picture? = held.also { held = null }

    /** Drops what waits; only a keyframe is taken next. */
    fun reset() {
        needKey = true
        held?.let { ack(it.seq) }
        held = null
    }
}
