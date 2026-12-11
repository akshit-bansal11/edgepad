package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.surface.Dial
import me.akshitbansal.edgepad.surface.Perimeter
import me.akshitbansal.edgepad.surface.RulerPainter

/**
 * A live corner of the control surface, drawn with the same painter at the length and height the sliders
 * hold, so a slide shows its effect at once, at the laptop's real volume once it has said what that is. At true size
 * while it fits the box; a longer ruler is drawn scaled down, so the whole of it is always seen.
 */
class DialPreview(
    context: Context,
    settings: Settings,
    level: Float = SAMPLE_LEVEL,
) : View(context) {
    /** Android lint requires a (Context) constructor on every custom View; nothing inflates this one. */
    constructor(context: Context) : this(context, Settings(context), SAMPLE_LEVEL)

    /** The volume shown. A report from the laptop after the page opened sets it, and only the preview redraws. */
    var level: Float = level
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val palette = Palette.of(context)
    private val label = context.getString(R.string.dial_volume_short)
    private val painter =
        RulerPainter(resources.displayMetrics, settings.dialLength, settings.dialHeight)
    private val unitsPerDp = Dial.BASE_UNITS_PER_DP * settings.sensitivity
    private var perimeter = Perimeter(1f, 1f, 1f)
    private var scale = 1f
    private val pt = FloatArray(4)
    private val border =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = Space.HAIR * density
            color = palette.line
        }

    init {
        contentDescription = context.getString(R.string.dial_preview_description)
    }

    fun show(
        lengthDp: Float,
        height: Float,
    ) {
        painter.halfLengthDp = lengthDp
        painter.height = height
        fit()
        invalidate()
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        fit()
    }

    /**
     * The box stands in for the phone's top-left corner; when the ruler and its label need more, the drawing
     * shrinks to fit. Its marks give way in the bend exactly as they do on the surface, so no mark crosses.
     */
    private fun fit() {
        if (width == 0 || height == 0) return
        val need = (painter.halfLengthDp + FIT_PAD_DP) * density
        // Clear of the card's rounded corner, which would otherwise cut the ruler's first marks off.
        val room = minOf(width, height) - INSET_DP * density
        scale = minOf(1f, room / need)
        perimeter = Perimeter((width - inset()) / scale, (height - inset()) / scale, BEND_DP * density)
    }

    private fun inset() = INSET_DP * density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(palette.background)
        // Rounded like the card that clips it, so the frame reaches the corners instead of being cut off by them.
        val corner = Space.PANEL_RADIUS * density - border.strokeWidth / 2
        canvas.drawRoundRect(
            border.strokeWidth / 2,
            border.strokeWidth / 2,
            width - border.strokeWidth / 2,
            height - border.strokeWidth / 2,
            corner,
            corner,
            border,
        )
        canvas.save()
        canvas.translate(inset(), inset())
        canvas.scale(scale, scale)
        painter.draw(
            canvas,
            perimeter,
            perimeter.lengthAt(0f),
            painter.halfLengthDp * density,
            painter.halfLengthDp * density,
            level / unitsPerDp,
            Dial.MAX_LEVEL / unitsPerDp,
            false,
            palette.ink,
            palette.accent,
            palette.dim,
            label,
            level.toInt().toString(),
            pt,
        )
        canvas.restore()
    }

    companion object {
        /** Finds the open preview, so a volume report can reach it. */
        const val TAG = "dial-preview"

        /** A typical display's own rounding, which a tall dial widens. */
        private const val BEND_DP = 24f
        private const val FIT_PAD_DP = 48f
        private const val INSET_DP = 16f

        /** What it shows before a laptop has said what its volume is. */
        const val SAMPLE_LEVEL = 50f
    }
}
