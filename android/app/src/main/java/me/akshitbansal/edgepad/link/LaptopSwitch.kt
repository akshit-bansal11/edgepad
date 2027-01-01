package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.UnavailableReason

/**
 * What the laptop says about something it has its own switch for. [OFF] and [UNSUPPORTED] are only ever what the laptop
 * said (TEXT 24): with no connection, or a laptop that said nothing (a player 2 phone hears nothing), it is [UNKNOWN]
 * and the control reads as it always did.
 */
enum class LaptopSwitch {
    ON,
    OFF,
    UNSUPPORTED,
    UNKNOWN,
    ;

    companion object {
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
                else -> UNKNOWN
            }
    }
}
