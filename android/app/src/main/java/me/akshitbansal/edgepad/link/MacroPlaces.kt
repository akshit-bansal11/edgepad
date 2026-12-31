package me.akshitbansal.edgepad.link

/**
 * What stands at each place of the macro grid: the groups first (scenes, then plain folders, each in the laptop's
 * order), then the macros the laptop returns for [MacroPages.HOME]. A search, and an open folder, show macros only.
 */
object MacroPlaces {
    /** The groups as folder numbers, 1 up. */
    fun groups(folders: List<MacroFolder>): List<Int> = folders.indices.sortedBy { !folders[it].scene }.map { it + 1 }

    /** What the laptop is asked for: a search looks in every folder, else the open folder, else home. */
    fun folder(
        query: String,
        open: Int,
    ): Int =
        when {
            query.isNotEmpty() -> 0
            open > 0 -> open
            else -> MacroPages.HOME
        }

    /** The groups on the grid while the laptop is asked for [folder]: only home has them. */
    fun shown(
        folder: Int,
        folders: List<MacroFolder>,
    ): List<Int> = if (folder == MacroPages.HOME) groups(folders) else emptyList()

    /** How many places there are; [total] is -1 until the laptop has answered. */
    fun count(
        groups: Int,
        total: Int,
    ): Int = groups + total.coerceAtLeast(0)

    /** The places of the laptop's matches that [places] of the grid show, or the first one when all are groups. */
    fun macros(
        places: IntRange,
        groups: Int,
    ): IntRange = (places.first - groups).coerceAtLeast(0)..(places.last - groups).coerceAtLeast(0)
}
