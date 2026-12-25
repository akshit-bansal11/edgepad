package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.protocol.StreamAsk
import me.akshitbansal.edgepad.protocol.StreamKind
import me.akshitbansal.edgepad.protocol.StreamState

/** How long the notification that asks to be tapped waits. */
private const val NOTICE_MS = 60_000L

/**
 * What happens when a laptop asks for this phone's camera or screen: who may, what is asked of the person first, and
 * what the laptop is told. One request of each kind at a time. Pure, on the main thread; [Host] does the doing.
 */
class StreamAsks(
    private val host: Host,
) {
    /** [trusted] is a paired laptop over the encrypted network link that did not admit this phone as a guest. */
    data class Peer(
        val id: String,
        val name: String,
        val trusted: Boolean,
    )

    interface Host {
        /** What the person answered for this laptop's camera, or null when never asked. */
        fun consent(id: String): Boolean?

        fun remember(
            id: String,
            name: String,
            allow: Boolean,
        )

        fun forget(id: String)

        fun locked(): Boolean

        /** Edgepad is on screen, so it may ask and may open the camera. */
        fun visible(): Boolean

        /** The camera may be opened although Edgepad is not on screen. */
        fun background(): Boolean

        fun permitted(): Boolean

        fun askConsent(peer: Peer)

        fun dismissConsent()

        fun askPermission()

        /** Android's own capture question. */
        fun askCapture(id: String)

        /** The laptop this phone's screen is going to, or null. */
        fun sharingWith(): String?

        fun stopShare()

        /** The notification that asks to be tapped. */
        fun notify(
            peer: Peer,
            kind: StreamKind,
        )

        fun clearNotice(kind: StreamKind)

        /** False when the camera cannot be started at all. */
        fun openCamera(
            id: String,
            front: Boolean,
        ): Boolean

        fun flipCamera(front: Boolean)

        fun closeCamera()

        fun after(
            ms: Long,
            block: () -> Unit,
        )

        fun report(
            id: String,
            text: String,
        )
    }

    private class Job(
        val peer: Peer,
        val kind: StreamKind,
        var front: Boolean,
    ) {
        var state: StreamState? = null
        var noticed = false
        var consentUp = false
        var permissionAsked = false
        var captureAsked = false

        val running: Boolean get() = state == StreamState.STARTING || state == StreamState.LIVE
    }

    private val jobs = HashMap<StreamKind, Job>()

    fun asked(
        peer: Peer,
        text: String,
    ) {
        val ask = StreamAsk.parse(text) ?: return
        when {
            !peer.trusted -> if (ask.start) refuse(peer.id, ask.kind, StreamState.DENIED)
            ask.start -> start(peer, ask)
            else -> stop(ask.kind, peer.id)
        }
    }

    private fun start(
        peer: Peer,
        ask: StreamAsk,
    ) {
        val job = jobs[ask.kind]
        val sharing = host.sharingWith().takeIf { ask.kind == StreamKind.SCREEN }
        when {
            host.locked() -> {
                val own = job?.takeIf { it.peer.id == peer.id }
                if (own != null) end(own, StreamState.LOCKED) else refuse(peer.id, ask.kind, StreamState.LOCKED)
            }

            job != null && job.peer.id != peer.id -> {
                refuse(peer.id, ask.kind, StreamState.ERROR)
            }

            // Asked again: the answer is repeated, and nothing is asked of the person twice.
            job != null -> {
                if (ask.kind == StreamKind.CAMERA && ask.front != job.front) {
                    job.front = ask.front
                    if (job.running) host.flipCamera(ask.front)
                }
                job.state?.let { refuse(peer.id, ask.kind, it) }
            }

            ask.kind == StreamKind.CAMERA && host.consent(peer.id) == false -> {
                refuse(peer.id, ask.kind, StreamState.DENIED)
            }

            sharing != null && sharing != peer.id -> {
                refuse(peer.id, ask.kind, StreamState.ERROR)
            }

            else -> {
                val next = Job(peer, ask.kind, ask.front)
                jobs[ask.kind] = next
                if (sharing != null) set(next, StreamState.LIVE) else advance(next)
            }
        }
    }

    /** Takes a request as far as it can go now. */
    private fun advance(job: Job) {
        if (job.running) return
        if (host.locked()) return end(job, StreamState.LOCKED)
        if (job.kind == StreamKind.SCREEN) {
            if (!host.visible()) return await(job)
            host.clearNotice(job.kind)
            set(job, StreamState.ASKING)
            if (!job.captureAsked) {
                job.captureAsked = true
                host.askCapture(job.peer.id)
            }
            return
        }
        val consent = host.consent(job.peer.id)
        when {
            consent == false -> end(job, StreamState.DENIED)

            consent == null -> {
                if (!host.visible()) return await(job)
                host.clearNotice(job.kind)
                set(job, StreamState.ASKING)
                if (!job.consentUp) {
                    job.consentUp = true
                    host.askConsent(job.peer)
                }
            }

            !host.permitted() -> {
                if (!host.visible()) return await(job)
                host.clearNotice(job.kind)
                set(job, StreamState.ASKING)
                if (!job.permissionAsked) {
                    job.permissionAsked = true
                    host.askPermission()
                }
            }

            !host.visible() && !host.background() -> await(job)

            else -> {
                host.clearNotice(job.kind)
                set(job, StreamState.STARTING)
                if (!host.openCamera(job.peer.id, job.front)) end(job, StreamState.ERROR)
            }
        }
    }

    /** Only a tap can carry this further: one notification, once, for a minute. */
    private fun await(job: Job) {
        set(job, StreamState.ASKING)
        if (job.noticed) return
        job.noticed = true
        host.notify(job.peer, job.kind)
        host.after(NOTICE_MS) {
            val asked = job.consentUp || job.permissionAsked || job.captureAsked
            if (jobs[job.kind] === job && job.state == StreamState.ASKING && !asked) end(job, StreamState.OFF)
        }
    }

    private fun stop(
        kind: StreamKind,
        id: String,
    ) {
        val job = jobs[kind]
        if (job?.peer?.id == id) return end(job, StreamState.OFF)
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
        host.report(job.peer.id, state.of(job.kind))
    }

    private fun refuse(
        id: String,
        kind: StreamKind,
        state: StreamState,
    ) = host.report(id, state.of(kind))

    private fun end(
        job: Job,
        state: StreamState,
        tell: Boolean = true,
    ) {
        jobs.remove(job.kind)
        host.clearNotice(job.kind)
        if (job.kind == StreamKind.CAMERA) {
            if (job.consentUp) host.dismissConsent()
            host.closeCamera()
        } else if (job.running) {
            host.stopShare()
        }
        if (tell) refuse(job.peer.id, job.kind, state)
    }

    private fun camera(): Job? = jobs[StreamKind.CAMERA]

    /** The person's answer to [Host.askConsent]. */
    fun consented(
        peer: Peer,
        allow: Boolean,
    ) {
        host.remember(peer.id, peer.name, allow)
        val job = camera()?.takeIf { it.peer.id == peer.id } ?: return
        job.consentUp = false
        advance(job)
    }

    /** The question was closed unanswered: nothing is remembered. */
    fun consentDismissed() {
        val job = camera()?.takeIf { it.consentUp } ?: return
        job.consentUp = false
        end(job, StreamState.OFF)
    }

    /** The switch in the settings. */
    fun consentChanged(
        id: String,
        name: String,
        allow: Boolean,
    ) {
        host.remember(id, name, allow)
        val job = camera()?.takeIf { it.peer.id == id } ?: return
        if (!allow) end(job, StreamState.DENIED)
    }

    fun permissionAnswered(granted: Boolean) {
        val job = camera()?.takeIf { it.permissionAsked && !it.running } ?: return
        job.permissionAsked = false
        if (granted) advance(job) else end(job, StreamState.DENIED)
    }

    fun captureAnswered(
        id: String,
        allowed: Boolean,
    ) {
        val job = jobs[StreamKind.SCREEN]?.takeIf { it.peer.id == id && !it.running } ?: return
        if (allowed) set(job, StreamState.STARTING) else end(job, StreamState.DENIED)
    }

    fun cameraLive() {
        camera()?.takeIf { it.state == StreamState.STARTING }?.let { set(it, StreamState.LIVE) }
    }

    fun cameraOver(state: StreamState) {
        camera()?.takeIf { it.running }?.let { end(it, state) }
    }

    fun shareStarted(id: String) {
        jobs[StreamKind.SCREEN]?.takeIf { it.peer.id == id }?.let { set(it, StreamState.LIVE) }
    }

    fun shareEnded() {
        val job = jobs[StreamKind.SCREEN]?.takeIf { it.running } ?: return
        val state =
            when {
                host.locked() -> StreamState.LOCKED
                job.state == StreamState.STARTING -> StreamState.ERROR
                else -> StreamState.OFF
            }
        jobs.remove(job.kind)
        refuse(job.peer.id, job.kind, state)
    }

    /** Stop on the camera's notification. */
    fun stopCamera() {
        camera()?.let { end(it, StreamState.OFF) }
    }

    /** The screen went off or locked; a share ends by itself. */
    fun phoneLocked() {
        camera()?.let { end(it, StreamState.LOCKED) }
    }

    fun shown() {
        jobs.values.toList().forEach(::advance)
    }

    /** Edgepad left the screen. */
    fun hidden() {
        val job = camera() ?: return
        if (job.consentUp || (job.running && !host.background())) end(job, StreamState.OFF)
    }

    /** The screen is being rebuilt and our question went with it: the next [shown] asks again. */
    fun rebuilt() {
        camera()?.let { it.consentUp = false }
    }

    /** The link to [id] ended: everything of its stops, with nothing left to tell it. */
    fun gone(id: String) {
        jobs.values.filter { it.peer.id == id }.forEach { end(it, StreamState.OFF, tell = false) }
        if (host.sharingWith() == id) host.stopShare()
    }

    fun forgotten(id: String) {
        gone(id)
        host.forget(id)
    }
}
