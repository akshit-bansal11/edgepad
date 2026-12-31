package me.akshitbansal.edgepad.video

/** What the arriving H.264 is written into. */
internal interface Movie {
    /** Makes the file from the stream's parameter sets; false when it cannot be made. */
    fun begin(
        sps: ByteArray,
        pps: ByteArray,
    ): Boolean

    /** One access unit, from [from] to the end of [data]; false when it could not be written. */
    fun write(
        data: ByteArray,
        from: Int,
        key: Boolean,
        us: Long,
    ): Boolean

    /** Closes the file, publishing it with [keep] and removing it without; false when nothing usable was left. */
    fun close(keep: Boolean): Boolean
}

/**
 * One recording of the frames as they arrive, with no second encoding. It waits for a keyframe that carries its
 * parameter sets; [end] may be called from any thread and any number of times, and answers the same each time.
 */
internal class Recording(
    private val movie: Movie,
) {
    enum class State { WAITING, WRITING, ENDED }

    enum class End { SAVED, EMPTY, FAILED }

    var state = State.WAITING
        private set

    private var result = End.EMPTY
    private var first = 0L
    private var last = -1L

    /** False once the recording is over because of the file, so that the screen can say so. */
    @Synchronized
    fun frame(
        data: ByteArray,
        from: Int,
        key: Boolean,
        us: Long,
    ): Boolean {
        if (state == State.ENDED) return result != End.FAILED
        if (state == State.WAITING) {
            val sets = (if (key) parameterSets(data, from) else null) ?: return true
            if (!movie.begin(sets.first, sets.second)) {
                movie.close(keep = false)
                finish(End.FAILED)
                return false
            }
            first = us
        }
        // The file's clock starts at its first picture and must only go forward.
        val at = maxOf(us - first, last + 1)
        if (!movie.write(data, from, key, at)) {
            // What is there is kept; a file with nothing in it is not.
            finish(if (movie.close(keep = state == State.WRITING)) End.SAVED else End.FAILED)
            return false
        }
        last = at
        state = State.WRITING
        return true
    }

    @Synchronized
    fun end(): End {
        if (state == State.ENDED) return result
        val wrote = state == State.WRITING
        val saved = movie.close(keep = wrote)
        finish(
            when {
                !wrote -> End.EMPTY
                saved -> End.SAVED
                else -> End.FAILED
            },
        )
        return result
    }

    private fun finish(how: End) {
        result = how
        state = State.ENDED
    }
}

private const val NAL_SPS = 7
private const val NAL_PPS = 8
private const val NAL_TYPE = 0x1F
private const val START = 3

/** The first SPS and PPS of an Annex B access unit, each behind a four-byte start code; null without both. */
internal fun parameterSets(
    data: ByteArray,
    from: Int,
): Pair<ByteArray, ByteArray>? {
    var sps: ByteArray? = null
    var pps: ByteArray? = null
    var at = startCode(data, from)
    while (at < data.size && (sps == null || pps == null)) {
        val begin = at + START
        val next = startCode(data, begin)
        // The zero before a four-byte start code belongs to that code, not to this unit.
        var end = next
        while (end > begin && data[end - 1] == 0.toByte()) end--
        if (end > begin) {
            val unit = byteArrayOf(0, 0, 0, 1) + data.copyOfRange(begin, end)
            when (data[begin].toInt() and NAL_TYPE) {
                NAL_SPS -> sps = unit
                NAL_PPS -> pps = unit
            }
        }
        at = next
    }
    val first = sps ?: return null
    val second = pps ?: return null
    return first to second
}

/** Where the next 00 00 01 starts, or the end of [data]. */
private fun startCode(
    data: ByteArray,
    from: Int,
): Int {
    for (i in from..data.size - START) {
        if (data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte()) return i
    }
    return data.size
}
