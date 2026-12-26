package me.akshitbansal.edgepad.video

private const val QUARTER = 90
private const val FULL = 360

/** How near a quarter turn the phone has to be held before the picture follows it. */
private const val SNAP = 30
private const val MATRIX = 16

/**
 * Where in the camera's picture, as SurfaceTexture's matrix gives it, to read each point of what is sent, for a phone
 * turned [turn] degrees: a column-major 4x4 matrix over texture coordinates. The camera service has already mirrored
 * the [front] camera in that picture, so it is flipped back; and seen from the front the phone turns the other way.
 */
fun turnMatrix(
    turn: Int,
    front: Boolean,
): FloatArray {
    // u = a*x + b*y + c and v = d*x + e*y + f, for the point (x, y) of what is sent.
    val (a, b, c) =
        when (turn) {
            QUARTER -> Triple(0f, 1f, 0f)
            2 * QUARTER -> if (front) Triple(1f, 0f, 0f) else Triple(-1f, 0f, 1f)
            3 * QUARTER -> Triple(0f, -1f, 1f)
            else -> if (front) Triple(-1f, 0f, 1f) else Triple(1f, 0f, 0f)
        }
    val (d, e, f) =
        when (turn) {
            QUARTER -> if (front) Triple(1f, 0f, 0f) else Triple(-1f, 0f, 1f)
            2 * QUARTER -> Triple(0f, -1f, 1f)
            3 * QUARTER -> if (front) Triple(-1f, 0f, 1f) else Triple(1f, 0f, 0f)
            else -> Triple(0f, 1f, 0f)
        }
    return FloatArray(MATRIX).also {
        it[0] = a
        it[4] = b
        it[12] = c
        it[1] = d
        it[5] = e
        it[13] = f
        it[10] = 1f
        it[15] = 1f
    }
}

/**
 * The turn, counted as Display.getRotation counts it, of a phone held [orientation] degrees as
 * OrientationEventListener reports it, which counts the other way; [last] while it is between two or lies flat.
 */
fun turnFor(
    orientation: Int,
    last: Int,
): Int {
    if (orientation < 0) return last
    val nearest = (orientation + QUARTER / 2) / QUARTER * QUARTER
    if (kotlin.math.abs(orientation - nearest) > SNAP) return last
    return (FULL - nearest % FULL) % FULL
}

/**
 * The size of the camera's picture once upright: a [width] by [height] buffer from a sensor mounted [sensor] degrees
 * round, on a phone turned [turn] degrees.
 */
fun uprightSize(
    width: Int,
    height: Int,
    sensor: Int,
    turn: Int,
): Pair<Int, Int> = if ((sensor + turn) / QUARTER % 2 == 0) width to height else height to width

private const val STEADY_FPS = 30
private const val THOUSANDS = 1000

/**
 * The exposure range, of those the camera offers as lower to upper, that keeps 30 pictures a second in the dark: the
 * one topping out at 30 with the highest floor, or null to leave the camera's default. Some old phones give the same
 * numbers times a thousand; the range is returned as it was given.
 */
fun steadyRange(ranges: List<Pair<Int, Int>>): Pair<Int, Int>? {
    fun perSecond(value: Int) = if (value >= THOUSANDS) value / THOUSANDS else value
    return ranges.filter { perSecond(it.second) == STEADY_FPS }.maxByOrNull { perSecond(it.first) }
}
