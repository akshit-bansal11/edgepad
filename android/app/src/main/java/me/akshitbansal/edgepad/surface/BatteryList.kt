package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.protocol.BatteryKind
import kotlin.math.ceil

/** One line of the battery list: [row] under the one [name] the list calls it. */
data class BatteryLine(
    val name: String,
    val row: BatteryRow,
) {
    /** What makes this the same device after its level or charging state changes. */
    val key: String get() = "${row.isPhone}/${row.kind}/${row.group}/${row.name}"
}

/** The pure rules of the battery list: its order, and how wide its panel is and where it hangs. */
object BatteryList {
    const val MAX_WIDTH_DP = 360f
    private const val GRID_DP = 8f

    /**
     * The laptop in use, this phone, then every other device, the low ones first and by level. The laptop in use is
     * [laptop]; another connected laptop's own battery goes by that laptop's name, so no two lines share one.
     */
    fun lines(
        groups: BatteryGroups,
        laptop: String,
    ): List<BatteryLine> {
        val used = groups.inUse?.rows.orEmpty()
        val own = used.firstOrNull { it.kind == BatteryKind.LAPTOP }
        val rest =
            (used.filter { it !== own } + groups.others.flatMap { it.rows })
                .map { BatteryLine(if (it.kind == BatteryKind.LAPTOP) it.group else it.name, it) }
                .sortedWith(compareBy<BatteryLine>({ !it.row.low }, { it.row.level }))
        return listOfNotNull(own?.let { BatteryLine(laptop, it) }, groups.phone?.let { BatteryLine(it.name, it) }) +
            rest
    }

    /**
     * [now] in the order [shown] has on screen, so a level that changes moves no line. When a device came or went it
     * is [now] as it is.
     */
    fun keep(
        shown: List<BatteryLine>,
        now: List<BatteryLine>,
    ): List<BatteryLine> {
        if (shown.size != now.size) return now
        val left = now.toMutableList()
        val kept =
            shown.mapNotNull { old ->
                val at = left.indexOfFirst { it.key == old.key }
                if (at < 0) null else left.removeAt(at)
            }
        return if (left.isEmpty()) kept else now
    }

    /**
     * The panel's width in dp: its [content] rounded up to the 8 dp grid, never narrower than the [strip] it grows
     * from, and at most [MAX_WIDTH_DP] or the [safe] width.
     */
    fun width(
        content: Float,
        strip: Float,
        safe: Float,
    ): Float = minOf(maxOf(ceil(content / GRID_DP) * GRID_DP, strip), MAX_WIDTH_DP, safe)

    /** The left edge of a panel [width] wide centred on [centre], kept between [safeLeft] and [safeRight]. */
    fun left(
        centre: Float,
        width: Float,
        safeLeft: Float,
        safeRight: Float,
    ): Float = (centre - width / 2).coerceAtMost(safeRight - width).coerceAtLeast(safeLeft)

    /**
     * How far a part of the panel sits from its own place with the panel [at] of the way open: the whole way from
     * its own centre [to] to the strip's [from] at 0, nothing at 1. Sizes go the same way, as a scale from
     * `from / to` to 1.
     */
    fun travel(
        from: Float,
        to: Float,
        at: Float,
    ): Float = (from - to) * (1f - at)

    fun scale(
        from: Float,
        to: Float,
        at: Float,
    ): Float = if (to <= 0f) 1f else 1f + (from / to - 1f) * (1f - at)
}
