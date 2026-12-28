package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.link.RowStatus
import me.akshitbansal.edgepad.link.Transport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceRowsTest {
    private fun button(
        status: RowStatus,
        active: Boolean = false,
        notPaired: Boolean = false,
        reachable: Boolean = true,
    ) = DeviceRows.button(status, active, notPaired, reachable)

    @Test
    fun eachStateHasItsOneButton() {
        assertEquals(RowButton.OPEN_CONTROLS, button(RowStatus.CONNECTED, active = true))
        assertEquals(RowButton.MAKE_ACTIVE, button(RowStatus.CONNECTED))
        assertEquals(RowButton.CONNECT, button(RowStatus.NONE))
        assertEquals(RowButton.CONNECT, button(RowStatus.REMEMBERED))
        assertEquals(RowButton.CONNECT, button(RowStatus.FAILED))
        assertEquals(RowButton.PAIR_AGAIN, button(RowStatus.FAILED, notPaired = true))
        assertEquals(RowButton.ANSWER, button(RowStatus.ASKING))
        assertEquals(RowButton.CANCEL, button(RowStatus.CONNECTING))
        assertEquals(RowButton.CANCEL, button(RowStatus.AWAITING))
        assertEquals(RowButton.CANCEL, button(RowStatus.RECONNECTING))
        assertNull(button(RowStatus.NONE, reachable = false))
    }

    @Test
    fun theMenuHoldsTheOtherTransportDisconnectAndForget() {
        val reach = listOf(Transport.BLUETOOTH, Transport.WIFI)
        assertEquals(
            listOf(
                RowEntry(RowAction.USE, Transport.BLUETOOTH),
                RowEntry(RowAction.DISCONNECT),
                RowEntry(RowAction.FORGET),
            ),
            DeviceRows.menu(RowButton.OPEN_CONTROLS, reach, Transport.WIFI, busy = true, known = true),
        )
    }

    @Test
    fun theMenuDoesNotRepeatCancelAndKeepsConnectBesidePairAgain() {
        val reach = listOf(Transport.WIFI)
        assertEquals(
            listOf(RowEntry(RowAction.FORGET)),
            DeviceRows.menu(RowButton.CANCEL, reach, Transport.WIFI, busy = true, known = true),
        )
        assertEquals(
            listOf(RowEntry(RowAction.CONNECT, Transport.WIFI)),
            DeviceRows.menu(RowButton.PAIR_AGAIN, reach, Transport.WIFI, busy = false, known = false),
        )
    }
}
