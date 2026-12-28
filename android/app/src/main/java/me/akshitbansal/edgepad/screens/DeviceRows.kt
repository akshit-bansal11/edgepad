package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.link.RowStatus
import me.akshitbansal.edgepad.link.Transport

/** The one button a laptop's row carries in Devices. */
enum class RowButton { OPEN_CONTROLS, MAKE_ACTIVE, CONNECT, PAIR_AGAIN, ANSWER, CANCEL }

/** What the three dots of a row can do. */
enum class RowAction { CONNECT, USE, DISCONNECT, FORGET }

/** One line of that menu; [transport] is the one [RowAction.USE] connects over. */
data class RowEntry(
    val action: RowAction,
    val transport: Transport? = null,
)

/** Pure: from what is known of a laptop to its row's button and menu. */
object DeviceRows {
    /**
     * [active] is the laptop the controls go to, [notPaired] says it refused this phone as unknown, and [reachable]
     * that there is a way to connect to it now. Null leaves the button's column empty.
     */
    fun button(
        status: RowStatus,
        active: Boolean,
        notPaired: Boolean,
        reachable: Boolean,
    ): RowButton? =
        when (status) {
            RowStatus.CONNECTED -> if (active) RowButton.OPEN_CONTROLS else RowButton.MAKE_ACTIVE
            RowStatus.ASKING -> RowButton.ANSWER
            RowStatus.CONNECTING, RowStatus.AWAITING, RowStatus.RECONNECTING -> RowButton.CANCEL
            RowStatus.FAILED -> if (notPaired) RowButton.PAIR_AGAIN else RowButton.CONNECT.takeIf { reachable }
            RowStatus.NONE, RowStatus.REMEMBERED -> RowButton.CONNECT.takeIf { reachable }
        }

    /**
     * The menu under the three dots: what [button] does not already offer. [reach] is every transport, [via] the one
     * in use, [busy] says a link is up or being tried and [known] that there is something to forget.
     */
    fun menu(
        button: RowButton?,
        reach: List<Transport>,
        via: Transport?,
        busy: Boolean,
        known: Boolean,
    ): List<RowEntry> =
        buildList {
            if (button == RowButton.PAIR_AGAIN && via != null) add(RowEntry(RowAction.CONNECT, via))
            reach.filter { it != via }.forEach { add(RowEntry(RowAction.USE, it)) }
            if (busy && button != RowButton.CANCEL) add(RowEntry(RowAction.DISCONNECT))
            if (known) add(RowEntry(RowAction.FORGET))
        }
}
