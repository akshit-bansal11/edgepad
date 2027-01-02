package me.akshitbansal.edgepad

import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.Frame

/**
 * Whether the remote panel ([RemoteActivity]) may send [frame]. Nothing goes while the phone is [locked] or while a
 * laptop's own press is on this phone ([laptopTouching]), except what lets go of something held on the laptop. That no
 * laptop is connected, or that this phone is only player 2, is [me.akshitbansal.edgepad.link.LinkHooks]'s to refuse.
 */
internal fun remoteAllows(
    frame: Frame,
    locked: Boolean,
    laptopTouching: Boolean,
): Boolean {
    val release =
        (frame is Frame.PointerButton && !frame.down) ||
            (frame is Frame.RunAction && frame.id == ActionId.APP_SWITCH_END.id)
    return release || (!locked && !laptopTouching)
}
