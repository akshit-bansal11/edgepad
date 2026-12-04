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

/** The now-playing styles' design tiles, pure so geometry and tests read them. Null keeps the first style's box. */
object NowPlayingTiles {
    const val UNIT_DP = 1f
    private val BOUNDS = arrayOfNulls<TileBounds>(Overlay.NOW_PLAYING.styles)
    private val LINES = arrayOfNulls<TileBounds>(Overlay.NOW_PLAYING.styles)

    init {
        // Measured from the design's SVG (strokes included), padded by 4 and clamped; the text styles span their clip.
        BOUNDS[1] = TileBounds(24f, 61f, 273f, 103f)
        BOUNDS[2] = TileBounds(18f, 30f, 282f, 130f)
        BOUNDS[3] = TileBounds(60f, 20f, 240f, 138f)
        BOUNDS[4] = TileBounds(25f, 42f, 276f, 132f)
        BOUNDS[5] = TileBounds(26f, 44f, 274f, 116f)
        BOUNDS[6] = TileBounds(16f, 56f, 284f, 104f)
        BOUNDS[7] = TileBounds(18f, 36f, 282f, 124f)
        BOUNDS[8] = TileBounds(107f, 8f, 194f, 152f)
        BOUNDS[9] = TileBounds(30f, 50f, 270f, 112f)
        LINES[1] = TileBounds(29f, 98f, 268f, 98f)
        LINES[2] = TileBounds(114f, 110f, 262f, 110f)
        LINES[3] = TileBounds(80f, 132f, 220f, 132f)
        LINES[4] = TileBounds(30f, 126f, 270f, 126f)
        LINES[8] = TileBounds(112f, 146f, 188f, 146f)
    }

    /** The style's tight content box in tile units, or null for the first style's box sized by its text. */
    fun bounds(style: Int): TileBounds? = BOUNDS.getOrNull(style)

    /** The progress line's x1..x2 at its y, as a zero-height box in tile units, or null when the style has none. */
    fun progressLine(style: Int): TileBounds? = LINES.getOrNull(style)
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
        val bounds = NowPlayingTiles.bounds(style)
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
        round(canvas, 22f, 34f, 278f, 126f, 16f, kit.faint)
        if (look.shows(OverlayPart.APP_ICON)) {
            round(canvas, 34f, 46f, 102f, 114f, 10f, kit.faint)
            logo(canvas, data, 68f, 80f, 40f)
        }
        text(canvas, data.titleLine, 114f, 72f, 15f, Type.bold, kit.ink, Paint.Align.LEFT, 114f, 270f)
        if (look.shows(OverlayPart.APP_LINE)) {
            text(canvas, data.subLine, 114f, 92f, 13f, Type.face, kit.readable, Paint.Align.LEFT, 114f, 270f)
        }
        progress(canvas, look, data, 114f, 262f, 110f, 3f)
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
        progress(canvas, look, data, 80f, 220f, 132f, 3f)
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
        progress(canvas, look, data, 30f, 270f, 126f, 3f)
    }

    /** The icon sits in a ring that is the progress; with progress hidden neither the track nor the arc is drawn. */
    private fun ringIcon(
        canvas: Canvas,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        if (!data.noProgress && look.shows(OverlayPart.PROGRESS)) {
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
        round(canvas, 22f, 40f, 278f, 120f, 14f, kit.faint)
        if (!data.noProgress && look.shows(OverlayPart.PROGRESS)) {
            canvas.save()
            kit.rect.set(22f, 40f, 278f, 120f)
            kit.path.reset()
            kit.path.addRoundRect(kit.rect, 14f, 14f, Path.Direction.CW)
            canvas.clipPath(kit.path)
            kit.tFill.color = fillTint
            canvas.drawRect(22f, 40f, 22f + 256f * data.fraction, 120f, kit.tFill)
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
        progress(canvas, look, data, 112f, 188f, 146f, 3f)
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
