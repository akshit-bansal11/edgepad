package me.akshitbansal.edgepad.surface

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.util.TypedValue
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.blob.MediaIconStore

/**
 * What the two media overlays draw with: the colours, the icons decoded once, the paints and the two sizes. The
 * style classes read it; [SurfacePainter] owns it. Nothing here allocates while drawing.
 */
internal class MediaKit(
    context: Context,
    val ink: Int,
    val accent: Int,
    val dim: Int,
    val faint: Int,
    val onAccent: Int,
    dark: Boolean,
    nowScale: Float,
    transportScale: Float,
) {
    private val metrics = context.resources.displayMetrics
    val density = metrics.density
    private val logo = AppLogo(context, dark)

    /** The now-playing piece's size and the transport's, each as the owner set it. */
    var nowScale = nowScale
        private set
    var transportScale = transportScale
        private set

    // Text in the dim ink, a step stronger than dim so a caption reads at 4.5:1 on either theme (UX-1, UX-67).
    val readable = SurfacePainter.withAlpha(dim, READABLE_ALPHA)
    val stroke =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(Space.HAIR)
        }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val titlePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.bold
            textSize = sp(TITLE_SP) * nowScale
        }
    val subPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Type.face
            textSize = sp(Type.MICRO) * nowScale
            color = readable
        }
    val skipBackIcon = icon(context, R.drawable.ic_skip_back, ink)
    val skipForwardIcon = icon(context, R.drawable.ic_skip_forward, ink)
    val seekIcon = icon(context, R.drawable.ic_refresh_cw, ink)
    val playIcon = icon(context, R.drawable.ic_play, onAccent)
    val pauseIcon = icon(context, R.drawable.ic_pause, onAccent)

    // The tile toolkit: a style past the first draws in its design tile's units between beginTile and endTile.
    val tText = TextPaint(Paint.ANTI_ALIAS_FLAG)
    val tStroke =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    val tFill = Paint(Paint.ANTI_ALIAS_FLAG)
    val path = Path()
    val rect = RectF()

    /** New sizes for the two pieces; the text paints follow, the icons are kept. */
    fun setScales(
        now: Float,
        transport: Float,
    ) {
        nowScale = now
        transportScale = transport
        titlePaint.textSize = sp(TITLE_SP) * now
        subPaint.textSize = sp(Type.MICRO) * now
    }

    fun dp(value: Float): Float = value * density

    /** A now-playing dp, at that piece's size. */
    fun nowPx(value: Float): Float = value * density * nowScale

    /** A transport dp, at that piece's size. */
    fun transportPx(value: Float): Float = value * density * transportScale

    fun drawIcon(
        canvas: Canvas,
        icon: Drawable,
        cx: Float,
        cy: Float,
        size: Float,
    ) {
        val half = (size / 2).toInt()
        icon.setBounds(cx.toInt() - half, cy.toInt() - half, cx.toInt() + half, cy.toInt() + half)
        icon.draw(canvas)
    }

    /** The playing [app]'s logo in a [size] box centred on ([cx], [cy]), else the laptop's icon or the artwork. */
    fun drawLogo(
        canvas: Canvas,
        app: String,
        cx: Float,
        cy: Float,
        size: Float,
        icons: MediaIconStore<Bitmap>,
    ) {
        logo.draw(canvas, app, cx, cy, size, ink, icons.forApp(app), icons.get(MediaIconStore.ARTWORK))
    }

    /** The pressed state of a button: a fill step drawn while the finger is down, no animation (UX-28). */
    fun pressDisc(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
    ) {
        fill.color = faint
        canvas.drawCircle(cx, cy, radius, fill)
    }

    /** Saves [canvas] and maps [bounds] onto [box], centre on centre, at one uniform scale, which it returns. */
    fun beginTile(
        canvas: Canvas,
        box: RectF,
        bounds: TileBounds,
    ): Float {
        val scale = box.width() / bounds.width
        canvas.save()
        canvas.translate(box.centerX(), box.centerY())
        canvas.scale(scale, scale)
        canvas.translate(-bounds.centreX, -bounds.centreY)
        return scale
    }

    fun endTile(canvas: Canvas) {
        canvas.restore()
    }

    /** Draws [s] with [tText] at [size] tile units, shrunk evenly when it is wider than [maxWidth] tile units. */
    fun fitText(
        canvas: Canvas,
        s: String,
        x: Float,
        y: Float,
        size: Float,
        maxWidth: Float,
        face: Typeface,
        color: Int,
        align: Paint.Align,
    ) = fitDraw(canvas, tText, s, x, y, size, maxWidth, face, color, align)

    private fun sp(value: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, metrics)

    private companion object {
        const val READABLE_ALPHA = 0.74f
        const val TITLE_SP = 15f

        fun icon(
            context: Context,
            id: Int,
            color: Int,
        ): Drawable = checkNotNull(context.getDrawable(id)).mutate().apply { setTint(color) }
    }
}
