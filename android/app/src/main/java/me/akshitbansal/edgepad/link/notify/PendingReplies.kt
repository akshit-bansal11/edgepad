package me.akshitbansal.edgepad.link.notify

/**
 * The reply actions of the phone notifications last sent to a laptop, by the id the laptop echoes in TEXT 52. At most
 * [capacity], the oldest dropped first. Each entry is the notification's key and a way to answer it, never its text.
 * Held in memory only: emptied when the link goes, and an entry goes with its notification.
 */
class PendingReplies(
    private val capacity: Int = CAPACITY,
) {
    private class Entry(
        val key: String,
        val reply: (String) -> Unit,
    )

    private val entries = LinkedHashMap<String, Entry>()

    val size: Int
        @Synchronized get() = entries.size

    /** Keeps [reply] as [id]'s, in place of any earlier one for the same notification [key]. */
    @Synchronized
    fun put(
        id: String,
        key: String,
        reply: (String) -> Unit,
    ) {
        forget(key)
        entries[id] = Entry(key, reply)
        if (entries.size > capacity) entries.remove(entries.keys.first())
    }

    /** [id]'s reply, taken out so it answers once; null for an id this phone does not hold. */
    @Synchronized
    fun take(id: String): ((String) -> Unit)? = entries.remove(id)?.reply

    /** The notification [key] was removed, or posted again with no reply. */
    @Synchronized
    fun forget(key: String) {
        entries.values.removeAll { it.key == key }
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    companion object {
        const val CAPACITY = 20
    }
}
