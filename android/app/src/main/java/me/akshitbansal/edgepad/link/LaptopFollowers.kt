package me.akshitbansal.edgepad.link

/**
 * What is on screen now and shows something the laptop decides. The link's listener calls [changed] when the laptop
 * names its features or reasons again, or the connection changes; nothing polls. Main thread only.
 */
object LaptopFollowers {
    private val shown = LinkedHashSet<() -> Unit>()

    fun add(show: () -> Unit) {
        shown.add(show)
        show()
    }

    fun remove(show: () -> Unit) {
        shown.remove(show)
    }

    fun changed() = shown.toList().forEach { it() }
}
