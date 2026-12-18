package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind

/**
 * TEXT 49 PHONE_FEATURES: what this phone names, sent once after each handshake on every kind of link. A feature both
 * ends name is in force ([on]); a laptop that never hears the frame treats this phone as an old one. A later feature
 * adds its token here, and nowhere else.
 */
object PhoneFeatures {
    private val named = setOf(Feature.BIG_FILES, Feature.MACRO_LIST)

    fun frame(): Frame = TextKind.PHONE_FEATURES.frame(named.joinToString("/") { it.token })

    /** Whether [feature] is in force with a laptop that named [laptop] in its TEXT 9. */
    fun on(
        feature: Feature,
        laptop: Set<Feature>,
    ): Boolean = feature in named && feature in laptop
}
