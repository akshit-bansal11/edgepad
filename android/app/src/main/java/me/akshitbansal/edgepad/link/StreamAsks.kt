package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.StreamAsk
import me.akshitbansal.edgepad.protocol.StreamKind
import me.akshitbansal.edgepad.protocol.StreamState
import kotlin.random.Random

/** How long a question or the notification that asks to be tapped waits. */
private const val ASK_MS = 60_000L

/** After "Don't allow", how long that laptop's next requests are turned down unasked. */
private const val REFUSED_MS = 10_000L

/** How long a running camera's job outlives a lost link, to go on if the laptop is straight back. */
private const val LOST_MS = 10_000L

/** Only a paired laptop over the encrypted network link, and not one that took this phone as a second player. */
internal fun streamPeer(laptop: Laptop): StreamAsks.Peer {
    val network = laptop.target is Target.Network && laptop.kind != Transport.BLUETOOTH
    val link = laptop.link?.takeIf { it.connected }
    return StreamAsks.Peer(laptop.id, nameOf(laptop), network && !laptop.state.guest, link)
}

/**
 * What happens when a laptop asks for this phone's camera or screen: who may, what is asked of the person first, and
 * what the laptop is told. One request of each kind at a time, and the phone's own share button takes the screen's
 * place in the same way. Every answer is matched to the request that asked for it, or thrown away. Pure, on the main
 * thread; [Host] does the doing.
 */
class StreamAsks(
    private val host: Host,
) {
    /**
     * [trusted] is a paired laptop over the encrypted network link that did not admit this phone as a guest. [link] is
     * the very connection, or null when there is none: an answer given for one never goes to another.
     */
    data class Peer(
        val id: String,
        val name: String,
        val trusted: Boolean,
        val link: Any? = null,
    )

    interface Host {
        /** The laptop as it is now, or null when it is gone. */
        fun peer(id: String): Peer?

        /** The phone's own switch for its camera: off, no laptop gets it and none is asked about. */
        fun cameraOn(): Boolean

        /** Whether this laptop was allowed the camera. Only that is ever kept: anything else means ask. */
        fun allowed(id: String): Boolean

        fun remember(
            id: String,
            name: String,
        )

        fun forget(id: String)

        /** Unlocked and with the display on: what starting anything takes. */
        fun ready(): Boolean

        /** Edgepad is on screen, so it may ask and may open the camera. */
        fun visible(): Boolean

        /** The camera may be opened although Edgepad is not on screen. */
        fun background(): Boolean

        fun permitted(): Boolean

        fun askConsent(peer: Peer)

        fun dismissConsent()

        fun askPermission()

        /** "Show this phone's screen on <laptop>?", since Android's own question names nobody. */
        fun askShow(peer: Peer)

        fun dismissShow()

        /** Android's own capture question, whose answer comes back under [code]. */
        fun askCapture(code: Int)

        /** The laptop this phone's screen is going to, or null. */
        fun sharingWith(): String?

        fun stopShare()

        /** The notification that asks to be tapped. */
        fun notify(
            peer: Peer,
            kind: StreamKind,
        )

        fun clearNotice(kind: StreamKind)

        /** Whether the camera's notification, which holds Stop, would be seen. */
        fun canShowCamera(): Boolean

        /** Puts that notification up and starts listening for the screen, the notification and its settings. */
        fun showCamera(name: String)

        /**
         * False when the camera cannot be started. [resumed] is a camera already allowed to run going on after a lost
         * link, which the lock does not stop.
         */
        fun openCamera(
            id: String,
            front: Boolean,
            resumed: Boolean,
        ): Boolean

        fun flipCamera(front: Boolean)

        /** Closes the camera, takes its notification down and stops listening. */
        fun closeCamera()

        fun after(
            ms: Long,
            block: () -> Unit,
        )

        /** Keeps the processor up, display off too, for at most [ms]; [sleep] lets it go sooner. */
        fun stayAwake(ms: Long)

        fun sleep()

        /** The camera came on or went off: what holds the link in the background follows. */
        fun cameraChanged()

        fun report(
            id: String,
            text: String,
        )
    }

    private class Job(
        var peer: Peer,
        val kind: StreamKind,
        var front: Boolean,
        /** A laptop asked and is told how it goes; the phone's own button tells nobody. */
        var tell: Boolean = true,
    ) {
        var state: StreamState? = null
        var noticed = false
        var consentUp = false
        var permissionAsked = false
        var showUp = false
        var shown = false
        var lost = false
        var losses = 0

        /** The code Android's answer for the screen must carry, or 0 before it is asked. */
        var code = 0

        val running: Boolean get() = state == StreamState.STARTING || state == StreamState.LIVE
    }

    private val jobs = HashMap<StreamKind, Job>()

    /** Laptops just told "Don't allow", so that one asking again and again cannot keep the dialog up. */
    private val refused = HashSet<Pair<String, StreamKind>>()

    /** The camera is on, or waiting out a lost link: the link is kept off screen however Stay connected is set. */
    val holdsLink: Boolean get() = camera()?.running == true

    /** The lost link of [id] is being waited for: it is tried even with the display off. */
    fun waitsFor(id: String): Boolean = camera()?.let { it.lost && it.peer.id == id } == true

    // Random, so an answer left over from before the process restarted matches nothing.
    private var serial = Random.nextInt(FIRST_CODE, LAST_CODE)

    fun asked(
        peer: Peer,
        text: String,
    ) {
        val ask = StreamAsk.parse(text) ?: return
        when {
            !peer.trusted -> {
                if (ask.start) refuse(peer.id, ask.kind, StreamState.DENIED)
            }

            ask.start -> {
                start(peer, ask)
            }

            else -> {
                stop(ask.kind, peer.id)
            }
        }
    }

    private fun start(
        peer: Peer,
        ask: StreamAsk,
    ) {
        val job = jobs[ask.kind]
        val sharing = host.sharingWith().takeIf { ask.kind == StreamKind.SCREEN }
        when {
            ask.kind == StreamKind.CAMERA && !host.cameraOn() -> {
                refuse(peer.id, ask.kind, StreamState.DENIED)
            }

            job != null && job.peer.id != peer.id -> {
                refuse(peer.id, ask.kind, StreamState.ERROR)
            }

            job != null -> {
                again(job, peer, ask)
            }

            !host.ready() -> {
                refuse(peer.id, ask.kind, StreamState.LOCKED)
            }

            ask.kind == StreamKind.CAMERA && (peer.id to ask.kind) in refused && !host.allowed(peer.id) -> {
                refuse(peer.id, ask.kind, StreamState.DENIED)
            }

            ask.kind == StreamKind.SCREEN && (peer.id to ask.kind) in refused && sharing == null -> {
                refuse(peer.id, ask.kind, StreamState.DENIED)
            }

            sharing != null && sharing != peer.id -> {
                refuse(peer.id, ask.kind, StreamState.ERROR)
            }

            else -> {
                val next = Job(peer, ask.kind, ask.front)
                jobs[ask.kind] = next
                if (sharing != null) {
                    set(next, StreamState.LIVE)
                } else {
                    if (next.kind == StreamKind.SCREEN) expire(next)
                    advance(next)
                }
            }
        }
    }

    // Asked again: the answer is repeated, and nothing is asked of the person twice.
    private fun again(
        job: Job,
        peer: Peer,
        ask: StreamAsk,
    ) {
        job.tell = true
        if (!job.running && !host.ready()) return end(job, StreamState.LOCKED)
        // Turning the camera round is switching it on again, which a locked phone does not allow.
        if (job.kind == StreamKind.CAMERA && ask.front != job.front && host.ready()) {
            job.front = ask.front
            if (job.running && !job.lost) host.flipCamera(ask.front)
        }
        if (job.lost && peer.link != null) resume(job) else job.state?.let { refuse(peer.id, job.kind, it) }
    }

    /** The phone's own share button. False when a request for the screen is already waiting: nothing changes. */
    fun shareTapped(peer: Peer): Boolean {
        if (jobs[StreamKind.SCREEN] != null) return false
        val job = Job(peer, StreamKind.SCREEN, front = false, tell = false)
        job.shown = true
        jobs[job.kind] = job
        expire(job)
        advance(job)
        return true
    }

    private fun expire(job: Job) {
        host.after(ASK_MS) {
            if (jobs[job.kind] === job && !job.running) end(job, StreamState.OFF)
        }
    }

    /** Takes a request as far as it can go now. */
    private fun advance(job: Job) {
        if (job.running) return
        if (!host.ready()) return end(job, StreamState.LOCKED)
        if (job.kind == StreamKind.SCREEN) return advanceScreen(job)
        when {
            !host.allowed(job.peer.id) -> {
                if (!host.visible()) return await(job)
                asking(job)
                if (!job.consentUp) {
                    job.consentUp = true
                    host.askConsent(job.peer)
                }
            }

            !host.permitted() -> {
                if (!host.visible()) return await(job)
                asking(job)
                if (!job.permissionAsked) {
                    job.permissionAsked = true
                    host.askPermission()
                }
            }

            !host.visible() && !host.background() -> {
                await(job)
            }

            else -> {
                open(job)
            }
        }
    }

    private fun advanceScreen(job: Job) {
        if (!host.visible()) return await(job)
        asking(job)
        if (!job.shown) {
            if (!job.showUp) {
                job.showUp = true
                host.askShow(job.peer)
            }
        } else if (job.code == 0) {
            host.askCapture(nextCode(job))
        }
    }

    private fun asking(job: Job) {
        host.clearNotice(job.kind)
        set(job, StreamState.ASKING)
    }

    private fun open(job: Job) {
        host.clearNotice(job.kind)
        if (!host.canShowCamera()) return end(job, StreamState.ERROR)
        set(job, StreamState.STARTING)
        host.showCamera(job.peer.name)
        // Looked at again with the screen now listened to: it may have gone off since the request.
        if (!host.ready()) return end(job, StreamState.LOCKED)
        if (!host.openCamera(job.peer.id, job.front, resumed = false)) {
            end(job, if (host.ready()) StreamState.ERROR else StreamState.LOCKED)
        }
    }

    /** Only a tap can carry this further: one notification, once, for a minute. */
    private fun await(job: Job) {
        set(job, StreamState.ASKING)
        if (job.noticed) return
        job.noticed = true
        host.notify(job.peer, job.kind)
        host.after(ASK_MS) {
            val asked = job.consentUp || job.permissionAsked || job.showUp || job.code != 0
            if (jobs[job.kind] === job && job.state == StreamState.ASKING && !asked) end(job, StreamState.OFF)
        }
    }

    private fun stop(
        kind: StreamKind,
        id: String,
    ) {
        val job = jobs[kind]
        if (job?.peer?.id == id) {
            job.tell = true
            return end(job, StreamState.OFF)
        }
        // A share the phone's own button began.
        if (kind == StreamKind.SCREEN && host.sharingWith() == id) host.stopShare()
        refuse(id, kind, StreamState.OFF)
    }

    private fun set(
        job: Job,
        state: StreamState,
    ) {
        if (job.state == state) return
        job.state = state
        if (job.tell) refuse(job.peer.id, job.kind, state)
        if (job.kind == StreamKind.CAMERA && job.running) host.cameraChanged()
    }

    private fun refuse(
        id: String,
        kind: StreamKind,
        state: StreamState,
    ) = host.report(id, state.of(kind))

    private fun end(
        job: Job,
        state: StreamState,
        silent: Boolean = false,
    ) {
        jobs.remove(job.kind)
        host.clearNotice(job.kind)
        if (job.kind == StreamKind.CAMERA) {
            if (job.consentUp) host.dismissConsent()
            if (job.lost) host.sleep()
            host.closeCamera()
            if (job.running) host.cameraChanged()
        } else {
            if (job.showUp) host.dismissShow()
            if (job.running) host.stopShare()
        }
        if (job.tell && !silent) refuse(job.peer.id, job.kind, state)
    }

    private fun camera(): Job? = jobs[StreamKind.CAMERA]

    private fun screen(): Job? = jobs[StreamKind.SCREEN]

    /** The person's answer to [Host.askConsent]. */
    fun consented(
        peer: Peer,
        allow: Boolean,
    ) {
        if (allow) host.remember(peer.id, peer.name)
        val job = camera()?.takeIf { it.peer.id == peer.id } ?: return
        job.consentUp = false
        if (allow) advance(job) else turnDown(job)
    }

    /** The question was closed unanswered, which is "Don't allow". */
    fun consentDismissed() {
        val job = camera()?.takeIf { it.consentUp } ?: return
        job.consentUp = false
        turnDown(job)
    }

    // This one request: nothing is stored, and the next one asks again.
    private fun turnDown(job: Job) {
        holdOff(job.peer.id, job.kind)
        end(job, StreamState.DENIED)
    }

    private fun holdOff(
        id: String,
        kind: StreamKind,
    ) {
        refused.add(id to kind)
        host.after(REFUSED_MS) { refused.remove(id to kind) }
    }

    /** The phone's camera switch went off: a request or a running camera ends, and the laptop is told. */
    fun switchedOff() {
        camera()?.let { end(it, StreamState.DENIED) }
    }

    /** A laptop's own switch in the settings. */
    fun consentChanged(
        id: String,
        name: String,
        allow: Boolean,
    ) {
        if (allow) return host.remember(id, name)
        host.forget(id)
        camera()?.takeIf { it.peer.id == id }?.let { end(it, StreamState.DENIED) }
    }

    fun permissionAnswered(granted: Boolean) {
        val job = camera()?.takeIf { it.permissionAsked && !it.running } ?: return
        job.permissionAsked = false
        if (granted) advance(job) else end(job, StreamState.DENIED)
    }

    /** The person's answer to [Host.askShow]. */
    fun showAnswered(
        id: String,
        allow: Boolean,
    ) {
        val job = screen()?.takeIf { it.showUp && it.peer.id == id } ?: return
        job.showUp = false
        if (!allow) return denyShow(job)
        job.shown = true
        advance(job)
    }

    fun showDismissed() {
        val job = screen()?.takeIf { it.showUp } ?: return
        job.showUp = false
        if (job.tell) holdOff(job.peer.id, job.kind)
        end(job, StreamState.OFF)
    }

    // The phone's own share button holds nothing off: only a laptop asks again and again.
    private fun denyShow(job: Job) {
        if (job.tell) holdOff(job.peer.id, job.kind)
        end(job, StreamState.DENIED)
    }

    // The request still waiting under [code], with the same laptop on the same connection; else it is thrown away.
    private fun waiting(code: Int): Pair<Job, Peer>? {
        val job = screen()?.takeIf { it.code == code && !it.running } ?: return null
        val now = host.peer(job.peer.id)
        if (now != null && now.trusted && now.link != null && now.link === job.peer.link) return job to now
        end(job, StreamState.OFF)
        return null
    }

    private fun nextCode(job: Job): Int {
        serial = if (serial >= LAST_CODE) FIRST_CODE else serial + 1
        job.code = serial
        return serial
    }

    /** A second Android question for the same request, after the notification permission: its new code, or null. */
    fun recode(code: Int): Int? = waiting(code)?.let { (job, _) -> nextCode(job) }

    /** Android's answer under [code]: the laptop to send the screen to, or null when there is none to send to. */
    fun captured(
        code: Int,
        allowed: Boolean,
    ): Peer? {
        val (job, now) = waiting(code) ?: return null
        when {
            !allowed -> denyShow(job)
            !host.ready() -> end(job, StreamState.LOCKED)
            job.tell -> set(job, StreamState.STARTING)
            else -> jobs.remove(job.kind)
        }
        return now.takeIf { allowed && host.ready() }
    }

    /** The question under [code] could not be put at all. */
    fun captureFailed(code: Int) {
        screen()?.takeIf { it.code == code && !it.running }?.let { end(it, StreamState.ERROR) }
    }

    fun cameraLive() {
        camera()?.takeIf { it.state == StreamState.STARTING }?.let { set(it, StreamState.LIVE) }
    }

    fun cameraOver(state: StreamState) {
        camera()?.takeIf { it.running && !it.lost }?.let { end(it, state) }
    }

    fun shareStarted(id: String) {
        screen()?.takeIf { it.peer.id == id && it.state == StreamState.STARTING }?.let { set(it, StreamState.LIVE) }
    }

    fun shareEnded() {
        val job = screen()?.takeIf { it.running } ?: return
        val state =
            when {
                !host.ready() -> StreamState.LOCKED
                job.state == StreamState.STARTING -> StreamState.ERROR
                else -> StreamState.OFF
            }
        jobs.remove(job.kind)
        refuse(job.peer.id, job.kind, state)
    }

    /**
     * Stop on the camera's notification. That laptop's yes is taken back, so its next request asks here; and as with
     * "Don't allow", one that comes straight away, after a link that dropped before the stop was told, is turned down.
     */
    fun stopCamera() {
        val job = camera() ?: return
        host.forget(job.peer.id)
        holdOff(job.peer.id, job.kind)
        end(job, StreamState.OFF)
    }

    /** The display went off: a camera already live goes on, one still starting does not. A share ends by itself. */
    fun displayOff() {
        camera()?.takeIf { it.state != StreamState.LIVE }?.let { end(it, StreamState.LOCKED) }
    }

    /** Notifications or their channel were switched: a camera nobody can stop does not stay on. */
    fun noticesChanged() {
        val job = camera()?.takeIf { it.running } ?: return
        if (!host.canShowCamera()) end(job, StreamState.OFF)
    }

    fun noticeSwiped() {
        camera()?.takeIf { it.running }?.let { host.showCamera(it.peer.name) }
    }

    fun shown() {
        jobs.values.toList().forEach(::advance)
    }

    /** Edgepad left the screen. */
    fun hidden() {
        screen()?.takeIf { it.showUp }?.let { end(it, StreamState.OFF) }
        val job = camera() ?: return
        if (job.consentUp || (job.running && !host.background())) end(job, StreamState.OFF)
    }

    /** The screen is being rebuilt and our questions went with it: the next [shown] asks again. */
    fun rebuilt() {
        camera()?.consentUp = false
        screen()?.showUp = false
    }

    /** The person ended the link to [id]: everything of its stops, with nothing left to tell it. */
    fun gone(id: String) {
        jobs.values.filter { it.peer.id == id }.forEach { end(it, StreamState.OFF, silent = true) }
        if (host.sharingWith() == id) host.stopShare()
    }

    /** The link to [id] dropped by itself: a running camera waits [LOST_MS], closed, for it to come back. */
    fun lost(id: String) {
        // Only a camera that was really on waits: one still starting must not open later behind the lock.
        val job = camera()?.takeIf { it.peer.id == id && (it.state == StreamState.LIVE || it.lost) }
        if (job == null) return gone(id)
        if (job.lost) return
        screen()?.takeIf { it.peer.id == id }?.let { end(it, StreamState.OFF, silent = true) }
        if (host.sharingWith() == id) host.stopShare()
        job.lost = true
        val loss = ++job.losses
        host.closeCamera()
        host.stayAwake(LOST_MS)
        host.after(LOST_MS) {
            if (jobs[job.kind] === job && job.lost && job.losses == loss) end(job, StreamState.OFF, silent = true)
        }
    }

    fun back(id: String) {
        camera()?.takeIf { it.lost && it.peer.id == id }?.let(::resume)
    }

    private fun resume(job: Job) {
        val now = host.peer(job.peer.id)?.takeIf { it.trusted && it.link != null }
        if (now == null || !host.allowed(job.peer.id) || !host.canShowCamera()) {
            return end(job, StreamState.OFF)
        }
        job.peer = now
        job.lost = false
        host.sleep()
        job.state = null
        set(job, StreamState.STARTING)
        host.showCamera(now.name)
        if (!host.openCamera(now.id, job.front, resumed = true)) end(job, StreamState.ERROR)
    }

    fun forgotten(id: String) {
        gone(id)
        host.forget(id)
    }

    companion object {
        /** Request codes of the screen's questions, above every fixed one. */
        const val FIRST_CODE = 1_000
        private const val LAST_CODE = 60_000
    }
}
