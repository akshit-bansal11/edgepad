package me.akshitbansal.edgepad.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import me.akshitbansal.edgepad.DIM_ALPHA
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.link.blob.MediaIconStore
import me.akshitbansal.edgepad.phoneIsDark
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.surface.Clock
import me.akshitbansal.edgepad.surface.NowPlayingTiles
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.OverlayLook
import me.akshitbansal.edgepad.surface.RulerPainter
import me.akshitbansal.edgepad.surface.SurfacePainter
import me.akshitbansal.edgepad.surface.TransportTiles
import me.akshitbansal.edgepad.surface.WidgetPainter
import me.akshitbansal.edgepad.withNight
import kotlin.math.sqrt

/**
 * One placed home-screen widget's picture: a rounded card in the app's card colour with [look]'s overlay on it, drawn
 * by the same painters the trackpad uses (Stats, Network and AI through [WidgetPainter.single], Now playing and Media
 * buttons through [SurfacePainter]), into one reused bitmap of at most [MAX_PIXELS]. The clock widget is the
 * launcher's own clock text and has no renderer. With no laptop, or nothing to show, the card says "Not connected".
 *
 * Nothing runs by itself: the hub asks [changed] when the laptop said something, and [render] only when it did. The
 * painters, paints and strings are made on a look, size, theme or data change, never while drawing.
 */
class OverlayBitmapRenderer(
    private val context: Context,
    look: OverlayLook,
) {
    /** The look drawn; a new one rebuilds the painters at the next [render]. */
    var look: OverlayLook = look
        set(value) {
            field = value
            built = false
        }

    private val metrics = context.resources.displayMetrics
    private val density = metrics.density
    private val radius = context.resources.getDimension(R.dimen.widget_corner_radius)
    private val offText = context.getString(R.string.tile_subtitle_off)
    private val nothingPlaying = context.getString(R.string.surface_nothing_playing)
    private val panel = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, Type.SMALL, metrics)
        }

    private var built = false
    private var dark = false
    private var widgets: WidgetPainter? = null
    private var media: SurfacePainter? = null

    private var bitmap: Bitmap? = null
    private val canvas = Canvas()

    // The picture's size in px of the phone's density, which the painters draw in; the canvas scales it to the bitmap.
    private var w = 0f
    private var h = 0f
    private var laidOut = false
    private val card = RectF()
    private var shownOff = ""

    // The media overlays' box and button rects, placed on a layout change.
    private val box = RectF()
    private val boxDp = FloatArray(RECT)
    private val hits = FloatArray(TransportTiles.BUTTONS * RECT)
    private val seekBack = RectF()
    private val previous = RectF()
    private val play = RectF()
    private val next = RectF()
    private val seekForward = RectF()
    private var seeks = false

    // What the picture is made of, so an unchanged one is never drawn again.
    private var drawnOnce = false
    private var connected = false
    private var title = ""
    private var app = ""
    private var playing = false
    private var bucket = -1
    private var duration = 0
    private var art: Bitmap? = null
    private var appIcon: Bitmap? = null
    private var titleLine = ""
    private var played = ""
    private var length = ""
    private var fraction = 0f
    private var hasMedia = false

    /** Whether [state] (null: no laptop linked) would draw a different picture from the last one; takes it if so. */
    fun changed(state: LaptopState?): Boolean {
        build()
        val moved = !drawnOnce || (state != null) != connected
        connected = state != null
        if (state == null) return moved
        val painter = widgets ?: return media(state) or moved
        return painter.update(state) or moved
    }

    /**
     * The picture for a [widthDp] by [heightDp] widget with [state] (null: no laptop linked). The bitmap is the same
     * object every time until the size changes, so a caller hands it on before asking again.
     */
    fun render(
        widthDp: Float,
        heightDp: Float,
        state: LaptopState?,
    ): Bitmap {
        changed(state)
        val px = pxPerDp(widthDp, heightDp, density, MAX_PIXELS)
        val bw = (widthDp * px).toInt().coerceAtLeast(1)
        val bh = (heightDp * px).toInt().coerceAtLeast(1)
        var b = bitmap
        if (b == null || b.width != bw || b.height != bh) {
            b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            bitmap = b
            canvas.setBitmap(b)
            laidOut = false
        }
        val s = px / density
        if (!laidOut) layout(bw / s, bh / s)
        b.eraseColor(Color.TRANSPARENT)
        canvas.save()
        canvas.scale(s, s)
        draw(canvas)
        canvas.restore()
        drawnOnce = true
        return b
    }

    /**
     * The painters for [look] in the phone's current theme, not the app's: the launcher draws the clock widget and
     * every widget's own background in it. Again only when the look or the theme changed.
     */
    private fun build() {
        val nowDark = context.phoneIsDark()
        if (built && nowDark == dark) return
        val themed = context.withNight(nowDark)
        val palette = Palette.of(themed)
        built = true
        dark = nowDark
        laidOut = false
        drawnOnce = false
        Type.load(themed)
        panel.color = palette.card
        label.color = palette.dim
        label.typeface = Type.face
        val l = look
        if (l.overlay.widget != null) {
            widgets = WidgetPainter.single(themed, l, palette.ink, palette.accent, palette.card)
            media = null
        } else {
            widgets = null
            media =
                SurfacePainter(
                    themed,
                    palette.ink,
                    palette.accent,
                    // Ink with DIM_ALPHA, as the surface passes it: the painter's caption replaces that alpha with
                    // its own, where an opaque dim came out fainter than either.
                    palette.ink and RGB_MASK or DIM_ALPHA,
                    palette.faint,
                    palette.onAccent,
                    palette.dark,
                    l.scale,
                    l.scale,
                    RulerPainter(metrics, RULER_HALF_DP, RULER_HEIGHT),
                ).also {
                    val settings = Settings(context)
                    it.setSeekSeconds(settings.seekBack, settings.seekForward)
                    it.judgeOn(intArrayOf(palette.card))
                }
        }
    }

    /** Places the card, the overlay and the "Not connected" line for a [width] by [height] px picture. */
    private fun layout(
        width: Float,
        height: Float,
    ) {
        laidOut = true
        w = width
        h = height
        card.set(0f, 0f, width, height)
        shownOff =
            TextUtils.ellipsize(offText, label, width - 2 * Space.S * density, TextUtils.TruncateAt.END).toString()
        widgets?.layout(width, height)
        val painter = media ?: return
        val unit = placeMedia(look, width / density, height / density, boxDp, hits)
        box.set(boxDp[0] * density, boxDp[1] * density, boxDp[2] * density, boxDp[RECT - 1] * density)
        for (i in hits.indices) hits[i] *= density
        painter.setScales(unit, unit)
        seekBack.set(hits[0], hits[1], hits[2], hits[3])
        previous.set(hits[4], hits[5], hits[6], hits[7])
        play.set(hits[8], hits[9], hits[10], hits[11])
        next.set(hits[12], hits[13], hits[14], hits[15])
        seekForward.set(hits[16], hits[17], hits[18], hits[19])
        seeks = TransportTiles.hasSeek(look.style)
    }

    /** Takes what the media overlays draw from [state]. True when any of it moved. */
    private fun media(state: LaptopState): Boolean {
        val icons = state.mediaIcons
        val nowArt = icons.get(MediaIconStore.ARTWORK)
        val nowIcon = icons.forApp(state.app)
        val nowPlaying = state.flag(ControlId.MEDIA_POSITION)
        // The position moves every second; the picture follows it in steps, not each tick.
        val nowBucket = if (state.duration > 0) state.position / POSITION_STEP_S else -1
        val nowHas = state.app.isNotEmpty() || state.nowPlaying.isNotEmpty()
        val moved =
            title != state.nowPlaying ||
                app != state.app ||
                playing != nowPlaying ||
                bucket != nowBucket ||
                duration != state.duration ||
                art !== nowArt ||
                appIcon !== nowIcon ||
                hasMedia != nowHas
        if (!moved) return false
        title = state.nowPlaying
        app = state.app
        playing = nowPlaying
        bucket = nowBucket
        duration = state.duration
        art = nowArt
        appIcon = nowIcon
        hasMedia = nowHas
        titleLine = title.ifEmpty { nothingPlaying }
        val timed = duration > 0
        played = if (timed) Clock.format(state.position) else ""
        length = if (timed) Clock.format(duration) else ""
        fraction = if (timed) state.position.coerceAtLeast(0).toFloat() / duration else 0f
        return true
    }

    /**
     * No laptop, or nothing for a clock, stats, network or AI overlay to show: the card says "Not connected". A media
     * overlay with a laptop linked is always drawn: with nothing playing it says so, and Media buttons keep their keys.
     */
    private fun blank(): Boolean {
        if (!connected) return true
        val painter = widgets ?: return false
        return painter.blank
    }

    private fun draw(canvas: Canvas) {
        canvas.drawRoundRect(card, radius, radius, panel)
        val painter = widgets
        if (blank()) {
            val y = h / 2 - (label.ascent() + label.descent()) / 2
            canvas.drawText(shownOff, w / 2, y, label)
            return
        }
        if (painter != null) {
            painter.draw(canvas)
            return
        }
        val surface = media ?: return
        if (look.overlay == Overlay.NOW_PLAYING) {
            surface.drawNowPlaying(
                canvas,
                box,
                app,
                titleLine,
                app,
                duration <= 0,
                false,
                fraction,
                art,
                appIcon,
                look = look,
                played = played,
                length = length,
            )
        } else {
            surface.drawTransport(
                canvas,
                previous,
                play,
                next,
                playing,
                if (seeks) seekBack else null,
                if (seeks) seekForward else null,
                look = look,
            )
        }
    }

    companion object {
        /** The most pixels a widget's bitmap holds: 600 KB at four bytes each, well under a RemoteViews' ~1 MB. */
        const val MAX_PIXELS = 150_000

        private const val RECT = 4
        private const val POSITION_STEP_S = 5
        private const val RULER_HALF_DP = 0f
        private const val RULER_HEIGHT = 1f

        /** Bitmap px per dp for a [widthDp] by [heightDp] widget: the phone's [density], less past [max] pixels. */
        internal fun pxPerDp(
            widthDp: Float,
            heightDp: Float,
            density: Float,
            max: Int,
        ): Float {
            val area = widthDp * heightDp
            return if (area <= 0f) density else minOf(density, sqrt(max / area))
        }

        /**
         * Places a media overlay of [look] in a [widthDp] by [heightDp] picture: its tile centred at [look]'s size, or
         * smaller where it would not fit. [box] takes the tile in dp as left, top, right, bottom, [out] the five button
         * rects of [TransportTiles.hitRects] in dp (Media buttons only). Returns the tile's dp per design unit.
         */
        internal fun placeMedia(
            look: OverlayLook,
            widthDp: Float,
            heightDp: Float,
            box: FloatArray,
            out: FloatArray,
        ): Float {
            val transport = look.overlay == Overlay.TRANSPORT
            val tile = if (transport) TransportTiles.bounds(look) else NowPlayingTiles.bounds(look)
            val unit = minOf(look.scale, widthDp / tile.width, heightDp / tile.height)
            val tw = tile.width * unit
            val th = tile.height * unit
            val left = (widthDp - tw) / 2
            val top = (heightDp - th) / 2
            box[0] = left
            box[1] = top
            box[2] = left + tw
            box[RECT - 1] = top + th
            out.fill(0f)
            if (!transport) return unit
            TransportTiles.hitRects(look, tw, th, out)
            for (b in 0 until TransportTiles.BUTTONS) {
                val at = b * RECT
                // A button the look leaves out keeps its empty rect.
                if (out[at] == out[at + 2]) continue
                out[at] += left
                out[at + 1] += top
                out[at + 2] += left
                out[at + 3] += top
            }
            return unit
        }

        /**
         * Media buttons' five tap rects in a [widthDp] by [heightDp] widget, as fractions of it, left, top, right,
         * bottom per button in [TransportTiles.centres]' order (seek back, previous, play, next, seek forward); a
         * button [look] leaves out is all zeros.
         */
        fun tapRects(
            look: OverlayLook,
            widthDp: Float,
            heightDp: Float,
            out: FloatArray,
        ) {
            placeMedia(look, widthDp, heightDp, FloatArray(RECT), out)
            if (widthDp <= 0f || heightDp <= 0f) return
            for (i in out.indices) out[i] /= if (i % 2 == 0) widthDp else heightDp
        }
    }
}
