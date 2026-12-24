package me.akshitbansal.edgepad.screens

/** Turns what a speech recogniser heard into the sentence the user meant, before it lands in the Type text box. */
object SpeechTidy {
    private const val ENDINGS = ".?!…。？！؟।\n"

    // The full stop added at the end is English punctuation: it follows a Latin letter only, so dictation in another
    // script keeps what the recogniser wrote.
    private fun endsInLatinLetter(text: String): Boolean {
        val last = text.codePointBefore(text.length)
        return Character.isLetter(last) && Character.UnicodeScript.of(last) == Character.UnicodeScript.LATIN
    }

    private val spaces = Regex("\\s+")

    // A recogniser that punctuates may have put a mark beside the spoken one: that one goes with it. A line break keeps
    // the mark before it.
    private val marks =
        Regex(
            "(?: ?[,.?!]? ?\\b(comma|full stop|question mark|exclamation mark)| ?\\b(new line|newline))\\b[,.?!]?",
            RegexOption.IGNORE_CASE,
        )
    private val sentenceStart = Regex("(^|[.?!]\\s+|\n)(\\p{L})")

    private val spoken =
        mapOf(
            "comma" to ",",
            "full stop" to ".",
            "question mark" to "?",
            "exclamation mark" to "!",
            "new line" to "\n",
            "newline" to "\n",
        )

    /**
     * English only. Collapses spaces, swaps the spoken marks (comma, full stop, question mark,
     * exclamation mark, new line) for the mark itself and drops the space before it, capitalises the first letter
     * and the first letter after `.`, `?`, `!` and a line break, and ends the text with `.` when it ends in a Latin
     * letter and not in a mark already. Marks are matched as whole words, ignoring case, and "full stop" is replaced
     * everywhere it appears, including in a sentence about full stops. Blank input stays blank.
     */
    fun tidy(text: String): String {
        val heard = text.trim().replace(spaces, " ")
        if (heard.isEmpty()) return ""
        val marked =
            heard
                .replace(marks) { spoken.getValue(it.groupValues[1].ifEmpty { it.groupValues[2] }.lowercase()) }
                .replace("\n ", "\n")
        val capitalised = marked.replace(sentenceStart) { it.groupValues[1] + it.groupValues[2].uppercase() }
        val needsStop = capitalised.last() !in ENDINGS && endsInLatinLetter(capitalised)
        return if (needsStop) "$capitalised." else capitalised
    }
}
