package me.akshitbansal.edgepad.link

import android.graphics.Bitmap
import me.akshitbansal.edgepad.link.blob.MediaIconStore
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.surface.Seek

/**
 * What the notification that keeps the links alive says: the laptop the screens are on, and how many more are
 * connected beside it. [reconnecting] is a link that dropped and is being won back, with nothing connected, where the
 * notification says so instead of vanishing. [sharing] says clipboard sharing is live with the laptop it names, which
 * is the only time it has anything to say about what a tap sends. [playing] and [app] are what plays on that laptop and
 * in which app, empty for nothing, [isPlaying] whether it plays rather than stands paused, [seekBack] and
 * [seekForward] the seconds of the two seek buttons, 0 while the laptop cannot seek what plays, and [cover] its
 * picture when the laptop sent one: the lock screen shows them. Data, so a notification is only rewritten when
 * this actually changed.
 */
data class LinkNotice(
    val name: String,
    val others: Int,
    val reconnecting: Boolean = false,
    val sharing: Boolean = false,
    val playing: String = "",
    val app: String = "",
    val cover: Bitmap? = null,
    val isPlaying: Boolean = false,
    val seekBack: Int = 0,
    val seekForward: Int = 0,
    val fromAway: Boolean = false,
)

/**
 * Keeps the notification true while no activity is there to: [refresh] reads the notice as it stands and hands it to
 * [show] only when it differs from [shown], the one last put up. The play position is no part of a notice, so it
 * rewrites nothing.
 */
class NoticeKeeper(
    private var shown: LinkNotice?,
    private val read: () -> LinkNotice?,
    private val show: (LinkNotice) -> Unit,
) {
    fun refresh() {
        val now = read() ?: return
        if (now == shown) return
        shown = now
        show(now)
    }
}

/**
 * The notice for [laptops], or null when none is connected and none is being won back, which is when the notification
 * goes away. [selected] is named when it is connected; when it is not, a connected laptop that is takes its place, so
 * the notification never names a laptop with no link. With none connected, a laptop with a retry on its way is named
 * as being reconnected to, until its attempts run out. [clipboard] is the Share clipboard setting.
 */
internal fun linkNotice(
    laptops: List<Laptop>,
    selected: Laptop?,
    clipboard: Boolean = false,
    seekBack: Int = Seek.DEFAULT_BACK,
    seekForward: Int = Seek.DEFAULT_FORWARD,
    remoteEnabled: Boolean = false,
): LinkNotice? {
    val live = laptops.filter { it.connected }
    val shown = live.firstOrNull { it === selected } ?: live.firstOrNull()
    if (shown == null) {
        val lost = laptops.filter(::beingWonBack)
        val back = lost.firstOrNull { it === selected } ?: lost.firstOrNull() ?: return null
        return LinkNotice(nameOf(back), 0, reconnecting = true)
    }
    val state = shown.state
    return LinkNotice(
        nameOf(shown),
        live.size - 1,
        sharing = clipboard && Feature.CLIPBOARD in state.features,
        playing = state.nowPlaying,
        app = state.app,
        cover = state.mediaIcons.get(MediaIconStore.ARTWORK),
        isPlaying = state.flag(ControlId.MEDIA_POSITION),
        seekBack = if (canSeek(state)) seekBack else 0,
        seekForward = if (canSeek(state)) seekForward else 0,
        fromAway = remoteEnabled && shown.isRemote,
    )
}

/** Whether what plays on the laptop can be moved in: it sent Feature.SEEK and the track has a timeline. */
internal fun canSeek(state: LaptopState): Boolean = Feature.SEEK in state.features && state.duration > 0

internal fun nameOf(laptop: Laptop): String = laptop.state.laptopName?.takeIf { it.isNotEmpty() } ?: laptop.name

/** Dropped on its own with an attempt under way or one on its timer, and with attempts left. */
private fun beingWonBack(laptop: Laptop): Boolean =
    laptop.reconnecting &&
        laptop.attempts < LaptopConnections.MAX_ATTEMPTS &&
        (laptop.link != null || laptop.retryTimer != null || laptop.networkWait)
