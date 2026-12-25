package me.akshitbansal.edgepad.video

private const val QUARTER = 90
private const val FULL = 360

/** How near a quarter turn the phone has to be held before the picture follows it. */
private const val SNAP = 30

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
