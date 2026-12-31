package me.akshitbansal.edgepad.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val US = 1_000_000L
private const val ONE_WAY_US = 5_000L
private const val FAST = 100_000_000L
private const val SLOW = 4_000_000L
private const val SLOW_FROM = 3 * US
private const val END = 63 * US

/** A screen that always moves, sent the way MediaSender sends it, over a link that drops from [FAST] to [SLOW]. */
class SlowLinkTest {
    private class Sent(
        val at: Long,
        val underTarget: Boolean,
        val unacknowledged: Int,
    )

    private fun run(): Pair<List<Sent>, FlexRate> {
        val rate = FlexRate()
        rate.limit(60, fixed = false, hot = false)
        val window = ShareWindow().apply { size = FlexRate.MAX_IN_FLIGHT }
        val acks = ArrayDeque<Pair<Long, Int>>()
        val log = mutableListOf<Sent>()
        var now = 0L
        var linkFree = 0L
        var nextTick = US
        var key = true
        while (now < END) {
            while (acks.isNotEmpty() && acks.first().first <= now) {
                val (at, seq) = acks.removeFirst()
                if (window.acknowledge(seq, at / 1_000)) key = true
                rate.acknowledged(window.delayMs)
            }
            if (now >= nextTick) {
                rate.tick(nextTick / 1_000)
                nextTick += US
            }
            val under = window.unacknowledged < rate.inFlight
            rate.picture(left = under)
            val seq = window.take(key, now / 1_000)
            if (seq != null) {
                key = false
                val bits = rate.bitsPerSecond.toLong() / rate.step
                val speed = if (now < SLOW_FROM) FAST else SLOW
                linkFree = maxOf(linkFree, now + ONE_WAY_US) + bits * US / speed
                acks.addLast(linkFree + ONE_WAY_US to seq)
            }
            log.add(Sent(now, under, window.unacknowledged))
            now += US / rate.step
        }
        return log to rate
    }

    @Test
    fun aSlowLinkDoesNotKeepItsQueue() {
        val (log, rate) = run()
        assertTrue(log.filter { it.at < SLOW_FROM }.all { it.underTarget })
        assertTrue(log.all { it.unacknowledged <= FlexRate.MAX_IN_FLIGHT })
        // Six seconds after the link slowed, the queue is gone.
        val drained = log.filter { it.at in SLOW_FROM + 6 * US..SLOW_FROM + 8 * US }
        assertEquals(0, drained.count { !it.underTarget })
        // The bit rate feels for more room now and then; what that queues goes again.
        val after = log.filter { it.at >= SLOW_FROM + 6 * US }
        val overs = after.count { !it.underTarget }
        assertTrue("$overs of ${after.size} over the target", overs * 3 < after.size)
        var run = 0
        val longest = after.maxOf { if (it.underTarget) 0.also { run = 0 } else ++run }
        assertTrue("$longest pictures in a row over the target", longest < 5 * MIN_RATE)
        assertTrue("${rate.bitsPerSecond} bit/s", rate.bitsPerSecond <= SLOW * 5 / 4)
    }
}
