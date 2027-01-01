package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.UnavailableReason

/**
 * What the laptop says about something it has its own switch for. [OFF] is only ever what the laptop said (TEXT 24).
 * A laptop that named its features but neither this one nor a reason cannot do it: [UNSUPPORTED]. With no connection,
 * or a laptop that named nothing (a player 2 phone hears nothing), it is [UNKNOWN] and the control reads as it always
 * did.
 */
enum class LaptopSwitch {
    ON,
    OFF,
    UNSUPPORTED,
    UNKNOWN,
    ;

    /** Whether a switch here stays shut: it cannot be turned on, and one already on can still go off. */
    fun shuts(checked: Boolean): Boolean = (this == OFF || this == UNSUPPORTED) && !checked

    companion object {
        /** Whether a surface or widget says [feature] is off on the laptop: only when told so. A lost link clears it. */
        fun saysOff(
            reasons: Map<String, UnavailableReason>,
            feature: Feature,
        ): Boolean = reasons[feature.token] == UnavailableReason.OFF

        fun of(
            connected: Boolean,
            features: Set<Feature>,
            reasons: Map<String, UnavailableReason>,
            feature: Feature,
        ): LaptopSwitch =
            when {
                !connected -> UNKNOWN
                feature in features -> ON
                reasons[feature.token] == UnavailableReason.OFF -> OFF
                reasons[feature.token] == UnavailableReason.UNSUPPORTED -> UNSUPPORTED
                features.isEmpty() -> UNKNOWN
                else -> UNSUPPORTED
            }

        /** The AI usage overlay's: on while either tool is named, off only when the laptop says so. */
        fun ai(
            connected: Boolean,
            features: Set<Feature>,
            reasons: Map<String, UnavailableReason>,
        ): LaptopSwitch {
            val tools = listOf(Feature.CLAUDE, Feature.CODEX).map { of(connected, features, reasons, it) }
            return when {
                ON in tools -> ON
                OFF in tools -> OFF
                else -> UNKNOWN
            }
        }
    }
}
