package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.util.TypedValue
import me.akshitbansal.edgepad.Fitted
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.fitText
import me.akshitbansal.edgepad.gamepad.Binding
import me.akshitbansal.edgepad.gamepad.Control
import me.akshitbansal.edgepad.gamepad.ControlGeometry
import me.akshitbansal.edgepad.gamepad.ControlKind
import me.akshitbansal.edgepad.gamepad.PadAxis
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** What a control is doing, as far as its drawing cares. The stick's offset is a fraction of its travel. */
internal class PadLook {
    var on = false
    var held = false
    var pull = 0
    var bits = 0
    var stickX = 0f
    var stickY = 0f
}

/**
 * How far past its usual end the dial tick at [tick] degrees (clockwise from up) reaches, as a fraction of the most
 * it can, when a stick points [angle] degrees and is pushed [push] of the way; negative when the tick is not lit.
 * A harder push lights more ticks.
 */
internal fun tickReach(
    tick: Float,
    angle: Float,
    push: Float,
): Float {
    if (push <= TICK_DEAD) return -1f
    val off = abs(((tick - angle + HALF_TURN + FULL_TURN_DEG) % FULL_TURN_DEG) - HALF_TURN)
    val spread = TICK_SPREAD + push * TICK_SPREAD_MORE
    return if (off > spread) -1f else push * (1f - off / (spread + 1f))
}

/** How much of a trigger's ruler is filled, from its top or left end, for a pull of [pull]. */
internal fun triggerFill(pull: Int): Float = (pull.toFloat() / PadAxis.TRIGGER_MAX).coerceIn(0f, 1f)

private const val TICK_DEAD = 0.08f
private const val TICK_SPREAD = 18f
private const val TICK_SPREAD_MORE = 48f
private const val HALF_TURN = 180f
private const val FULL_TURN_DEG = 360f

/** Where a name is written inside a disc or a pill: that shape's half sides and the size the name would like, in px. */
internal class LabelSpot(
    val halfW: Float,
    val halfH: Float,
    val size: Float,
)

/** A trigger's ruler: every tall control, and whatever drives a trigger. */
private fun isRuler(control: Control): Boolean =
    control.kind == ControlKind.SHOULDER && (control.tall || control.binding is Binding.Trigger)

private fun padIcon(control: Control): PadIcon? =
    when {
        control.kind != ControlKind.BUTTON -> null
        control.label == "Start" -> PadIcon.START
        control.label == "Back" || control.label == "Select" -> PadIcon.BACK
        else -> null
    }

/** [control]'s spot for its name; null for the d-pad, an icon, and a stick that shows none. */
internal fun labelSpot(
    control: Control,
    density: Float,
): LabelSpot? {
    val halfW = ControlGeometry.width(control) * density / 2f
    val halfH = ControlGeometry.height(control) * density / 2f
    return when {
        isRuler(control) -> {
            val disc = min(halfW, halfH) * RULER_DISC
            LabelSpot(disc, disc, disc * RULER_TEXT)
        }

        control.kind == ControlKind.BUTTON -> {
            if (padIcon(control) != null) null else LabelSpot(halfW, halfW, halfW * DISC_TEXT)
        }

        control.kind == ControlKind.SHOULDER -> {
            LabelSpot(halfW, halfH, halfH * PILL_TEXT)
        }

        control.kind == ControlKind.STICK && control.label !in PLAIN_LABELS -> {
            val cap = halfW * CAP / STICK_UNITS
            LabelSpot(cap, cap, cap * PILL_TEXT)
        }

        else -> {
            null
        }
    }
}

/**
 * [label] in a pill [halfW] by [halfH] (a disc when they are equal): shrunk from [wanted] until it is no wider than
 * the shape is at the text's height, less [margin] a side, and cut only if it still does not fit at [floor].
 */
internal fun padLabel(
    label: String,
    halfW: Float,
    halfH: Float,
    wanted: Float,
    floor: Float,
    margin: Float,
    measure: (String, Float) -> Float,
): Fitted {
    fun room(size: Float): Float {
        val up = size * Type.CAP_CENTRE
        return 2 * (halfW - halfH + sqrt(max(halfH * halfH - up * up, 0f)) - margin)
    }
    var size = wanted
    while (size > floor && measure(label, size) > room(size)) size = max(floor, size * LABEL_STEP)
    return fitText(label, room(size), size, 1f, measure)
}

/** The smallest a control's name is written, in sp. */
internal const val LABEL_FLOOR_SP = 10f
private const val LABEL_STEP = 0.97f

/** Labels that say only what kind of control it is, and Look: sticks and the d-pad show any other one. */
private val PLAIN_LABELS = setOf("L stick", "R stick", "Look", "D-pad", "L", "D")

// The parts of a control's shape that hold its name.
private const val DISC_TEXT = 0.81f
private const val PILL_TEXT = 0.82f
private const val RULER_DISC = 0.8f
private const val RULER_TEXT = 0.84f

// Stick, [STICK_UNITS] from the centre to the end of a long tick.
private const val STICK_UNITS = 150f
private const val CAP = 66f

/**
 * One control's shapes and fitted words at one size, worked out once so that drawing allocates nothing.
 * Lengths are around the control's centre, in px.
 */
internal class PadFace(
    val control: Control,
    density: Float,
) {
    val halfW = ControlGeometry.width(control) * density / 2f
    val halfH = ControlGeometry.height(control) * density / 2f

    val ruler = isRuler(control)
    val analog = control.binding is Binding.Trigger
    val upright = halfH >= halfW
    val mirrored = (control.binding as? Binding.Trigger)?.side == Binding.Side.RIGHT || control.id == "rt"
    val icon = padIcon(control)

    /** The room round the control its pressed rays and lit ticks need. */
    val margin: Float =
        when {
            ruler -> Space.S * density
            control.kind == ControlKind.BUTTON -> halfW * BUTTON_MARGIN
            control.kind == ControlKind.SHOULDER -> halfH * PILL_MARGIN
            control.kind == ControlKind.DPAD -> halfW * DPAD_MARGIN
            else -> halfW * STICK_MARGIN
        }

    val path = Path()
    val second = Path()
    var words = ""
    var wordSize = 0f

    private companion object {
        const val BUTTON_MARGIN = 0.65f
        const val PILL_MARGIN = 0.75f
        const val DPAD_MARGIN = 0.35f
        const val STICK_MARGIN = 0.14f
    }
}

internal enum class PadIcon { BACK, START }

/**
 * How a gamepad control looks, shared by the live pad and its layout editor so a control cannot look one way in
 * the editor and another under the player's thumbs: solid discs and pills, a dial of ticks round each stick,
 * rulers for the triggers, and the accent with short rays for whatever is held.
 */
internal class PadPainter(
    context: Context,
) {
    private val palette = Palette.of(context)
    private val metrics = context.resources.displayMetrics
    private val density = metrics.density
    private val solid = context.getColor(R.color.pad_solid)
    private val onSolid = context.getColor(R.color.pad_on_solid)
    private val well = context.getColor(R.color.pad_well)
    private val edge = context.getColor(R.color.pad_edge)
    private val tick = context.getColor(R.color.pad_tick)
    private val grid = context.getColor(R.color.pad_grid)
    private val shade = context.getColor(R.color.pad_shade)
    private val smallest = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, Type.MICRO, metrics)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val floor = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, LABEL_FLOOR_SP, metrics)
    private val text: TextPaint = Type.pieceLabel(metrics).apply { typeface = Type.black }
    private val box = RectF()

    /** The shapes and words of [control], to be made again only when the control or the screen changes. */
    fun face(control: Control): PadFace {
        val face = PadFace(control, density)
        val halfW = face.halfW
        labelSpot(control, density)?.let { spot ->
            val wanted = max(spot.size, smallest)
            val margin = Space.XS * density
            take(face, padLabel(control.label, spot.halfW, spot.halfH, wanted, floor, margin, ::measure))
        }
        if (face.icon != null) icon(face)
        if (control.kind == ControlKind.DPAD) {
            cross(face.path, halfW / DPAD_UNITS)
            val u = halfW / DPAD_UNITS
            triangle(face.second, -DPAD_TIP * u, ARROW * u)
            if (control.label !in PLAIN_LABELS) {
                val wanted = max(halfW * DPAD_TEXT, smallest)
                take(face, fitText(control.label, halfW * DPAD_ROOM, wanted, floor / wanted, ::measure))
            }
        }
        return face
    }

    private fun measure(
        label: String,
        size: Float,
    ): Float {
        text.textSize = size
        return text.measureText(label)
    }

    private fun take(
        face: PadFace,
        fitted: Fitted,
    ) {
        face.words = fitted.text
        face.wordSize = fitted.size
    }

    private fun icon(face: PadFace) {
        val u = face.halfW / ICON_UNITS
        val path = face.path
        if (face.icon == PadIcon.START) {
            for (row in -1..1) {
                path.moveTo(-14 * u, row * 10 * u)
                path.lineTo(14 * u, row * 10 * u)
            }
        } else {
            path.addRoundRect(-15 * u, -11 * u, 6 * u, 6 * u, 3 * u, 3 * u, Path.Direction.CW)
            path.moveTo(-2 * u, 12 * u)
            path.lineTo(13 * u, 12 * u)
            path.quadTo(15 * u, 12 * u, 15 * u, 10 * u)
            path.lineTo(15 * u, -2 * u)
        }
    }

    /** The one-piece cross, [u] px to a unit of its drawing. */
    private fun cross(
        path: Path,
        u: Float,
    ) {
        val h = DPAD_UNITS * u
        val w = ARM_HALF * u
        val r = ARM_CORNER * u
        val k = ARM_JOIN * u
        path.moveTo(-w + r, -h)
        path.lineTo(w - r, -h)
        path.quadTo(w, -h, w, -h + r)
        path.lineTo(w, -w - k)
        path.quadTo(w, -w, w + k, -w)
        path.lineTo(h - r, -w)
        path.quadTo(h, -w, h, -w + r)
        path.lineTo(h, w - r)
        path.quadTo(h, w, h - r, w)
        path.lineTo(w + k, w)
        path.quadTo(w, w, w, w + k)
        path.lineTo(w, h - r)
        path.quadTo(w, h, w - r, h)
        path.lineTo(-w + r, h)
        path.quadTo(-w, h, -w, h - r)
        path.lineTo(-w, w + k)
        path.quadTo(-w, w, -w - k, w)
        path.lineTo(-h + r, w)
        path.quadTo(-h, w, -h, w - r)
        path.lineTo(-h, -w + r)
        path.quadTo(-h, -w, -h + r, -w)
        path.lineTo(-w - k, -w)
        path.quadTo(-w, -w, -w, -w - k)
        path.lineTo(-w, -h + r)
        path.quadTo(-w, -h, -w + r, -h)
        path.close()
    }

    /** An arrow head pointing up, its middle at (0, [y]). */
    private fun triangle(
        path: Path,
        y: Float,
        size: Float,
    ) {
        path.rewind()
        path.moveTo(0f, y - size)
        path.lineTo(size, y + size * ARROW_BASE)
        path.lineTo(-size, y + size * ARROW_BASE)
        path.close()
    }

    /** The pad's ground over the theme's background: a faint grid and a short accent ray in each corner. */
    fun ground(
        canvas: Canvas,
        width: Int,
        height: Int,
    ) {
        stroke(grid, Space.HAIR * density)
        val cell = GRID_CELL_DP * density
        var x = cell
        while (x < width) {
            canvas.drawLine(x, 0f, x, height.toFloat(), line)
            x += cell
        }
        var y = cell
        while (y < height) {
            canvas.drawLine(0f, y, width.toFloat(), y, line)
            y += cell
        }
        stroke(palette.accent, RAY_WIDTH_DP * density)
        val at = RAY_AT_DP * density
        val half = RAY_HALF_DP * density
        canvas.drawLine(at - half, at - half, at + half, at + half, line)
        canvas.drawLine(width - at + half, at - half, width - at - half, at + half, line)
        canvas.drawLine(at - half, height - at + half, at + half, height - at - half, line)
        canvas.drawLine(width - at - half, height - at - half, width - at + half, height - at + half, line)
    }

    /** Draws [face] centred on ([cx], [cy]) as [state] has it. */
    fun draw(
        canvas: Canvas,
        face: PadFace,
        state: PadLook,
        cx: Float,
        cy: Float,
    ) {
        canvas.save()
        canvas.translate(cx, cy)
        when {
            face.ruler -> ruler(canvas, face, state)
            face.control.kind == ControlKind.BUTTON -> disc(canvas, face, state.on)
            face.control.kind == ControlKind.SHOULDER -> pill(canvas, face, state.on)
            face.control.kind == ControlKind.DPAD -> dpad(canvas, face, state.bits)
            else -> stick(canvas, face, state)
        }
        canvas.restore()
    }

    private fun stroke(
        color: Int,
        width: Float,
    ) {
        line.color = color
        line.strokeWidth = width
    }

    private fun circle(
        canvas: Canvas,
        x: Float,
        y: Float,
        r: Float,
        color: Int,
    ) {
        fill.color = color
        canvas.drawCircle(x, y, r, fill)
    }

    private fun words(
        canvas: Canvas,
        face: PadFace,
        x: Float,
        y: Float,
        color: Int,
    ) {
        if (face.words.isEmpty()) return
        text.textSize = face.wordSize
        text.color = color
        canvas.drawText(face.words, x, y + face.wordSize * Type.CAP_CENTRE, text)
    }

    /** The logo's short rays all round a pressed key that reaches [rx] by [ry], [u] px to a unit. */
    private fun rays(
        canvas: Canvas,
        rx: Float,
        ry: Float,
        u: Float,
    ) {
        stroke(palette.accent, RAY_STROKE * u)
        for (i in 0 until RAYS) {
            val angle = i * (2 * Math.PI / RAYS)
            val c = cos(angle).toFloat()
            val s = sin(angle).toFloat()
            val long = (if (i % 2 == 0) RAY_SHORT else RAY_LONG) * u
            val gap = RAY_GAP * u
            canvas.drawLine(
                c * (rx + gap),
                s * (ry + gap),
                c * (rx + gap + long),
                s * (ry + gap + long),
                line,
            )
        }
    }

    private fun disc(
        canvas: Canvas,
        face: PadFace,
        on: Boolean,
    ) {
        val r = face.halfW
        circle(canvas, 0f, r * DROP, r, shade)
        circle(canvas, 0f, 0f, r, if (on) palette.accent else solid)
        val color = if (on) palette.onAccent else onSolid
        if (face.icon == null) {
            words(canvas, face, 0f, 0f, color)
        } else {
            stroke(color, r * ICON_STROKE / ICON_UNITS)
            canvas.drawPath(face.path, line)
        }
        if (on) rays(canvas, r, r, r / DISC_UNITS)
    }

    private fun pill(
        canvas: Canvas,
        face: PadFace,
        on: Boolean,
    ) {
        val w = face.halfW
        val h = face.halfH
        fill.color = shade
        canvas.drawRoundRect(-w, -h + h * DROP, w, h + h * DROP, h, h, fill)
        fill.color = if (on) palette.accent else solid
        canvas.drawRoundRect(-w, -h, w, h, h, h, fill)
        words(canvas, face, 0f, 0f, if (on) palette.onAccent else onSolid)
        if (on) rays(canvas, w, h, h / PILL_UNITS)
    }

    /**
     * A trigger: a ruler along its longer side, filled from its top or left end as far as it is pulled, the finger's
     * way, with its name in a disc at the far end.
     */
    private fun ruler(
        canvas: Canvas,
        face: PadFace,
        state: PadLook,
    ) {
        val across = min(face.halfW, face.halfH)
        val along = max(face.halfW, face.halfH)
        val u = 2 * across / RULER_UNITS
        val amount =
            when {
                face.analog -> triggerFill(state.pull)
                state.on -> 1f
                else -> 0f
            }
        canvas.save()
        // A lying ruler is the standing one turned: its top is then the left end.
        if (!face.upright) canvas.rotate(-QUARTER)
        box.set(-across, -along, across, along)
        fill.color = well
        canvas.drawRoundRect(box, across, across, fill)
        stroke(edge, EDGE_UNITS * u)
        canvas.drawRoundRect(box, across, across, line)
        marks(canvas, face, across, along, tick)
        if (amount > 0f) {
            canvas.save()
            canvas.clipRect(-across, -along, across, -along + 2 * along * amount)
            fill.color = palette.accent
            canvas.drawRoundRect(box, across, across, fill)
            marks(canvas, face, across, along, palette.onAccent)
            canvas.restore()
        }
        if (state.on) {
            stroke(palette.accent, HELD_UNITS * u)
            canvas.drawRoundRect(box, across, across, line)
        }
        canvas.restore()
        val disc = across * RULER_DISC
        val x = if (face.upright) 0f else along - across
        val y = if (face.upright) along - across else 0f
        circle(canvas, x, y, disc, solid)
        words(canvas, face, x, y, onSolid)
    }

    private fun marks(
        canvas: Canvas,
        face: PadFace,
        across: Float,
        along: Float,
        color: Int,
    ) {
        val u = 2 * across / RULER_UNITS
        val side = if (face.mirrored) -1f else 1f
        val from = side * (-across + MARK_INSET * u)
        val top = -along + across / 2
        val step = (2 * along - across / 2 - 2 * across) / MARKS
        for (i in 0..MARKS) {
            val major = i % MARK_EVERY == 0
            val long = (if (major) MARK_LONG else MARK_SHORT) * u
            stroke(color, (if (major) MARK_WIDE else MARK_THIN) * u)
            val y = top + i * step
            canvas.drawLine(from, y, from + side * long, y, line)
        }
    }

    private fun stick(
        canvas: Canvas,
        face: PadFace,
        state: PadLook,
    ) {
        val u = face.halfW / STICK_UNITS
        circle(canvas, 0f, 0f, BASE * u, well)
        stroke(edge, EDGE_UNITS * u)
        canvas.drawCircle(0f, 0f, BASE * u, line)
        val push = min(hypot(state.stickX, state.stickY), 1f)
        val angle = Math.toDegrees(atan2(state.stickX.toDouble(), -state.stickY.toDouble())).toFloat()
        for (i in 0 until TICKS) {
            val at = i * FULL_TURN_DEG / TICKS
            val major = i % TICK_EVERY == 0
            val reach = tickReach(at, angle, push)
            val inner = (if (major) TICK_MAJOR_IN else TICK_IN) * u
            var outer = (if (major) STICK_UNITS else TICK_OUT) * u
            if (reach >= 0f) {
                outer = (STICK_UNITS + reach * TICK_GROW) * u
                stroke(palette.accent, TICK_LIT * u)
            } else {
                stroke(tick, (if (major) MARK_WIDE else TICK_THIN) * u)
            }
            canvas.save()
            canvas.rotate(at)
            canvas.drawLine(0f, -inner, 0f, -outer, line)
            canvas.restore()
        }
        val x = state.stickX * (BASE - CAP) * u
        val y = state.stickY * (BASE - CAP) * u
        circle(canvas, x, y + CAP_DROP * u, CAP * u, shade)
        circle(canvas, x, y, CAP * u, solid)
        stroke(edge, EDGE_UNITS * u)
        canvas.drawCircle(x, y, CAP_RING * u, line)
        if (face.words.isEmpty()) circle(canvas, x, y, DOT * u, palette.accent)
        words(canvas, face, x, y, onSolid)
        if (state.held) {
            stroke(palette.accent, HELD_UNITS * u)
            canvas.drawCircle(x, y, CAP * u, line)
        }
    }

    private fun dpad(
        canvas: Canvas,
        face: PadFace,
        bits: Int,
    ) {
        val u = face.halfW / DPAD_UNITS
        canvas.save()
        canvas.translate(0f, DPAD_DROP * u)
        fill.color = shade
        canvas.drawPath(face.path, fill)
        canvas.restore()
        fill.color = solid
        canvas.drawPath(face.path, fill)
        // Up, right, down, left, a quarter turn apart.
        for (q in DPAD_BITS.indices) {
            val held = bits and DPAD_BITS[q] != 0
            canvas.save()
            canvas.rotate(q * QUARTER)
            if (held) {
                fill.color = palette.accent
                canvas.drawRoundRect(-38 * u, -116 * u, 38 * u, -42 * u, 19 * u, 19 * u, fill)
                stroke(palette.accent, DPAD_RAY * u)
                canvas.drawLine(0f, -DPAD_RAY_FROM * u, 0f, -DPAD_RAY_TO * u, line)
            }
            fill.color = if (held) palette.onAccent else onSolid
            canvas.drawPath(face.second, fill)
            canvas.restore()
        }
        if (face.words.isEmpty()) circle(canvas, 0f, 0f, DOT * u, edge)
        words(canvas, face, 0f, 0f, onSolid)
    }

    /** The accent ring round the control the editor has lifted, just outside its edge. */
    fun ring(
        canvas: Canvas,
        face: PadFace,
        box: RectF,
    ) {
        val out = RING_DP * density / 2
        stroke(palette.accent, RING_DP * density)
        box.inset(-out, -out)
        val corner = if (face.control.kind == ControlKind.DPAD) 0f else min(box.width(), box.height()) / 2
        canvas.drawRoundRect(box, corner, corner, line)
        box.inset(out, out)
    }

    private companion object {
        /** The d-pad's direction bits in the order its arms are drawn: up, right, down, left. */
        val DPAD_BITS = intArrayOf(1, 8, 2, 4)

        const val GRID_CELL_DP = 55f
        const val RAY_AT_DP = 26f
        const val RAY_HALF_DP = 10f
        const val RAY_WIDTH_DP = 6f
        const val RING_DP = 2f
        const val QUARTER = 90f
        const val DROP = 0.09f

        // Disc and pill, in the drawing's units.
        const val DISC_UNITS = 54f
        const val PILL_UNITS = 44f
        const val ICON_UNITS = 43f
        const val ICON_STROKE = 3.8f
        const val RAYS = 8
        const val RAY_GAP = 11f
        const val RAY_SHORT = 11f
        const val RAY_LONG = 18f
        const val RAY_STROKE = 7f

        // Ruler, [RULER_UNITS] across.
        const val RULER_UNITS = 96f
        const val EDGE_UNITS = 2.5f
        const val HELD_UNITS = 5f
        const val MARKS = 18
        const val MARK_EVERY = 3
        const val MARK_INSET = 14f
        const val MARK_LONG = 34f
        const val MARK_SHORT = 18f
        const val MARK_WIDE = 6f
        const val MARK_THIN = 4f

        // Stick, [STICK_UNITS] from the centre to the end of a long tick.
        const val BASE = 118f
        const val CAP_RING = 44f
        const val CAP_DROP = 7f
        const val DOT = 9f
        const val TICKS = 60
        const val TICK_EVERY = 5
        const val TICK_MAJOR_IN = 128f
        const val TICK_IN = 132f
        const val TICK_OUT = 144f
        const val TICK_GROW = 14f
        const val TICK_LIT = 7f
        const val TICK_THIN = 3.5f

        // D-pad, [DPAD_UNITS] from the centre to an arm's end.
        const val DPAD_UNITS = 120f
        const val ARM_HALF = 42f
        const val ARM_CORNER = 22f
        const val ARM_JOIN = 8f
        const val DPAD_TIP = 84f
        const val ARROW = 14f
        const val ARROW_BASE = 0.62f
        const val DPAD_DROP = 6f
        const val DPAD_RAY = 8f
        const val DPAD_RAY_FROM = 134f
        const val DPAD_RAY_TO = 152f
        const val DPAD_ROOM = 0.6f
        const val DPAD_TEXT = 0.25f
    }
}
