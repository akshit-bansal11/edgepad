package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.util.DisplayMetrics
import android.util.TypedValue
import me.akshitbansal.edgepad.ALPHA_SHIFT
import me.akshitbansal.edgepad.OPAQUE
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.contrast
import me.akshitbansal.edgepad.drawFitted
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Draws one corner ruler along a [Perimeter]: the notches, the fixed indicator, and the label and number
 * inside the bend. The control surface and the size preview in Settings share it, so what the preview
 * shows is what the surface draws. Allocation-free: the caller passes a scratch point array.
 *
 * Minor notches are dots and every fifth is a short rounded pill; the indicator is an accent pill over a
 * soft glow. On a level dial the notches between the indicator and the ruler's zero end, the amount the
 * user has, take the accent, so the dial reads as a bent progress bar. Both ends of the span feather out.
 */
class RulerPainter(
    private val metrics: DisplayMetrics,
    /** Half the ruler's length along the edge, in dp. */
    var halfLengthDp: Float,
    /** Mark length as a multiple of the base. */
    var height: Float,
) {
    // One paint for every mark: drawLine strokes it whatever its style, and drawCircle fills the dots.
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val labelPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.bold
            textAlign = Paint.Align.CENTER
            letterSpacing = LABEL_TRACKING
        }
    private val subPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.bold
            textAlign = Paint.Align.LEFT
        }
    private var clear = FloatArray(0)
    private val speakers = HashMap<Float, SpeakerText>()
    private var placedName = ""
    private var placedWidth = 0f
    private var placedHeight = 0f
    private var placedHalfLength = 0f
    private var placedDigits = UNPLACED
    private var placedWord = ""
    private var placedCentre = Float.NaN
    private var placedSpeaker: SpeakerText? = null
    private val speakerPt = FloatArray(4)
    private val split = FloatArray(3)
    private val keepOut = FloatArray(2)
    private var topRow: FloatArray? = null
    private var bottomRow: FloatArray? = null
    private val whole = FloatArray(3)
    private val moved = FloatArray(3)
    private val valuePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.black
            textAlign = Paint.Align.CENTER
            letterSpacing = Type.TRACKING_TIGHT
        }

    /**
     * Draws a ruler centred at path length [centre], reaching [after] pixels clockwise and [before]
     * anticlockwise. [rulerDp] is how far the ruler has slid clockwise; [rulerLengthDp] bounds a level's
     * ruler (null for a stepper, whose ruler has no ends). [mirror] flips the ruler end for end, for a dial that
     * raises the other way. Notches are [ink], the indicator and the lit notches [accent], the label [dim].
     */
    fun draw(
        canvas: Canvas,
        perimeter: Perimeter,
        centre: Float,
        after: Float,
        before: Float,
        rulerDp: Float,
        rulerLengthDp: Float?,
        armed: Boolean,
        ink: Int,
        accent: Int,
        dim: Int,
        label: String,
        number: String,
        pt: FloatArray,
        sub: String? = null,
        subIcon: Drawable? = null,
        mirror: Boolean = false,
    ) {
        val notch = dp(Dial.NOTCH_DP)
        val ruler = dp(rulerDp)
        // A dial that raises the other way draws its ruler flipped, so the marks still move with the finger.
        val way = if (mirror) -1f else 1f
        var first = ceil((-(if (mirror) after else before) - ruler) / notch).toInt()
        var last = floor(((if (mirror) before else after) - ruler) / notch).toInt()
        if (rulerLengthDp != null) {
            first = maxOf(first, RulerGeometry.lowestNotch(rulerLengthDp))
            last = minOf(last, 0)
        }
        val inset = dp(RulerGeometry.INSET_DP)
        val majorEnd = dp(RulerGeometry.majorEnd(height, armed))
        val dot = dp(RulerGeometry.dotDiameter(height))
        val feather = dp(FEATHER_DP)
        backRuler(canvas, perimeter, centre, ruler + first * notch, ruler + last * notch, way, armed, pt)
        for (n in first..last) {
            val s = ruler + n * notch
            val at = s * way
            val room = if (at >= 0) after - at else before + at
            // Feathered at both ends, and ducked as it slides under the indicator so the two never read
            // as one doubled stroke.
            val duck = DUCK_FLOOR + (1 - DUCK_FLOOR) * smooth((abs(s) / metrics.density - DUCK_START_DP) / DUCK_SPAN_DP)
            val fade = smooth(room / feather) * duck
            if (fade <= MIN_FADE) continue
            val lit = rulerLengthDp != null && s > dp(LIT_FROM_DP)
            perimeter.point(centre + at, pt)
            if (n % Dial.MAJOR_EVERY == 0) {
                tint(if (lit) accent else ink, (if (lit) 1f else MAJOR_OPACITY) * fade)
                mark.strokeWidth = dp(if (armed) ARMED_MAJOR_WIDTH_DP else MAJOR_WIDTH_DP)
                val limit = RulerGeometry.limit(perimeter.radius, perimeter.fromBend(centre + at))
                line(canvas, inset, minOf(majorEnd, limit), pt)
            } else {
                val opacity =
                    when {
                        lit -> LIT_DOT_OPACITY
                        armed -> ARMED_DOT_OPACITY
                        else -> restingDot(ink)
                    }
                tint(if (lit) accent else ink, opacity * fade)
                val depth = inset + dot / 2
                canvas.drawCircle(pt[0] + pt[2] * depth, pt[1] + pt[3] * depth, dot / 2, mark)
            }
        }

        perimeter.point(centre, pt)
        val start = dp(RulerGeometry.INSET_DP - INDICATOR_LEAD_DP)
        val end =
            minOf(
                dp(RulerGeometry.indicatorEnd(height, armed)),
                RulerGeometry.limit(perimeter.radius, perimeter.fromBend(centre)),
            )
        tint(accent, if (armed) ARMED_GLOW_OPACITY else GLOW_OPACITY)
        mark.strokeWidth = dp(GLOW_WIDTH_DP)
        // No reach on either side: what lies over the dial takes the whole ruler, and only the text is left.
        if (after > 0f || before > 0f) {
            line(canvas, start, end, pt)
            tint(accent, 1f)
            mark.strokeWidth = dp(INDICATOR_WIDTH_DP)
            line(canvas, start, end, pt)
        }

        val at = spot
        if (at != null) {
            drawSpot(canvas, at, armed, ink, accent, dim, label, number)
            at.speaker?.let { drawSpeaker(canvas, it, subIcon, dim) }
            return
        }
        if (isSplit(perimeter, centre)) {
            drawSplitText(canvas, perimeter, centre, after, before, armed, ink, accent, dim, label, number, pt)
            return
        }
        // The label and the number sit inside the corner, on its normal, clear of the longest mark the
        // height allows, so they do not move when the dial arms and its marks grow.
        // A dial with no number (Scroll, Tabs, Apps) has nothing else to read, so its name is larger and heavier.
        // Placed before [shift] so a cache miss cannot overwrite [moved] with the speaker's own shift.
        val speaker = sub?.let { speaker(perimeter, centre, it, number) }
        shift(perimeter, centre, label, number, pt)
        val labelSize = labelSize(number) * maxOf(moved[2], LABEL_LEAST_SP / LABEL_SP)
        val valueSize = maxOf(sp(if (armed) ARMED_VALUE_SP else VALUE_SP) * moved[2], sp(NUMBER_LEAST_SP))
        val base = if (number.isEmpty()) labelSize else labelSize + dp(GAP_DP) + valueSize
        // A name under the number grows the block both ways, so it is pushed out by half of what the name adds.
        val under = speaker?.takeIf { it.side == SpeakerPlace.Side.UNDER }
        val grown = if (under != null) dp(SUB_GAP_DP) + under.lines.size * lineHeight() else 0f
        // Text that has moved for the buttons is centred where it was placed, with the name hanging under it.
        val lift = if (moved[0] == 0f && moved[1] == 0f) grown / 2 else 0f
        val block = base + 2 * lift
        val depth = dp(RulerGeometry.reach(height) + LABEL_GAP_DP) + lift
        val ax = pt[0] + pt[2] * depth + moved[0]
        val ay = pt[1] + pt[3] * depth + moved[1]
        labelPaint.textAlign = Paint.Align.CENTER
        valuePaint.textAlign = Paint.Align.CENTER
        val top = ay - block / 2
        labelPaint.textSize = labelSize
        labelPaint.typeface = if (number.isEmpty()) Type.black else Type.bold
        labelPaint.color = dim
        val room = 2 * minOf(ax, perimeter.width - ax)
        backText(canvas, Paint.Align.CENTER, ax, top, labelSize, valueSize, label, number, room)
        labelPaint.drawFitted(canvas, label, ax, top + labelSize * BASELINE, room)
        if (number.isNotEmpty()) {
            valuePaint.textSize = valueSize
            valuePaint.color = if (armed) accent else ink
            canvas.drawText(number, ax, top + labelSize + dp(GAP_DP) + valueSize * BASELINE, valuePaint)
        }
        if (speaker != null) drawSpeaker(canvas, speaker, subIcon, dim)
    }

    /**
     * The drawn row of buttons along the top and the media row along the bottom, each as left, top, right, bottom in
     * pixels, or null for none. A whole corner's text keeps clear of them ([WholeLabel]).
     */
    fun keepWholeClear(
        top: FloatArray?,
        bottom: FloatArray?,
    ) {
        if (top.contentEquals(topRow) && bottom.contentEquals(bottomRow)) return
        topRow = top
        bottomRow = bottom
        clearSpeakers()
    }

    private fun labelSize(number: String): Float = sp(if (number.isEmpty()) LABEL_ALONE_SP else LABEL_SP)

    // How far the corner's text moves, and how much it shrinks, into [moved]. Nothing for the preview's dials, which
    // have no rows round them, or for a dial in the middle of an edge.
    private fun shift(
        perimeter: Perimeter,
        centre: Float,
        label: String,
        number: String,
        pt: FloatArray,
    ) {
        moved[0] = 0f
        moved[1] = 0f
        moved[2] = 1f
        if (topRow == null && bottomRow == null) return
        if (perimeter.fromBend(centre) > SPLIT_MATCH_PX) return
        val depth = dp(RulerGeometry.reach(height) + LABEL_GAP_DP)
        val x = pt[0] + pt[2] * depth
        val y = pt[1] + pt[3] * depth
        val top = y < perimeter.height / 2
        val row = (if (top) topRow else bottomRow) ?: return
        val left = x < perimeter.width / 2
        val from = if (left) x else perimeter.width - x
        labelPaint.textSize = labelSize(number)
        labelPaint.typeface = if (number.isEmpty()) Type.black else Type.bold
        var wide = 0f
        var tall = labelSize(number)
        if (number.isNotEmpty()) {
            valuePaint.textSize = sp(ARMED_VALUE_SP)
            wide = maxOf(valuePaint.measureText(number), valuePaint.measureText(SpeakerPlace.WIDEST_NUMBER))
            tall += dp(GAP_DP) + sp(ARMED_VALUE_SP)
        }
        WholeLabel.place(
            from,
            y,
            wide,
            labelPaint.measureText(label),
            tall,
            if (left) row[0] else perimeter.width - row[2],
            row[1],
            row[3],
            dp(RulerGeometry.majorEnd(height, armed = true)),
            dp(Space.S),
            NUMBER_LEAST_SP / ARMED_VALUE_SP,
            LABEL_LEAST_SP / LABEL_SP,
            top,
            whole,
        )
        moved[0] = if (left) whole[0] - from else from - whole[0]
        moved[1] = whole[1] - y
        moved[2] = whole[2]
    }

    /** Set before [draw] for a Vertical or Horizontal dial on the surface: where its text goes ([placeSide]). */
    internal var spot: LabelSpot? = null

    /**
     * The text of the Vertical or Horizontal dial at [centre], kept off [blocks]: big like a whole corner's, with the
     * speaker's [name], where there is room; smaller, without the name, and last a half's small size where not.
     * Called when the layout changes, never while drawing.
     */
    internal fun placeSide(
        perimeter: Perimeter,
        centre: Float,
        label: String,
        number: String,
        name: String?,
        blocks: FloatArray,
    ): LabelSpot {
        val pt = FloatArray(4)
        perimeter.point(centre, pt)
        val depth = dp(RulerGeometry.reach(height) + SPLIT_INSET_DP)
        val gap = dp(Space.S)
        val left = pt[0] < perimeter.width / 2
        val top = pt[1] < perimeter.height / 2
        val side = SplitLabel.isSideEdge(pt[2], pt[3])
        val area = FloatArray(4)
        SideLabels.area(perimeter.width, perimeter.height, left, top, depth, gap, area)
        val out = FloatArray(2)
        val named = !name.isNullOrEmpty()

        fun option(
            labelSize: Float,
            held: Float,
            rest: Float,
            speaker: Boolean,
        ): LabelSpot? {
            val room = area[2] - area[0]
            labelPaint.textSize = labelSize
            labelPaint.typeface = if (number.isEmpty()) Type.black else Type.bold
            var wide = labelPaint.measureText(label)
            var tall = labelSize
            if (number.isNotEmpty()) {
                valuePaint.textSize = held
                val widest = maxOf(valuePaint.measureText(SpeakerPlace.WIDEST_NUMBER), valuePaint.measureText(number))
                wide = maxOf(wide, widest)
                tall += dp(GAP_DP) + held
            }
            var lines = emptyList<String>()
            var lineWide = 0f
            if (speaker && name != null) {
                subPaint.textSize = sp(SUB_SP)
                val icon = dp(SPEAKER_ICON_DP + SUB_ICON_GAP_DP)
                val most = minOf(room, maxOf(wide, dp(SPEAKER_MAX_DP)))
                if (most < dp(SPEAKER_MIN_DP)) return null
                lines = SpeakerPlace.lines(name, most - icon, most) { subPaint.measureText(it) }
                lineWide = lines.indices.maxOf { subPaint.measureText(lines[it]) + if (it == 0) icon else 0f }
                wide = maxOf(wide, lineWide)
            }
            wide = minOf(wide, room)
            val all = tall + if (lines.isEmpty()) 0f else dp(SUB_GAP_DP) + lines.size * lineHeight()
            val wantX =
                when {
                    !side -> pt[0] - wide / 2
                    left -> area[0]
                    else -> area[2] - wide
                }
            val wantY =
                when {
                    side -> pt[1] - all / 2
                    top -> area[1]
                    else -> area[3] - all
                }
            if (!SideLabels.find(wantX, wantY, wide, all, area, gap, blocks, out)) return null
            val words =
                if (lines.isEmpty()) {
                    null
                } else {
                    val x = out[0] + (wide - lineWide) / 2
                    val y = out[1] + tall + dp(SUB_GAP_DP)
                    val box = floatArrayOf(x, y, x + lineWide, y + lines.size * lineHeight())
                    SpeakerText(lines, SpeakerPlace.Side.UNDER, box)
                }
            return LabelSpot(out[0], out[1], wide, all, labelSize, held, rest, words)
        }

        fun big(
            scale: Float,
            speaker: Boolean,
        ): LabelSpot? {
            val labelSize = labelSize(number) * maxOf(scale, LABEL_LEAST_SP / LABEL_SP)
            val held = maxOf(sp(ARMED_VALUE_SP) * scale, sp(NUMBER_LEAST_SP))
            return option(labelSize, held, held * VALUE_SP / ARMED_VALUE_SP, speaker)
        }

        val alone = if (number.isEmpty()) SPLIT_LABEL_ALONE_SP else SPLIT_LABEL_SP
        return (if (named) big(1f, true) ?: big(MIDDLE_SCALE, true) else null)
            ?: big(1f, false)
            ?: big(MIDDLE_SCALE, false)
            ?: big(NUMBER_LEAST_SP / ARMED_VALUE_SP, false)
            ?: option(sp(alone), sp(SPLIT_ARMED_VALUE_SP), sp(SPLIT_VALUE_SP), false)
            ?: LabelSpot(0f, 0f, 0f, 0f, 0f, 0f, 0f, null)
    }

    private fun drawSpot(
        canvas: Canvas,
        at: LabelSpot,
        armed: Boolean,
        ink: Int,
        accent: Int,
        dim: Int,
        label: String,
        number: String,
    ) {
        if (at.wide <= 0f) return
        val x = at.left + at.wide / 2
        labelPaint.textAlign = Paint.Align.CENTER
        labelPaint.textSize = at.labelSize
        labelPaint.typeface = if (number.isEmpty()) Type.black else Type.bold
        labelPaint.color = dim
        val size = if (armed) at.held else at.rest
        backText(canvas, Paint.Align.CENTER, x, at.top, at.labelSize, size, label, number, at.wide)
        labelPaint.drawFitted(canvas, label, x, at.top + at.labelSize * BASELINE, at.wide)
        if (number.isEmpty()) return
        valuePaint.textAlign = Paint.Align.CENTER
        valuePaint.textSize = if (armed) at.held else at.rest
        valuePaint.color = if (armed) accent else ink
        valuePaint.drawFitted(canvas, number, x, at.top + at.labelSize + dp(GAP_DP) + at.held * BASELINE, at.wide)
    }

    /** Lays the speaker's name out afresh: a dial's height changed. */
    fun forgetSpeakers() = clearSpeakers()

    /** What the speaker's name must not cover, as left, top, right, bottom each, in pixels. */
    fun keepClear(blocks: FloatArray) {
        if (blocks.contentEquals(clear)) return
        clear = blocks
        clearSpeakers()
    }

    private fun clearSpeakers() {
        speakers.clear()
        placedDigits = UNPLACED
        placedCentre = Float.NaN
        placedSpeaker = null
    }

    private fun reserveDigits(number: String): Int =
        when {
            number.isEmpty() -> EMPTY_RESERVE
            SpeakerPlace.allDigits(number) -> number.length
            else -> WORD_RESERVE
        }

    private fun sameSpeakers(
        perimeter: Perimeter,
        name: String,
        number: String,
    ): Boolean {
        val digits = reserveDigits(number)
        return name == placedName &&
            perimeter.width == placedWidth &&
            perimeter.height == placedHeight &&
            halfLengthDp == placedHalfLength &&
            digits == placedDigits &&
            (digits != WORD_RESERVE || number == placedWord)
    }

    /** Whether [speaker] would lay [name] out again for [number] at [centre], without allocating. */
    internal fun speakerNeedsLayout(
        perimeter: Perimeter,
        centre: Float,
        name: String,
        number: String,
    ): Boolean {
        if (name.isEmpty() || isSplit(perimeter, centre)) return false
        return !sameSpeakers(perimeter, name, number)
    }

    /**
     * [name] laid out for the dial at [centre]: beside its number on the side facing the middle, or under it when
     * upright or when there is no room beside. Worked out again only when the name, the dial, what [number] reserves
     * or what it has to stay clear of changed. Null for no name, and for half of a split corner, which has no room
     * for one.
     */
    internal fun speaker(
        perimeter: Perimeter,
        centre: Float,
        name: String,
        number: String,
    ): SpeakerText? {
        if (name.isEmpty() || isSplit(perimeter, centre)) return null
        // Not the height, which differs from dial to dial: a change of one calls [forgetSpeakers].
        if (!sameSpeakers(perimeter, name, number)) {
            val digits = reserveDigits(number)
            clearSpeakers()
            placedName = name
            placedWidth = perimeter.width
            placedHeight = perimeter.height
            placedHalfLength = halfLengthDp
            placedDigits = digits
            placedWord = if (digits == WORD_RESERVE) number else ""
        }
        val cached = placedSpeaker
        if (cached != null && placedCentre == centre) return cached
        val built = speakers.getOrPut(centre) { place(perimeter, centre, name, number) }
        placedCentre = centre
        placedSpeaker = built
        return built
    }

    private fun place(
        perimeter: Perimeter,
        centre: Float,
        name: String,
        number: String,
    ): SpeakerText {
        val reserve = SpeakerPlace.reserve(number)
        perimeter.point(centre, speakerPt)
        shift(perimeter, centre, "", reserve, speakerPt)
        speakerPt[0] += moved[0]
        speakerPt[1] += moved[1]
        val labelSize = sp(LABEL_SP)
        val base = labelSize + dp(GAP_DP) + sp(VALUE_SP)
        val depth = dp(RulerGeometry.reach(height) + LABEL_GAP_DP)
        val ax = speakerPt[0] + speakerPt[2] * depth
        val ay = speakerPt[1] + speakerPt[3] * depth
        subPaint.textSize = sp(SUB_SP)
        val icon = dp(SPEAKER_ICON_DP + SUB_ICON_GAP_DP)
        val margin = dp(Space.S)
        val most = dp(SPEAKER_MAX_DP)
        val line = lineHeight()
        // As wide as the value gets while held, so arming the dial never reaches the name.
        valuePaint.textSize = sp(ARMED_VALUE_SP)
        val widest = valuePaint.measureText(reserve)
        val offset = widest / 2 + dp(SPEAKER_GAP_DP)
        var side = SpeakerPlace.side(ax, perimeter.width, perimeter.height)
        val start = if (side == SpeakerPlace.Side.LEFT) ax - offset else ax + offset
        var room = 0f
        if (side != SpeakerPlace.Side.UNDER) {
            val toRight = side == SpeakerPlace.Side.RIGHT
            val free = SpeakerPlace.room(start, toRight, ay - line, ay + line, perimeter.width, margin, clear)
            room = minOf(most, free)
            if (room < dp(SPEAKER_MIN_DP)) side = SpeakerPlace.Side.UNDER
        }

        // Under the number the block of label, number and name is centred on the normal, further in by half the
        // name's height, as [draw] places it. Where that puts the block's middle and the name's top, for [rows].
        fun middle(rows: Int): Float = depth + (dp(SUB_GAP_DP) + rows * line) / 2

        fun nameTop(rows: Int): Float =
            speakerPt[1] + speakerPt[3] * middle(rows) - (base + dp(SUB_GAP_DP) + rows * line) / 2 + base +
                dp(SUB_GAP_DP)

        if (side == SpeakerPlace.Side.UNDER) {
            val cx = speakerPt[0] + speakerPt[2] * middle(2)
            val upper = nameTop(2)
            val right = SpeakerPlace.room(cx, true, upper, upper + 2 * line, perimeter.width, margin, clear)
            val left = SpeakerPlace.room(cx, false, upper, upper + 2 * line, perimeter.width, margin, clear)
            room = minOf(most, 2 * minOf(left, right))
        }
        val lines = SpeakerPlace.lines(name, room - icon, room) { subPaint.measureText(it) }
        val wide = lines.indices.maxOf { subPaint.measureText(lines[it]) + if (it == 0) icon else 0f }
        val left: Float
        val upper: Float
        if (side == SpeakerPlace.Side.UNDER) {
            left = speakerPt[0] + speakerPt[2] * middle(lines.size) - wide / 2
            upper = nameTop(lines.size)
        } else {
            left = if (side == SpeakerPlace.Side.LEFT) start - wide else start
            upper = ay - lines.size * line / 2
        }
        return SpeakerText(lines, side, floatArrayOf(left, upper, left + wide, upper + lines.size * line))
    }

    private fun lineHeight(): Float = sp(SUB_SP) * SPEAKER_LEADING

    /** The name, dim, with a small icon of its kind on the first line at the number's side. */
    private fun drawSpeaker(
        canvas: Canvas,
        speaker: SpeakerText,
        icon: Drawable?,
        dim: Int,
    ) {
        val (left, top, right) = speaker.box
        val size = sp(SUB_SP)
        val gap = dp(SUB_ICON_GAP_DP)
        val mark = dp(SPEAKER_ICON_DP)
        subPaint.textSize = size
        subPaint.color = dim
        speaker.lines.forEachIndexed { i, text ->
            val wide = subPaint.measureText(text)
            val lead = if (i == 0 && icon != null) mark + gap else 0f
            val x =
                when (speaker.side) {
                    SpeakerPlace.Side.RIGHT -> left + lead
                    SpeakerPlace.Side.LEFT -> right - lead - wide
                    SpeakerPlace.Side.UNDER -> (left + right - wide - lead) / 2 + lead
                }
            val y = top + i * lineHeight()
            canvas.drawText(text, x, y + size * BASELINE, subPaint)
            if (i == 0 && icon != null) {
                val at = (if (speaker.side == SpeakerPlace.Side.LEFT) right - mark else x - lead).roundToInt()
                val t = y.roundToInt()
                icon.setBounds(at, t, at + mark.roundToInt(), t + mark.roundToInt())
                icon.draw(canvas)
            }
        }
    }

    /**
     * The left and right of the buttons' keep-out along the top edge in pixels, which a top or bottom edge's split
     * text stays out of ([SplitLabel]). The control surface sets it with the dials' own keep-out; the Settings
     * preview has no buttons.
     */
    fun clearOf(
        left: Float,
        right: Float,
    ) {
        keepOut[0] = left
        keepOut[1] = right
    }

    /**
     * One half of a split corner: a smaller label and number at the far end of its own ruler, where
     * [SplitLabel] puts it. Laid out for the held size and the widest number, so nothing moves.
     */
    private fun drawSplitText(
        canvas: Canvas,
        perimeter: Perimeter,
        centre: Float,
        after: Float,
        before: Float,
        armed: Boolean,
        ink: Int,
        accent: Int,
        dim: Int,
        label: String,
        number: String,
        pt: FloatArray,
    ) {
        val labelSize = sp(if (number.isEmpty()) SPLIT_LABEL_ALONE_SP else SPLIT_LABEL_SP)
        val held = sp(SPLIT_ARMED_VALUE_SP)
        val gap = dp(SPLIT_GAP_DP)
        SplitLabel.anchor(
            perimeter,
            centre,
            SplitLabel.farEnd(perimeter, centre, after, before),
            dp(RulerGeometry.reach(height) + SPLIT_INSET_DP),
            labelSize + gap + held,
            held * SPLIT_WIDE_EMS,
            dp(Space.S),
            keepOut,
            pt,
            split,
        )
        val align = if (split[2] > 0) Paint.Align.LEFT else Paint.Align.RIGHT
        val top = split[1]
        labelPaint.textAlign = align
        labelPaint.textSize = labelSize
        labelPaint.typeface = if (number.isEmpty()) Type.black else Type.bold
        labelPaint.color = dim
        val valueAt = if (armed) held else sp(SPLIT_VALUE_SP)
        backText(canvas, align, split[0], top, labelSize, valueAt, label, number, held * SPLIT_WIDE_EMS)
        labelPaint.drawFitted(canvas, label, split[0], top + labelSize * BASELINE, held * SPLIT_WIDE_EMS)
        if (number.isNotEmpty()) {
            val valueSize = if (armed) held else sp(SPLIT_VALUE_SP)
            valuePaint.textAlign = align
            valuePaint.textSize = valueSize
            valuePaint.color = if (armed) accent else ink
            canvas.drawText(number, split[0], top + labelSize + gap + valueSize * BASELINE, valuePaint)
        }
    }

    /**
     * Whether [centre] is one half of a split corner. The control surface puts a half exactly half the ruler
     * out from the bend along its edge, a place a whole dial never has (it sits mid-bend, or mid-edge, far out
     * of that). Read off the position so the painter's signature, which two screens share, stays as it is.
     */
    private fun isSplit(
        perimeter: Perimeter,
        centre: Float,
    ): Boolean = abs(perimeter.fromBend(centre) - dp(halfLengthDp) / 2f) < SPLIT_MATCH_PX

    /** A backing under the ruler and its text, for a dial drawn over another app; null draws none. */
    var band: Paint? = null
    private val bandPath = Path()

    /**
     * Fills [band] along the edge from the notch at [from] to the one at [to] (slid path lengths from [centre], flipped
     * by [way]), the indicator always included, as deep as the longest mark and [BAND_PAD_DP] round it.
     */
    private fun backRuler(
        canvas: Canvas,
        perimeter: Perimeter,
        centre: Float,
        from: Float,
        to: Float,
        way: Float,
        armed: Boolean,
        pt: FloatArray,
    ) {
        val paint = band ?: return
        val pad = dp(BAND_PAD_DP)
        val lo = minOf(0f, from * way, to * way) - pad
        val hi = maxOf(0f, from * way, to * way) + pad
        val near = maxOf(0f, dp(RulerGeometry.INSET_DP) - pad)
        val far = dp(maxOf(RulerGeometry.majorEnd(height, armed), RulerGeometry.indicatorEnd(height, armed))) + pad
        val steps = maxOf(1, ceil((hi - lo) / dp(BAND_STEP_DP)).toInt())
        bandPath.rewind()
        // Out along the edge side, back along the deep side, which stops short at a bend as the marks do.
        for (i in 0..steps) {
            perimeter.point(centre + lo + (hi - lo) * i / steps, pt)
            val x = pt[0] + pt[2] * near
            val y = pt[1] + pt[3] * near
            if (i == 0) bandPath.moveTo(x, y) else bandPath.lineTo(x, y)
        }
        for (i in steps downTo 0) {
            val s = centre + lo + (hi - lo) * i / steps
            val depth = minOf(far, RulerGeometry.limit(perimeter.radius, perimeter.fromBend(s)) + pad)
            perimeter.point(s, pt)
            bandPath.lineTo(pt[0] + pt[2] * depth, pt[1] + pt[3] * depth)
        }
        bandPath.close()
        canvas.drawPath(bandPath, paint)
    }

    /**
     * Fills [band] round a dial's label and, under it, its number, [BAND_PAD_DP] clear of both. Where that meets the
     * ruler's backing it is left out, so the two never stack their alpha.
     */
    private fun backText(
        canvas: Canvas,
        align: Paint.Align,
        x: Float,
        top: Float,
        labelSize: Float,
        valueSize: Float,
        label: String,
        number: String,
        room: Float,
    ) {
        val paint = band ?: return
        var wide = minOf(labelPaint.measureText(label), room)
        var tall = labelSize
        if (number.isNotEmpty()) {
            valuePaint.textSize = valueSize
            wide = maxOf(wide, valuePaint.measureText(number))
            tall += dp(GAP_DP) + valueSize
        }
        val left =
            when (align) {
                Paint.Align.LEFT -> x
                Paint.Align.CENTER -> x - wide / 2
                Paint.Align.RIGHT -> x - wide
            }
        val pad = dp(BAND_PAD_DP)
        canvas.save()
        canvas.clipOutPath(bandPath)
        canvas.drawRoundRect(left - pad, top - pad, left + wide + pad, top + tall + pad, pad, pad, paint)
        canvas.restore()
    }

    // The last ink judged and the resting dot's opacity for it: worked out when the ink changes, not per frame.
    private var dotInk = 0
    private var dotOpacity = DOT_OPACITY

    /** A dark ink, on a light ground, needs a stronger dot than a light one to reach 3:1. */
    private fun restingDot(ink: Int): Float {
        if (ink != dotInk) {
            dotInk = ink
            dotOpacity = if (contrast(ink, -1) > contrast(ink, OPAQUE)) DARK_INK_DOT_OPACITY else DOT_OPACITY
        }
        return dotOpacity
    }

    /** [color] at [opacity] of its own alpha. */
    private fun tint(
        color: Int,
        opacity: Float,
    ) {
        mark.color = color
        mark.alpha = ((color ushr ALPHA_SHIFT) * opacity).roundToInt()
    }

    /** A mark along the inward normal at [pt], from [from] to [to] pixels in from the edge. */
    private fun line(
        canvas: Canvas,
        from: Float,
        to: Float,
        pt: FloatArray,
    ) = canvas.drawLine(pt[0] + pt[2] * from, pt[1] + pt[3] * from, pt[0] + pt[2] * to, pt[1] + pt[3] * to, mark)

    private fun dp(value: Float): Float = value * metrics.density

    private fun sp(value: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, metrics)

    private companion object {
        const val MAJOR_WIDTH_DP = 3.2f
        const val ARMED_MAJOR_WIDTH_DP = 3.6f
        const val MAJOR_OPACITY = 0.85f
        const val DOT_OPACITY = 0.42f
        const val DARK_INK_DOT_OPACITY = 0.5f

        /** The room round the ruler and its text inside [band], and how finely its edge follows a bend. */
        const val BAND_PAD_DP = 5f
        const val BAND_STEP_DP = 6f
        const val ARMED_DOT_OPACITY = 0.6f
        const val LIT_DOT_OPACITY = 0.95f

        /** A notch counts as held once it is this far clockwise of the indicator. */
        const val LIT_FROM_DP = 0.5f

        /** How far the ends fade over, and below what a notch is not worth drawing. */
        const val FEATHER_DP = 36f
        const val MIN_FADE = 0.02f

        /** A notch under the indicator keeps this much, and is whole again [DUCK_SPAN_DP] past [DUCK_START_DP]. */
        const val DUCK_FLOOR = 0.15f
        const val DUCK_START_DP = 3f
        const val DUCK_SPAN_DP = 9f

        /** The indicator starts this much nearer the edge than the notches, so it reads as the one on top. */
        const val INDICATOR_LEAD_DP = 1f
        const val INDICATOR_WIDTH_DP = 5f
        const val GLOW_WIDTH_DP = 12f
        const val GLOW_OPACITY = 0.18f
        const val ARMED_GLOW_OPACITY = 0.28f

        const val LABEL_GAP_DP = 40f

        /** The step between a Vertical or Horizontal dial's full text and its smallest big one. */
        const val MIDDLE_SCALE = 0.7f

        /**
         * Split mode's text, smaller so eight fit: a 10 sp label over an 18 sp number, 22 held, the same growth as
         * the whole dial's 26 to 32. It starts 5 dp past the longest mark, and each unit is reserved 3.2 em of
         * the held size, "240 Hz" in Lato Black (3.17 em) rounded up. See [SplitLabel].
         */
        const val SPLIT_LABEL_SP = 10f
        const val SPLIT_LABEL_ALONE_SP = 13f
        const val SPLIT_VALUE_SP = 18f
        const val SPLIT_ARMED_VALUE_SP = 22f
        const val SPLIT_GAP_DP = 2f
        const val SPLIT_INSET_DP = 5f
        const val SPLIT_WIDE_EMS = 3.2f
        const val SPLIT_MATCH_PX = 0.5f
        const val LABEL_SP = 12f
        const val LABEL_ALONE_SP = 15f

        /** The smallest a whole corner's text shrinks to for the buttons. */
        const val LABEL_LEAST_SP = 10f
        const val NUMBER_LEAST_SP = 14f

        /** The one place 2.0 spaces letters: a three-letter abbreviation in capitals reads better opened up. */
        const val LABEL_TRACKING = 0.06f
        const val VALUE_SP = 28f
        const val ARMED_VALUE_SP = 34f
        const val GAP_DP = 4f
        const val BASELINE = 0.8f

        /** The output name beside or under a volume dial's number, and the gaps around it. */
        const val SUB_SP = 12f
        const val SUB_GAP_DP = 2f
        const val SUB_ICON_GAP_DP = 3f
        const val SPEAKER_ICON_DP = 14f
        const val SPEAKER_GAP_DP = 8f
        const val SPEAKER_MIN_DP = 56f
        const val SPEAKER_MAX_DP = 140f
        const val SPEAKER_LEADING = 1.25f
        const val UNPLACED = 0
        const val EMPTY_RESERVE = -1
        const val WORD_RESERVE = -2

        /** Smoothstep, clamped: 0 below 0, 1 above 1, an S between. */
        fun smooth(x: Float): Float {
            val t = x.coerceIn(0f, 1f)
            return t * t * (3 - 2 * t)
        }
    }
}

/**
 * How far each mark of a corner ruler reaches in from the edge, in dp, and how far any mark may reach at a
 * given place for no two to cross. Pure, and apart from the painter, so that promise is tested on the JVM.
 *
 * A mark is drawn along the path's inward normal, and on a bend of radius R every normal converges on the
 * bend's centre, so two marks cross exactly when one reaches past R. The path follows the display's own
 * rounding exactly, so the dials sit in the phone's real corners, and a tall dial's marks are what give way:
 * [limit] holds a mark in the bend short of its centre and lets it grow back one for one as it moves out
 * along a straight edge, so the marks shorten smoothly into a corner instead of folding over each other.
 * (3.1.0 widened the bend instead, which left a gap between a small display rounding and the dial.)
 */
object RulerGeometry {
    /** Every mark starts this far in from the edge. */
    const val INSET_DP = 5f

    private const val MAJOR_DP = 20f
    private const val INDICATOR_DP = 32f
    private const val ARMED_GROWTH = 1.2f
    private const val DOT_DP = 3f
    private const val DOT_PER_HEIGHT_DP = 0.8f

    /** The share of the bend's radius a mark in the bend may reach, short of the centre where normals meet. */
    private const val BEND_REACH = 0.85f

    /** Floor for the bend of a display with little or no rounding of its own. */
    private const val MIN_BEND_DP = 24f

    /**
     * The bend of the ruler path: the display's own corner radius, floored at [MIN_BEND_DP]. The path runs on
     * the screen edge and each mark starts [INSET_DP] in along its normal, so the marks' first arc is concentric
     * with the screen's corner, at [bend] less the inset, whatever the rounding.
     */
    fun bend(
        cornerPx: Float,
        density: Float,
    ): Float = maxOf(cornerPx, MIN_BEND_DP * density)

    private fun grow(armed: Boolean): Float = if (armed) ARMED_GROWTH else 1f

    /** Where every fifth notch, the pill, ends. */
    fun majorEnd(
        height: Float,
        armed: Boolean,
    ): Float = INSET_DP + MAJOR_DP * height * grow(armed)

    /** Where the indicator ends. */
    fun indicatorEnd(
        height: Float,
        armed: Boolean,
    ): Float = INSET_DP + INDICATOR_DP * height * grow(armed)

    /** A minor notch's dot, which sits just inside [INSET_DP]. */
    fun dotDiameter(height: Float): Float = DOT_DP + DOT_PER_HEIGHT_DP * height

    /** The lowest notch a level ruler of [rulerLengthDp] draws, counted from the indicator's own notch 0 downwards. */
    fun lowestNotch(rulerLengthDp: Float): Int = -floor(rulerLengthDp / Dial.NOTCH_DP).toInt()

    /**
     * How far, in dp along the edge, a level dial's drawn notches run on its clockwise side: its notches sit at
     * `rulerDp + n * NOTCH_DP` for n from [lowestNotch] to 0, flipped for a [mirror]ed dial. Never below 0. What the
     * painter draws and what takes a touch both come from here, so the two cannot drift apart.
     */
    fun runAfter(
        rulerDp: Float,
        rulerLengthDp: Float,
        mirror: Boolean,
    ): Float = maxOf(0f, if (mirror) -(rulerDp + lowestNotch(rulerLengthDp) * Dial.NOTCH_DP) else rulerDp)

    /** The same on the anticlockwise side. */
    fun runBefore(
        rulerDp: Float,
        rulerLengthDp: Float,
        mirror: Boolean,
    ): Float = maxOf(0f, if (mirror) rulerDp else -(rulerDp + lowestNotch(rulerLengthDp) * Dial.NOTCH_DP))

    /** The furthest any mark reaches at [height]: the indicator, armed. */
    fun reach(height: Float): Float = indicatorEnd(height, armed = true)

    /**
     * The furthest in any mark may end, for a path bending at [radius] and a mark [fromBend] along a straight
     * edge from the nearest bend (0 in the bend), in the path's own units. On one edge the marks are parallel;
     * across a corner, a mark on each edge crosses only when each is longer than the other's distance from the
     * corner, which this rules out; in the bend, no mark reaches the centre every normal meets at.
     */
    fun limit(
        radius: Float,
        fromBend: Float,
    ): Float = BEND_REACH * radius + fromBend
}
