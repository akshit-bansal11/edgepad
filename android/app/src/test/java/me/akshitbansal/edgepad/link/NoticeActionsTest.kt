package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Which buttons the notification carries. */
class NoticeActionsTest {
    @Test
    fun connectedHasFiveInOrder() {
        assertEquals(
            listOf(
                NoticeAction.VOLUME_DOWN,
                NoticeAction.PLAY_PAUSE,
                NoticeAction.VOLUME_UP,
                NoticeAction.SEND_COPIED,
                NoticeAction.DISCONNECT,
            ),
            noticeActions(LinkNotice("Desk", 0)),
        )
    }

    @Test
    fun playingShowsPause() {
        val playing = LinkNotice("Desk", 0, playing = "Song", isPlaying = true)
        assertEquals(R.drawable.ic_pause, NoticeAction.PLAY_PAUSE.icon(playing))
        assertEquals(R.string.notice_pause, NoticeAction.PLAY_PAUSE.label(playing))
    }

    @Test
    fun pausedAndNothingPlayingShowPlay() {
        for (notice in listOf(LinkNotice("Desk", 0, playing = "Song"), LinkNotice("Desk", 0))) {
            assertEquals(R.drawable.ic_media_play, NoticeAction.PLAY_PAUSE.icon(notice))
            assertEquals(R.string.notice_play, NoticeAction.PLAY_PAUSE.label(notice))
        }
    }

    /** The notification is rewritten only when the notice differs, so the flag alone must make it differ. */
    @Test
    fun thePlayFlagAloneChangesTheNotice() {
        val paused = LinkNotice("Desk", 0, playing = "Song")
        assertNotEquals(paused, paused.copy(isPlaying = true))
    }

    @Test
    fun reconnectingHasOnlyDisconnect() {
        assertEquals(listOf(NoticeAction.DISCONNECT), noticeActions(LinkNotice("Desk", 0, reconnecting = true)))
    }
}
