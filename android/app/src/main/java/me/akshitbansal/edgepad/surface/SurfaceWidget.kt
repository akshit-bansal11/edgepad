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
    // into Network on a 20:9 phone (Galaxy M42, 5.4.3). Solved from WidgetDefaultsTest's boxes: on a 411 x 890 dp
    // phone, with any one widget at its largest style, each gap clears by 1.5 to 3 dp, and AI's largest style ends
    // 3 dp above Now playing. ponytail: fixed fractions; placement by measured size if more styles grow.
    CLOCK(0.5f, 0.17f, 0.1f, 0.35f),
    SYSTEM(0.5f, 0.305f, 0.65f, 0.525f),
    NETWORK(0.5f, 0.452f, 0.5f, 0.725f),
    AI(0.5f, 0.62f, 0.25f, 0.625f),
}
