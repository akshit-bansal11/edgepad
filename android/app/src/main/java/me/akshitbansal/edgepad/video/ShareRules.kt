package me.akshitbansal.edgepad.video

/** The longest side sent, whatever the laptop asks for: a weak phone encodes this comfortably. */
private const val LONG_SIDE = 1280
private const val MIN_SIDE = 160

/**
 * The size to encode a [width] by [height] screen at: inside the laptop's [maxWidth] by [maxHeight] and [LONG_SIDE],
 * never scaled up, each side rounded down to what the encoder takes and at least [MIN_SIDE].
 */
fun shareSize(
    width: Int,
    height: Int,
    maxWidth: Int,
    maxHeight: Int,
    alignWidth: Int,
    alignHeight: Int,
): Pair<Int, Int> {
    val scale =
        minOf(
            1f,
            maxWidth.toFloat() / width,
            maxHeight.toFloat() / height,
            LONG_SIDE.toFloat() / maxOf(width, height),
        )

    fun side(
        length: Int,
        align: Int,
    ): Int {
        val step = maxOf(align, 2)
        val rounded = (length * scale).toInt() / step * step
        return maxOf(rounded, (MIN_SIDE + step - 1) / step * step)
    }
    return side(width, alignWidth) to side(height, alignHeight)
}

/** Whether the Annex B video at [from] begins with a sequence parameter set, as a self-standing keyframe must. */
fun startsWithSps(
    data: ByteArray,
    from: Int,
): Boolean {
    var at = from
    while (at < data.size && data[at] == 0.toByte()) at++
    val prefixed = at - from >= 2 && at + 1 < data.size && data[at] == 1.toByte()
    return prefixed && data[at + 1].toInt() and NAL_TYPE == NAL_SPS
}

private const val NAL_TYPE = 0x1F
private const val NAL_SPS = 7

/**
 * Which encoded pictures go to the laptop: at most three unacknowledged, and after one is left out only a keyframe,
 * since the pictures after it build on it. Not thread-safe: the share thread alone uses it.
 */
class ShareWindow {
    private val sent = HashMap<Int, Long>()
    private var next = 1

    /** True while nothing but a keyframe can be sent. */
    var needsKeyframe = true
        private set

    /** How long the last acknowledged picture took to be acknowledged, or [UNKNOWN_DELAY]. */
    var delayMs = UNKNOWN_DELAY
        private set

    val full: Boolean get() = sent.size >= WINDOW

    /** The sequence number to send this picture under, or null to leave it out. */
    fun take(
        key: Boolean,
        now: Long,
    ): Int? {
        if (full) {
            needsKeyframe = true
            return null
        }
        if (needsKeyframe && !key) return null
        needsKeyframe = false
        val seq = next++
        sent[seq] = now
        return seq
    }

    /** True when the encoder should now be asked for a keyframe. */
    fun acknowledge(
        seq: Int,
        now: Long,
    ): Boolean {
        val at = sent.remove(seq) ?: return false
        delayMs = (now - at).coerceIn(0L, UNKNOWN_DELAY - 1L).toInt()
        return needsKeyframe
    }

    /** The laptop asked for a keyframe, or the picture changed size. */
    fun restart() {
        needsKeyframe = true
    }

    companion object {
        const val UNKNOWN_DELAY = 0xFFFF
        private const val WINDOW = 3
    }
}
