package me.akshitbansal.edgepad.link.xfer

/**
 * The last few files saved whose SAVED may never have reached its sender, in memory only, so that the same file sent
 * again on a later link is not saved a second time. A save stays unconfirmed until its own link hears from the laptop
 * [GRACE_MS] or more after SAVED was said, or takes another BEGIN: the laptop went on. What a dead link was still
 * carrying arrives at once or never, so it confirms nothing. One for the app, as a link has a receiver of its own. Any
 * thread; no timer.
 */
class UnconfirmedSaves {
    /** One file saved: who sent it and as what, where it is and how it was left there, when, and who said SAVED. */
    data class Save(
        val peer: String,
        val key: String,
        val size: Long,
        val folder: String?,
        val name: String,
        val modified: Long,
        val at: Long,
        val link: Any,
    )

    private val saves = ArrayList<Save>()

    @Synchronized
    fun add(save: Save) {
        saves.removeAll { it.peer == save.peer && it.key == save.key && it.size == save.size }
        saves += save
        if (saves.size > KEPT) saves.removeAt(0)
    }

    /** Something came from the laptop on [link] at [now]. */
    @Synchronized
    fun heard(
        link: Any,
        now: Long,
    ) {
        saves.removeAll { it.link === link && now - it.at >= GRACE_MS }
    }

    /** The laptop began another file on [link]: it has had every answer said there. */
    @Synchronized
    fun wentOn(link: Any) {
        saves.removeAll { it.link === link }
    }

    /** The unconfirmed save this file, begun on [link], may be again; null when there is none. */
    @Synchronized
    fun find(
        peer: String,
        key: String,
        size: Long,
        link: Any,
        now: Long,
    ): Save? {
        saves.removeAll { now - it.at > EXPIRY_MS }
        return saves.find { it.peer == peer && it.key == key && it.size == size && it.link !== link }
    }

    @Synchronized
    fun forget(save: Save) {
        saves.remove(save)
    }

    companion object {
        const val KEPT = 8
        const val GRACE_MS = 2_000L
        const val EXPIRY_MS = 10 * 60 * 1000L
        val shared = UnconfirmedSaves()
    }
}
