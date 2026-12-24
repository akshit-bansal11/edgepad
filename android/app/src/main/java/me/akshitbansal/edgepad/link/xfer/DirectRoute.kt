package me.akshitbansal.edgepad.link.xfer

import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/** One attempt at joining a laptop's group. */
interface DirectJoiner {
    /** Joins [offer]'s group and answers once this phone has an address in it. Blocks; false when it could not. */
    fun join(offer: DirectOffer): Boolean

    /** Leaves the group, or gives up a join still running. Safe to call twice. */
    fun leave()
}

/**
 * The way to one laptop's direct link, and every step back to the router path: no offer in [OFFER_MS], an empty or bad
 * one, a join that fails or a socket that breaks all leave [host] null, with nothing said to the user.
 *
 * @param send Sends TEXT 59 DIRECT_ASK.
 */
class DirectRoute(
    private val send: () -> Unit,
    private val joiner: () -> DirectJoiner,
    private val clock: () -> Long = { System.nanoTime() / NANOS_PER_MS },
    private val start: (() -> Unit) -> Unit = { work -> thread(name = "edgepad-direct", block = work) },
    // Never given the offer: a network name and passphrase are not for logs.
    private val log: (String) -> Unit = {},
) {
    private enum class State { IDLE, ASKING, JOINING, READY, FAILED }

    private val lock = ReentrantLock()
    private val changed = lock.newCondition()
    private var state = State.IDLE
    private var askedAt = 0L
    private var current: DirectJoiner? = null
    private var ip: String? = null
    private var banned = false

    /** The laptop's address in the joined group, or null while the router path is the only one. */
    val host: String? get() = lock.withLock { ip }

    /** Asks for a link, once: a failed one is not tried again until [close]. */
    fun ask() {
        val first =
            lock.withLock {
                val idle = state == State.IDLE && !banned
                if (idle) {
                    askedAt = clock()
                    move(State.ASKING)
                }
                idle
            }
        if (first) {
            log("asked")
            send()
        }
    }

    /** As [fail], and no link is asked for again on this connection: it was too slow. */
    fun ban() {
        lock.withLock { banned = true }
        fail()
    }

    /** The laptop's TEXT 60. Only an answer to an [ask] still waiting is taken. Never blocks. */
    fun offered(text: String) {
        val offer = DirectOffer.parse(text)
        lock.withLock {
            if (state != State.ASKING) return
            if (offer == null || clock() - askedAt > OFFER_MS) {
                log("no usable offer, staying on the router")
                move(State.FAILED)
                return
            }
            log("offer received after ${clock() - askedAt} ms")
            val made = joiner()
            current = made
            move(State.JOINING)
            start { attempt(made, offer) }
        }
    }

    private fun attempt(
        made: DirectJoiner,
        offer: DirectOffer,
    ) {
        val started = clock()
        val joined = made.join(offer)
        val took = clock() - started
        log(if (joined) "joined after $took ms" else "join failed after $took ms, staying on the router")
        val keep =
            lock.withLock {
                // Closed or given up while joining: this group is nobody's.
                val wanted = current === made
                if (wanted && joined) {
                    ip = offer.ip
                    move(State.READY)
                } else if (wanted) {
                    current = null
                    move(State.FAILED)
                }
                wanted && joined
            }
        if (!keep) made.leave()
    }

    /**
     * Holds the caller, at most [HOLD_MS] from the [ask], for a link on its way; [host] is then the answer. A join
     * slower than that goes on, for the next file.
     */
    fun await(cancelled: () -> Boolean) {
        lock.withLock {
            while (!cancelled()) {
                val waited = clock() - askedAt
                if (state == State.ASKING && waited >= OFFER_MS) move(State.FAILED)
                val coming = state == State.ASKING || state == State.JOINING
                if (!coming || waited >= HOLD_MS) return
                changed.await(STEP_MS, TimeUnit.MILLISECONDS)
            }
        }
    }

    /** The link broke: back to the router path until [close]. */
    fun fail() = end(State.FAILED)

    /** Leaves the group; the next [ask] starts over. */
    fun close() = end(State.IDLE)

    private fun end(next: State) {
        val leaving =
            lock.withLock {
                val held = current
                current = null
                ip = null
                move(next)
                held
            }
        leaving?.leave()
    }

    // Under the lock.
    private fun move(next: State) {
        state = next
        changed.signalAll()
    }

    companion object {
        /** A batch over this asks for a link. */
        const val ASK_BYTES = 50L * 1024 * 1024

        /** A file this big waits for the link; a smaller one starts on the router path at once. */
        const val HOLD_BYTES = 200L * 1024 * 1024

        const val OFFER_MS = 3_000L
        const val HOLD_MS = 6_000L
        private const val STEP_MS = 100L
        private const val NANOS_PER_MS = 1_000_000L
    }
}
