package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.video.Consents
import java.util.concurrent.CountDownLatch

/**
 * When Android 9's storage question goes up, and what ends it, apart from Android so that a JVM test can run it.
 * [post] runs on the main thread, where [blocked], [show] and [notice] are called. A save nobody tapped on the phone,
 * a file from the laptop, gets a notification to tap instead of a question while [blocked]: it would cover another
 * question, or go up where the laptop's hands are.
 */
internal class SaveQuestion(
    private val post: (() -> Unit) -> Unit,
    private val blocked: () -> Boolean,
    private val show: () -> Unit,
    private val notice: () -> Unit,
) {
    private var waiting: CountDownLatch? = null
    private var refused = false

    /** Asks, unless one is on its way. After a no, only a [tapped] save asks again. */
    @Synchronized
    fun ask(tapped: Boolean) {
        if (waiting != null || (refused && !tapped)) return
        val latch = CountDownLatch(1)
        waiting = latch
        post {
            if (!tapped && blocked()) {
                notice()
                release()
            } else {
                show()
            }
        }
    }

    /** What to wait on for the answer, or null when none is coming. */
    @Synchronized
    fun pending(): CountDownLatch? = waiting

    /** The question is on the screen: the laptop may not answer it. Once, however often its activity is rebuilt. */
    fun opened() {
        if (!Consents.asked(ASKER)) Consents.systemAsked(ASKER)
    }

    /** The question is over: [granted] is the answer, null when it went without one. Ends this question alone. */
    fun ended(granted: Boolean?) {
        Consents.systemAnswered(ASKER)
        if (granted != null) synchronized(this) { refused = !granted }
        release()
    }

    @Synchronized
    private fun release() {
        waiting?.countDown()
        waiting = null
    }

    private companion object {
        const val ASKER = "storage"
    }
}
