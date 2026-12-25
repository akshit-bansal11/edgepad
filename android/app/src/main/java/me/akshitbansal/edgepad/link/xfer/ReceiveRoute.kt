package me.akshitbansal.edgepad.link.xfer

import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * How a file arriving uses the second socket. [beforeBegin] opens it before the receiver answers, so READY and every
 * later status go down it and the laptop, which sends on whichever socket is attached, sends the chunks there too.
 *
 * The answers that end a file (SAVED, BAD_HASH, REJECTED, WRITE_FAILED, CANCELLED, BUSY) go on the control link, as
 * before there was a second socket: one lost with that socket would leave the laptop saying a saved file failed. One
 * may pass a status still on its way down the other socket, which the laptop then ignores, the file being over.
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
) {
    /** Call with every frame of the control link, on its reading thread, before the receiver takes it. */
    fun beforeBegin(frame: Frame) {
        if (frame is Frame.XferBegin) open()
    }

    /** Takes one status for the laptop. */
    fun reply(status: Frame) {
        // An answer that ends a file is never trusted to the second socket: nothing would say it again.
        if (second() == null || endsTheFile(status)) {
            control(status)
        } else {
            post(Runnable { (second() ?: control)(status) })
        }
    }

    // TEXT XFER_STOP goes the way of the CANCELLED behind it, or it could arrive after it.
    private fun endsTheFile(status: Frame): Boolean =
        (status is Frame.XferStatus && status.status !in GOING) ||
            (status is Frame.Text && status.kind == TextKind.XFER_STOP.id)

    private companion object {
        val GOING =
            listOf(XferCode.PROGRESS, XferCode.READY, XferCode.PAUSED, XferCode.RESUME).map { it.value }

        fun statusThread(): (Runnable) -> Unit {
            val pool = ThreadPoolExecutor(1, 1, 1L, TimeUnit.SECONDS, LinkedBlockingQueue<Runnable>())
            pool.allowCoreThreadTimeOut(true)
            return { pool.execute(it) }
        }
    }
}
