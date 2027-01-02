package me.akshitbansal.edgepad.surface

/**
 * Where the speaker's name goes by the volume dial's number. Pure, so a test can check the side, the room and the
 * two lines. The dial's place on the screen decides the side, never the language's direction.
 */
internal object SpeakerPlace {
    enum class Side { RIGHT, LEFT, UNDER }

    const val WIDEST_NUMBER = "100"
    private const val ELLIPSIS = "…"

    /**
     * The text kept clear beside the speaker's name for what the dial shows now: as many zeros as a digit count has,
     * [widest] when empty, else [number] itself (such as the word for muted).
     */
    fun reserve(
        number: String,
        widest: String = WIDEST_NUMBER,
    ): String =
        when {
            number.isEmpty() -> widest
            allDigits(number) -> "0".repeat(number.length)
            else -> number
        }

    /** Whether [text] is non-empty and every character is an ASCII digit. */
    fun allDigits(text: String): Boolean {
        if (text.isEmpty()) return false
        for (i in text.indices) {
            if (text[i] !in '0'..'9') return false
        }
        return true
    }

    /** Toward the middle of a surface wider than tall; upright there is no room beside the number. */
    fun side(
        x: Float,
        width: Float,
        height: Float,
    ): Side =
        when {
            height > width -> Side.UNDER
            x < width / 2 -> Side.RIGHT
            else -> Side.LEFT
        }

    /**
     * The free width from [start] going right when [toRight], else left, between [top] and [bottom]: up to the edge
     * of a surface [width] wide or the first of [blocks] (left, top, right, bottom each), less [margin].
     */
    fun room(
        start: Float,
        toRight: Boolean,
        top: Float,
        bottom: Float,
        width: Float,
        margin: Float,
        blocks: FloatArray,
    ): Float {
        var free = if (toRight) width - start else start
        for (i in 0 until blocks.size / 4) {
            val left = blocks[4 * i]
            val upper = blocks[4 * i + 1]
            val right = blocks[4 * i + 2]
            val lower = blocks[4 * i + 3]
            if (right <= left || upper >= bottom || lower <= top) continue
            val ahead = if (toRight) right > start else left < start
            if (ahead) free = minOf(free, if (toRight) left - start else start - right)
        }
        return maxOf(0f, free - margin)
    }

    /**
     * [name] on one line, or two broken at a space: the first as many whole words as [first] holds, the rest under
     * them in [second]. A line that still does not fit ends with an ellipsis.
     */
    fun lines(
        name: String,
        first: Float,
        second: Float,
        measure: (String) -> Float,
    ): List<String> {
        if (measure(name) <= first) return listOf(name)
        val words = name.split(' ').filter { it.isNotEmpty() }
        var taken = 1
        while (taken < words.size && measure(words.take(taken + 1).joinToString(" ")) <= first) taken++
        val head = cut(words.take(taken).joinToString(" "), first, measure)
        val rest = words.drop(taken).joinToString(" ")
        return if (rest.isEmpty()) listOf(head) else listOf(head, cut(rest, second, measure))
    }

    private fun cut(
        text: String,
        room: Float,
        measure: (String) -> Float,
    ): String {
        if (measure(text) <= room) return text
        var keep = text.length
        while (keep > 0 && measure(text.take(keep).trimEnd() + ELLIPSIS) > room) keep--
        return if (keep == 0) "" else text.take(keep).trimEnd() + ELLIPSIS
    }
}

/** The speaker's name as laid out for one dial: its lines, its box, and which side of the number it stands. */
internal class SpeakerText(
    val lines: List<String>,
    val side: SpeakerPlace.Side,
    val box: FloatArray,
)
