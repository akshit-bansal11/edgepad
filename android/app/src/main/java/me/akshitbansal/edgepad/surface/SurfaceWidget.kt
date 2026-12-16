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
    // Portrait spreads them over the room above Now playing (0.78). At 0.31 and 0.425, Stats' four-line legend ran
    // into Network on a 20:9 phone (Galaxy M42, 5.4.3). ponytail: fixed fractions; a 16:9 phone is shorter in dp
    // and can still touch, which would need placement by measured size.
    CLOCK(0.5f, 0.17f, 0.1f, 0.35f),
    SYSTEM(0.5f, 0.29f, 0.65f, 0.525f),
    NETWORK(0.5f, 0.435f, 0.5f, 0.725f),
    AI(0.5f, 0.60f, 0.25f, 0.625f),
}
