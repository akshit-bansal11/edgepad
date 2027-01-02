package me.akshitbansal.edgepad.surface

/**
 * How the dials lie, chosen on the Corners page. Corners, Vertical and Horizontal are the same four corner dials in
 * three places, so switching between them loses nothing; All 8 has its own eight slots. Pure, so tested on the JVM.
 */
enum class DialStyle {
    CORNERS,
    VERTICAL,
    HORIZONTAL,
    ALL,
    ;

    /**
     * The slot [corner]'s dial sits in: [Dial.WHOLE] for the whole corner, else the corner's half on the side edge
     * (Vertical) or on the top or bottom edge (Horizontal). All 8 has no corner dials to place.
     */
    fun slotFor(corner: Int): Int =
        when (this) {
            VERTICAL -> CornerSlots.inheritedSlot(corner)
            HORIZONTAL -> CornerSlots.inheritedSlot(corner) xor 1
            CORNERS, ALL -> Dial.WHOLE
        }

    companion object {
        /** The style [stored] names; before there was one, [split] (the old Split corners switch) says which. */
        fun of(
            stored: String?,
            split: Boolean,
        ): DialStyle = entries.firstOrNull { it.name == stored } ?: if (split) ALL else CORNERS
    }
}

/** One dial as it lies on the screen: what it is, its corner, and its slot or [Dial.WHOLE]. */
data class PlacedDial(
    val kind: DialKind,
    val corner: Int,
    val slot: Int,
)

/** The dials [style] draws, from what each corner ([corner]) or, for All 8, each slot ([slot]) holds. */
fun placeDials(
    style: DialStyle,
    corner: (Int) -> DialKind?,
    slot: (Int) -> DialKind?,
): List<PlacedDial> =
    if (style == DialStyle.ALL) {
        (0 until Perimeter.SLOTS).mapNotNull { at ->
            slot(at)?.let { PlacedDial(it, CornerSlots.corner(at), at) }
        }
    } else {
        (0 until Perimeter.CORNERS).mapNotNull { at ->
            corner(at)?.let { PlacedDial(it, at, style.slotFor(at)) }
        }
    }

/** The names a dial's own height is stored under: a corner's, or a slot's in All 8, as its dial is. */
object DialHeights {
    const val PREFIX = "dialHeight."

    fun key(
        style: DialStyle,
        corner: Int,
        slot: Int,
    ): String = if (style == DialStyle.ALL) "${PREFIX}slot.$slot" else "${PREFIX}corner.$corner"

    /** A dial's height: its [own], else the [shared] one every dial has, within [range]. */
    fun resolve(
        own: Float?,
        shared: Float,
        range: ClosedFloatingPointRange<Float>,
    ): Float = (own ?: shared).coerceIn(range)

    /** The stored keys that a move of the one slider for all dials removes. */
    fun own(keys: Set<String>): List<String> = keys.filter { it.startsWith(PREFIX) }
}
