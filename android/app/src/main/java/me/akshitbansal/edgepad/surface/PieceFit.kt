package me.akshitbansal.edgepad.surface

/**
 * A media piece's look at a size that keeps it inside a [w] by [h] px surface: a phone has no room for a large one.
 * What is stored is not touched.
 */
internal fun OverlayLook.fitted(
    w: Float,
    h: Float,
    density: Float,
): OverlayLook {
    val bounds = if (overlay == Overlay.NOW_PLAYING) NowPlayingTiles.bounds(this) else TransportTiles.bounds(this)
    val unit = if (overlay == Overlay.NOW_PLAYING) NowPlayingTiles.UNIT_DP else TransportTiles.UNIT_DP
    val size = OverlayRules.fitted(scale, bounds.width * unit * density, bounds.height * unit * density, w, h)
    if (size == scale) return this
    return OverlayLook(overlay, style, hidden, size, font, fontSize, layout, hours, colours)
}
