package me.akshitbansal.edgepad.surface

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.blob.MediaIconStore

/**
 * The now-playing styles' design tiles, pure so geometry and tests read them. Null keeps the first style's box.
 * Hidden parts close up: a box is the union of the shown parts' extents, padded by 4; the progress below the app
 * line rises by its pitch, and a card frame shrinks with its content. Worked out once per (style, hidden) pair.
 */
object NowPlayingTiles {
    const val UNIT_DP = 1f
    private const val SLOTS = 32
    private const val PAD = 4f
    private val ICON = OverlayRules.bit(Overlay.NOW_PLAYING, OverlayPart.APP_ICON)
    private val LINE = OverlayRules.bit(Overlay.NOW_PLAYING, OverlayPart.APP_LINE)
    private val PROGRESS = OverlayRules.bit(Overlay.NOW_PLAYING, OverlayPart.PROGRESS)
    private val NO_FRAME = TileBounds(0f, 0f, 0f, 0f)
    private val BOUNDS = arrayOfNulls<TileBounds>(Overlay.NOW_PLAYING.styles * SLOTS)
    private val LINES = arrayOfNulls<TileBounds>(Overlay.NOW_PLAYING.styles * SLOTS)
    private val FRAMES = arrayOfNulls<TileBounds>(Overlay.NOW_PLAYING.styles * SLOTS)
    private val LIFTS = FloatArray(Overlay.NOW_PLAYING.styles * SLOTS)

    /**
     * One style's parts as left, top, right, bottom extents in tile units; the title always stays. [track] is the
     * progress line's x1, y, x2; [pitch] is how far the progress rises when the app line is hidden; [ringed] means
     * the progress is the icon's ring, so it goes with the icon; [frameX] and [frameY] are a card frame's margins.
     */
    private class Parts(
        val title: FloatArray,
        val icon: FloatArray? = null,
        val line: FloatArray? = null,
        val progress: FloatArray? = null,
        val track: FloatArray? = null,
        val pitch: Float = 0f,
        val ringed: Boolean = false,
        val frameX: Float = 0f,
        val frameY: Float = 0f,
    )

    init {
        // Measured from the design's SVG (strokes included); the text styles span their clip.
        fill(
            1,
            Parts(
                title = floatArrayOf(58f, 66f, 180f, 86f),
                icon = floatArrayOf(29f, 65f, 51f, 87f),
                line = floatArrayOf(180f, 66f, 268f, 86f),
                progress = floatArrayOf(28f, 97f, 269f, 99f),
                track = floatArrayOf(29f, 98f, 268f),
            ),
        )
        fill(
            2,
            Parts(
                title = floatArrayOf(114f, 58f, 266f, 77f),
                icon = floatArrayOf(34f, 46f, 102f, 114f),
                line = floatArrayOf(114f, 79f, 266f, 97f),
                progress = floatArrayOf(114f, 108f, 262f, 112f),
                track = floatArrayOf(114f, 110f, 262f),
                pitch = 20f,
                frameX = 12f,
                frameY = 12f,
            ),
        )
        fill(
            3,
            Parts(
                title = floatArrayOf(64f, 77f, 236f, 94f),
                icon = floatArrayOf(130f, 24f, 170f, 64f),
                line = floatArrayOf(64f, 101f, 236f, 115f),
                progress = floatArrayOf(80f, 130f, 220f, 134f),
                track = floatArrayOf(80f, 132f, 220f),
                pitch = 22f,
            ),
        )
        fill(
            4,
            Parts(
                title = floatArrayOf(29f, 46f, 272f, 84f),
                line = floatArrayOf(29f, 92f, 272f, 108f),
                progress = floatArrayOf(29f, 124f, 272f, 128f),
                track = floatArrayOf(30f, 126f, 270f),
                pitch = 26f,
            ),
        )
        // The ring is the progress around the icon, so hiding the icon hides the ring too.
        fill(
            5,
            Parts(
                title = floatArrayOf(106f, 64f, 270f, 80f),
                icon = floatArrayOf(42f, 60f, 82f, 100f),
                line = floatArrayOf(106f, 88f, 270f, 102f),
                progress = floatArrayOf(30f, 48f, 94f, 112f),
                ringed = true,
            ),
        )
        // The title and the app line share one row, so hiding the line leaves the strip as it was.
        fill(6, Parts(title = floatArrayOf(20f, 60f, 280f, 100f)))
        fill(
            7,
            Parts(
                title = floatArrayOf(78f, 56f, 264f, 82f),
                icon = floatArrayOf(36f, 64f, 68f, 96f),
                line = floatArrayOf(78f, 86f, 264f, 104f),
                frameX = 14f,
                frameY = 16f,
            ),
        )
        fill(
            8,
            Parts(
                title = floatArrayOf(111f, 98f, 190f, 114f),
                icon = floatArrayOf(111f, 12f, 189f, 88f),
                line = floatArrayOf(111f, 117f, 190f, 131f),
                progress = floatArrayOf(111f, 144f, 190f, 148f),
                track = floatArrayOf(112f, 146f, 188f),
                pitch = 18f,
            ),
        )
        fill(
            9,
            Parts(
                title = floatArrayOf(34f, 54f, 266f, 84f),
                line = floatArrayOf(34f, 90f, 266f, 108f),
            ),
        )
    }

    private fun fill(
        style: Int,
        p: Parts,
    ) {
        for (h in 0 until SLOTS) {
            val icon = p.icon != null && h and ICON == 0
            val line = p.line != null && h and LINE == 0
            val progress = p.progress != null && h and PROGRESS == 0 && (!p.ringed || icon)
            val lift = if (p.line != null && !line) p.pitch else 0f
            val box = p.title.copyOf()
            if (icon) grow(box, p.icon, 0f)
            if (line) grow(box, p.line, 0f)
            if (progress) grow(box, p.progress, lift)
            val i = style * SLOTS + h
            val fx = p.frameX
            val fy = p.frameY
            BOUNDS[i] = TileBounds(box[0] - fx - PAD, box[1] - fy - PAD, box[2] + fx + PAD, box[3] + fy + PAD)
            if (fx > 0f) FRAMES[i] = TileBounds(box[0] - fx, box[1] - fy, box[2] + fx, box[3] + fy)
            val t = p.track
            if (progress && t != null) LINES[i] = TileBounds(t[0], t[1] - lift, t[2], t[1] - lift)
            LIFTS[i] = lift
        }
    }

    /** [box] widened to hold [r], which sits [dy] higher than drawn. */
    private fun grow(
        box: FloatArray,
        r: FloatArray?,
        dy: Float,
    ) {
        if (r == null) return
        box[0] = minOf(box[0], r[0])
        box[1] = minOf(box[1], r[1] - dy)
        box[2] = maxOf(box[2], r[2])
        box[3] = maxOf(box[3], r[3] - dy)
    }

    private fun index(
        style: Int,
        hidden: Int,
    ): Int = style * SLOTS + (hidden and SLOTS - 1)

    /** The style's tight content box in tile units with [hidden] parts closed up, or null for the first style. */
    fun bounds(
        style: Int,
        hidden: Int = 0,
    ): TileBounds? = if (style in 1 until Overlay.NOW_PLAYING.styles) BOUNDS[index(style, hidden)] else null

    /** The progress line's x1..x2 at its y after the close-up, a zero-height box, or null when none is drawn. */
    fun progressLine(
        style: Int,
        hidden: Int = 0,
    ): TileBounds? = if (style in 1 until Overlay.NOW_PLAYING.styles) LINES[index(style, hidden)] else null

    /** How far the progress rises when the app line is hidden, in tile units. */
    internal fun lift(
        style: Int,
        hidden: Int,
    ): Float = LIFTS[index(style, hidden)]

    /** A card style's frame after the close-up. */
    internal fun frame(
        style: Int,
        hidden: Int,
    ): TileBounds = FRAMES[index(style, hidden)] ?: NO_FRAME
}

/** What one now-playing draw shows; one holder, overwritten before each draw, so drawing allocates nothing. */
internal class NowPlayingData {
    var app = ""
    var titleLine = ""
    var subLine = ""
    var titleSize = 0f
    var fraction = 0f
    var scrubbing = false
    var noProgress = false
    lateinit var icons: MediaIconStore<Bitmap>
}

/** Draws the now-playing piece in each of its styles. */
internal class NowPlayingStyles(
    private val kit: MediaKit,
) {
    private val fillTint = SurfacePainter.withAlpha(kit.accent, FILL_ALPHA)

    fun draw(
        canvas: Canvas,
        box: RectF,
        style: Int,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        val bounds = NowPlayingTiles.bounds(style, look.hidden)
        if (bounds == null) {
            style1(canvas, box, look, data)
            return
        }
        kit.beginTile(canvas, box, bounds)
        canvas.clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
        when (style) {
            1 -> compact(canvas, look, data)
            2 -> card(canvas, look, data)
            3 -> centred(canvas, look, data)
            4 -> bigTitle(canvas, look, data)
            5 -> ringIcon(canvas, look, data)
            6 -> strip(canvas, look, data)
            7 -> fillingCard(canvas, look, data)
            8 -> uprightCard(canvas, look, data)
            else -> wordsOnly(canvas, look, data)
        }
        kit.endTile(canvas)
    }

    private fun compact(
        canvas: Canvas,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        if (look.shows(OverlayPart.APP_ICON)) logo(canvas, data, 40f, 76f, 22f)
        text(canvas, data.titleLine, 58f, 81f, 15f, Type.bold, kit.ink, Paint.Align.LEFT, 58f, 180f)
        if (look.shows(OverlayPart.APP_LINE)) {
            text(canvas, data.subLine, 268f, 81f, 13f, Type.face, kit.readable, Paint.Align.RIGHT, 180f, 268f)
        }
        progress(canvas, look, data, 29f, 268f, 98f, 2f)
    }

    private fun card(
        canvas: Canvas,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        val frame = NowPlayingTiles.frame(2, look.hidden)
        round(canvas, frame.left, frame.top, frame.right, frame.bottom, 16f, kit.faint)
        if (look.shows(OverlayPart.APP_ICON)) {
            round(canvas, 34f, 46f, 102f, 114f, 10f, kit.faint)
            logo(canvas, data, 68f, 80f, 40f)
        }
        text(canvas, data.titleLine, 114f, 72f, 15f, Type.bold, kit.ink, Paint.Align.LEFT, 114f, 270f)
        if (look.shows(OverlayPart.APP_LINE)) {
            text(canvas, data.subLine, 114f, 92f, 13f, Type.face, kit.readable, Paint.Align.LEFT, 114f, 270f)
        }
        progress(canvas, look, data, 114f, 262f, 110f - NowPlayingTiles.lift(2, look.hidden), 3f)
    }

    private fun centred(
        canvas: Canvas,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        if (look.shows(OverlayPart.APP_ICON)) logo(canvas, data, 150f, 44f, 40f)
        text(canvas, data.titleLine, 150f, 90f, 16f, Type.bold, kit.ink, Paint.Align.CENTER, 60f, 240f)
        if (look.shows(OverlayPart.APP_LINE)) {
            text(canvas, data.subLine, 150f, 112f, 13f, Type.face, kit.readable, Paint.Align.CENTER, 60f, 240f)
        }
        progress(canvas, look, data, 80f, 220f, 132f - NowPlayingTiles.lift(3, look.hidden), 3f)
    }

    private fun bigTitle(
        canvas: Canvas,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        text(canvas, data.titleLine, 30f, 78f, 32f, Type.black, kit.ink, Paint.Align.LEFT, 30f, 270f)
        if (look.shows(OverlayPart.APP_LINE)) {
            text(canvas, data.subLine, 30f, 104f, 15f, Type.face, kit.readable, Paint.Align.LEFT, 30f, 270f)
        }
        progress(canvas, look, data, 30f, 270f, 126f - NowPlayingTiles.lift(4, look.hidden), 3f)
    }

    /** The icon sits in a ring that is the progress; hiding the icon or the progress hides the ring. */
    private fun ringIcon(
        canvas: Canvas,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        if (!data.noProgress && look.shows(OverlayPart.PROGRESS) && look.shows(OverlayPart.APP_ICON)) {
            val stroke = kit.tStroke
            stroke.strokeWidth = 4f
            stroke.color = kit.faint
            canvas.drawCircle(62f, 80f, 30f, stroke)
            stroke.color = kit.accent
            kit.rect.set(32f, 50f, 92f, 110f)
            canvas.drawArc(kit.rect, -90f, 360f * data.fraction, false, stroke)
        }
        if (look.shows(OverlayPart.APP_ICON)) logo(canvas, data, 62f, 80f, 40f)
        text(canvas, data.titleLine, 106f, 76f, 16f, Type.bold, kit.ink, Paint.Align.LEFT, 106f, 270f)
        if (look.shows(OverlayPart.APP_LINE)) {
            text(canvas, data.subLine, 106f, 98f, 13f, Type.face, kit.readable, Paint.Align.LEFT, 106f, 270f)
        }
    }

    /** One line: the title, then the app line after it in the dim ink. */
    private fun strip(
        canvas: Canvas,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        round(canvas, 20f, 60f, 280f, 100f, 8f, kit.faint)
        kit.tFill.color = kit.accent
        canvas.drawRect(20f, 60f, 26f, 100f, kit.tFill)
        text(canvas, data.titleLine, 40f, 85f, 14f, Type.bold, kit.ink, Paint.Align.LEFT, 40f, 272f)
        if (look.shows(OverlayPart.APP_LINE)) {
            val after = 40f + kit.tText.measureText(data.titleLine) + 8f
            text(canvas, data.subLine, after, 85f, 14f, Type.face, kit.readable, Paint.Align.LEFT, after, 272f)
        }
    }

    /** The card fills with the accent as the track plays; hidden progress leaves it empty. */
    private fun fillingCard(
        canvas: Canvas,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        val frame = NowPlayingTiles.frame(7, look.hidden)
        round(canvas, frame.left, frame.top, frame.right, frame.bottom, 14f, kit.faint)
        if (!data.noProgress && look.shows(OverlayPart.PROGRESS)) {
            canvas.save()
            kit.rect.set(frame.left, frame.top, frame.right, frame.bottom)
            kit.path.reset()
            kit.path.addRoundRect(kit.rect, 14f, 14f, Path.Direction.CW)
            canvas.clipPath(kit.path)
            kit.tFill.color = fillTint
            canvas.drawRect(frame.left, frame.top, frame.left + frame.width * data.fraction, frame.bottom, kit.tFill)
            canvas.restore()
        }
        if (look.shows(OverlayPart.APP_ICON)) logo(canvas, data, 52f, 80f, 32f)
        text(canvas, data.titleLine, 78f, 76f, 15f, Type.bold, kit.ink, Paint.Align.LEFT, 78f, 270f)
        if (look.shows(OverlayPart.APP_LINE)) {
            text(canvas, data.subLine, 78f, 98f, 13f, Type.face, kit.readable, Paint.Align.LEFT, 78f, 270f)
        }
    }

    private fun uprightCard(
        canvas: Canvas,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        if (look.shows(OverlayPart.APP_ICON)) {
            round(canvas, 112f, 12f, 188f, 88f, 12f, kit.faint)
            logo(canvas, data, 150f, 50f, 44f)
        }
        text(canvas, data.titleLine, 150f, 110f, 14f, Type.bold, kit.ink, Paint.Align.CENTER, 112f, 188f)
        if (look.shows(OverlayPart.APP_LINE)) {
            text(canvas, data.subLine, 150f, 128f, 12f, Type.face, kit.readable, Paint.Align.CENTER, 112f, 188f)
        }
        progress(canvas, look, data, 112f, 188f, 146f - NowPlayingTiles.lift(8, look.hidden), 3f)
    }

    private fun wordsOnly(
        canvas: Canvas,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        text(canvas, data.titleLine, 150f, 78f, 24f, Type.black, kit.accent, Paint.Align.CENTER, 30f, 270f)
        if (look.shows(OverlayPart.APP_LINE)) {
            text(canvas, data.subLine, 150f, 104f, 15f, Type.face, kit.ink, Paint.Align.CENTER, 30f, 270f)
        }
    }

    /**
     * [s] at ([x], [y]) in tile units, shrunk to the room [left]..[right] leaves it (titles to 70% of [size], other
     * lines to 50%), then cut there so what still does not fit never leaks.
     */
    private fun text(
        canvas: Canvas,
        s: String,
        x: Float,
        y: Float,
        size: Float,
        face: Typeface,
        color: Int,
        align: Paint.Align,
        left: Float,
        right: Float,
    ) {
        val paint = kit.tText
        paint.typeface = face
        paint.textSize = size
        paint.color = color
        paint.textAlign = align
        val room =
            when (align) {
                Paint.Align.LEFT -> right - x
                Paint.Align.RIGHT -> x - left
                else -> 2 * minOf(x - left, right - x)
            }
        val w = paint.measureText(s)
        val floor = if (face === Type.face) SUB_FLOOR else TITLE_FLOOR
        if (w > room && w > 0f) paint.textSize = size * maxOf(floor, room / w)
        canvas.save()
        canvas.clipRect(left, y - size, right, y + size * DESCENT)
        canvas.drawText(s, x, y, paint)
        canvas.restore()
    }

    private fun round(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
        color: Int,
    ) {
        kit.rect.set(left, top, right, bottom)
        kit.tFill.color = color
        canvas.drawRoundRect(kit.rect, radius, radius, kit.tFill)
    }

    /** The app's logo in a [size] box, or an empty frame when nothing plays. */
    private fun logo(
        canvas: Canvas,
        data: NowPlayingData,
        cx: Float,
        cy: Float,
        size: Float,
    ) {
        if (data.app.isEmpty()) {
            val stroke = kit.tStroke
            stroke.color = kit.faint
            stroke.strokeWidth = 1.5f
            kit.rect.set(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2)
            canvas.drawRoundRect(kit.rect, size * LOGO_ROUNDING, size * LOGO_ROUNDING, stroke)
        } else {
            kit.drawLogo(canvas, data.app, cx, cy, size, data.icons)
        }
    }

    /** The progress line from [x1] to [x2] at [y], played part in the accent; none when hidden or a dial scrubs. */
    private fun progress(
        canvas: Canvas,
        look: OverlayLook,
        data: NowPlayingData,
        x1: Float,
        x2: Float,
        y: Float,
        width: Float,
    ) {
        if (data.noProgress || !look.shows(OverlayPart.PROGRESS)) return
        val stroke = kit.tStroke
        stroke.strokeWidth = width
        stroke.color = kit.faint
        canvas.drawLine(x1, y, x2, y, stroke)
        stroke.color = kit.accent
        canvas.drawLine(x1, y, x1 + (x2 - x1) * data.fraction, y, stroke)
    }

    /**
     * Logo (or an empty frame), the two text lines and, unless a dial scrubs, the progress line with its thumb at
     * the played fraction. A hidden part is skipped; with no line the text is centred, as it always was.
     */
    private fun style1(
        canvas: Canvas,
        box: RectF,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        val noLine = data.noProgress || !look.shows(OverlayPart.PROGRESS)
        val size = kit.nowPx(ControlSurface.LOGO_DP)
        val cy = box.centerY() - (if (noLine) 0f else kit.dp(PROGRESS_BELOW_DP) / 2)
        val withLogo = look.shows(OverlayPart.APP_ICON)
        if (withLogo) {
            val cx = box.left + size / 2
            if (data.app.isEmpty()) {
                kit.stroke.color = kit.faint
                val corner = size * LOGO_ROUNDING
                canvas.drawRoundRect(
                    cx - size / 2,
                    cy - size / 2,
                    cx + size / 2,
                    cy + size / 2,
                    corner,
                    corner,
                    kit.stroke,
                )
            } else {
                kit.drawLogo(canvas, data.app, cx, cy, size, data.icons)
            }
        }
        val textX = if (withLogo) box.left + size + kit.dp(Space.M) else box.left
        val titlePaint = kit.titlePaint
        val titleBase = titlePaint.textSize
        if (data.titleSize > 0f) titlePaint.textSize = data.titleSize
        canvas.drawText(data.titleLine, textX, cy - kit.dp(Space.XS), titlePaint)
        titlePaint.textSize = titleBase
        if (look.shows(OverlayPart.APP_LINE)) {
            canvas.drawText(data.subLine, textX, cy + kit.subPaint.textSize + kit.dp(Space.S), kit.subPaint)
        }
        // The progress line only when no dial scrubs; then it can be slid itself.
        if (noLine) return
        val stroke = kit.stroke
        val progressY = box.bottom
        stroke.color = kit.faint
        stroke.strokeWidth = kit.dp(PROGRESS_STROKE_DP)
        canvas.drawLine(box.left, progressY, box.right, progressY, stroke)
        // What has played is live, so it takes the accent, as a level dial's held notches do.
        stroke.color = kit.accent
        canvas.drawLine(box.left, progressY, box.left + box.width() * data.fraction, progressY, stroke)
        stroke.strokeWidth = kit.dp(Space.HAIR)
        kit.fill.color = kit.accent
        canvas.drawCircle(
            box.left + box.width() * data.fraction,
            progressY,
            kit.dp(if (data.scrubbing) THUMB_HELD_DP else THUMB_DP) / 2,
            kit.fill,
        )
    }

    private companion object {
        const val FILL_ALPHA = 0.22f
        const val TITLE_FLOOR = 0.7f
        const val SUB_FLOOR = 0.5f

        /** Room under the baseline for descenders when a text is clipped, as a fraction of its size. */
        const val DESCENT = 0.35f

        /** An empty logo slot's corners, as a fraction of its size: an app icon's rounding. */
        const val LOGO_ROUNDING = 0.22f
        const val PROGRESS_BELOW_DP = 16f
        const val PROGRESS_STROKE_DP = 2f
        const val THUMB_DP = 8f
        const val THUMB_HELD_DP = 14f
    }
}
