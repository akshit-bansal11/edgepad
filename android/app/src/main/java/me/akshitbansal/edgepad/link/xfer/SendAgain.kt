package me.akshitbansal.edgepad.link.xfer

/** How long a file whose answer was lost waits for the laptop's next link. */
internal const val SEND_AGAIN_MS = 60_000L

private const val SEND_AGAIN_POLL_MS = 250L

/**
 * For a file whose every byte went out on [first] but whose answer the lost link took along
 * ([XferSender.unanswered]): waits for the next link to the same laptop and offers the file again there. A laptop that
 * saved it answers as holding it and then SAVED, writing nothing ([UnconfirmedSaves]); one that did not takes what it
 * lacks. [next] is the ready link that has taken the given one's place, or null. With none in [waitMs] the file ends as
 * SESSION_ENDED, as before; [cancelled] ends a wait too. The protocol is unchanged.
 */
internal fun <L : Any> sendAgain(
    first: L,
    next: (L) -> L?,
    send: (L) -> XferCode,
    cancelled: () -> Boolean,
    waitMs: Long = SEND_AGAIN_MS,
    clock: () -> Long = { System.nanoTime() / 1_000_000 },
    pause: (Long) -> Unit = Thread::sleep,
): XferCode {
    var last = first
    var code = XferCode.SESSION_ENDED
    // Once unanswered, a link lost again at any point still leaves the truth with the laptop.
    while (code == XferCode.SESSION_ENDED) {
        val deadline = clock() + waitMs
        var to = next(last)
        while (to == null) {
            if (cancelled()) return XferCode.CANCELLED
            if (clock() >= deadline) return XferCode.SESSION_ENDED
            pause(SEND_AGAIN_POLL_MS)
            to = next(last)
        }
        // A Stop pressed just as the link came back: nothing is sent.
        if (cancelled()) return XferCode.CANCELLED
        last = to
        code = send(to)
    }
    return code
}
