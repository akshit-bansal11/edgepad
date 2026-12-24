package me.akshitbansal.edgepad.link.xfer

import org.junit.Assert.assertEquals
import org.junit.Test

class SendAgainTest {
    private var now = 0L
    private val sent = mutableListOf<String>()

    private fun run(
        next: (String) -> String?,
        cancelled: Boolean = false,
        send: (String) -> XferCode = { XferCode.SAVED },
    ) = sendAgain(
        first = "first",
        next = next,
        send = {
            sent += it
            send(it)
        },
        cancelled = { cancelled },
        waitMs = 1_000,
        clock = { now },
        pause = { now += it },
    )

    @Test
    fun theFileGoesAgainOnTheNextLink() {
        assertEquals(XferCode.SAVED, run(next = { if (now < 500) null else "second" }))
        assertEquals(listOf("second"), sent)
    }

    @Test
    fun aSecondCutStillWaitsForTheTruth() {
        val code =
            run(next = { if (it == "first") "second" else "third" }) {
                if (it == "second") XferCode.SESSION_ENDED else XferCode.SAVED
            }
        assertEquals(XferCode.SAVED, code)
        assertEquals(listOf("second", "third"), sent)
    }

    @Test
    fun withNoNextLinkItFailsAsBefore() {
        assertEquals(XferCode.SESSION_ENDED, run(next = { null }))
        assertEquals(1_000, now)
    }

    @Test
    fun aStopEndsTheWait() {
        assertEquals(XferCode.CANCELLED, run(next = { null }, cancelled = true))
    }

    @Test
    fun aStopAsTheLinkComesBackSendsNothingMore() {
        assertEquals(XferCode.CANCELLED, run(next = { "second" }, cancelled = true))
        assertEquals(emptyList<String>(), sent)
    }
}
