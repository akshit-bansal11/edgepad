package me.akshitbansal.edgepad.screens

/** Turns what a speech recogniser heard into the sentence the user meant, before it lands in the Type text box. */
object SpeechTidy {
    private const val ENDINGS = ".?!\n"

    private val spaces = Regex("\\s+")
    private val marks =
        Regex(
            " ?\\b(comma|full stop|period|question mark|exclamation mark|new line|newline)\\b",
            RegexOption.IGNORE_CASE,
        )
    private val sentenceStart = Regex("(^|[.?!]\\s+|\n)(\\p{L})")

    private val spoken =
        mapOf(
            "comma" to ",",
            "full stop" to ".",
            "period" to ".",
            "question mark" to "?",
            "exclamation mark" to "!",
            "new line" to "\n",
            "newline" to "\n",
        )

    /**
     * English only. Collapses spaces, swaps the spoken marks (comma, full stop, period, question mark,
     * exclamation mark, new line) for the mark itself and drops the space before it, capitalises the first letter
     * and the first letter after `.`, `?`, `!` and a line break, and ends the text with `.` unless it already ends
     * in `.`, `?`, `!` or a line break. Marks are matched as whole words, ignoring case, and "full stop" is replaced
     * everywhere it appears, including in a sentence about full stops. Blank input stays blank.
     */
    fun tidy(text: String): String {
        val heard = text.trim().replace(spaces, " ")
        if (heard.isEmpty()) return ""
        val marked =
            heard
                .replace(marks) { spoken.getValue(it.groupValues[1].lowercase()) }
                .replace("\n ", "\n")
        val capitalised = marked.replace(sentenceStart) { it.groupValues[1] + it.groupValues[2].uppercase() }
        return if (capitalised.last() in ENDINGS) capitalised else "$capitalised."
    }
}
