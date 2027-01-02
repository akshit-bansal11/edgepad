package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.surface.Seek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Which buttons the notification carries. */
class NoticeActionsTest {
    @Test
    fun withoutSeekingTheVolumeStaysBesidePlay() {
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
        assertEquals(listOf(NoticeAction.MUTE, NoticeAction.REMOTE), noticeRow(LinkNotice("Desk", 0)))
    }

    @Test
    fun seekingTakesThePlacesBesidePlayAndTheVolumeMovesToTheRow() {
        val notice = LinkNotice("Desk", 0, seekBack = 10, seekForward = 30)
        assertEquals(
            listOf(NoticeAction.SEEK_BACK, NoticeAction.PLAY_PAUSE, NoticeAction.SEEK_FORWARD),
            noticeActions(notice).take(3),
        )
        assertEquals(
            listOf(NoticeAction.VOLUME_DOWN, NoticeAction.MUTE, NoticeAction.VOLUME_UP, NoticeAction.REMOTE),
            noticeRow(notice),
        )
    }

    @Test
    fun theSeekButtonsSendThePersonsSeconds() {
        assertEquals(Seek.frame(-15), NoticeAction.SEEK_BACK.frame(15, 45))
        assertEquals(Seek.frame(45), NoticeAction.SEEK_FORWARD.frame(15, 45))
    }

    @Test
    fun playingShowsPause() {
        val playing = LinkNotice("Desk", 0, playing = "Song", isPlaying = true)
        assertEquals(R.drawable.ic_notice_pause, NoticeAction.PLAY_PAUSE.icon(playing))
        assertEquals(R.string.notice_pause, NoticeAction.PLAY_PAUSE.label(playing))
    }

    @Test
    fun pausedAndNothingPlayingShowPlay() {
        for (notice in listOf(LinkNotice("Desk", 0, playing = "Song"), LinkNotice("Desk", 0))) {
            assertEquals(R.drawable.ic_notice_play, NoticeAction.PLAY_PAUSE.icon(notice))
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
        assertEquals(emptyList<NoticeAction>(), noticeRow(LinkNotice("Desk", 0, reconnecting = true)))
    }
}
