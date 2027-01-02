package me.akshitbansal.edgepad.link

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import me.akshitbansal.edgepad.link.net.Sas
import me.akshitbansal.edgepad.link.notify.PhoneNotificationRelay
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind

/** Time and delayed work, apart so the manager's tests can wind the clock by hand. */
interface Scheduler {
    fun now(): Long

    /** Runs [run] on the main thread after [delayMs]; the function returned cancels it. */
    fun after(
        delayMs: Long,
        run: () -> Unit,
    ): () -> Unit
}

/** The real [Scheduler]: time since boot, which a wall-clock change cannot move, and the main looper. */
class MainScheduler : Scheduler {
    private val handler = Handler(Looper.getMainLooper())

    override fun now(): Long = SystemClock.elapsedRealtime()

    override fun after(
        delayMs: Long,
        run: () -> Unit,
    ): () -> Unit {
        val job = Runnable(run)
        handler.postDelayed(job, delayMs)
        return { handler.removeCallbacks(job) }
    }
}

/**
 * Every laptop this phone is connected to or trying to reach. [selected] gets [send] and is the one the screens draw;
 * the others stay connected, are pinged slowly and retry on their own when lost.
 *
 * Main thread only. It outlives a rebuilt activity: the new one sets [events], which is read when each event is
 * delivered, so nothing lands on the dead activity. The links already post to the main thread, so a rebuild is one
 * message and no event can fall between the two activities.
 *
 * The retry rules are the activity's, per laptop. Retrying needs [foreground] and [reconnect]; a quick retry needs
 * only [foreground].
 */
class LaptopConnections(
    private val links: LinkFactory,
    private val scheduler: Scheduler,
    var events: Events,
    /** Null, as in most tests, holds no retry back. */
    private val networks: Networks? = null,
    /** Null, as in most tests, ignores a laptop that asks for this phone's camera or screen. */
    private val asks: StreamAsks? = null,
    /** Told when the Wi-Fi is to be kept awake and when it no longer is; see [holdsWifi]. */
    private val keepWifiAwake: (Boolean) -> Unit = {},
) {
    private var wifiHeld = false

    /** Stops the network watch; null while no lost laptop is being waited for. */
    private var unwatch: (() -> Unit)? = null

    /** A [LinkEvents] with the laptop named, plus what the manager itself decides. */
    interface Events {
        /** An attempt began, whether a [connect] or a retry. */
        fun onConnecting(laptop: Laptop)

        fun onConnected(laptop: Laptop)

        fun onAwaitingLaptop(laptop: Laptop)

        /** [Laptop.pinAttemptsLeft] holds the count. */
        fun onPinRequest(laptop: Laptop)

        fun onPairingCode(
            laptop: Laptop,
            code: Sas,
        )

        fun onPairingConfirm(laptop: Laptop)

        /** Only a frame [Laptop.state] kept; the state is already updated. */
        fun onFrame(
            laptop: Laptop,
            frame: Frame,
        )

        /** TEXT 69 `REMOTE_JOIN` from a proved local network link, carrying validated account and laptop device ids. */
        fun onRemoteJoin(
            laptop: Laptop,
            accountId: String,
            laptopDev: String,
        ) {}

        /** [Laptop.rtt] already holds [ms]. */
        fun onRoundTrip(
            laptop: Laptop,
            ms: Double,
        )

        /** Any laptop's link; [selected] says whether it was the one on screen. */
        fun onClosed(
            laptop: Laptop,
            closure: LaptopLink.Closure,
        )

        /**
         * [laptop] is about to stop being [selected], and still is: the last moment a release can reach it. Every
         * change of selection comes through here first.
         */
        fun onDeselecting(laptop: Laptop)

        /** [selected] changed. Null when no laptop is left to select. */
        fun onSelected(laptop: Laptop?)

        /**
         * Nobody listening: the manager outlives an activity Android destroyed while Stay connected holds the
         * process (see [LinkSession]). The records still update; only the screens are not told.
         */
        object None : Events {
            override fun onConnecting(laptop: Laptop) = Unit

            override fun onConnected(laptop: Laptop) = Unit

            override fun onAwaitingLaptop(laptop: Laptop) = Unit

            override fun onPinRequest(laptop: Laptop) = Unit

            override fun onPairingCode(
                laptop: Laptop,
                code: Sas,
            ) = Unit

            override fun onPairingConfirm(laptop: Laptop) = Unit

            override fun onFrame(
                laptop: Laptop,
                frame: Frame,
            ) = Unit

            override fun onRoundTrip(
                laptop: Laptop,
                ms: Double,
            ) = Unit

            override fun onClosed(
                laptop: Laptop,
                closure: LaptopLink.Closure,
            ) = Unit

            override fun onDeselecting(laptop: Laptop) = Unit

            override fun onSelected(laptop: Laptop?) = Unit
        }
    }

    private val all = ArrayList<Laptop>()

    val laptops: List<Laptop> get() = all

    var selected: Laptop? = null
        private set

    /** The activity is started. Off, waiting attempts are dropped; back on, every lost laptop tries at once. */
    var foreground = false
        set(value) {
            field = value
            syncWifi()
            refreshRetries()
        }

    /**
     * The process is kept alive past the screen by the Stay connected service, so lost laptops go on retrying with the
     * app minimized, up to [MAX_ATTEMPTS] like anywhere else. Off, leaving the foreground holds the retries.
     */
    var keepAlive = false
        set(value) {
            field = value
            // Turning it on while a laptop is already reconnecting in the background must restart that retry.
            refreshRetries()
        }

    /**
     * The phone's screen is on. The timers stop while the CPU sleeps with it off, so a retry would connect and then
     * leave the link unpinged until the laptop drops it: retries wait for the screen. A working link is left alone.
     */
    var screenOn = true
        set(value) {
            field = value
            refreshRetries()
        }

    /** The "Reconnect" setting. */
    var reconnect = false
        set(value) {
            field = value
            refreshRetries()
        }

    /**
     * The "Lock laptop when the phone drops" setting, as CONTROL 15 to every laptop that names autolock: after each of
     * its TEXT 9, and to every connected one when it changes. Only a drop with no GOODBYE ever locks; a phone killed
     * by the system or put into doze sends none, so the laptop counts that as a drop too.
     */
    var autoLock = false
        set(value) {
            if (value == field) return
            field = value
            all.forEach(::sendAutoLock)
        }

    /** A screen showing the round trip is up: [selected] is pinged every [PING_FAST_MS], not [PING_SLOW_MS]. */
    var fastPing = false
        set(value) {
            val rising = value && !field
            field = value
            // The tick waiting may be a slow one.
            if (rising) selected?.let(::startPinger)
        }

    /**
     * Connects to [target], ending any link that laptop already had; other laptops are left alone. Selects it when
     * nothing is selected or [select] says so. [tapped] is the owner's own tap, which starts a fresh set of attempts
     * and earns the one quick retry; a retry or the automatic connect at start never does. [replacing] names the same
     * laptop's records over other transports: once this one connects, it takes their selection and they end.
     *
     * Only [Target.key] finds a record. TEXT DEVICE is a claim, and over Bluetooth nothing proves it, so what a laptop
     * says of itself never ends a link, removes a record or moves the selection: a laptop reached over Bluetooth and
     * the network is two records. Wi-Fi and USB share a key because EDGL1 verifies that pinned id on every connect.
     */
    fun connect(
        target: Target,
        name: String,
        kind: Transport,
        tapped: Boolean = false,
        select: Boolean = false,
        replacing: List<String> = emptyList(),
    ) {
        val laptop =
            all.firstOrNull { it.id == target.key }
                ?: Laptop(target.key, name, kind, target).also { all.add(it) }
        laptop.name = name
        laptop.kind = kind
        laptop.reconnecting = false
        laptop.replacing = replacing
        laptop.siblings = replacing
        laptop.guestRetries = 0
        laptop.heldUntil = 0
        laptop.handedTo = null
        if (tapped) laptop.attempts = 0
        if (selected == null || (select && laptop !== selected)) change(laptop)
        // A switch to another transport of the same laptop: the working link ends first and on purpose, so the laptop
        // sees one phone let go and not a second address take over. The new one connects once that close is done.
        val working = replacing.mapNotNull(::find).filter { it !== laptop && it.link?.connected == true }
        if (working.isEmpty()) {
            open(laptop, target)
        } else {
            stopRetry(laptop)
            // An attempt of this record's own already in flight would reach the laptop while the old link is up.
            // Cleared first, as in [open], so its close is an event for a closed link.
            val stale = laptop.link
            laptop.link = null
            stale?.close(LaptopLink.Closure(LaptopLink.Cause.ENDED))
            laptop.awaitingClose = working.map { it.id }
            laptop.switchTarget = target
            for (old in working) {
                old.handedTo = laptop.id
                end(old)
            }
        }
        // A QR target gets no quick retry: it would resume without the secret and fall back to a typed code.
        laptop.quickRetryLeft = tapped && (target as? Target.Network)?.qrSecret == null
    }

    /** Ends [id]'s link and its retries. The laptop stays listed; if it was [selected], the next connected one is. */
    fun disconnect(id: String) {
        val laptop = find(id) ?: return
        laptop.letGo++
        moveOn(laptop)
        end(laptop)
    }

    /** [disconnect], and off the list. If it was [selected], the next connected laptop is, or none. */
    fun forget(id: String) {
        val laptop = find(id) ?: return
        laptop.letGo++
        all.remove(laptop)
        if (selected === laptop) change(all.firstOrNull { it.connected })
        end(laptop)
    }

    /** Never touches a link or a retry: selecting a lost laptop leaves the others as they are. */
    fun select(id: String) {
        val laptop = find(id) ?: return
        if (laptop !== selected) change(laptop)
    }

    fun send(frame: Frame) {
        selected?.link?.send(frame)
    }

    fun sendTo(
        id: String,
        frame: Frame,
    ) {
        find(id)?.link?.send(frame)
    }

    /** The reconnect screen's "Try now". */
    fun retryNow(id: String) {
        val laptop = find(id) ?: return
        stopRetry(laptop)
        if (laptop.link != null) return
        if (laptop.attempts >= MAX_ATTEMPTS) laptop.attempts = 0
        if (retrying(laptop)) open(laptop, laptop.target)
    }

    /** The reconnect screen left: no more attempts, and one in flight ends with no event. */
    fun stopRetrying(id: String) {
        val laptop = find(id) ?: return
        laptop.letGo++
        stopRetry(laptop)
        cancelSwitch(laptop)
        asks?.gone(laptop.id)
        laptop.reconnecting = false
        val attempt = laptop.link
        if (attempt != null && !attempt.connected) {
            laptop.link = null
            attempt.close(LaptopLink.Closure(LaptopLink.Cause.ENDED))
        }
        syncWifi()
        syncWatch()
        moveOn(laptop)
    }

    /**
     * Closes every link with [cause], for the linger and for the app going away. A laptop already lost and waiting is
     * left as it is, so coming back still tries it. [goodbye] false is the linger's: see [LaptopLink.Closure.goodbye].
     */
    fun closeAll(
        cause: LaptopLink.Cause,
        goodbye: Boolean = true,
    ) {
        // This phone is ending them: said first, so that the order the closes arrive in cannot matter.
        all.forEach { asks?.gone(it.id) }
        all.forEach { it.link?.close(LaptopLink.Closure(cause, goodbye = goodbye)) }
    }

    /**
     * The user's Disconnect all: every link ends and every retry still waiting is dropped, so that nothing comes back
     * by itself. [closeAll] alone leaves a lost laptop to its retries, which is what the linger wants.
     */
    fun disconnectAll() {
        // A switch under way is called off with the rest: no record it closed gets itself back when its close arrives.
        for (laptop in all) laptop.handedTo = null
        closeAll(LaptopLink.Cause.ENDED)
        for (laptop in all.toList()) stopRetrying(laptop.id)
    }

    /**
     * The app is going away: every link closes and no event follows, for an activity that is no longer there. [goodbye]
     * false is for the system destroying the activity: nobody chose to leave, so it counts as a lost link, as the
     * linger does.
     */
    fun shutDown(goodbye: Boolean = true) {
        for (laptop in all) {
            stopRetry(laptop)
            stopPinger(laptop)
            val link = laptop.link
            // Cleared first, as in [open]: this link's own close is then an event for a closed link.
            laptop.link = null
            link?.close(LaptopLink.Closure(LaptopLink.Cause.ENDED, goodbye = goodbye))
        }
        all.clear()
        selected = null
        syncWifi()
        syncWatch()
    }

    private fun find(id: String): Laptop? = all.firstOrNull { it.id == id }

    private fun sendAutoLock(laptop: Laptop) {
        if (!laptop.connected || !PhoneFeatures.on(Feature.AUTO_LOCK, laptop.state.features)) return
        laptop.link?.send(ControlId.AUTO_LOCK.set(if (autoLock) 1 else 0))
    }

    /** The only place [selected] moves. */
    private fun change(laptop: Laptop?) {
        selected?.let(events::onDeselecting)
        selected = laptop
        syncWifi()
        events.onSelected(laptop)
        // The tick waiting for this laptop may be a slow one.
        if (fastPing && laptop?.connected == true) startPinger(laptop)
    }

    /** [laptop] is done with for now: if the screens were on it, they go to the next connected laptop, if any. */
    private fun moveOn(laptop: Laptop) {
        if (laptop === selected) all.firstOrNull { it !== laptop && it.connected }?.let(::change)
    }

    // Only a link lost by accident leaves a running camera a short while to come back. Every cause is named, so that a
    // new one does not get that by default.
    private fun endStreams(
        id: String,
        cause: LaptopLink.Cause,
        switching: Boolean,
    ) {
        val asks = asks ?: return
        when (cause) {
            LaptopLink.Cause.LOST,
            LaptopLink.Cause.UNREACHABLE,
            LaptopLink.Cause.NO_ANSWER,
            -> {
                if (switching) asks.gone(id) else asks.lost(id)
            }

            LaptopLink.Cause.ENDED,
            LaptopLink.Cause.REFUSED,
            LaptopLink.Cause.MISMATCH,
            LaptopLink.Cause.UNEXPECTED,
            LaptopLink.Cause.NO_PERMISSION,
            LaptopLink.Cause.PIN_LOCKED,
            LaptopLink.Cause.NOT_PAIRED,
            LaptopLink.Cause.NOT_THIS_LAPTOP,
            LaptopLink.Cause.PAIRING_FAILED,
            LaptopLink.Cause.PAIRING_LOCKED,
            LaptopLink.Cause.QR_GONE,
            LaptopLink.Cause.NO_DIRECT_PATH,
            LaptopLink.Cause.LAPTOP_OFFLINE,
            -> {
                asks.gone(id)
            }
        }
    }

    private fun clearAsking(laptop: Laptop) {
        laptop.pinAsked = false
        laptop.pairCode = null
        laptop.pairAsking = false
        laptop.awaiting = false
    }

    private fun end(laptop: Laptop) {
        stopRetry(laptop)
        cancelSwitch(laptop)
        laptop.reconnecting = false
        laptop.ending = true
        asks?.gone(laptop.id)
        laptop.link?.close(LaptopLink.Closure(LaptopLink.Cause.ENDED))
        syncWifi()
        syncWatch()
    }

    private fun open(
        laptop: Laptop,
        target: Target,
    ) {
        stopRetry(laptop)
        stopPinger(laptop)
        laptop.quickRetryLeft = false
        laptop.failed = false
        laptop.ending = false
        if (scheduler.now() >= laptop.heldUntil) laptop.heldUntil = 0
        laptop.lastCause = null
        clearAsking(laptop)
        laptop.pinSentOnLink = false
        val old = laptop.link
        // Cleared first, so the old link's own close is an event for a closed link.
        laptop.link = null
        if (old != null) asks?.gone(laptop.id)
        old?.close(LaptopLink.Closure(LaptopLink.Cause.ENDED))
        laptop.state.forgetFeatures()
        laptop.state.forgetMacroOpen()
        laptop.state.forgetInputBlocked()
        laptop.state.forgetPower()
        // A list belongs to the session that asked for it: its tokens mean nothing to the next one.
        laptop.state.apps.clear()
        laptop.target = resumable(target)
        laptop.rtt.clear()
        val attempt = Attempt(laptop)
        val link = links.create(target, attempt, laptop.kind)
        attempt.link = link
        laptop.link = link
        syncWifi()
        events.onConnecting(laptop)
        link.start()
    }

    /** A retry resumes: "Pair again" is the user's choice for one attempt, never something a retry repeats. */
    private fun resumable(target: Target): Target =
        if (target is Target.Network && (target.pairAgain || target.qrSecret != null)) {
            Target.Network(target.laptopId, target.name, target.hosts, target.port)
        } else {
            target
        }

    private fun closed(
        laptop: Laptop,
        link: ManagedLink,
        closure: LaptopLink.Closure,
    ) {
        stopPinger(laptop)
        // A real player 2 changing transport left no first-phone session behind, so there is nothing to wait out.
        if (link.wasConnected) laptop.endedAt = scheduler.now().takeUnless { laptop.state.guest }
        // The laptop may let go of the old link as the new one comes in: that is the switch, not a drop.
        val successor = all.firstOrNull { it !== laptop && laptop.id in it.replacing && it.link != null }
        val quiet =
            closeReaction(closure.cause == LaptopLink.Cause.ENDED, link.wasConnected, successor != null) ==
                CloseReaction.QUIET
        if (successor != null && quiet && laptop === selected) change(successor)
        endStreams(laptop.id, closure.cause, switching = successor != null)
        // Let go with no one's say-so: the switch may still fail, and then this record must get itself back.
        val handedOn = successor?.id.takeIf { quiet && closure.cause != LaptopLink.Cause.ENDED }
        // A record this phone ended for a switch keeps the name of the one it handed to, until that one connects.
        laptop.handedTo = handedOn ?: laptop.handedTo.takeIf { laptop.ending }
        laptop.link = null
        // A switch that failed must not end the old record's link at some later connect.
        val handed = laptop.replacing
        laptop.replacing = emptyList()
        laptop.state.forgetMacroOpen()
        laptop.state.forgetInputBlocked()
        laptop.state.forgetPower()
        clearAsking(laptop)
        // With player 2 seated, this phone changing transport is refused while the laptop still holds its old link.
        val refusedByItself = closure.cause == LaptopLink.Cause.REFUSED && ownLinkMayBeStale(laptop)
        laptop.failed = !quiet
        laptop.lastCause = closure.cause.takeIf { laptop.failed }
        laptop.lastDetail = closure.detail
        when {
            // A link ended on purpose, or handed over to its replacement, restarts with a full set of attempts.
            quiet -> {
                laptop.attempts = 0
                laptop.reconnecting = false
            }

            refusedByItself -> {
                laptop.failed = false
                laptop.lastCause = null
                // The switch goes on: the record it replaces is not given back until the trying ends.
                laptop.replacing = handed
                retryPastOwnLink(laptop, GUEST_RETRY_MS)
            }

            // The laptop said no, or cannot be asked: another attempt would only hear the same, so retrying ends.
            !retryable(closure.cause) -> {
                laptop.reconnecting = false
            }

            // It was working and dropped on its own: try to get it back.
            link.wasConnected -> {
                reconnectAfterLoss(laptop)
            }

            laptop.reconnecting -> {
                laptop.attempts++
                scheduleRetry(laptop, RETRY_DELAY_MS)
            }

            // The first connect of a tap never reached the laptop: once more before saying anything.
            closure.cause == LaptopLink.Cause.UNREACHABLE && laptop.quickRetryLeft -> {
                laptop.quickRetryLeft = false
                attemptIn(laptop, QUICK_RETRY_MS)
            }
        }
        // A switch that never connected gives back the record it was to replace, if that one dropped meanwhile:
        // however the attempt ended, even cancelled (ENDED), since handedTo is cleared once a successor connects.
        // Disconnect all stops every record's retries after closing them, so it still leaves nothing retrying.
        for (id in handed.takeUnless { refusedByItself }.orEmpty()) {
            val old = find(id)?.takeIf { it.handedTo == laptop.id && it.link == null } ?: continue
            giveBack(old)
            if (laptop === selected) change(old)
        }
        // Before the event, so a laptop that failed for good is reported as one no longer on screen.
        if (laptop.failed && laptop.idle) moveOn(laptop)
        // A retry on its way reads as a lost link, not as the laptop saying no.
        syncWifi()
        syncWatch()
        events.onClosed(laptop, if (refusedByItself) LaptopLink.Closure(LaptopLink.Cause.LOST) else closure)
        resumeSwitch(laptop)
    }

    /**
     * Whether the laptop most likely still holds this phone's own link over another transport: one ended under
     * [OWN_STALE_MS] ago and the laptop may not have noticed yet, so it takes this link for player 2 or refuses it.
     * Judged only on what this phone did itself, never on a device id, which anyone can claim.
     */
    private fun ownLinkMayBeStale(laptop: Laptop): Boolean {
        if (laptop.guestRetries >= GUEST_RETRIES) return false
        val now = scheduler.now()
        // A try by hand soon after leaving meets the laptop still holding this phone as player 2.
        if (laptop.leftGuestAt?.let { now - it < GUEST_HELD_MS } == true) return true
        return laptop.siblings.any { id -> find(id)?.endedAt?.let { now - it < OWN_STALE_MS } == true }
    }

    /**
     * Drops the link with a GOODBYE and tries once more after [LEAVE_GUEST_MS], when the old link has died on the
     * laptop and it no longer holds this address as player 2. The laptop takes no word of the phone's for that.
     */
    private fun leaveOwnStaleLink(laptop: Laptop) {
        laptop.leftGuestAt = scheduler.now()
        leave(laptop, LEAVE_GUEST_MS)
    }

    /** Drops the link with a GOODBYE and tries again after [delayMs], with Reconnect automatically off too. */
    private fun leave(
        laptop: Laptop,
        delayMs: Long,
    ) {
        stopPinger(laptop)
        val link = laptop.link
        // Cleared first, as in [open], so its close is an event for a closed link.
        laptop.link = null
        link?.close(LaptopLink.Closure(LaptopLink.Cause.ENDED))
        retryPastOwnLink(laptop, delayMs)
        events.onClosed(laptop, LaptopLink.Closure(LaptopLink.Cause.LOST))
    }

    /** One more try, counted, for a link the laptop read as a second phone's. */
    private fun retryPastOwnLink(
        laptop: Laptop,
        delayMs: Long,
    ) {
        laptop.guestRetries++
        laptop.lostAt = scheduler.now()
        laptop.heldUntil = scheduler.now() + delayMs
        laptop.reconnecting = true
        attemptIn(laptop, delayMs)
    }

    /** The old record of a switch that did not happen gets itself back, as after any loss. */
    private fun giveBack(old: Laptop) {
        old.handedTo = null
        old.failed = true
        old.lastCause = LaptopLink.Cause.LOST
        reconnectAfterLoss(old)
        // This phone ended it for the switch, it was not lost: it comes back even with Reconnect automatically off.
        if (old.retryTimer == null && retrying(old)) attemptIn(old, RETRY_DELAY_MS)
    }

    /** [old] has closed for a switch: once every record the new one replaces has, the new one connects. */
    private fun resumeSwitch(old: Laptop) {
        val next = old.handedTo?.let(::find) ?: return
        if (old.id !in next.awaitingClose) {
            // The switch was called off while this close was on its way.
            if (next.link == null) giveBack(old)
            return
        }
        next.awaitingClose -= old.id
        val target = next.switchTarget
        if (next.awaitingClose.isEmpty() && target != null) open(next, target)
    }

    /** A switch that has not started its connect is called off: the records it closed get themselves back. */
    private fun cancelSwitch(laptop: Laptop) {
        if (laptop.awaitingClose.isEmpty()) return
        laptop.awaitingClose = emptyList()
        val handed = laptop.replacing
        laptop.replacing = emptyList()
        // A record still closing is given back by [resumeSwitch], when its close arrives.
        for (id in handed) find(id)?.takeIf { it.handedTo == laptop.id && it.link == null }?.let(::giveBack)
    }

    /** A working link dropped on its own: try to get it back. */
    private fun reconnectAfterLoss(laptop: Laptop) {
        val now = scheduler.now()
        laptop.lostAt = now
        if (now - laptop.connectedAt >= STABLE_LINK_MS) laptop.attempts = 0 else laptop.attempts++
        laptop.reconnecting = true
        scheduleRetry(laptop, RETRY_DELAY_MS)
    }

    private fun refreshRetries() {
        for (laptop in all) {
            if (!retrying(laptop)) stopRetry(laptop)
            if (laptop.reconnecting) scheduleRetry(laptop, 0L)
        }
        syncWatch()
    }

    /**
     * Retries run on screen, or in the background while [keepAlive] holds the process; and, display off too, for the
     * few seconds a camera waits for its own laptop.
     */
    private fun retrying(laptop: Laptop): Boolean =
        ((foreground || keepAlive) && screenOn) || asks?.waitsFor(laptop.id) == true

    private fun scheduleRetry(
        laptop: Laptop,
        delay: Long,
    ) {
        stopRetry(laptop)
        // A wait this phone chose for itself is finished even with Reconnect automatically off.
        val wanted = reconnect || laptop.heldUntil != 0L || asks?.waitsFor(laptop.id) == true
        if (retrying(laptop) && wanted && laptop.attempts < MAX_ATTEMPTS) attemptIn(laptop, delay)
        // Also with the tries used up: a new network earns them again.
        syncWatch()
    }

    private fun attemptIn(
        laptop: Laptop,
        delay: Long,
    ) {
        // Whatever asks for a retry, a wait past this phone's own stale link is not cut short.
        val wait = maxOf(delay, laptop.heldUntil - scheduler.now())
        laptop.retryTimer = scheduler.after(wait) { attempt(laptop) }
        syncWatch()
    }

    private fun attempt(laptop: Laptop) {
        laptop.retryTimer = null
        if (!retrying(laptop) || laptop.link != null) return
        val there = if (laptop.reconnecting) usable(laptop) else null
        if (there != null) {
            laptop.networks = laptop.networks.orEmpty() + there
            // With no network the try would only be used up: it waits for [networksChanged].
            if (there.isEmpty()) {
                laptop.networkWait = true
                return
            }
        }
        open(laptop, laptop.target)
    }

    /** The networks that could reach [laptop]; null when that plays no part: Bluetooth, USB, or not known yet. */
    private fun usable(laptop: Laptop): Set<Long>? {
        val target = laptop.target as? Target.Network
        if (target == null || laptop.kind == Transport.BLUETOOTH) return null
        return networks?.let { it.usable(it.relayed(target.laptopId)) }
    }

    /** A lost laptop on the network that this phone still means to get back. */
    private fun awaited(laptop: Laptop): Boolean =
        laptop.reconnecting &&
            !laptop.connected &&
            laptop.kind != Transport.BLUETOOTH &&
            laptop.target is Target.Network &&
            (reconnect || laptop.heldUntil != 0L) &&
            retrying(laptop)

    /** After anything that can change what [holdsWifi] is asked about. */
    private fun syncWifi() {
        val laptop = selected
        val hold =
            holdsWifi(
                connected = laptop != null && laptop.connected && !laptop.ending,
                overWifi = laptop?.kind == Transport.WIFI,
                inFront = foreground,
            )
        if (hold == wifiHeld) return
        wifiHeld = hold
        keepWifiAwake(hold)
    }

    private fun syncWatch() {
        val watched = networks ?: return
        if (all.none(::awaited)) {
            unwatch?.invoke()
            unwatch = null
        } else if (unwatch == null) {
            unwatch = watched.watch(::networksChanged)
        }
    }

    private fun networksChanged() {
        for (laptop in all.filter(::awaited)) {
            val there = usable(laptop) ?: continue
            val seen = laptop.networks
            laptop.networks = seen.orEmpty() + there
            // Held for want of a network, anything will do: a tether or a hotspot keeps its name in the set.
            val arrived = (laptop.networkWait && there.isNotEmpty()) || (seen != null && newNetwork(seen, there))
            if (!arrived) continue
            // Its own wait for this phone's stale link still holds; see [attemptIn].
            laptop.attempts = 0
            laptop.networkWait = false
            if (laptop.link == null) {
                stopRetry(laptop)
                attemptIn(laptop, 0L)
            }
        }
    }

    private fun stopRetry(laptop: Laptop) {
        laptop.retryTimer?.invoke()
        laptop.retryTimer = null
        laptop.networkWait = false
    }

    /** The only way a pinger starts: it clears any tick waiting, so one laptop can never have two running. */
    private fun startPinger(laptop: Laptop) {
        stopPinger(laptop)
        laptop.pingTimer = scheduler.after(0L) { ping(laptop) }
    }

    private fun stopPinger(laptop: Laptop) {
        laptop.pingTimer?.invoke()
        laptop.pingTimer = null
    }

    private fun ping(laptop: Laptop) {
        val link = laptop.link ?: return
        if (!link.connected) return
        // A laptop that vanished never answers, and TCP would take its retransmit limit, minutes, to say so.
        if (link.silentMs > SILENCE_MS) {
            link.close(LaptopLink.Closure(LaptopLink.Cause.LOST))
            return
        }
        link.send(Frame.Ping(System.nanoTime()))
        val interval = if (fastPing && laptop === selected) PING_FAST_MS else PING_SLOW_MS
        laptop.pingTimer = scheduler.after(interval) { ping(laptop) }
    }

    /** One link's reports. Anything from a link its laptop has moved on from is dropped here. */
    private inner class Attempt(
        private val laptop: Laptop,
    ) : LinkEvents {
        lateinit var link: ManagedLink

        private val current: Boolean get() = laptop.link === link

        /**
         * [current], and not ended by this phone. A link posts to the main thread, so what it had queued still arrives
         * after [end]; let through, a late TEXT DEVICE would remember a forgotten laptop, or turn a disconnected one's
         * automatic connect back on.
         */
        private val live: Boolean get() = current && !laptop.ending

        override fun onConnected() {
            if (!live) return
            laptop.connectedAt = scheduler.now()
            // The label follows the socket: a laptop saved as tethered is reached over Wi-Fi the next day.
            link.via?.takeIf { laptop.kind != Transport.BLUETOOTH }?.let { laptop.kind = it }
            laptop.reconnecting = false
            clearAsking(laptop)
            startPinger(laptop)
            asks?.back(laptop.id)
            // The selected one gave up or never answered: the first laptop to come up takes over.
            if (selected?.idle == true) change(laptop)
            // A switch of transport: this record takes the selection from the one it replaces, which then ends.
            val old = laptop.replacing
            laptop.replacing = emptyList()
            for (id in old) find(id)?.handedTo = null
            val chosen = selected
            if (chosen != null && chosen.id in old) change(laptop)
            for (id in old) if (id != laptop.id) disconnect(id)
            syncWifi()
            syncWatch()
            events.onConnected(laptop)
        }

        override fun onAwaitingLaptop() {
            if (!live) return
            laptop.awaiting = true
            events.onAwaitingLaptop(laptop)
        }

        /** From here the owner is answering, so a failure is theirs to see and not one to retry. */
        override fun onPinRequest(attemptsLeft: Int) {
            if (!live) return
            laptop.pinAttemptsLeft = attemptsLeft
            laptop.pinAnswered = false
            laptop.pinAsked = true
            laptop.awaiting = false
            laptop.reconnecting = false
            events.onPinRequest(laptop)
        }

        override fun onPairingCode(code: Sas) {
            if (!live) return
            laptop.reconnecting = false
            laptop.awaiting = false
            laptop.pairCode = code
            laptop.pairDeadline = scheduler.now() + PAIR_CODE_MS
            laptop.pairAsking = false
            events.onPairingCode(laptop, code)
        }

        override fun onPairingConfirm() {
            if (!live) return
            laptop.pairAsking = true
            events.onPairingConfirm(laptop)
        }

        override fun onFrame(frame: Frame) {
            if (!live) return
            // TEXT 52 answers one of this phone's notifications: the relay's alone, never state, and only from a
            // laptop phonenotify is in force with. Here and not in the activity, so a reply works with none.
            if (frame is Frame.Text && frame.kind == TextKind.NOTIFY_REPLY.id) {
                if (PhoneFeatures.on(Feature.PHONE_NOTIFY, laptop.state.features)) {
                    PhoneNotificationRelay.shared.reply(frame.text)
                }
                return
            }
            if (frame is Frame.Text && frame.kind == TextKind.STREAM_ASK.id) {
                asks?.asked(streamPeer(laptop), frame.text)
                return
            }
            val wasGuest = laptop.state.guest
            val kept = laptop.state.take(frame)
            val role = frame is Frame.Text && frame.kind == TextKind.ROLE.id
            val told = role && laptop.state.guest
            if (told && ownLinkMayBeStale(laptop)) {
                leaveOwnStaleLink(laptop)
                return
            }
            if (frame is Frame.Text && frame.kind == TextKind.FEATURES.id) sendAutoLock(laptop)
            if (kept) {
                events.onFrame(laptop, frame)
                LinkHooks.panel?.invoke()
            }
            // The first phone's place is free. This link only ever drives a pad, so a new one is made for the whole app.
            if (role && wasGuest && !laptop.state.guest) leave(laptop, REJOIN_MS)
        }

        override fun onRemoteJoin(
            accountId: String,
            laptopDev: String,
        ) {
            if (!live) return
            events.onRemoteJoin(laptop, accountId, laptopDev)
        }

        override fun onRoundTrip(ms: Double) {
            if (!live) return
            laptop.rtt.add(ms)
            events.onRoundTrip(laptop, ms)
        }

        // A loss already queued when this phone ended the link is still the phone's ending: no retry follows it.
        override fun onClosed(closure: LaptopLink.Closure) {
            if (!current) return
            closed(laptop, link, if (laptop.ending) LaptopLink.Closure(LaptopLink.Cause.ENDED) else closure)
            LinkHooks.panel?.invoke()
        }
    }

    companion object {
        /** Wi-Fi is kept awake only for a connected laptop, reached over Wi-Fi, with the app in front. */
        fun holdsWifi(
            connected: Boolean,
            overWifi: Boolean,
            inFront: Boolean,
        ): Boolean = connected && overWifi && inFront

        /** A network that was not there when the tries were counted earns them all again. */
        fun newNetwork(
            seen: Set<Long>,
            there: Set<Long>,
        ): Boolean = !seen.containsAll(there)

        /** Only a link that dropped or never got through is worth another attempt; null is nothing failed yet. */
        fun retryable(cause: LaptopLink.Cause?): Boolean =
            cause == null ||
                cause == LaptopLink.Cause.LOST ||
                cause == LaptopLink.Cause.UNREACHABLE ||
                cause == LaptopLink.Cause.NO_ANSWER

        const val MAX_ATTEMPTS = 10
        const val RETRY_DELAY_MS = 2_000L

        /** Long enough for the laptop to finish whatever made the first connect miss, short enough to go unnoticed. */
        const val QUICK_RETRY_MS = 1_500L

        /** The laptop ends a silent session at most 35 s after its last frame: 30 s of silence, checked every 5 s. */
        const val OWN_STALE_MS = 35_000L
        const val GUEST_RETRY_MS = 5_000L

        /** Between leaving as player 2 and connecting again for the whole app. */
        const val REJOIN_MS = 500L

        /** Past [OWN_STALE_MS], and past the 30 s the laptop keeps a guest that left as player 2. */
        const val LEAVE_GUEST_MS = 36_000L

        /** Told player 2 this soon after leaving, the laptop still holds what was left: the 30 s and a margin. */
        const val GUEST_HELD_MS = 31_000L

        /** More than fit in [OWN_STALE_MS], and an end to the trying whatever the clock says. */
        const val GUEST_RETRIES = 8

        /** A link that lasted less than this did not really come back, so it does not earn a fresh set of attempts. */
        const val STABLE_LINK_MS = 5_000L
        const val PING_FAST_MS = 500L
        const val PING_SLOW_MS = 5_000L

        /**
         * A connected laptop that has sent nothing for this long is gone, and its link closes as lost. It must exceed
         * three slow ping periods (PING_SLOW_MS * 3 = 15 s; the fast period is shorter), so one late pong never ends a
         * working link.
         */
        const val SILENCE_MS = 15_000L

        /** The pairing code's countdown, the same 90 s the network transport waits for the laptop's answer. */
        const val PAIR_CODE_MS = 90_000L
    }
}
