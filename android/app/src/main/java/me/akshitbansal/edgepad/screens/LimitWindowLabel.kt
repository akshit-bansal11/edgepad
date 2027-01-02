package me.akshitbansal.edgepad.screens

import android.content.Context
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.link.LimitEntry
import me.akshitbansal.edgepad.link.LimitWindow
import me.akshitbansal.edgepad.surface.latinString

/** How a limit window is named: which string, and what goes in it. The screen turns the key into a resource. */
data class LimitLabel(
    val key: Key,
    val number: Int = 0,
    val text: String = "",
) {
    enum class Key {
        WEEK,
        MONTH,
        CREDITS,
        CONTEXT,
        MINUTES,
        HOURS,
        DAYS,
        TEXT,
    }
}

/** Pure, with no Context, so a table can test it. */
object LimitWindowLabel {
    private const val WEEK = 10_080
    private const val MONTH = 43_200
    private const val HOUR = 60
    private const val DAY = 1_440
    private const val SPEND_LIMIT = "spend_limit"
    private const val MODEL_WEEK = "seven_day_"

    /** Whether [window] is the extra-usage credits limit Claude Code reports as `spend_limit`. */
    fun isCredits(window: LimitWindow): Boolean = window is LimitWindow.Named && window.name == SPEND_LIMIT

    /**
     * A model's own weekly limit: Claude Code names it `seven_day_<model>`, and the label is that model name as it
     * gave it, first letter up and underscores as spaces (`seven_day_fable` is Fable). Anything else is its name.
     */
    fun modelName(name: String): String =
        name
            .removePrefix(MODEL_WEEK)
            .replace('_', ' ')
            .trim()
            .replaceFirstChar { it.uppercaseChar() }

    fun of(window: LimitWindow): LimitLabel =
        when (window) {
            LimitWindow.Context -> {
                LimitLabel(LimitLabel.Key.CONTEXT)
            }

            is LimitWindow.Named -> {
                when {
                    window.name == SPEND_LIMIT -> {
                        LimitLabel(LimitLabel.Key.CREDITS)
                    }

                    window.name.startsWith(MODEL_WEEK) && window.name.length > MODEL_WEEK.length -> {
                        LimitLabel(LimitLabel.Key.TEXT, text = modelName(window.name))
                    }

                    else -> {
                        LimitLabel(LimitLabel.Key.TEXT, text = window.name)
                    }
                }
            }

            is LimitWindow.Minutes -> {
                when (window.minutes) {
                    WEEK -> LimitLabel(LimitLabel.Key.WEEK)
                    MONTH -> LimitLabel(LimitLabel.Key.MONTH)
                    else -> duration(window.minutes)
                }
            }
        }

    /** Shortest window first, then the named limits (the credits last of them), then the context. */
    val shortestFirst: Comparator<LimitEntry> =
        compareBy<LimitEntry> {
            when {
                it.window is LimitWindow.Minutes -> 0
                isCredits(it.window) -> 2
                it.window is LimitWindow.Named -> 1
                else -> 3
            }
        }.thenBy { (it.window as? LimitWindow.Minutes)?.minutes ?: 0 }

    /** A length of time: minutes under an hour, hours under a day, else days. */
    fun duration(minutes: Int): LimitLabel =
        when {
            minutes < HOUR -> LimitLabel(LimitLabel.Key.MINUTES, minutes)
            minutes < DAY -> LimitLabel(LimitLabel.Key.HOURS, minutes / HOUR)
            else -> LimitLabel(LimitLabel.Key.DAYS, minutes / DAY)
        }

    /** The time left: days from a day up, hours from an hour up, and minutes. A zero among them stays. */
    fun left(minutes: Int): List<LimitLabel> =
        listOfNotNull(
            LimitLabel(LimitLabel.Key.DAYS, minutes / DAY).takeIf { minutes >= DAY },
            LimitLabel(LimitLabel.Key.HOURS, minutes % DAY / HOUR).takeIf { minutes >= HOUR },
            LimitLabel(LimitLabel.Key.MINUTES, minutes % HOUR),
        )
}

/** [minutes] left until a reset, in words: "2 d 3 h 15 min". */
fun timeLeft(
    context: Context,
    minutes: Long,
): String =
    LimitWindowLabel
        .left(minutes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        .joinToString(" ") { it.words(context) }

/** The words for a label, from the app's strings. */
fun LimitLabel.words(context: Context): String =
    when (key) {
        LimitLabel.Key.WEEK -> context.getString(R.string.ai_win_week)
        LimitLabel.Key.MONTH -> context.getString(R.string.ai_win_month)
        LimitLabel.Key.CREDITS -> context.getString(R.string.ai_win_credits)
        LimitLabel.Key.CONTEXT -> context.getString(R.string.ai_ctx)
        LimitLabel.Key.MINUTES -> context.latinString(R.string.dur_min, number)
        LimitLabel.Key.HOURS -> context.latinString(R.string.dur_hr, number)
        LimitLabel.Key.DAYS -> context.latinString(R.string.dur_day, number)
        LimitLabel.Key.TEXT -> text
    }
