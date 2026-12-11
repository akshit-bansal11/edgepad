package me.akshitbansal.edgepad.surface

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.drawable.Drawable
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.protocol.ActionId
import kotlin.math.roundToInt

/**
 * Where the transport's hit rects fall, as pure arithmetic so a layout editor can place the same pieces the
 * surface does and a test can pin them. [out] takes play, previous and next, then with [transport]'s seek the seek
 * back and seek forward buttons, each as left, top, right, bottom.
 */
object PieceGeometry {
    const val TRANSPORT_RECTS = 20

    /** Where each button of [TransportTiles.centres]' order lands in a transport's [TRANSPORT_RECTS] floats. */
    private val SLOT = intArrayOf(12, 4, 0, 8, 16)
    private const val PLAY_BUTTON = 2

    /**
     * The transport's hit rects in [style]; a button [hidden] hides gets an empty rect, so it takes no tap. Play is
     * never hidden.
     */
    fun transport(
        w: Float,
        h: Float,
        tx: Float,
        ty: Float,
        density: Float,
        mediaScale: Float,
        touchDp: Float,
        out: FloatArray,
        seek: Boolean = false,
        style: Int = 0,
        hidden: Int = 0,
    ) {
        val touch = touchDp * density / 2
        val cx = tx * w
        val cy = ty * h
        val centres = TransportTiles.centres(style, if (seek) hidden else hidden or TransportTiles.SEEK_BITS)
        if (centres == null) {
            val play = maxOf(ControlSurface.PLAY_DP * density * mediaScale / 2, touch)
            val gap = maxOf(ControlSurface.SKIP_GAP_DP * density * mediaScale, play + touch)
            rect(out, 0, cx - play, cy - play, cx + play, cy + play)
            rect(out, 4, cx - gap - touch, cy - touch, cx - gap + touch, cy + touch)
            rect(out, 8, cx + gap - touch, cy - touch, cx + gap + touch, cy + touch)
            if (seek) {
                val far = gap + touch * 2
                rect(out, 12, cx - far - touch, cy - touch, cx - far + touch, cy + touch)
                rect(out, 16, cx + far - touch, cy - touch, cx + far + touch, cy + touch)
            }
        } else {
            val unit = TransportTiles.UNIT_DP * density * mediaScale
            val play = maxOf(TransportTiles.playRadius(style) * unit, touch)
            for (i in 0 until TransportTiles.BUTTONS) {
                if (!seek && (i == 0 || i == TransportTiles.BUTTONS - 1)) continue
                val half = if (i == PLAY_BUTTON) play else touch
                val x = cx + centres[i * 2] * unit
                val y = cy + centres[i * 2 + 1] * unit
                rect(out, SLOT[i], x - half, y - half, x + half, y + half)
            }
        }
        val parts = Overlay.TRANSPORT.hideable
        for (i in parts.indices) {
            val part = parts[i]
            if (OverlayRules.shows(Overlay.TRANSPORT, hidden, part)) continue
            val at =
                when (part) {
                    OverlayPart.SEEK_BACK -> SLOT[0]
                    OverlayPart.PREVIOUS -> SLOT[1]
                    OverlayPart.NEXT -> SLOT[3]
                    else -> SLOT[4]
                }
            rect(out, at, 0f, 0f, 0f, 0f)
        }
    }

    /**
     * The transport's drawn box centred at ([tx], [ty]) as left, top, right, bottom in [out]: the style's tile when
     * it has one, else the first style's buttons as drawn, with no touch inflation (seek buttons too when [seek]).
     */
    fun transportBox(
        w: Float,
        h: Float,
        tx: Float,
        ty: Float,
        density: Float,
        mediaScale: Float,
        touchDp: Float,
        out: FloatArray,
        seek: Boolean = false,
        style: Int = 0,
        hidden: Int = 0,
    ) {
        val bounds = TransportTiles.bounds(style, if (seek) hidden else hidden or TransportTiles.SEEK_BITS)
        val px = density * mediaScale
        val halfW: Float
        val halfH: Float
        if (bounds != null) {
            halfW = bounds.width * TransportTiles.UNIT_DP * px / 2
            halfH = bounds.height * TransportTiles.UNIT_DP * px / 2
        } else {
            val touch = touchDp * density / 2
            val play = maxOf(ControlSurface.PLAY_DP * px / 2, touch)
            val gap = maxOf(ControlSurface.SKIP_GAP_DP * px, play + touch)
            halfW =
                if (seek) {
                    gap + touch * 2 + TransportStyles.SEEK_DP * px / 2
                } else {
                    gap + TransportStyles.SKIP_DP * px / 2
                }
            halfH = ControlSurface.PLAY_DP * px / 2
        }
        rect(out, 0, tx * w - halfW, ty * h - halfH, tx * w + halfW, ty * h + halfH)
    }

    /** The now-playing piece's nominal box centred at fractions [nx], [ny], as left, top, right, bottom in [out]. */
    fun nowPlaying(
        w: Float,
        h: Float,
        nx: Float,
        ny: Float,
        density: Float,
        mediaScale: Float,
        out: FloatArray,
    ) {
        val px = density * mediaScale
        val halfW = (ControlSurface.NOW_PLAYING_WIDTH_DP / 2 + NowPlayingTiles.ARROW_SIDE) * px
        val halfH = ControlSurface.NOW_PLAYING_HEIGHT_DP * px / 2
        rect(out, 0, nx * w - halfW, ny * h - halfH, nx * w + halfW, ny * h + halfH)
    }

    /** The now-playing piece's box in [style]'s tile, with [hidden] parts, in [layout] at [fontSize]. */
    fun nowPlayingStyled(
        w: Float,
        h: Float,
        nx: Float,
        ny: Float,
        density: Float,
        mediaScale: Float,
        style: Int,
        out: FloatArray,
        hidden: Int = 0,
        layout: OverlayLayout = OverlayCatalogue.defaultLayout(Overlay.NOW_PLAYING, style),
        fontSize: Float = 1f,
    ) {
        val bounds = NowPlayingTiles.bounds(style, hidden, layout, fontSize)
        val unit = NowPlayingTiles.UNIT_DP * density * mediaScale
        val halfW = bounds.width * unit / 2
        val halfH = bounds.height * unit / 2
        rect(out, 0, nx * w - halfW, ny * h - halfH, nx * w + halfW, ny * h + halfH)
    }

    private fun rect(
        out: FloatArray,
        at: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        out[at] = left
        out[at + 1] = top
        out[at + 2] = right
        out[at + 3] = bottom
    }
}

/**
 * Everything the surface paints that is not the finger, the trackpad's own hints or the widgets: the now-playing
 * piece, the media transport, the dials' rulers, the top buttons and the battery strip. [ControlSurface] and the
 * layout editors call the same methods with a Canvas and what to show, so a preview is the real drawing.
 *
 * Every Paint, Drawable and tint is made here once; the draw methods allocate nothing. Touch handling is not here.
 */
class SurfacePainter(
    context: Context,
    private val ink: Int,
    private val accent: Int,
    dim: Int,
    private val faint: Int,
    onAccent: Int,
    dark: Boolean,
    nowScale: Float,
    transportScale: Float,
    private val ruler: RulerPainter,
) {
    private val kit = MediaKit(context, ink, accent, dim, faint, onAccent, dark, nowScale, transportScale)
    private val nowPlaying = NowPlayingStyles(kit)
    private val transport = TransportStyles(kit)
    private val nowData = NowPlayingData()
    private val besideData = NowPlayingData()
    private val transportRects = TransportRects()

    /** Public so the surface can measure and cut its lines with the paints they are drawn in. */
    val titlePaint = kit.titlePaint
    val subPaint = kit.subPaint
    private val lockTint = withAlpha(accent, LOCK_TINT_ALPHA)
    private val lockIconOn = icon(context, R.drawable.ic_lock, accent)

    /** New sizes for the two media pieces, so an editor resizes them live; the icons stay decoded. */
    fun setScales(
        now: Float,
        transport: Float,
    ) {
        kit.setScales(now, transport)
        this.transport.rescale()
    }

    /**
     * The piece that says what is playing in [look]'s style and parts: logo (or an empty frame), the two text lines
     * and, unless a dial scrubs, the progress line with its thumb at [fraction]. The content slides [shift] px inside
     * the card for a swipe or a switch, with the [beside] player's card a card's width away on the side it uncovers.
     * An arrow at each side points each way another player is open.
     */
    fun drawNowPlaying(
        canvas: Canvas,
        box: RectF,
        app: String,
        titleLine: String,
        subLine: String,
        scrubOnADial: Boolean,
        scrubbing: Boolean,
        fraction: Float,
        art: Bitmap?,
        appIcon: Bitmap?,
        titleSize: Float = 0f,
        look: OverlayLook,
        shift: Float = 0f,
        hasPrevious: Boolean = false,
        hasNext: Boolean = false,
        beside: CardFace? = null,
        besideArt: Bitmap? = null,
    ) {
        nowData.shift = shift
        nowData.hasPrevious = hasPrevious
        nowData.hasNext = hasNext
        nowData.app = app
        nowData.titleLine = titleLine
        nowData.subLine = subLine
        nowData.titleSize = titleSize
        nowData.fraction = fraction
        nowData.scrubbing = scrubbing
        nowData.noProgress = scrubOnADial
        nowData.art = art
        nowData.appIcon = appIcon
        nowData.beside =
            beside?.let {
                // Its own words and pictures at the start of its line, laid out as this card is so the two line up.
                besideData.app = it.app
                besideData.titleLine = it.titleLine
                besideData.subLine = it.subLine
                besideData.titleSize = it.titleSize
                besideData.fraction = 0f
                besideData.scrubbing = false
                besideData.noProgress = scrubOnADial
                besideData.art = besideArt
                besideData.appIcon = it.appIcon
                besideData
            }
        nowPlaying.draw(canvas, box, look, nowData)
    }

    /** Seek back and forward's seconds, as the numbers drawn in their arrows; cut once, here, not while drawing. */
    fun setSeekSeconds(
        back: Int,
        forward: Int,
    ) {
        transport.setSeekSeconds(back, forward)
    }

    /**
     * Seek back, previous, play or pause, next, seek forward, in [look]'s style, without the buttons it hides;
     * [pressed] is the one whose button is held, if any. The seek buttons draw only when their rects are given;
     * [seekPressed] is -1 for back, 1 for forward, else 0.
     */
    fun drawTransport(
        canvas: Canvas,
        prevHit: RectF,
        playHit: RectF,
        nextHit: RectF,
        playing: Boolean,
        pressed: ActionId?,
        seekBackHit: RectF? = null,
        seekForwardHit: RectF? = null,
        seekPressed: Int = 0,
        look: OverlayLook,
    ) {
        val rects = transportRects
        rects.play.set(playHit)
        rects.previous.set(prevHit)
        rects.next.set(nextHit)
        val seeks = seekBackHit != null && seekForwardHit != null
        if (seekBackHit != null) rects.seekBack.set(seekBackHit) else rects.seekBack.setEmpty()
        if (seekForwardHit != null) rects.seekForward.set(seekForwardHit) else rects.seekForward.setEmpty()
        transport.draw(canvas, look.style, look, rects, playing, pressed, seekPressed, seeks)
    }

    /** One top button: its press disc, the lit lock's tint with the accent copy of the lock icon, or [icon]. */
    fun drawTopButton(
        canvas: Canvas,
        hit: RectF,
        icon: Drawable,
        pressed: Boolean,
        lockLit: Boolean,
    ) {
        val cx = hit.centerX()
        val cy = hit.centerY()
        if (pressed) kit.pressDisc(canvas, cx, cy, kit.dp(LOCK_TINT_DP) / 2)
        if (lockLit) {
            kit.fill.color = lockTint
            canvas.drawCircle(cx, cy, kit.dp(LOCK_TINT_DP) / 2, kit.fill)
        }
        drawIcon(canvas, if (lockLit) lockIconOn else icon, cx, cy, kit.dp(ICON_DP))
    }

    /** The battery strip, and a round-rect press fill over it while a finger is on it. */
    fun drawBatteryStrip(
        canvas: Canvas,
        strip: BatteryStrip,
        pressed: Boolean,
    ) {
        strip.draw(canvas)
        if (pressed) {
            val radius = strip.hit.height() / 2
            kit.fill.color = faint
            canvas.drawRoundRect(strip.hit, radius, radius, kit.fill)
        }
    }

    /** One dial's ruler, label and value, in the painter's colours. [scratch] is the caller's four-float buffer. */
    fun drawDial(
        canvas: Canvas,
        perimeter: Perimeter,
        dial: Dial,
        centre: Float,
        after: Float,
        before: Float,
        valueText: String,
        scratch: FloatArray,
        outputName: String?,
        outputIcon: Drawable?,
    ) {
        ruler.draw(
            canvas,
            perimeter,
            centre,
            after,
            before,
            dial.rulerDp,
            if (dial.control != null) dial.rulerLengthDp else null,
            dial.armed,
            ink,
            accent,
            kit.readable,
            dial.label,
            valueText,
            scratch,
            if (dial.kind == DialKind.VOLUME) outputName else null,
            outputIcon,
            dial.sign < 0,
        )
    }

    fun drawIcon(
        canvas: Canvas,
        icon: Drawable,
        cx: Float,
        cy: Float,
        size: Float,
    ) {
        kit.drawIcon(canvas, icon, cx, cy, size)
    }

    companion object {
        private const val MAX_ALPHA = 255
        private const val ALPHA_SHIFT = 24

        /** The lit lock's round tint. */
        private const val LOCK_TINT_DP = 44f
        private const val LOCK_TINT_ALPHA = 0.16f
        private const val ICON_DP = 24f

        /** [color] with its alpha replaced by [fraction] of opaque. */
        fun withAlpha(
            color: Int,
            fraction: Float,
        ): Int = color and RGB_MASK or ((fraction * MAX_ALPHA).roundToInt() shl ALPHA_SHIFT)

        private fun icon(
            context: Context,
            id: Int,
            color: Int,
        ): Drawable = checkNotNull(context.getDrawable(id)).mutate().apply { setTint(color) }
    }
}
