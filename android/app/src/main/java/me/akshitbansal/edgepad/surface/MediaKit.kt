package me.akshitbansal.edgepad.surface

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.util.TypedValue
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type

/**
 * What the two media overlays draw with: the colours, the paints and the two sizes. The
 * style classes read it; [SurfacePainter] owns it. Nothing here allocates while drawing.
 */
internal class MediaKit(
    context: Context,
    val ink: Int,
    accent: Int,
    val dim: Int,
    val faint: Int,
    val onAccent: Int,
    dark: Boolean,
    nowScale: Float,
    transportScale: Float,
) : TileKit(context, accent) {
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

    /**
     * The track's [art] in a [size] box centred on ([cx], [cy]), rounded by [corner], else [app]'s logo or the laptop's
     * [appIcon] for it.
     */
    fun drawLogo(
        canvas: Canvas,
        app: String,
        cx: Float,
        cy: Float,
        size: Float,
        appIcon: Bitmap?,
        art: Bitmap?,
        corner: Float,
    ) {
        logo.draw(canvas, app, cx, cy, size, ink, appIcon, art, corner)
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

    private fun sp(value: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, metrics)

    private companion object {
        const val READABLE_ALPHA = 0.74f
        const val TITLE_SP = 15f
    }
}
