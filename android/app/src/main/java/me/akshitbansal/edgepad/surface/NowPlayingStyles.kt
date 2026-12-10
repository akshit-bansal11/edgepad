package me.akshitbansal.edgepad.surface

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type

/**
 * The now-playing styles' design tiles, pure so geometry and tests read them. Null keeps the first style's box.
 * Hidden parts close up: a box is the union of the shown parts' extents, padded by 4; the progress below the app
 * line rises by its pitch, and a card frame shrinks with its content. Worked out once per (style, hidden) pair.
 */
object NowPlayingTiles {
    const val UNIT_DP = 1f

    /** The room at each side of the card for the arrow to the player before or after, in tile units (dp in style 0). */
    const val ARROW_SIDE = 16f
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
    private val ARROWS = FloatArray(Overlay.NOW_PLAYING.styles * SLOTS)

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
            // The arrows' room is inside the box, outside a card's frame, so whatever the box clears they clear too.
            val side = PAD + ARROW_SIDE
            val bottom = box[3] + fy
            BOUNDS[i] = TileBounds(box[0] - fx - side, box[1] - fy - PAD, box[2] + fx + side, bottom + PAD)
            if (fx > 0f) FRAMES[i] = TileBounds(box[0] - fx, box[1] - fy, box[2] + fx, bottom)
            ARROWS[i] = (box[1] + box[3]) / 2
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

    /** [look]'s tile in design units: its measured extents, or the whole design tile where it has none. */
    fun bounds(look: OverlayLook): TileBounds = bounds(look.style, look.hidden) ?: DESIGN_TILE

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

    /** The y of the arrows to the other open players, in tile units. */
    internal fun arrowsY(
        style: Int,
        hidden: Int,
    ): Float = ARROWS[index(style, hidden)]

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

    /** The track's cover, drawn with no tile behind it, and the laptop's icon for the app, under its logo. */
    var art: Bitmap? = null
    var appIcon: Bitmap? = null

    /** How far, in px, the content follows a swipe; the card's frame and the arrows stay put. */
    var shift = 0f

    /** Whether an open player sits before or after this one: an arrow points each way there is one. */
    var hasPrevious = false
    var hasNext = false

    /**
     * The player beside this one, drawn a card's width away on the side [shift] uncovers, so a swipe or a switch
     * slides one card out as the other comes in. Null draws nothing there.
     */
    var beside: NowPlayingData? = null
}

/**
 * What one open player's card showed when it was last on the card, so it can slide in beside the one playing now:
 * its words as they were laid out, the laptop's icon for it, and the key its cover is filed under.
 */
class CardFace(
    val app: String,
    val titleLine: String,
    val subLine: String,
    val titleSize: Float,
    val appIcon: Bitmap?,
    val artKey: String,
)

/** Draws the now-playing piece in each of its styles. */
internal class NowPlayingStyles(
    private val kit: MediaKit,
) {
    private val fillTint = SurfacePainter.withAlpha(kit.accent, FILL_ALPHA)
    private val inner = RectF()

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
        val scale = kit.beginTile(canvas, box, bounds)
        canvas.clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
        backdrop(canvas, style, look, data)
        val arrowsY = NowPlayingTiles.arrowsY(style, look.hidden)
        val mid = NowPlayingTiles.ARROW_SIDE / 2
        arrows(canvas, bounds.left + mid, bounds.right - mid, arrowsY, ARROW_SIZE, data)
        // A swipe slides what plays inside the card, cut at the card's edge; the card itself does not move.
        canvas.save()
        clipToCard(canvas, style, look, bounds)
        canvas.translate(data.shift / scale, 0f)
        content(canvas, style, look, data)
        val beside = data.beside
        if (beside != null && data.shift != 0f) {
            canvas.translate(if (data.shift < 0f) bounds.width else -bounds.width, 0f)
            content(canvas, style, look, beside)
        }
        canvas.restore()
        kit.endTile(canvas)
    }

    private fun content(
        canvas: Canvas,
        style: Int,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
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
    }

    /** What stays still under a swipe: a card's frame, the strip's bar, the filling card's fill. */
    private fun backdrop(
        canvas: Canvas,
        style: Int,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        when (style) {
            2 -> {
                val frame = NowPlayingTiles.frame(2, look.hidden)
                round(canvas, frame.left, frame.top, frame.right, frame.bottom, 16f, kit.faint)
            }

            6 -> {
                round(canvas, 20f, 60f, 280f, 100f, 8f, kit.faint)
                kit.tFill.color = kit.accent
                canvas.drawRect(20f, 60f, 26f, 100f, kit.tFill)
            }

            7 -> {
                val frame = NowPlayingTiles.frame(7, look.hidden)
                round(canvas, frame.left, frame.top, frame.right, frame.bottom, 14f, kit.faint)
                if (!data.noProgress && look.shows(OverlayPart.PROGRESS)) {
                    canvas.save()
                    roundClip(canvas, frame.left, frame.top, frame.right, frame.bottom, 14f)
                    kit.tFill.color = fillTint
                    val played = frame.left + frame.width * data.fraction
                    canvas.drawRect(frame.left, frame.top, played, frame.bottom, kit.tFill)
                    canvas.restore()
                }
            }
        }
    }

    /** Cuts the sliding content at a card's frame or the strip's edge; the tile's own clip holds the rest. */
    private fun clipToCard(
        canvas: Canvas,
        style: Int,
        look: OverlayLook,
        bounds: TileBounds,
    ) {
        when (style) {
            2, 7 -> {
                val frame = NowPlayingTiles.frame(style, look.hidden)
                roundClip(canvas, frame.left, frame.top, frame.right, frame.bottom, if (style == 2) 16f else 14f)
            }

            6 -> {
                canvas.clipRect(26f, 60f, 280f, 100f)
            }

            // Clear of the arrows at the sides.
            else -> {
                val side = NowPlayingTiles.ARROW_SIDE
                canvas.clipRect(bounds.left + side, bounds.top, bounds.right - side, bounds.bottom)
            }
        }
    }

    private fun roundClip(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
    ) {
        kit.rect.set(left, top, right, bottom)
        kit.path.reset()
        kit.path.addRoundRect(kit.rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(kit.path)
    }

    /**
     * A chevron [size] tall at [left], pointing back, when a player sits before this one, and at [right], pointing on,
     * when one follows. [paint] is the stroke of the coordinates in use, tile or px.
     */
    private fun arrows(
        canvas: Canvas,
        left: Float,
        right: Float,
        y: Float,
        size: Float,
        data: NowPlayingData,
        paint: Paint = kit.tStroke,
    ) {
        paint.color = kit.ink
        paint.strokeWidth = size / ARROW_STROKE
        val half = size / 2
        val reach = size / 4
        if (data.hasPrevious) {
            canvas.drawLine(left + reach, y - half, left - reach, y, paint)
            canvas.drawLine(left - reach, y, left + reach, y + half, paint)
        }
        if (data.hasNext) {
            canvas.drawLine(right - reach, y - half, right + reach, y, paint)
            canvas.drawLine(right + reach, y, right - reach, y + half, paint)
        }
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
        if (look.shows(OverlayPart.APP_ICON)) tiledLogo(canvas, data, 34f, 46f, 102f, 114f, 10f, 40f)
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
        if (look.shows(OverlayPart.APP_ICON)) tiledLogo(canvas, data, 112f, 12f, 188f, 88f, 12f, 44f)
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
            kit.drawLogo(canvas, data.app, cx, cy, size, data.appIcon, data.art, size * LOGO_ROUNDING)
        }
    }

    /**
     * The logo on its tile from [left], [top] to [right], [bottom], or, when the track has a cover, the cover alone
     * filling that tile's place with its rounding: the tile is only a backing for logos.
     */
    private fun tiledLogo(
        canvas: Canvas,
        data: NowPlayingData,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
        size: Float,
    ) {
        val cx = (left + right) / 2
        val cy = (top + bottom) / 2
        if (data.art != null && data.app.isNotEmpty()) {
            kit.drawLogo(canvas, data.app, cx, cy, right - left, data.appIcon, data.art, radius)
        } else {
            round(canvas, left, top, right, bottom, radius, kit.faint)
            logo(canvas, data, cx, cy, size)
        }
    }

    /**
     * The progress line from [x1] to [x2] at [y], played part in the accent, and the dot at its end that a finger drags
     * to seek; none when hidden or a dial scrubs.
     */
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
        val played = x1 + (x2 - x1) * data.fraction
        canvas.drawLine(x1, y, played, y, stroke)
        kit.tFill.color = kit.accent
        canvas.drawCircle(played, y, if (data.scrubbing) TILE_THUMB_HELD else TILE_THUMB, kit.tFill)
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
        // The arrows take a strip at each side; what plays slides in between, cut there and at the thumb's reach.
        val side = kit.nowPx(NowPlayingTiles.ARROW_SIDE)
        val arrow = kit.nowPx(ARROW_SIZE)
        arrows(canvas, box.left + side / 2, box.right - side / 2, box.centerY(), arrow, data, kit.stroke)
        // The shared px stroke is left a hairline, as the progress line leaves it.
        kit.stroke.strokeWidth = kit.dp(Space.HAIR)
        inner.set(box.left + side, box.top, box.right - side, box.bottom)
        val thumb = kit.dp(THUMB_HELD_DP) / 2
        canvas.save()
        canvas.clipRect(inner.left - thumb, box.top, inner.right + thumb, box.bottom + thumb)
        canvas.translate(data.shift, 0f)
        style1Content(canvas, inner, inner.bottom, look, data)
        val beside = data.beside
        if (beside != null && data.shift != 0f) {
            canvas.translate(if (data.shift < 0f) box.width() else -box.width(), 0f)
            style1Content(canvas, inner, inner.bottom, look, beside)
        }
        canvas.restore()
    }

    private fun style1Content(
        canvas: Canvas,
        box: RectF,
        bottom: Float,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        val noLine = data.noProgress || !look.shows(OverlayPart.PROGRESS)
        val size = kit.nowPx(ControlSurface.LOGO_DP)
        val cy = (box.top + bottom) / 2 - (if (noLine) 0f else kit.dp(PROGRESS_BELOW_DP) / 2)
        val withLogo = look.shows(OverlayPart.APP_ICON)
        if (withLogo) {
            val cx = box.left + size / 2
            val corner = size * LOGO_ROUNDING
            if (data.app.isEmpty()) {
                kit.stroke.color = kit.faint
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
                kit.drawLogo(canvas, data.app, cx, cy, size, data.appIcon, data.art, corner)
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
        // The progress line only when no dial scrubs; then its dot can be slid itself.
        if (!noLine) progressLine(canvas, box, bottom, data)
    }

    /** The first style's progress line across [box] at [progressY], and its dot. */
    private fun progressLine(
        canvas: Canvas,
        box: RectF,
        progressY: Float,
        data: NowPlayingData,
    ) {
        val stroke = kit.stroke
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

        /** How tall the arrows to the other players are, in tile units (dp in the first style). */
        const val ARROW_SIZE = 14f

        /** An arrow's height over its stroke's width. */
        const val ARROW_STROKE = 7f

        /** The progress line's dot in the tile styles, at rest and held, in tile units. */
        const val TILE_THUMB = 4f
        const val TILE_THUMB_HELD = 6f
        const val THUMB_DP = 8f
        const val THUMB_HELD_DP = 14f
    }
}
