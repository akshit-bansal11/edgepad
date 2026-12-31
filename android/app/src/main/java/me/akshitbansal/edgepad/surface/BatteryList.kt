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
    private const val STRIP_GONE = 1f / 3
    private const val LINES_IN = 0.6f

    /** The numbers in a box: its four sides, and with them its corner radius. */
    const val SIDES = 4
    const val BOX = 5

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

    /** Where between [start] and [end] a move is, [fraction] of its clock in. A turned move starts where it stood. */
    fun between(
        start: Float,
        end: Float,
        fraction: Float,
    ): Float = start + (end - start) * fraction

    /**
     * The panel's edges and corner radius with it [at] of the way open, written into [out] as left, top, right,
     * bottom and radius, from the strip's pill [from] (left, top, right, bottom) joined to the top edge at 0 to the
     * whole [width] by [height] with corners of [radius] at 1. The top is a radius above the card, so the corners
     * there are cut off and the edge is square. [out] is the caller's, so a frame allocates nothing.
     */
    fun box(
        from: FloatArray,
        width: Float,
        height: Float,
        radius: Float,
        at: Float,
        out: FloatArray,
    ) {
        out[4] = between((from[3] - from[1]) / 2, radius, at)
        out[0] = between(from[0], 0f, at)
        out[1] = -out[4]
        out[2] = between(from[2], width, at)
        out[3] = between(from[3], height, at)
    }

    /** The strip's content in the panel: gone once it is a third of the way open. */
    fun stripAlpha(at: Float): Float = (1f - at / STRIP_GONE).coerceIn(0f, 1f)

    /** The one alpha of the block of lines: from when the strip is gone, to full at [LINES_IN]. */
    fun linesAlpha(at: Float): Float = ((at - STRIP_GONE) / (LINES_IN - STRIP_GONE)).coerceIn(0f, 1f)
}
