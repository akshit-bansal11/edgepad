package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.protocol.ActionId

/** The transport styles' design tiles, pure so geometry and tests read them. Null keeps the first style's maths. */
object TransportTiles {
    const val UNIT_DP = 1f
    const val BUTTONS = 5
    private val BOUNDS = arrayOfNulls<TileBounds>(Overlay.TRANSPORT.styles)
    private val CENTRES = arrayOfNulls<FloatArray>(Overlay.TRANSPORT.styles)
    private val PLAY_RADII = FloatArray(Overlay.TRANSPORT.styles)

    fun bounds(style: Int): TileBounds? = BOUNDS.getOrNull(style)

    /**
     * x, y per button in the order seek back, previous, play, next, seek forward, in tile units from the style's
     * bounds centre; null for the first style, whose buttons sit by the gap formula.
     */
    fun centres(style: Int): FloatArray? = CENTRES.getOrNull(style)

    /** The play disc's radius in tile units; 0 where the style has no tile. */
    fun playRadius(style: Int): Float = PLAY_RADII.getOrElse(style) { 0f }
}

/** The transport's five hit rects, owned by the caller and reused every draw. */
internal class TransportRects {
    val play = RectF()
    val previous = RectF()
    val next = RectF()
    val seekBack = RectF()
    val seekForward = RectF()
}

/** Draws the transport in each of its styles. */
internal class TransportStyles(
    private val kit: MediaKit,
) {
    // The play disc casts a soft accent glow downward, the one control on the surface that is lifted.
    private val playPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = kit.accent }
    private val seekPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.bold
            color = kit.ink
            textAlign = Paint.Align.CENTER
        }
    private var seekBack = Seek.DEFAULT_BACK
    private var seekBackText = seekBack.toString()
    private var seekForward = Seek.DEFAULT_FORWARD
    private var seekForwardText = seekForward.toString()

    init {
        rescale()
    }

    /** Follows the transport's size into the glow; called when the size changes, never while drawing. */
    fun rescale() {
        playPaint.setShadowLayer(
            kit.transportPx(PLAY_GLOW_DP),
            0f,
            kit.transportPx(PLAY_GLOW_DROP_DP),
            SurfacePainter.withAlpha(kit.accent, PLAY_GLOW_ALPHA),
        )
    }

    /** Seek back and forward's seconds, as the numbers drawn in their arrows; cut once, here, not while drawing. */
    fun setSeekSeconds(
        back: Int,
        forward: Int,
    ) {
        if (back != seekBack) {
            seekBack = back
            seekBackText = back.toString()
        }
        if (forward != seekForward) {
            seekForward = forward
            seekForwardText = forward.toString()
        }
    }

    /** [seekPressed] is -1 for back, 1 for forward, else 0; the seek buttons draw only when [seeks]. */
    fun draw(
        canvas: Canvas,
        style: Int,
        look: OverlayLook,
        rects: TransportRects,
        playing: Boolean,
        pressed: ActionId?,
        seekPressed: Int,
        seeks: Boolean,
    ) {
        when (style) {
            else -> style1(canvas, look, rects, playing, pressed, seekPressed, seeks)
        }
    }

    private fun style1(
        canvas: Canvas,
        look: OverlayLook,
        rects: TransportRects,
        playing: Boolean,
        pressed: ActionId?,
        seekPressed: Int,
        seeks: Boolean,
    ) {
        if (seeks && look.shows(OverlayPart.SEEK_BACK)) drawSeek(canvas, rects.seekBack, true, seekPressed < 0)
        if (seeks && look.shows(OverlayPart.SEEK_FORWARD)) {
            drawSeek(canvas, rects.seekForward, false, seekPressed > 0)
        }
        val skipRadius = kit.dp(Space.TOUCH) / 2
        val prev = rects.previous
        if (look.shows(OverlayPart.PREVIOUS)) {
            if (pressed == ActionId.PREVIOUS_TRACK) kit.pressDisc(canvas, prev.centerX(), prev.centerY(), skipRadius)
            kit.drawIcon(canvas, kit.skipBackIcon, prev.centerX(), prev.centerY(), kit.transportPx(SKIP_DP))
        }
        val next = rects.next
        if (look.shows(OverlayPart.NEXT)) {
            if (pressed == ActionId.NEXT_TRACK) kit.pressDisc(canvas, next.centerX(), next.centerY(), skipRadius)
            kit.drawIcon(canvas, kit.skipForwardIcon, next.centerX(), next.centerY(), kit.transportPx(SKIP_DP))
        }
        val cx = rects.play.centerX()
        val cy = rects.play.centerY()
        val radius = kit.transportPx(ControlSurface.PLAY_DP) / 2
        canvas.drawCircle(cx, cy, radius, playPaint)
        if (pressed == ActionId.PLAY_PAUSE) kit.pressDisc(canvas, cx, cy, radius)
        // On the accent disc in its own on-accent colour: a pause while playing, else a play.
        kit.drawIcon(canvas, if (playing) kit.pauseIcon else kit.playIcon, cx, cy, kit.transportPx(PLAY_ICON_DP))
    }

    /** One seek button: the refresh arrow (turned anticlockwise when [back]) with its seconds inside the circle. */
    private fun drawSeek(
        canvas: Canvas,
        hit: RectF,
        back: Boolean,
        pressed: Boolean,
    ) {
        val cx = hit.centerX()
        val cy = hit.centerY()
        if (pressed) kit.pressDisc(canvas, cx, cy, kit.dp(Space.TOUCH) / 2)
        val text = if (back) seekBackText else seekForwardText
        if (back) {
            canvas.save()
            canvas.scale(-1f, 1f, cx, cy)
            kit.drawIcon(canvas, kit.seekIcon, cx, cy, kit.transportPx(SEEK_DP))
            canvas.restore()
        } else {
            kit.drawIcon(canvas, kit.seekIcon, cx, cy, kit.transportPx(SEEK_DP))
        }
        // Three digits take a smaller size, so the number stays inside the circle.
        seekPaint.textSize = kit.transportPx(if (text.length > 2) SEEK_TEXT3_DP else SEEK_TEXT_DP)
        canvas.drawText(text, cx, cy - (seekPaint.ascent() + seekPaint.descent()) / 2, seekPaint)
    }

    companion object {
        /** The play disc's glow: how soft, how far down it falls, and how strong. */
        private const val PLAY_GLOW_DP = 14f
        private const val PLAY_GLOW_DROP_DP = 6f
        private const val PLAY_GLOW_ALPHA = 0.35f

        /** A skip arrow, and a seek button's arrow; [PieceGeometry.transportBox] reads both. */
        const val SKIP_DP = 24f
        const val SEEK_DP = 34f

        /** A seek button's number's size inside it, for two digits and for three. */
        private const val SEEK_TEXT_DP = 10f
        private const val SEEK_TEXT3_DP = 7.5f
        private const val PLAY_ICON_DP = 24f
    }
}
