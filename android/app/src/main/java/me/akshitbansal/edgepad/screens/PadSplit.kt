package me.akshitbansal.edgepad.screens

/** Where the trackpad goes beside the full keyboard; [NONE] when this screen is too narrow for both. */
internal enum class PadPlace { NONE, SIDE, BELOW }

/** The keyboard's own size in dp for [place]; the trackpad takes the rest. */
internal data class PadSplit(
    val place: PadPlace,
    val keyboardWidth: Float,
    val keyboardHeight: Float,
)

/** The board's padding on both sides, as KeyboardScreen draws it. */
private const val BOARD_PADDING_DP = 12f
private const val KEY_DP = 40f
private const val SIDE_SHARE = 2f / 3f
private const val SIDE_MOST = 0.75f
private const val PAD_LEAST_DP = 160f
private const val BELOW_SHARE = 0.5f

/**
 * Sideways the pad sits on the right, the keyboard keeping two thirds, up to three quarters for [KEY_DP] keys. Upright
 * it sits below. A key is never narrower than the most crowded board gives on this screen held sideways, nor asked to
 * be wider than [KEY_DP] for that.
 */
internal fun padSplit(
    width: Float,
    height: Float,
    units: Float,
    widestUnits: Float,
): PadSplit {
    val sideways = width > height
    val board =
        if (sideways) {
            val wanted = maxOf(width * SIDE_SHARE, KEY_DP * units + BOARD_PADDING_DP)
            minOf(wanted, width * SIDE_MOST, width - PAD_LEAST_DP)
        } else {
            width
        }
    val least = minOf(KEY_DP, (maxOf(width, height) - BOARD_PADDING_DP) / widestUnits)
    return when {
        (board - BOARD_PADDING_DP) / units < least -> PadSplit(PadPlace.NONE, width, height)
        sideways -> PadSplit(PadPlace.SIDE, board, height)
        else -> PadSplit(PadPlace.BELOW, width, height * BELOW_SHARE)
    }
}
