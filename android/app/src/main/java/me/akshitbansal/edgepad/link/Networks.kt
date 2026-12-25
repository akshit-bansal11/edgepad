package me.akshitbansal.edgepad.link

/** The networks a lost laptop could be reached over, told only while one is being waited for. */
interface Networks {
    /**
     * The networks there are now that could reach a laptop, by handle: Wi-Fi, cable and this phone's own hotspot,
     * and with [relayed] any that has internet. Null until that is known, and then a try is made as ever.
     */
    fun usable(relayed: Boolean): Set<Long>?

    /** Whether this laptop can also be reached from away, through a relay. */
    fun relayed(laptopId: ByteArray): Boolean

    /** Runs [changed] on the main thread as networks come and go, until the returned stop. */
    fun watch(changed: () -> Unit): () -> Unit
}
