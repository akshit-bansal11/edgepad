package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.link.net.Sas

/**
 * One laptop this phone knows of right now and everything that belongs to it alone: what it reported, its round
 * trips, its link and where its retries stand. [LaptopConnections] owns these and keeps them on the main thread.
 *
 * [id] is [Target.key]. [target] is what a retry connects to, so it never carries a "Pair again".
 */
class Laptop(
    val id: String,
    var name: String,
    var kind: Transport,
    var target: Target,
) {
    /** What a prompt from this laptop is waiting for. */
    enum class Ask { PIN, PAIR_CODE }

    val address: String get() = target.key
    val state = LaptopState()
    val rtt = RttStats()

    /** Set from the moment an attempt starts, so null means nothing is being tried. */
    var link: ManagedLink? = null
    var attempts = 0

    /** How often this record was disconnected or forgotten: a dropped link leaves it as it is. */
    var letGo = 0
    var lostAt = 0L
    var connectedAt = 0L

    /** The records this one takes over from once it connects: the same laptop over another transport. */
    var replacing: List<String> = emptyList()

    /** The records of [replacing] whose deliberate close is still to complete; this one connects once all have. */
    var awaitingClose: List<String> = emptyList()

    /** What [LaptopConnections.connect] was asked to reach while [awaitingClose] is not empty. */
    var switchTarget: Target? = null

    /** The record whose connecting this one let go for, until that one connects or fails; null when none. */
    var handedTo: String? = null

    /** What the laptop's last PIN question allowed, for the PIN screen; a count, never a digit. */
    var pinAttemptsLeft = 0

    /** True once the PIN screen sent its answer to the current question, so a rebuild cannot send a second. */
    var pinAnswered = false

    /**
     * True once a PIN answer went out on the current link. The laptop counts wrong answers per address, so a new
     * link's first question can already allow fewer than five; only after an answer of this link's is that a miss.
     */
    var pinSentOnLink = false

    /** The laptop has a PIN question open, answered or not. Over when the link is up or gone. */
    var pinAsked = false

    /** The code a network pairing shows and when its countdown ends; null when no pairing is waiting. */
    var pairCode: Sas? = null
    var pairDeadline = 0L

    /** The laptop answered the pairing and the owner is asked whether it accepted the code. */
    var pairAsking = false

    /** The laptop is deciding whether to trust this phone. */
    var awaiting = false

    /** The last attempt ended and nobody ended it on purpose. */
    var failed = false

    /** Why the last attempt ended, for the row to offer what fits it; cleared when the next attempt starts. */
    var lastCause: LaptopLink.Cause? = null

    /** What came with [lastCause]; for a version mismatch, the laptop's protocol number. */
    var lastDetail = ""

    /** This phone ended the link and has not opened another: of what it still has queued, only the close counts. */
    var ending = false

    /** True from a working link dropping until it is back or given up on: a failed attempt then retries. */
    var reconnecting = false

    /** A tap has one quick retry coming if its connect never reaches the laptop. */
    var quickRetryLeft = false

    /** Cancels the waiting ping or next attempt. */
    var pingTimer: (() -> Unit)? = null
    var retryTimer: (() -> Unit)? = null

    /** A retry is held back until there is a network to make it over. */
    var networkWait = false

    /** The networks there have been while this record's tries were counted; see [Networks.usable]. */
    var networks: Set<Long>? = null

    /** The records the last connect of this one was to replace: this phone's other links to the same laptop. */
    var siblings: List<String> = emptyList()

    /** When a working link of this record last ended; null if none has. */
    var endedAt: Long? = null

    /** How often this record has dropped a link on which the laptop took it for player 2 beside itself. */
    var guestRetries = 0

    /** The gamepad is up only because the laptop made this phone player 2, not because the person opened it. */
    var padForRole = false

    /** When this record last left a laptop that had taken it for player 2 beside itself; null if it never did. */
    var leftGuestAt: Long? = null

    /** No automatic retry runs before this; 0 when none is being waited out. */
    var heldUntil = 0L

    val connected: Boolean get() = link?.connected == true

    /** True when the live link came through direct remote access. */
    val isRemote: Boolean get() = link?.isRemote == true

    /** Nothing is happening and nothing is coming: no link, no retry on its way. */
    val idle: Boolean get() = link == null && !reconnecting && retryTimer == null

    /** The prompt waiting on the owner, held here so a laptop that is not selected can wait on its row. */
    val asking: Ask?
        get() =
            when {
                pinAsked && !pinAnswered -> Ask.PIN
                pairCode != null -> Ask.PAIR_CODE
                else -> null
            }
}
