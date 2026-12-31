package me.akshitbansal.edgepad.screens

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

// How each Controls icon acts out its tool, as keyframe tables (owner decision 2026-12-28), free of Android types so a
// JVM test can run them. Times are milliseconds of an [ACT_LENGTH] long move; [ControlActDrawable] plays it faster.

/** The length the times in the tables are written for. */
internal const val ACT_LENGTH = 850f

/** The easing from one key to the next, as the control points of a cubic bezier. */
internal enum class Curve(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
) {
    LINEAR(0f, 0f, 1f, 1f),
    OUT(0.2f, 0.8f, 0.2f, 1f),
    IN(0.6f, 0f, 0.9f, 0.4f),
    IN_OUT(0.65f, 0f, 0.35f, 1f),
    CLIP_INNER(0.5f, 0f, 0.8f, 0.8f),
    CLIP_OUTER(0.2f, 0.2f, 0.3f, 1f),
}

/** [Curve] applied to a fraction of the way from one key to the next. */
internal fun interface Ease {
    fun of(
        curve: Curve,
        fraction: Float,
    ): Float
}

internal class Key(
    val ms: Float,
    val value: Float,
    val curve: Curve = Curve.LINEAR,
)

/** One value over the move: held at its first key before it and at its last after it. */
internal class Track(
    vararg val keys: Key,
) {
    fun at(
        ms: Float,
        ease: Ease,
    ): Float {
        var next = 0
        while (next < keys.size && keys[next].ms <= ms) next++
        if (next == 0) return keys[0].value
        val from = keys[next - 1]
        if (next == keys.size) return from.value
        val to = keys[next]
        return from.value + (to.value - from.value) * ease.of(from.curve, (ms - from.ms) / (to.ms - from.ms))
    }
}

/**
 * What moves of one part of an icon; what is not named rests. Offsets are on the 24 grid and [turn] is in degrees.
 * [dash] is how far along its length a line's visible stretch is pushed: 1 hides it ahead, -1 behind.
 */
internal class Part(
    val dx: Track? = null,
    val dy: Track? = null,
    val sx: Track? = null,
    val sy: Track? = null,
    val turn: Track? = null,
    val alpha: Track? = null,
    val dash: Track? = null,
)

/**
 * The parts of [art]'s move by name. The paperclip's inner line takes [clipShare] of its drawing time, and the pen
 * follows the points ([inkX], [inkY]) spaced evenly in time along Annotate's stroke.
 */
internal fun controlMove(
    art: ControlArt,
    clipShare: Float,
    inkX: FloatArray,
    inkY: FloatArray,
): Map<String, Part> =
    when (art) {
        ControlArt.KEYBOARD -> keyboardMove()
        ControlArt.MACROS -> macrosMove()
        ControlArt.GAMEPAD -> gamepadMove()
        ControlArt.PRESENTER -> presenterMove()
        ControlArt.CAPTURE -> captureMove()
        ControlArt.ANNOTATE -> annotateMove(inkX, inkY)
        ControlArt.CLIPBOARD -> clipboardMove(clipShare)
        ControlArt.SEND -> sendMove()
        ControlArt.DISPLAY -> displaysMove()
        ControlArt.WEBCAM -> popMove("lens")
        ControlArt.SECOND_SCREEN -> popMove("plus")
        ControlArt.SYSTEM -> statsMove()
        ControlArt.DEVELOPER -> developerMove()
        ControlArt.POWER -> powerMove()
    }

/** A line drawn from its start: hidden until [from], complete at [to]. */
private fun drawn(
    from: Float,
    to: Float,
    curve: Curve,
): Part =
    Part(
        dash = Track(Key(from, 1f, curve), Key(to, 0f)),
        alpha = Track(Key(from, 0f, curve), Key(from + FADE_IN, 1f)),
    )

private const val FADE_IN = 30f

private fun keyboardMove(): Map<String, Part> {
    val parts = HashMap<String, Part>()
    listOf("d1" to 0f, "d2" to 110f, "d3" to 220f).forEach { (name, t) ->
        parts[name] = Part(dy = Track(Key(t, 0f, Curve.OUT), Key(t + 80, 2f, Curve.IN_OUT), Key(t + 200, 0f)))
        parts["${name}b"] =
            Part(alpha = Track(Key(t, 0f), Key(t + 60, 1f), Key(t + 130, 1f), Key(t + 200, 0f)))
    }
    parts["bar"] =
        Part(
            sx = Track(Key(360f, 1f, Curve.OUT), Key(450f, 1.14f, Curve.IN_OUT), Key(640f, 1f)),
            dy =
                Track(
                    Key(360f, 0f, Curve.OUT),
                    Key(450f, 2f, Curve.IN_OUT),
                    Key(640f, -0.4f, Curve.IN_OUT),
                    Key(850f, 0f),
                ),
        )
    parts["board"] =
        Part(
            dy =
                Track(
                    Key(380f, 0f, Curve.OUT),
                    Key(470f, 0.8f, Curve.IN_OUT),
                    Key(620f, -0.2f, Curve.IN_OUT),
                    Key(760f, 0f),
                ),
        )
    return parts
}

private fun macrosMove(): Map<String, Part> =
    mapOf(
        "l1" to drawn(0f, 260f, Curve.OUT),
        "l2" to drawn(90f, 350f, Curve.OUT),
        "l3" to drawn(180f, 440f, Curve.OUT),
        "tri" to
            Part(
                dx = Track(Key(330f, -15f, Curve.OUT), Key(640f, 2f, Curve.IN_OUT), Key(850f, 0f)),
                alpha = Track(Key(330f, 0f, Curve.OUT), Key(400f, 1f)),
            ),
        "trif" to Part(alpha = Track(Key(330f, 0f), Key(850f, 1f))),
    )

private fun gamepadMove(): Map<String, Part> {
    val parts = HashMap<String, Part>()
    parts["pad"] =
        Part(
            turn =
                Track(
                    Key(0f, 0f, Curve.IN_OUT),
                    Key(212f, -14f, Curve.IN_OUT),
                    Key(425f, 11f, Curve.IN_OUT),
                    Key(640f, -5f, Curve.IN_OUT),
                    Key(850f, 0f),
                ),
        )
    val press = Track(Key(110f, 1f, Curve.OUT), Key(212f, 0.7f, Curve.IN_OUT), Key(340f, 1f))
    parts["cross"] = Part(sx = press, sy = press)
    listOf("b1" to 330f, "b2" to 420f).forEach { (name, t) ->
        val pop =
            Track(
                Key(t, 1f, Curve.IN),
                Key(t + 80, 0.4f, Curve.OUT),
                Key(t + 190, 1.25f, Curve.IN_OUT),
                Key(t + 300, 1f),
            )
        parts[name] = Part(sx = pop, sy = pop)
    }
    return parts
}

/** Three stand-ins show the slides moving on: the front one leaves, the middle takes its place, the next comes in. */
private fun presenterMove(): Map<String, Part> =
    mapOf(
        "far" to
            Part(
                dx = Track(Key(0f, 0f, Curve.IN), Key(300f, -5f)),
                alpha = Track(Key(0f, 1f, Curve.IN), Key(300f, 0f)),
            ),
        "mid" to
            Part(
                dx = Track(Key(120f, 0f, Curve.IN_OUT), Key(520f, -4f)),
                sy = Track(Key(120f, 1f, Curve.IN_OUT), Key(520f, 0.714f)),
            ),
        "midb" to Part(alpha = Track(Key(220f, 0f), Key(480f, 1f))),
        "old" to
            Part(
                dx = Track(Key(200f, 0f, Curve.IN_OUT), Key(560f, -10f)),
                sx = Track(Key(200f, 1f, Curve.IN_OUT), Key(560f, 0.12f)),
                sy = Track(Key(200f, 1f, Curve.IN_OUT), Key(560f, 0.78f)),
                alpha = Track(Key(480f, 1f), Key(580f, 0f)),
            ),
        "newmid" to Part(alpha = Track(Key(470f, 0f), Key(580f, 1f))),
        "next" to
            Part(
                dx = Track(Key(380f, 16f, Curve.OUT), Key(700f, -1.2f, Curve.IN_OUT), Key(850f, 0f)),
                alpha = Track(Key(379f, 0f), Key(380f, 1f)),
            ),
    )

private fun captureMove(): Map<String, Part> {
    val parts = HashMap<String, Part>()
    val shut = Track(Key(0f, 1f, Curve.IN), Key(260f, 0.1f, Curve.OUT), Key(450f, 1.14f, Curve.IN_OUT), Key(560f, 1f))
    parts["lens"] = Part(sx = shut, sy = shut)
    parts["body"] = Part(dy = Track(Key(230f, 0f, Curve.OUT), Key(300f, 1f, Curve.IN_OUT), Key(460f, 0f)))
    listOf(Triple("f1", 0f, -2.5f), Triple("f2", 2f, -2f), Triple("f3", 2.5f, 0f)).forEach { (name, x, y) ->
        parts[name] =
            Part(
                dx = Track(Key(230f, -x / 2, Curve.OUT), Key(620f, x)),
                dy = Track(Key(230f, -y / 2, Curve.OUT), Key(620f, y)),
                alpha = Track(Key(230f, 0f, Curve.OUT), Key(280f, 1f), Key(470f, 1f), Key(620f, 0f)),
            )
    }
    return parts
}

private const val INK_END = 620f
private const val PEN_GONE = 800f
private const val PEN_AWAY_X = 21.5f
private const val PEN_AWAY_Y = 4.5f

private fun annotateMove(
    inkX: FloatArray,
    inkY: FloatArray,
): Map<String, Part> {
    val last = inkX.size - 1
    val times = FloatArray(inkX.size) { INK_END * it / last }

    fun along(
        points: FloatArray,
        away: Float,
    ) = Track(
        *Array(points.size + 1) {
            if (it > last) {
                Key(PEN_GONE, away)
            } else {
                Key(times[it], points[it], if (it == last) Curve.IN else Curve.LINEAR)
            }
        },
    )

    val dash = Array(inkX.size) { Key(times[it], 1f - inkShare(it.toFloat() / last)) }
    return mapOf(
        "ink" to Part(dash = Track(*dash), alpha = Track(Key(0f, 0f), Key(times[1], 1f))),
        "pen" to
            Part(
                dx = along(inkX, PEN_AWAY_X),
                dy = along(inkY, PEN_AWAY_Y),
                alpha = Track(Key(0f, 0f), Key(times[1], 1f), Key(INK_END, 1f, Curve.IN), Key(PEN_GONE, 0f)),
            ),
    )
}

/** The share of Annotate's stroke drawn at [fraction] of its time: slow at both ends. */
internal fun inkShare(fraction: Float): Float = ((1 - cos(PI * fraction)) / 2).toFloat()

private const val CLIP_DRAWN = 700f

private fun clipboardMove(share: Float): Map<String, Part> {
    val turn = (CLIP_DRAWN * share).roundToInt().toFloat()
    return mapOf(
        "inner" to drawn(0f, turn, Curve.CLIP_INNER),
        "outer" to drawn(turn, CLIP_DRAWN, Curve.CLIP_OUTER),
        "clip" to Part(turn = Track(Key(690f, 0f, Curve.OUT), Key(765f, 6f, Curve.IN_OUT), Key(850f, 0f))),
    )
}

private fun sendMove(): Map<String, Part> {
    fun flight(
        back: Float,
        out: Float,
        from: Float,
        over: Float,
    ) = Track(
        Key(0f, 0f, Curve.OUT),
        Key(130f, back, Curve.IN),
        Key(400f, out),
        Key(430f, from, Curve.OUT),
        Key(720f, over, Curve.IN_OUT),
        Key(850f, 0f),
    )

    val shrink = Track(Key(130f, 1f, Curve.IN), Key(400f, 0.8f), Key(430f, 1f))
    val parts = HashMap<String, Part>()
    parts["plane"] =
        Part(
            dx = flight(-1.5f, 22f, -20f, 1.6f),
            dy = flight(1.5f, -22f, 20f, -1.6f),
            sx = shrink,
            sy = shrink,
            alpha = Track(Key(390f, 1f), Key(400f, 0f), Key(430f, 0f, Curve.OUT), Key(445f, 1f)),
        )
    listOf("w1" to 150f, "w2" to 190f).forEach { (name, t) ->
        parts[name] =
            Part(
                dx = Track(Key(t, 2f, Curve.OUT), Key(610f, -2f)),
                dy = Track(Key(t, -2f, Curve.OUT), Key(610f, 2f)),
                alpha = Track(Key(t, 0f, Curve.OUT), Key(t + 90, 1f), Key(420f, 1f), Key(610f, 0f)),
            )
    }
    return parts
}

private fun displaysMove(): Map<String, Part> =
    mapOf(
        "gap" to Part(alpha = Track(Key(120f, 1f), Key(300f, 0f))),
        "front" to
            Part(
                dx = Track(Key(0f, -6.7f, Curve.OUT), Key(360f, 0.6f, Curve.IN_OUT), Key(480f, 0f)),
                dy = Track(Key(0f, -4.55f, Curve.OUT), Key(360f, 0.4f, Curve.IN_OUT), Key(480f, 0f)),
                alpha = Track(Key(0f, 0f, Curve.OUT), Key(110f, 1f)),
            ),
        "back" to
            Part(
                dx = Track(Key(100f, 0f, Curve.OUT), Key(280f, -1.6f, Curve.IN_OUT), Key(520f, 0f)),
                dy = Track(Key(100f, 0f, Curve.OUT), Key(280f, -1.1f, Curve.IN_OUT), Key(520f, 0f)),
            ),
        "fill" to Part(sy = Track(Key(400f, 0f, Curve.OUT), Key(850f, 1f))),
    )

/** The part named [name] shrinks to nothing and pops back, a little past its size. */
private fun popMove(name: String): Map<String, Part> {
    val size = Track(Key(0f, 0f, Curve.OUT), Key(360f, 1.25f, Curve.IN_OUT), Key(560f, 1f))
    return mapOf(name to Part(sx = size, sy = size))
}

// The corners of the pulse line, and how much time a unit of each stretch takes: the peaks go twice as fast.
private val PULSE_X = floatArrayOf(6f, 9f, 11f, 13.5f, 15f, 18f)
private val PULSE_Y = floatArrayOf(11f, 11f, 7.5f, 13.5f, 11f, 11f)
private val PULSE_PACE = floatArrayOf(1f, 0.5f, 0.5f, 0.5f, 1f)
private const val PULSE_FROM = 150f
private const val PULSE_FOR = 630f

private fun statsMove(): Map<String, Part> {
    val length = FloatArray(PULSE_PACE.size) { hypot(PULSE_X[it + 1] - PULSE_X[it], PULSE_Y[it + 1] - PULSE_Y[it]) }
    val cost = FloatArray(length.size) { length[it] * PULSE_PACE[it] }
    val times = FloatArray(PULSE_X.size) { PULSE_FROM + PULSE_FOR * cost.take(it).sum() / cost.sum() }
    val dash = Array(PULSE_X.size) { Key(times[it], 1f - length.take(it).sum() / length.sum()) }
    val end = PULSE_X.size - 1

    fun corners(points: FloatArray) = Track(*Array(points.size) { Key(times[it], points[it]) })

    return mapOf(
        "new" to Part(dash = Track(*dash), alpha = Track(Key(times[0], 0f), Key(times[1], 1f))),
        "old" to
            Part(
                dash = Track(Key(0f, 0f), Key(550f, -1f)),
                alpha = Track(Key(520f, 1f), Key(550f, 0f)),
            ),
        "dot" to
            Part(
                dx = corners(PULSE_X),
                dy = corners(PULSE_Y),
                alpha = Track(Key(times[0], 0f), Key(times[1], 1f), Key(times[end], 1f), Key(ACT_LENGTH, 0f)),
            ),
    )
}

private fun developerMove(): Map<String, Part> {
    fun bracket(from: Float) =
        Part(
            dx = Track(Key(0f, from, Curve.OUT), Key(260f, -from * OVERSHOOT, Curve.IN_OUT), Key(380f, 0f)),
            alpha = Track(Key(0f, 0f, Curve.OUT), Key(60f, 1f)),
        )

    return mapOf(
        "left" to bracket(5f),
        "right" to bracket(-5f),
        "slash" to
            Part(
                dash = Track(Key(240f, 1f, Curve.OUT), Key(560f, 0f)),
                alpha =
                    Track(
                        Key(240f, 0f, Curve.OUT),
                        Key(270f, 1f),
                        Key(620f, 1f),
                        Key(650f, 0f),
                        Key(740f, 0f),
                        Key(770f, 1f),
                    ),
            ),
    )
}

private const val OVERSHOOT = 0.09f

private fun powerMove(): Map<String, Part> {
    val wave = Track(Key(600f, 1f, Curve.OUT), Key(850f, 1.25f))
    return mapOf(
        "ring" to drawn(0f, 520f, Curve.IN_OUT),
        "stem" to
            Part(
                dy = Track(Key(420f, -4f, Curve.IN), Key(600f, 0.36f, Curve.IN_OUT), Key(700f, 0f)),
                alpha = Track(Key(420f, 0f, Curve.IN), Key(460f, 1f)),
            ),
        "wave" to Part(sx = wave, sy = wave, alpha = Track(Key(600f, 0f, Curve.OUT), Key(650f, 0.6f), Key(850f, 0f))),
    )
}
