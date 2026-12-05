package me.akshitbansal.edgepad.surface

/**
 * The two parts of the media controls, each placed anywhere on the surface as a fraction of its width
 * and height. Portrait and landscape each keep a layout of their own. By default they stack at the
 * bottom: the player and the track, then previous, play and next under them.
 */
enum class MediaPiece(
    val defaultX: Float,
    val defaultY: Float,
    /** The landscape screen is short, so the two pieces need more of its height between them. */
    val landscapeY: Float = defaultY,
) {
    /**
     * The app's logo, the title and the time, with the progress line under them; the time and the line only when no
     * corner scrubs. In landscape it sits between the Clock and System widgets' default boxes, its dots row included.
     */
    NOW_PLAYING(0.5f, 0.78f, 0.643f),

    /** Previous, play/pause and next in a row. */
    TRANSPORT(0.5f, 0.9f),
}
