package me.akshitbansal.edgepad.surface

/** How the battery strip's text is shrunk to fit its chips, kept apart from the drawing so it can be tested. */
internal object StripFit {
    /** The scale the text is drawn at: the [needed] one to fit, but never past 1 or under [floor]. */
    fun scale(
        needed: Float,
        floor: Float,
    ): Float = needed.coerceIn(floor, 1f)

    /**
     * The pressed highlight's left, top, right and bottom: the content from [left] to [right], [height] tall on
     * [centre], with [padX] at the sides and [padY] above and below. It stays on a surface [width] wide, under
     * [minTop] and over [maxBottom], where the buttons begin, and stays centred on the content.
     */
    fun pill(
        left: Float,
        right: Float,
        centre: Float,
        height: Float,
        padX: Float,
        padY: Float,
        minTop: Float,
        maxBottom: Float,
        width: Float,
    ): FloatArray {
        val half = maxOf(0f, minOf(height / 2 + padY, centre - minTop, maxBottom - centre))
        val side = maxOf(0f, minOf(padX, left, width - right))
        return floatArrayOf(left - side, centre - half, right + side, centre + half)
    }

    /** Whether the device icons go: the text would otherwise have to shrink under [floor]. */
    fun dropsIcons(
        needed: Float,
        floor: Float,
    ): Boolean = needed < floor
}
