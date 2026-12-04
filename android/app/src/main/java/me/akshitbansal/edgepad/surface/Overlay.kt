package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.R

/**
 * The six things drawn on the trackpad surface. Each wraps the [SurfaceWidget] or the [MediaPiece] that holds its
 * position. The names are stored in settings keys later, so never rename one.
 */
enum class Overlay(
    val nameRes: Int,
    val widget: SurfaceWidget?,
    val piece: MediaPiece?,
) {
    CLOCK(R.string.widget_clock, SurfaceWidget.CLOCK, null),
    STATS(R.string.overlay_stats, SurfaceWidget.SYSTEM, null),
    NETWORK(R.string.overlay_network, SurfaceWidget.NETWORK, null),
    NOW_PLAYING(R.string.piece_now_playing, null, MediaPiece.NOW_PLAYING),
    TRANSPORT(R.string.overlay_media_buttons, null, MediaPiece.TRANSPORT),
    AI(R.string.widget_ai, SurfaceWidget.AI, null),
    ;

    companion object {
        /** Every overlay, except the AI usage one unless developer mode is on. */
        fun shown(developer: Boolean): List<Overlay> = entries.filter { developer || it != AI }

        fun of(widget: SurfaceWidget): Overlay = entries.first { it.widget == widget }

        fun of(piece: MediaPiece): Overlay = entries.first { it.piece == piece }
    }
}
