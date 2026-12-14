package me.akshitbansal.edgepad.surface

/**
 * The widgets drawn behind the trackpad, each placed anywhere on the surface as a fraction of its width and height
 * like a [MediaPiece]. Every one is off until it is switched on in the surface settings. Portrait and landscape each
 * keep a position of their own, and start in different places so that nothing overlaps by default.
 */
enum class SurfaceWidget(
    val portraitX: Float,
    val portraitY: Float,
    val landscapeX: Float,
    val landscapeY: Float,
) {
    CLOCK(0.5f, 0.20f, 0.1f, 0.35f),
    SYSTEM(0.5f, 0.31f, 0.65f, 0.525f),
    NETWORK(0.5f, 0.425f, 0.5f, 0.725f),
    AI(0.5f, 0.60f, 0.25f, 0.625f),
}
