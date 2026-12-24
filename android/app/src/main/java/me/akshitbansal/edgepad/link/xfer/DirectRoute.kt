package me.akshitbansal.edgepad.link.xfer

import java.util.concurrent.locks.ReentrantLock
import javax.net.SocketFactory
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/** The ways the lab tries, in this order. [offerMs] is how long the laptop may take to answer. */
enum class DirectWay(
    val code: Int,
    val offerMs: Long,
) {
    JOIN(1, DirectRoute.OFFER_MS),
    PAIRED(2, 8_000L),
    SPECIFIER(3, 8_000L),
    REVERSE(4, 70_000L),
}

/** One attempt at joining a laptop's group. */
interface DirectJoiner {
    /** Where the sockets of this way are made, when the default network's route will not reach the laptop. */
    val sockets: SocketFactory?
        get() = null

    /** What the laptop must be told with the ask, or null to skip this way. Blocks. */
    fun prepare(): String? = ""

    /** Joins [offer]'s group and answers once this phone has an address in it. Blocks; false when it could not. */
    fun join(offer: DirectOffer): Boolean

    /** Leaves the group, or gives up a join still running. Safe to call twice. */
    fun leave()
}

/**
 * The way to one laptop's direct link, and every step back to the router path: no offer in [OFFER_MS], an empty or bad
 * one, a join that fails or a socket that breaks all leave [host] null, with nothing said to the user.
 *
 * @param send Sends TEXT 59 DIRECT_ASK with `way\nextra`, or `0` to have the laptop take its group down.
 */
class DirectRoute(
    private val send: (String) -> Unit,
    private val joiner: (DirectWay) -> DirectJoiner,
    private val clock: () -> Long = { System.nanoTime() / NANOS_PER_MS },
    private val start: (() -> Unit) -> Unit = { work -> thread(name = "edgepad-direct", block = work) },
    // Never given the offer: a network name and passphrase are not for logs.
    private val log: (String) -> Unit = {},
    private val ways: List<DirectWay> = listOf(DirectWay.JOIN),
    // Between two ways, while both ends take the last one down.
    private val pause: () -> Unit = {},
) {
    private enum class State { IDLE, PREPARING, ASKING, JOINING, READY, FAILED }

    private val lock = ReentrantLock()
    private var state = State.IDLE
    private var askedAt = 0L
    private var current: DirectJoiner? = null
    private var ip: String? = null
    private var banned = false
    private var step = 0

    // Moves on every end, so a way still waiting to begin knows it is nobody's.
    private var round = 0

    /** The laptop's address in the joined group, or null while the router path is the only one. */
    val host: String? get() = lock.withLock { ip }

    /** Where the sockets to [host] are made; null for the default. */
    val sockets: SocketFactory?
        get() = lock.withLock { current?.sockets }

    /** The way being tried, or the one that worked. */
    val way: DirectWay get() = lock.withLock { ways[step.coerceAtMost(ways.lastIndex)] }

    /** Whether a way is still being tried. */
    val trying: Boolean
        get() = lock.withLock { state == State.PREPARING || state == State.ASKING || state == State.JOINING }

    /** Asks for a link, once: a failed one is not tried again until [close]. */
    fun ask() {
        val first =
            lock.withLock {
                val idle = state == State.IDLE && !banned
                if (idle) {
                    step = 0
                    move(State.PREPARING)
                }
                if (idle) round else null
            }
        if (first != null) start { begin(first) }
    }

    private fun begin(mine: Int) {
        val (made, way) =
            lock.withLock {
                if (round != mine || state != State.PREPARING) return
                val way = ways[step]
                val made = joiner(way)
                current = made
                made to way
            }
        log("way ${way.code} ${way.name}: preparing")
        val extra = made.prepare()
        if (extra == null) {
            log("way ${way.code} ${way.name}: skipped")
            advance(made)
            return
        }
        lock.withLock {
            if (current !== made) return
            askedAt = clock()
            move(State.ASKING)
        }
        log("way ${way.code} ${way.name}: asked")
        send("${way.code}\n$extra")
    }

    // The way [made] is over with no address: the next one, or the router path for good.
    private fun advance(made: DirectJoiner) {
        val next =
            lock.withLock {
                if (current !== made) return
                current = null
                step++
                val more = step < ways.size
                move(if (more) State.PREPARING else State.FAILED)
                if (more) round else null
            }
        made.leave()
        if (ways.size == 1) return
        send("0")
        if (next == null) {
            log("no way worked, the file stays on the router")
            return
        }
        start {
            pause()
            begin(next)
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
            val made = current
            if (state != State.ASKING || made == null) return
            val way = ways[step]
            val after = clock() - askedAt
            if (offer == null || after > way.offerMs) {
                val why = if (offer == null) "empty or bad" else "late"
                log("way ${way.code} ${way.name}: no usable offer after $after ms ($why)")
                move(State.JOINING)
                start { advance(made) }
                return
            }
            val at = if (offer.frequency > 0) "at ${offer.frequency} MHz" else "with no frequency"
            log("way ${way.code} ${way.name}: offer received after $after ms, $at")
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
        val at = "way ${way.code} ${way.name}"
        log(if (joined) "$at: joined after $took ms" else "$at: join failed after $took ms")
        // Closed or given up while joining: this group is nobody's.
        val wanted = lock.withLock { current === made }
        if (wanted && !joined) {
            advance(made)
            return
        }
        val keep =
            lock.withLock {
                val still = current === made
                if (still) {
                    ip = offer.ip
                    move(State.READY)
                }
                still
            }
        if (!keep) made.leave()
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
                round++
                move(next)
                held
            }
        leaving?.leave()
    }

    // Under the lock.
    private fun move(next: State) {
        state = next
    }

    companion object {
        /** A batch over this asks for a link. */
        const val ASK_BYTES = 50L * 1024 * 1024

        const val OFFER_MS = 3_000L
        private const val NANOS_PER_MS = 1_000_000L
    }
}
