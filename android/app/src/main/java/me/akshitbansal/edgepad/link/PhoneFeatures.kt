package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind

/**
 * TEXT 49 PHONE_FEATURES: what this phone names, sent after each handshake on every kind of link, and again when
 * phonenotify comes or goes (a laptop takes the latest as the whole set). A feature both
 * ends name is in force ([on]); a laptop that never hears the frame treats this phone as an old one. A later feature
 * adds its token here, and nowhere else.
 */
object PhoneFeatures {
    private val always =
        setOf(
            Feature.BIG_FILES,
            Feature.MACRO_LIST,
            Feature.FOLDERS,
            Feature.AUTO_LOCK,
            Feature.WAKE,
            Feature.XFER_STOP,
        )

    /**
     * Whether this phone names phonenotify: Send phone notifications to laptop is on and notification access is
     * granted. The activity sets it, and sends [frame] again to every connected laptop when it changes.
     */
    @Volatile
    var phoneNotify = false

    /** Whether this phone names textbox: Open the keyboard on text boxes is on. Set and resent as [phoneNotify] is. */
    @Volatile
    var textBox = false

    private val named: Set<Feature>
        get() {
            val notify = if (phoneNotify) always + Feature.PHONE_NOTIFY else always
            return if (textBox) notify + Feature.TEXT_BOX else notify
        }

    fun frame(): Frame = TextKind.PHONE_FEATURES.frame(named.joinToString("/") { it.token })

    /** Whether [feature] is in force with a laptop that named [laptop] in its TEXT 9. */
    fun on(
        feature: Feature,
        laptop: Set<Feature>,
    ): Boolean = feature in named && feature in laptop
}
