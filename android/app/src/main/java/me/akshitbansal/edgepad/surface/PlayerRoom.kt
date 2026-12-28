package me.akshitbansal.edgepad.surface

/**
 * How wide the player card may grow for a long title. It stays centred on [centre], so it grows the same to both
 * sides, between [top] and [bottom], from [half] its width as designed. [block] is told everything it must not cover,
 * and [margin] is kept from that and from the edges of a surface [width] wide. Pure, so a test can check the limits.
 */
internal class PlayerRoom(
    private val centre: Float,
    private val top: Float,
    private val bottom: Float,
    private val half: Float,
    width: Float,
    private val margin: Float,
) {
    private var most = minOf(centre, width - centre) - margin

    /** Something on the surface the card must stay clear of. What it already covers as designed stops its growth. */
    fun block(
        left: Float,
        upper: Float,
        right: Float,
        lower: Float,
    ) {
        if (right <= left || upper >= bottom || lower <= top) return
        val clear =
            when {
                left >= centre -> left - centre - margin
                right <= centre -> centre - right - margin
                else -> half
            }
        most = minOf(most, clear)
    }

    /** Half the card's width for text that would have it [wanted]: never less than designed. */
    fun half(wanted: Float): Float = maxOf(half, minOf(wanted, most))
}
