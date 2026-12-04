package me.akshitbansal.edgepad.surface

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.link.blob.MediaIconStore

/** The now-playing styles' design tiles, pure so geometry and tests read them. Null keeps the first style's box. */
object NowPlayingTiles {
    const val UNIT_DP = 1f
    private val BOUNDS = arrayOfNulls<TileBounds>(Overlay.NOW_PLAYING.styles)
    private val LINES = arrayOfNulls<TileBounds>(Overlay.NOW_PLAYING.styles)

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
    fun draw(
        canvas: Canvas,
        box: RectF,
        style: Int,
        look: OverlayLook,
        data: NowPlayingData,
    ) {
        when (style) {
            else -> style1(canvas, box, look, data)
        }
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
        /** An empty logo slot's corners, as a fraction of its size: an app icon's rounding. */
        const val LOGO_ROUNDING = 0.22f
        const val PROGRESS_BELOW_DP = 16f
        const val PROGRESS_STROKE_DP = 2f
        const val THUMB_DP = 8f
        const val THUMB_HELD_DP = 14f
    }
}
