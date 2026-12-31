package me.akshitbansal.edgepad.link.xfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.text.format.Formatter
import me.akshitbansal.edgepad.Notifications
import me.akshitbansal.edgepad.R

/** Lets a progress through at most once per percent: a notification is rebuilt 100 times a file, not per chunk. */
internal class PercentGate {
    private var last = -1

    /** True when [done] of [total] is a percent not yet let through; the first call and 100 always are. */
    fun pass(
        done: Long,
        total: Long,
    ): Boolean {
        val percent = if (total <= 0) 100 else (done * 100 / total).toInt()
        if (percent == last) return false
        last = percent
        return true
    }
}

/**
 * [name] cut in the middle to at most [max] characters, so that the end, which carries the extension, stays:
 * `quarterly-report-final-v2.pdf` becomes `quarterly-report-fina…v2.pdf`. UX-D39. Pure, so a test covers it.
 */
internal fun middleTruncated(
    name: String,
    max: Int = NAME_MAX,
): String {
    if (name.length <= max) return name
    val dot = name.lastIndexOf('.')
    val hasExtension = dot > 0 && name.length - dot <= MAX_EXTENSION
    var tail = if (hasExtension) name.length - dot + EXTENSION_LEAD else max / 3
    tail = tail.coerceAtMost(max - 2)
    var head = max - 1 - tail
    // Never leave half of a surrogate pair at either cut.
    if (name[head - 1].isHighSurrogate()) head--
    var from = name.length - tail
    if (name[from].isLowSurrogate()) from++
    return name.substring(0, head) + "…" + name.substring(from)
}

private const val NAME_MAX = 28
private const val MAX_EXTENSION = 8

/** Characters kept in front of the extension, so that `v2.pdf` is not all that is left of the end. */
private const val EXTENSION_LEAD = 2

/**
 * The one notification of the transfer running: a progress bar, updated only when a chunk arrives or goes and at most
 * once per percent, with Pause (or Resume) and Stop actions; a tap on it opens the app, which shows the transfer card
 * again. Never without permission. No timer; the final state replaces the bar.
 *
 * @param cancel What the Stop action fires; the wiring supplies it. Without one the action is left off.
 * @param pause What the Pause or Resume action fires. Without one the action is left off.
 */
class XferNotification(
    context: Context,
    private val cancel: PendingIntent? = null,
    private val pause: PendingIntent? = null,
    // The receive's notification goes by its own, so that a send running alongside does not write over it.
    private val own: String = TAG,
) {
    private val context: Context = context.applicationContext
    private var gate = PercentGate()
    private var gateIndex = 0
    private val pace = PaceGate()
    private val main = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null
    private var paused = false
    private var lastTitle: String? = null
    private var lastText: String? = null
    private var lastPercent = 0
    private var lastDone = 0L
    private var lastTotal = 0L

    /**
     * Shows [done] of [total] bytes of [name] if that is a new percent; [name] is file [index] of [count] in a batch
     * sent. With [batch] of several files, the bar and the percent are the batch's and [name] stands under its title.
     * Posted no more often than for one file. Safe on any thread, one transfer at a time.
     */
    fun progress(
        name: String,
        done: Long,
        total: Long,
        sending: Boolean,
        index: Int = 1,
        count: Int = 1,
        batch: XferSnapshot? = null,
    ) {
        if (index != gateIndex) {
            gate = PercentGate()
            gateIndex = index
        }
        if (!gate.pass(done, total)) return
        val percent = if (total <= 0) 100 else (done * 100 / total).toInt()
        val shown = middleTruncated(name)
        val several = batch?.takeIf { it.several }
        val title =
            when {
                several != null -> batchTitle(context, several)
                sending && count > 1 -> context.getString(R.string.xfer_sending_n, shown, index, count, percent)
                sending -> context.getString(R.string.xfer_sending, shown, percent)
                else -> context.getString(R.string.xfer_receiving, shown, percent)
            }
        lastTitle = title
        lastPercent = several?.percent ?: percent
        lastText =
            several?.let {
                val of = maxOf(it.total, it.index)
                "$shown · " + context.getString(R.string.xfer_detail_count, it.index, of, "${it.percent}%")
            }
        lastDone = several?.figures?.first ?: done
        lastTotal = several?.figures?.second ?: total
        // Held back, the values above still reach the next post, a Pause's included; the end posts on its own.
        if (!pace.pass()) return
        post(title, ongoing = true, percent = lastPercent)
    }

    /** The transfer was held or let go: rebuilds the notification now, so its action and text follow. No timer. */
    fun held(held: Boolean) {
        if (held == paused) return
        paused = held
        val title = lastTitle ?: return
        post(title, ongoing = true, percent = lastPercent)
    }

    /** Rebuilds a held notification: which buttons it may offer has changed. */
    fun repost() {
        if (!paused) return
        val title = lastTitle ?: return
        post(title, ongoing = true, percent = lastPercent)
    }

    /** Replaces the bar with the outcome of a batch of several files: all [sent], or how many [failed]. */
    fun finishBatch(
        sent: Int,
        failed: Int,
    ) {
        val title =
            if (failed == 0) {
                context.resources.getQuantityString(R.plurals.xfer_card_sent, sent, sent)
            } else {
                context.resources.getQuantityString(R.plurals.xfer_card_not_sent, failed, failed)
            }
        post(title, ongoing = false)
    }

    /** Takes the notification down: a person stopped the transfer, so there is nothing to say. */
    fun clear() {
        paused = false
        synchronized(this) {
            dropPending()
            pace.open()
        }
        context.getSystemService(NotificationManager::class.java)?.cancel(own, NOTICE_ID)
    }

    /** Says [failed] files of an older batch did not go, beside the newer batch's notification and not over it. */
    fun missed(failed: Int) {
        val title = context.resources.getQuantityString(R.plurals.xfer_card_not_sent, failed, failed)
        post(title, ongoing = false, tag = MISSED_TAG)
    }

    /** Says how many files of this batch arrived, with its [openTop] folder to open. */
    fun gotBatch(
        count: Int,
        openTop: String,
    ) {
        val title = context.resources.getQuantityString(R.plurals.xfer_card_received, count, count)
        post(title, ongoing = false, openTop = openTop)
    }

    /** Says how many files arrived beside another laptop's batch, in one notification updated in place. */
    fun gotBeside(count: Int) {
        val title = context.resources.getQuantityString(R.plurals.xfer_card_received, count, count)
        post(title, ongoing = false, tag = RECEIVED_TAG)
    }

    /** Replaces the bar with the outcome: saved, or failed. A file received names its [openTop] folder, to open. */
    fun finish(
        name: String,
        saved: Boolean,
        openTop: String? = null,
    ) {
        val title = context.getString(if (saved) R.string.xfer_done else R.string.xfer_failed, middleTruncated(name))
        post(title, ongoing = false, openTop = openTop)
    }

    private fun post(
        title: String,
        ongoing: Boolean,
        percent: Int = 0,
        openTop: String? = null,
        tag: String = own,
    ) {
        // The end of a batch lets go of any hold.
        if (!ongoing && tag == own) paused = false
        val notifications = context.getSystemService(NotificationManager::class.java) ?: return
        if (!Notifications.canPost(context, notifications)) return
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.xfer_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val builder =
            Notification
                .Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setOnlyAlertOnce(true)
                .setOngoing(ongoing)
                .setAutoCancel(!ongoing)
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            val open = PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
            builder.setContentIntent(open)
        }
        openTop?.let { top ->
            val intent = Intent(context, OpenFolderActivity::class.java).putExtra(OpenFolderActivity.TOP, top)
            val open =
                PendingIntent.getActivity(
                    context,
                    2,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            val icon = Icon.createWithResource(context, R.drawable.ic_file)
            val label = context.getString(R.string.xfer_open_folder)
            builder.addAction(Notification.Action.Builder(icon, label, open).build())
        }
        if (ongoing) {
            builder.setProgress(100, percent, false)
            lastText?.let(builder::setContentText)
            if (paused) {
                val sent = Formatter.formatFileSize(context, lastDone)
                val size = Formatter.formatFileSize(context, lastTotal)
                builder.setContentText(context.getString(R.string.xfer_detail_paused, sent, size))
            }
            pause?.takeIf { !paused || Transfers.progress.snapshot.heldHere }?.let {
                val icon = Icon.createWithResource(context, if (paused) R.drawable.ic_play else R.drawable.ic_pause)
                val label = context.getString(if (paused) R.string.xfer_resume else R.string.xfer_pause)
                builder.addAction(Notification.Action.Builder(icon, label, it).build())
            }
            cancel?.let {
                val icon = Icon.createWithResource(context, R.drawable.ic_stop)
                val label = context.getString(R.string.xfer_stop)
                builder.addAction(Notification.Action.Builder(icon, label, it).build())
            }
        }
        send(notifications, tag, builder.build(), ongoing)
    }

    // The batch's own notification shows the newest state only: an outcome that is too early waits, and whatever comes
    // after it takes its place. Progress is paced by its caller, and a Pause or Resume goes at once.
    @Synchronized
    private fun send(
        notifications: NotificationManager,
        tag: String,
        notification: Notification,
        ongoing: Boolean,
    ) {
        if (tag != own) {
            notifications.notify(tag, NOTICE_ID, notification)
            return
        }
        dropPending()
        val wait = if (ongoing) 0L else pace.wait()
        if (wait == 0L) {
            notifications.notify(tag, NOTICE_ID, notification)
            return
        }
        val later =
            Runnable {
                synchronized(this) {
                    pending = null
                    pace.mark()
                    notifications.notify(tag, NOTICE_ID, notification)
                }
            }
        pending = later
        main.postDelayed(later, wait)
    }

    private fun dropPending() {
        pending?.let(main::removeCallbacks)
        pending = null
    }

    companion object {
        private const val CHANNEL = "xfer"
        const val TAG = "xfer"
        const val RECEIVING_TAG = "xfer-in"
        private const val MISSED_TAG = "xfer-missed"
        private const val RECEIVED_TAG = "xfer-received"

        /** With a tag of its own, so the same id as another notice cannot collide. */
        private const val NOTICE_ID = 5
    }
}

/** What a batch of several files goes by: its folder's name, or "N files". */
internal fun batchTitle(
    context: Context,
    s: XferSnapshot,
): String =
    if (s.folder.isNotEmpty()) {
        middleTruncated(s.folder)
    } else {
        context.resources.getQuantityString(R.plurals.xfer_files, s.total, s.total)
    }
