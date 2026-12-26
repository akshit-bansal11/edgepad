package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.link.net.Sas
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.Pin

/** The link, event recorder and clock [LaptopConnectionsTest] drives [LaptopConnections] with. */
internal object LaptopConnectionsFakes {
    class FakeLink(
        val target: Target,
        val events: LinkEvents,
    ) : ManagedLink {
        val sent = ArrayList<Frame>()
        var closedWith: LaptopLink.Cause? = null

        /** A real link posts its close: a test sets this and delivers what was queued by hand, then the close. */
        var holdClose = false
        override val id: Any = Any()
        override var connected = false
        override var wasConnected = false
        override var iconPx = 128
        override var blobs: ((Frame) -> Unit)? = null
        override val queued = 0
        override var via: Transport? = null
        override val lastInputMs = 0L

        var silent = 0L
        override val silentMs: Long get() = silent

        fun accept() {
            connected = true
            wasConnected = true
            events.onConnected()
        }

        fun drop(cause: LaptopLink.Cause = LaptopLink.Cause.LOST) = close(LaptopLink.Closure(cause))

        override fun start() = Unit

        override fun send(frame: Frame) {
            sent.add(frame)
        }

        override fun answerPin(pin: Pin) = Unit

        override fun answerPairing(accepted: Boolean) = Unit

        override fun close(closure: LaptopLink.Closure) {
            if (closedWith != null) return
            closedWith = closure.cause
            connected = false
            if (!holdClose) events.onClosed(closure)
        }
    }

    class Recorder : LaptopConnections.Events {
        val lines = ArrayList<String>()
        var onDeselecting: () -> Unit = {}
        var deselected = 0

        override fun onConnecting(laptop: Laptop) {
            lines.add("connecting ${laptop.id}")
        }

        override fun onConnected(laptop: Laptop) {
            lines.add("connected ${laptop.id}")
        }

        override fun onAwaitingLaptop(laptop: Laptop) {
            lines.add("awaiting ${laptop.id}")
        }

        override fun onPinRequest(laptop: Laptop) {
            lines.add("pin ${laptop.id}")
        }

        override fun onPairingCode(
            laptop: Laptop,
            code: Sas,
        ) {
            lines.add("code ${laptop.id}")
        }

        override fun onPairingConfirm(laptop: Laptop) {
            lines.add("confirm ${laptop.id}")
        }

        override fun onFrame(
            laptop: Laptop,
            frame: Frame,
        ) {
            lines.add("frame ${laptop.id}")
        }

        override fun onRoundTrip(
            laptop: Laptop,
            ms: Double,
        ) {
            lines.add("rtt ${laptop.id}")
        }

        override fun onClosed(
            laptop: Laptop,
            closure: LaptopLink.Closure,
        ) {
            lines.add("closed ${laptop.id}")
        }

        override fun onDeselecting(laptop: Laptop) {
            deselected++
            onDeselecting()
        }

        override fun onSelected(laptop: Laptop?) {
            lines.add("selected ${laptop?.id}")
        }
    }

    class FakeScheduler : Scheduler {
        private class Job(
            val at: Long,
            val run: () -> Unit,
        )

        private val jobs = ArrayList<Job>()
        private var time = 0L

        override fun now(): Long = time

        override fun after(
            delayMs: Long,
            run: () -> Unit,
        ): () -> Unit {
            val job = Job(time + delayMs, run)
            jobs.add(job)
            return { jobs.remove(job) }
        }

        fun advance(ms: Long) {
            val end = time + ms
            while (true) {
                val next = jobs.filter { it.at <= end }.minByOrNull { it.at } ?: break
                jobs.remove(next)
                time = next.at
                next.run()
            }
            time = end
        }
    }
}
