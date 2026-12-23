package me.akshitbansal.edgepad.link.notify

import android.app.Notification
import me.akshitbansal.edgepad.protocol.FrameCodec
import java.security.SecureRandom
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Takes this phone's notifications to the laptops that want them (BLOB 9) and answers the ones they reply to (TEXT 52).
 * It has [targets] only while Send phone notifications is on, access is granted and a connected laptop named
 * phonenotify; with none, [PhoneNotificationService] returns at once and nothing is kept. A notification's text lives
 * only as long as it takes to encode and send; it is never stored or logged. Only a reply action is kept, by id, in
 * [PendingReplies].
 *
 * [posted], [removed], [reply] and [targets] are the main thread's.
 *
 * @param run Runs a send off the main thread, because each blocks for its transfer.
 * @param limiter Rate and duplicate limit, as for the laptop's notifications.
 * @param replies The reply actions of what was sent.
 */
class PhoneNotificationRelay(
    private val run: (() -> Unit) -> Unit,
    private val limiter: NotifyLimiter = NotifyLimiter(),
    private val replies: PendingReplies = PendingReplies(),
) {
    /** One laptop that takes this phone's notifications. [send] blocks for the transfer of one blob, label and body. */
    class Target(
        val connected: () -> Boolean,
        val send: (String, ByteArray) -> Unit,
    )

    /** The laptops in force right now. Set empty, every kept reply goes. */
    @Volatile
    var targets: List<Target> = emptyList()
        set(value) {
            field = value
            if (value.isEmpty()) replies.clear()
        }

    /** Whether a notification would go anywhere: the service does nothing more when false. */
    val active: Boolean get() = targets.isNotEmpty()

    private val random = SecureRandom()

    /** One notification posted on this phone. [key] is its system key; [reply] answers it, or null for none. */
    fun posted(
        key: String,
        app: String,
        title: String,
        body: String,
        reply: ((String) -> Unit)?,
    ) {
        val to = targets.filter { it.connected() }
        if (to.isEmpty()) {
            replies.clear()
            return
        }
        val data = Wire.encode(app, title, body) ?: return
        if (!limiter.allow(data.contentHashCode())) return
        // Random, not a count: a count restarts with the process, and a laptop still showing an older card would then
        // answer whichever notification took that number since.
        val id = random.nextLong().toULong().toString(Character.MAX_RADIX)
        if (reply == null) replies.forget(key) else replies.put(id, key, reply)
        val label = Wire.label(id, reply != null)
        run { for (target in to) target.send(label, data) }
    }

    /** A notification gone from the phone: its reply goes with it. */
    fun removed(key: String) {
        replies.forget(key)
    }

    /** TEXT 52 `<id><TAB><text>`: answers that notification alone. An id this phone does not hold is dropped. */
    fun reply(value: String) {
        val tab = value.indexOf('\t')
        if (tab < 1) return
        val answer = replies.take(value.substring(0, tab)) ?: return
        answer(Wire.fold(value.substring(tab + 1), Wire.MAX_BODY))
    }

    /**
     * BLOB 9's wire: label `<id>/<flags>`, flag `r` for a reply, and body `app LF title LF body`, the laptop's
     * NotifyMessage encoding, so both send the same bytes for the same text and the laptop's decoder takes it.
     */
    object Wire {
        const val MAX_APP = 40
        const val MAX_TITLE = 60
        const val MAX_BODY = 200

        /** The whole is kept strictly below this, in UTF-8 bytes. */
        const val MAX_BYTES = 1024

        /** Null when the title and the body are both blank after folding: there is nothing to show. */
        fun encode(
            app: String,
            title: String,
            body: String,
        ): ByteArray? {
            val appText = fold(app, MAX_APP)
            val titleText = fold(title, MAX_TITLE)
            val bodyText = fold(body, MAX_BODY)
            if (titleText.isBlank() && bodyText.isBlank()) return null
            // Two separators, then the body gets whatever bytes the other two fields leave under the total.
            val header = utf8Size(appText) + utf8Size(titleText) + 2
            val cut = FrameCodec.truncate(bodyText, MAX_BYTES - 1 - header)
            return "$appText\n$titleText\n$cut".toByteArray(Charsets.UTF_8)
        }

        fun label(
            id: String,
            canReply: Boolean,
        ): String = if (canReply) "$id/r" else "$id/"

        /** The first [max] code points, with control characters (line feeds too) as spaces. */
        fun fold(
            value: String,
            max: Int,
        ): String {
            val text = StringBuilder()
            var count = 0
            var at = 0
            while (at < value.length && count < max) {
                val point = value.codePointAt(at)
                text.appendCodePoint(if (Character.isISOControl(point)) ' '.code else point)
                at += Character.charCount(point)
                count++
            }
            return text.toString()
        }

        private fun utf8Size(text: String): Int = text.toByteArray(Charsets.UTF_8).size
    }

    companion object {
        private const val IDLE_SECONDS = 10L

        /** One thread at most, and none once idle: the phone runs nothing while no notification is on its way. */
        private val background = ThreadPoolExecutor(0, 1, IDLE_SECONDS, TimeUnit.SECONDS, LinkedBlockingQueue())

        /** This process's relay: the service, the activity and the links share it. */
        val shared = PhoneNotificationRelay({ background.execute(it) })

        /**
         * Whether a notification is one to send: not ongoing (music, calls, Edgepad's own link), not a group's
         * summary, not Edgepad's own, not one its app marked secret, and not one it kept to this device.
         */
        fun relayable(
            ongoing: Boolean,
            own: Boolean,
            flags: Int,
            visibility: Int,
        ): Boolean =
            !ongoing &&
                !own &&
                (flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_LOCAL_ONLY)) == 0 &&
                visibility != Notification.VISIBILITY_SECRET
    }
}
