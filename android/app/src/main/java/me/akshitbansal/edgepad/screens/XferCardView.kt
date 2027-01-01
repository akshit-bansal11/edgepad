package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.text.StaticLayout
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.xfer.Transfers
import me.akshitbansal.edgepad.link.xfer.XferFailure
import me.akshitbansal.edgepad.link.xfer.XferPhase
import me.akshitbansal.edgepad.link.xfer.XferSnapshot
import me.akshitbansal.edgepad.link.xfer.batchTitle
import me.akshitbansal.edgepad.link.xfer.middleTruncated
import me.akshitbansal.edgepad.link.xfer.openReceivedFolder

/** What the card's title says, from the snapshot alone. */
enum class CardTitle { RUNNING_SEND, RUNNING_RECEIVE, DONE_ALL, DONE_SOME, FAILED_ONE, FAILED_MANY }

/** Which title the transfer card shows for [s]: running one way, or how the batch ended. */
internal fun titleKind(s: XferSnapshot): CardTitle =
    when {
        !s.settled -> if (s.sending) CardTitle.RUNNING_SEND else CardTitle.RUNNING_RECEIVE
        s.failed.isEmpty() -> CardTitle.DONE_ALL
        s.done > 0 -> CardTitle.DONE_SOME
        s.failed.size == 1 -> CardTitle.FAILED_ONE
        else -> CardTitle.FAILED_MANY
    }

/**
 * Which buttons the card shows: [hold] is Pause or Resume, [resume] says it reads Resume, [stop] and
 * [retry] as named.
 */
internal data class CardButtons(
    val hold: Boolean,
    val resume: Boolean,
    val stop: Boolean,
    val retry: Boolean,
    val open: Boolean = false,
)

/** The one short line that says why a file did not go. */
internal fun reasonOf(why: XferFailure): Int =
    when (why) {
        XferFailure.REFUSED -> R.string.xfer_why_refused
        XferFailure.DAMAGED -> R.string.xfer_why_damaged
        XferFailure.WRITE_FAILED -> R.string.xfer_why_write_failed
        XferFailure.BUSY -> R.string.xfer_why_busy
        XferFailure.TIMED_OUT -> R.string.xfer_why_timed_out
        XferFailure.LINK_LOST -> R.string.xfer_why_link_lost
        XferFailure.UNREADABLE -> R.string.xfer_why_unreadable
        XferFailure.TOO_BIG -> R.string.xfer_why_too_big
        XferFailure.CANCELLED, XferFailure.STOPPED -> R.string.xfer_why_cancelled
        XferFailure.NOT_SENT -> R.string.xfer_why_not_sent
    }

/**
 * [title] with the file [name] in it cut further in its middle until the whole [fits], keeping the extension and every
 * word around it. A title that still does not fit with the shortest name is left to take more lines.
 */
internal fun fittedTitle(
    title: String,
    name: String,
    fits: (String) -> Boolean,
): String {
    val shown = middleTruncated(name)
    if (name.isEmpty() || shown !in title) return title
    var max = shown.length
    var fitted = title
    while (!fits(fitted) && max > SHORTEST_NAME) {
        max--
        fitted = title.replace(shown, middleTruncated(name, max))
    }
    return fitted
}

private const val TITLE_LINES = 2
private const val SHORTEST_NAME = 8

/** Whether the figures start with "file 2 of 5": a batch of several files, one of them begun. */
internal fun showsCount(s: XferSnapshot) = s.total > 1 && s.index > 0

/** Which of the card's buttons show for [s]: Pause or Resume and Stop while it runs, Retry once a send has failures. */
internal fun buttonsOf(
    s: XferSnapshot,
    canRetry: Boolean = true,
): CardButtons {
    val running = !s.settled
    // A file too big stays too big, so a batch of only those offers nothing.
    val retry = !running && s.sending && canRetry && s.failed.any { it.why != XferFailure.TOO_BIG }
    val open = !running && !s.sending && s.savedTop != null
    // The laptop's hold is the laptop's to lift: the protocol has no word for it, so no button offers to.
    val hold = running && (!s.paused || s.heldHere)
    return CardButtons(hold, running && s.paused, running, retry, open)
}

/**
 * The small card of the batch of files moving: a file icon, the file's name, a line of figures, a thin bar while it
 * moves, and three buttons: Pause or Resume, Stop, and Close, which only hides the card. After the end only Close (and
 * Try again after a failed send) is left. Its views are made once; [bind] only sets text, visibility and the bar.
 */
class XferCardView(
    private val ui: Ui,
    onCancel: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) : LinearLayout(ui.context) {
    /** Android lint requires a (Context) constructor on every custom View; nothing inflates this one. */
    constructor(context: Context) : this(Ui(context), {}, {}, {}, {}, {})

    private val p = ui.palette
    private val icon =
        ImageView(ui.context).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

    // No line limit and no ellipsis: onMeasure shortens the name instead, so the words after it are never cut.
    private val line = ui.text("", Type.VALUE, p.ink, face = Type.bold)
    private var title = ""
    private var titleName = ""
    private var fittedWidth = 0
    private val detail =
        // Wraps to a second line at a large font scale rather than cutting the figures.
        ui.text("", Type.MICRO, p.dim)
    private val fillShape = ui.rounded(p.accent, BAR_DP / 2)
    private val fill = ClipDrawable(fillShape, Gravity.START, ClipDrawable.HORIZONTAL)
    private val bar =
        FrameLayout(ui.context).apply {
            // The faint empty part barely shows on the card: an outline gives the bar's whole length.
            background = ui.rounded(p.faint, BAR_DP / 2).apply { setStroke(ui.dp(Space.HAIR), p.track) }
            addView(View(ui.context).apply { background = fill }, matchBoth())
        }
    private val retry = ui.button(ui.string(R.string.xfer_retry), Ui.Style.QUIET, onRetry)
    private var savedTop = ""
    private val open =
        ui.button(ui.string(R.string.xfer_open_folder), Ui.Style.QUIET) { openReceivedFolder(ui.context, savedTop) }
    private var held = false
    private val pause =
        iconButton(ui.context.tinted(R.drawable.ic_pause, p.ink), ICON_DP) { if (held) onResume() else onPause() }

    // Stop asks first, in the card: the first tap arms it, the second within [CONFIRM_MS] ends the transfer.
    private val guard = ConfirmTap()
    private var shown: XferSnapshot? = null
    private val disarm = Runnable { disarmStop() }
    private val stop: ImageView =
        iconButton(ui.context.tinted(R.drawable.ic_stop, p.danger), STOP_DP, ui.string(R.string.xfer_stop)) {
            stopTapped(onCancel)
        }
    private val close =
        iconButton(ui.context.tinted(R.drawable.ic_close, p.ink), ICON_DP, ui.string(R.string.xfer_close)) { onClose() }

    private var lastKind: CardTitle? = null
    private var lastHeld: Boolean? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = ui.rounded(p.popover, Space.CARD_RADIUS)
        elevation = ui.dp(ELEVATION_DP).toFloat()
        setPaddingRelative(ui.dp(PAD_START_DP), ui.dp(Space.M), ui.dp(Space.XS), ui.dp(Space.M))
        accessibilityPaneTitle = ui.string(R.string.xfer_card_a11y)
        addView(icon, LayoutParams(ui.dp(ICON_DP), ui.dp(ICON_DP)))
        val words =
            LinearLayout(ui.context).apply {
                orientation = VERTICAL
                addView(line)
                addView(detail)
                val barParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(BAR_DP))
                barParams.topMargin = ui.dp(Space.XS)
                addView(bar, barParams)
                addView(retry)
                addView(open)
            }
        addView(
            words,
            LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = ui.dp(GAP_DP) },
        )
        stop.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        for (button in listOf(pause, stop, close)) {
            addView(button, LayoutParams(ui.dp(BUTTON_W_DP), ui.dp(Space.TOUCH)))
        }
    }

    private fun stopTapped(onCancel: () -> Unit) {
        removeCallbacks(disarm)
        if (guard.tap()) {
            stop.contentDescription = ui.string(R.string.xfer_stop)
            onCancel()
        } else {
            stop.contentDescription = ui.string(R.string.xfer_stop_confirm)
            postDelayed(disarm, CONFIRM_MS)
            shown?.let(::bind)
        }
    }

    private fun disarmStop() {
        disarmQuietly()
        shown?.let(::bind)
    }

    /** Shows [s]. */
    fun bind(s: XferSnapshot) {
        shown = s
        val kind = titleKind(s)
        val running = kind == CardTitle.RUNNING_SEND || kind == CardTitle.RUNNING_RECEIVE
        // Asked only when there is something to retry: most binds are a running batch.
        val buttons = buttonsOf(s, canRetry = s.phase == XferPhase.FINISHED && Transfers.canRetry())
        val hold = buttons.resume
        if (kind != lastKind || hold != lastHeld) {
            val changed = kind != lastKind
            val before = lastKind
            lastKind = kind
            lastHeld = hold
            held = hold
            val bad = kind == CardTitle.FAILED_ONE || kind == CardTitle.FAILED_MANY || kind == CardTitle.DONE_SOME
            val tone =
                if (bad) {
                    p.danger
                } else if (hold) {
                    p.dim
                } else {
                    p.accent
                }
            showHead(kind, tone, changed, before != null)
            fillShape.setColor(if (hold) p.track else p.accent)
            pause.setImageDrawable(ui.context.tinted(if (hold) R.drawable.ic_play else R.drawable.ic_pause, p.ink))
            pause.contentDescription = ui.string(if (hold) R.string.xfer_resume else R.string.xfer_pause)
        }
        // The words follow every percent, but only the end is read aloud.
        line.accessibilityLiveRegion =
            if (running) View.ACCESSIBILITY_LIVE_REGION_NONE else View.ACCESSIBILITY_LIVE_REGION_POLITE
        val text = if (running && s.cancelling) ui.string(R.string.xfer_card_cancelling) else lineOf(kind, s)
        if (title != text) {
            title = text
            titleName = if (kind == CardTitle.FAILED_ONE) s.failed[0].name else s.name
            fittedWidth = 0
            line.text = text
        }
        // The end of the batch leaves nothing to confirm.
        if (!running || s.cancelling) disarmQuietly()
        val figures =
            when {
                guard.armed -> ui.string(R.string.xfer_stop_confirm)
                running -> detailOf(s, hold)
                else -> whyOf(kind, s)
            }
        if (detail.text.toString() != figures) detail.text = figures
        show(detail, figures.isNotEmpty())
        show(bar, running)
        show(pause, buttons.hold)
        show(stop, buttons.stop)
        show(retry, buttons.retry)
        savedTop = s.savedTop.orEmpty()
        show(open, buttons.open)
        pause.isEnabled = !s.cancelling
        stop.isEnabled = !s.cancelling
        if (running) fill.level = s.percent * LEVEL_PER_PERCENT
    }

    private fun disarmQuietly() {
        if (!guard.armed) return
        removeCallbacks(disarm)
        guard.tap()
        stop.contentDescription = ui.string(R.string.xfer_stop)
    }

    // The head icon: the arrow coming down for a file being received, the tick drawn when the batch is done, else
    // the file. A new [kind] plays once; a tick only where the card saw the transfer before it ended.
    private fun showHead(
        kind: CardTitle,
        tone: Int,
        changed: Boolean,
        seen: Boolean,
    ) {
        if (!changed) {
            val shown = icon.drawable
            if (shown is MovingIcon) shown.recolour(tone) else shown?.setTint(tone)
            return
        }
        val context = ui.context
        val art =
            when (kind) {
                CardTitle.RUNNING_RECEIVE -> {
                    val tray = context.tinted(R.drawable.ic_set_download_still, tone)
                    val arrow = context.tinted(R.drawable.ic_set_download_accent, tone)
                    MovingIcon(tray, arrow, Move.DROP, tone, p.accent)
                }

                CardTitle.DONE_ALL -> {
                    MovingIcon(null, context.tinted(R.drawable.ic_check, tone), Move.DRAW, tone, p.accent)
                }

                else -> {
                    context.tinted(R.drawable.ic_file, tone)
                }
            }
        icon.setImageDrawable(art)
        if (art is MovingIcon && (kind == CardTitle.RUNNING_RECEIVE || seen)) art.play()
    }

    // Fitted once for each title and width, so a progress update costs nothing more.
    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val width = line.measuredWidth
        if (width <= 0 || width == fittedWidth) return
        fittedWidth = width
        val fitted =
            fittedTitle(title, titleName) {
                val rows = StaticLayout.Builder.obtain(it, 0, it.length, line.paint, width)
                rows.build().lineCount <= TITLE_LINES
            }
        if (line.text.toString() != fitted) {
            line.text = fitted
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    // Why the batch's failures happened, in one line: the file is named too when the title does not.
    private fun whyOf(
        kind: CardTitle,
        s: XferSnapshot,
    ): String {
        val failed = s.failed.firstOrNull { it.why != XferFailure.NOT_SENT } ?: s.failed.firstOrNull() ?: return ""
        val why = ui.string(reasonOf(failed.why))
        if (kind == CardTitle.FAILED_ONE) return why
        return ui.context.getString(R.string.xfer_why_named, middleTruncated(failed.name), why)
    }

    private fun detailOf(
        s: XferSnapshot,
        hold: Boolean,
    ): String {
        val (moved, whole) = s.figures
        val sent = Formatter.formatShortFileSize(ui.context, moved)
        val size = Formatter.formatShortFileSize(ui.context, whole)
        val figures =
            if (hold) {
                ui.string(R.string.xfer_detail_paused, sent, size)
            } else {
                ui.string(R.string.xfer_detail, sent, size, Formatter.formatShortFileSize(ui.context, s.bytesPerSecond))
            }
        val counted = if (showsCount(s)) ui.string(R.string.xfer_detail_count, s.index, s.total, figures) else figures
        // The title is the batch's, so the file moving is named here.
        return if (s.several && s.name.isNotEmpty()) "${middleTruncated(s.name)} · $counted" else counted
    }

    /** A button 48 dp wide in a 48 dp tall touch target, its [icon] [sizeDp] square in [color]. */
    private fun iconButton(
        art: Drawable,
        sizeDp: Float,
        description: String? = null,
        onTap: () -> Unit,
    ) = ImageView(ui.context).apply {
        setImageDrawable(art)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        val side = ui.dp((BUTTON_W_DP - sizeDp) / 2)
        val top = ui.dp((Space.TOUCH - sizeDp) / 2)
        setPadding(side, top, side, top)
        contentDescription = description
        ui.tappable(this, Space.S, onTap)
    }

    private fun lineOf(
        kind: CardTitle,
        s: XferSnapshot,
    ): String {
        val res = ui.context.resources
        val name = middleTruncated(s.name)
        return when (kind) {
            CardTitle.RUNNING_SEND, CardTitle.RUNNING_RECEIVE -> {
                // The name alone: the figures are the line under it. Before a file is named, the old words.
                val send = kind == CardTitle.RUNNING_SEND
                if (s.several) return batchTitle(ui.context, s)
                name.ifEmpty {
                    ui.string(
                        if (send) R.string.xfer_sending else R.string.xfer_receiving,
                        name,
                        s.percent,
                    )
                }
            }

            CardTitle.DONE_ALL -> {
                if (s.done == 1) {
                    ui.string(R.string.xfer_done, name)
                } else {
                    val plural = if (s.sending) R.plurals.xfer_card_sent else R.plurals.xfer_card_received
                    res.getQuantityString(plural, s.done, s.done)
                }
            }

            CardTitle.DONE_SOME -> {
                val total = s.done + s.failed.size
                val plural = if (s.sending) R.plurals.xfer_card_partial else R.plurals.xfer_card_partly_received
                res.getQuantityString(plural, total, s.done, total)
            }

            CardTitle.FAILED_ONE -> {
                val one = if (s.sending) R.string.xfer_failed else R.string.xfer_receive_failed
                ui.string(one, middleTruncated(s.failed[0].name))
            }

            CardTitle.FAILED_MANY -> {
                val plural = if (s.sending) R.plurals.xfer_card_not_sent else R.plurals.xfer_card_not_received
                res.getQuantityString(plural, s.failed.size, s.failed.size)
            }
        }
    }

    private fun show(
        view: View,
        visible: Boolean,
    ) {
        val wanted = if (visible) View.VISIBLE else View.GONE
        if (view.visibility != wanted) view.visibility = wanted
    }

    private fun matchBoth() =
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

    private companion object {
        const val ICON_DP = 24f
        const val STOP_DP = 18f
        const val BUTTON_W_DP = 48f
        const val PAD_START_DP = 14f
        const val GAP_DP = 10f
        const val BAR_DP = 4f
        const val ELEVATION_DP = 8f

        /** How long Stop waits for its second tap. */
        const val CONFIRM_MS = 3000L

        /** A ClipDrawable's level runs to 10000. */
        const val LEVEL_PER_PERCENT = 100
    }
}
