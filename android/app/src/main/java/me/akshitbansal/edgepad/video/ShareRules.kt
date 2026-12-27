package me.akshitbansal.edgepad.video

/** The longest side sent, whatever the laptop asks for. */
const val LONG_SIDE = 1920

/** What an encoder that will not start at [LONG_SIDE] is tried at. */
const val SMALL_LONG_SIDE = 1280
private const val MIN_SIDE = 160

/**
 * The size to encode a [width] by [height] screen at: never scaled up, its long side inside the longer of [maxWidth]
 * and [maxHeight] and inside [longSide], its short side inside the shorter. The laptop takes its box either way up, so
 * an upright phone is not squeezed into the height of a wide one. Each side is rounded down to what the encoder takes
 * and is at least [MIN_SIDE].
 */
fun shareSize(
    width: Int,
    height: Int,
    maxWidth: Int,
    maxHeight: Int,
    alignWidth: Int,
    alignHeight: Int,
    longSide: Int = LONG_SIDE,
): Pair<Int, Int> {
    val scale =
        minOf(
            1f,
            minOf(maxOf(maxWidth, maxHeight), longSide).toFloat() / maxOf(width, height),
            minOf(maxWidth, maxHeight).toFloat() / minOf(width, height),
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

/**
 * The encoder's bit rate: it steps down when a picture has to wait for the link and back up once none has for a
 * while. Each call says the rate to change to, or null to leave it. Not thread-safe: the share thread alone uses it.
 */
class ShareRate {
    var bitsPerSecond = MAX
        private set

    private var changedAt = -DOWN_EVERY_MS
    private var waitedAt = 0L

    /** A picture found no room. */
    fun waited(now: Long): Int? {
        waitedAt = now
        if (now - changedAt < DOWN_EVERY_MS) return null
        return change(maxOf(MIN, bitsPerSecond / 4 * 3), now)
    }

    /** A picture left at once. */
    fun sent(now: Long): Int? {
        if (now - waitedAt < UP_AFTER_MS || now - changedAt < UP_AFTER_MS) return null
        return change(minOf(MAX, bitsPerSecond / 4 * 5), now)
    }

    private fun change(
        to: Int,
        now: Long,
    ): Int? {
        if (to == bitsPerSecond) return null
        bitsPerSecond = to
        changedAt = now
        return to
    }

    companion object {
        const val MAX = 10_000_000
        const val MIN = 2_000_000
        private const val DOWN_EVERY_MS = 1_000L
        private const val UP_AFTER_MS = 5_000L
    }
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
 * Which encoded pictures go to the laptop: at most [size] unacknowledged, and after one is left out only a keyframe,
 * since the pictures after it build on it. Not thread-safe: the share thread alone uses it.
 */
class ShareWindow {
    var size = 3

    private val sent = HashMap<Int, Long>()
    private var next = 1

    /** True while nothing but a keyframe can be sent. */
    var needsKeyframe = true
        private set

    /** How long the last acknowledged picture took to be acknowledged, or [UNKNOWN_DELAY]. */
    var delayMs = UNKNOWN_DELAY
        private set

    val unacknowledged: Int get() = sent.size

    val full: Boolean get() = unacknowledged >= size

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
    }
}
