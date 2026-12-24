package me.akshitbansal.edgepad.link.xfer

import me.akshitbansal.edgepad.protocol.Frame
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * How a file arriving uses the second socket. [beforeBegin] opens it before the receiver answers, so READY and every
 * later status go down it and the laptop, which sends on whichever socket is attached, sends the chunks there too.
 *
 * A status for the second socket is handed to a thread of its own and never written by the caller: the thread reading
 * the socket must not wait behind a write (a file going the other way fills the same socket, and both ends would stop),
 * and the main thread, which pauses and cancels, may not write to a socket at all. One thread keeps their order; it
 * ends when nothing has been said for a second.
 *
 * @param control Sends on the control link, without blocking.
 * @param second The writer of the second socket while it is up, else null.
 * @param open Opens the second socket. Blocks.
 */
internal class ReceiveRoute(
    private val control: (Frame) -> Unit,
    private val second: () -> ((Frame) -> Unit)?,
    private val open: () -> Unit,
    private val post: (Runnable) -> Unit = statusThread(),
    private val finished: () -> Unit = {},
) {
    /** Call with every frame of the control link, on its reading thread, before the receiver takes it. */
    fun beforeBegin(frame: Frame) {
        if (frame is Frame.XferBegin) open()
    }

    /** Takes one status for the laptop. */
    fun reply(status: Frame) {
        if (second() == null) {
            control(status)
            answered(status)
        } else {
            post(
                Runnable {
                    (second() ?: control)(status)
                    answered(status)
                },
            )
        }
    }

    // The speed lab's one line, once a file's last answer has gone.
    private fun answered(status: Frame) {
        val lab = SpeedLab.rx ?: return
        if (status !is Frame.XferStatus) return
        val code = status.status
        val open =
            listOf(XferCode.READY, XferCode.PROGRESS, XferCode.PAUSED, XferCode.RESUME, XferCode.BUSY)
                .any { it.value == code }
        if (open || lab.bytes == 0L) return
        SpeedLab.rx = null
        SpeedLab.Trace.out(lab.line(code))
        finished()
    }

    private companion object {
        fun statusThread(): (Runnable) -> Unit {
            val pool = ThreadPoolExecutor(1, 1, 1L, TimeUnit.SECONDS, LinkedBlockingQueue<Runnable>())
            pool.allowCoreThreadTimeOut(true)
            return { pool.execute(it) }
        }
    }
}
