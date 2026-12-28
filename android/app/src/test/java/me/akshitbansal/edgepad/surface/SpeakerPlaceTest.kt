package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.surface.SpeakerPlace.Side
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeakerPlaceTest {
    private val perLetter = { s: String -> s.length * 10f }

    @Test
    fun sidewaysItStandsTowardTheMiddle() {
        for (y in listOf("top", "bottom")) {
            assertEquals(y, Side.RIGHT, SpeakerPlace.side(80f, 800f, 360f))
            assertEquals(y, Side.LEFT, SpeakerPlace.side(720f, 800f, 360f))
        }
    }

    @Test
    fun uprightItGoesUnderInEveryCorner() {
        assertEquals(Side.UNDER, SpeakerPlace.side(80f, 360f, 800f))
        assertEquals(Side.UNDER, SpeakerPlace.side(280f, 360f, 800f))
    }

    @Test
    fun theRoomEndsAtWhatStandsAheadInItsBand() {
        val blocks = floatArrayOf(300f, 0f, 500f, 100f)
        assertEquals(190f, SpeakerPlace.room(100f, true, 50f, 90f, 800f, 10f, blocks), 0f)
        assertEquals(190f, SpeakerPlace.room(700f, false, 50f, 90f, 800f, 10f, blocks), 0f)
        assertEquals(690f, SpeakerPlace.room(100f, true, 100f, 140f, 800f, 10f, blocks), 0f)
        assertEquals(0f, SpeakerPlace.room(400f, true, 50f, 90f, 800f, 10f, blocks), 0f)
    }

    @Test
    fun aLongNameBreaksAtASpaceBeforeItIsCut() {
        assertEquals(listOf("Sony"), SpeakerPlace.lines("Sony", 100f, 100f, perLetter))
        assertEquals(listOf("Sony", "WH-1000XM5"), SpeakerPlace.lines("Sony WH-1000XM5", 100f, 100f, perLetter))
        assertEquals(listOf("Sony", "WH-10…"), SpeakerPlace.lines("Sony WH-1000XM5", 60f, 60f, perLetter))
    }
}
