package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.view.View
import me.akshitbansal.edgepad.R

/**
 * One of Edgepad's icons for the plain screens, tinted and centred in its view. It is drawn at the 24 dp its
 * grid was drawn on, so its 20 dp live area lands on the dp grid; drawn smaller, every stroke fell between pixels.
 */
class Glyph(
    context: Context,
    shape: Shape,
    color: Int,
) : View(context) {
    /** Android lint requires a (Context) constructor on every custom View; nothing inflates this one. */
    constructor(context: Context) : this(context, Shape.CHEVRON_RIGHT, 0)

    enum class Shape(
        val icon: Int,
    ) {
        CHEVRON_RIGHT(R.drawable.ic_chevron_right),
        CHEVRON_LEFT(R.drawable.ic_chevron_left),
        GEAR(R.drawable.ic_settings),
        REFRESH(R.drawable.ic_refresh_cw),
        BLUETOOTH(R.drawable.ic_bluetooth),
        OPTIONS(R.drawable.ic_sliders_horizontal),
        CHECK(R.drawable.ic_check),
        LAPTOP(R.drawable.ic_laptop),
        PHONE(R.drawable.ic_smartphone),
        TABLET(R.drawable.ic_tablet),
        KEYBOARD(R.drawable.ic_set_keyboard),
        SCAN_QR(R.drawable.ic_scan_qr_code),
        MIC(R.drawable.ic_mic),
        STOP(R.drawable.ic_stop),
        TRACKPAD(R.drawable.ic_set_trackpad),
        PHONE_CAST(R.drawable.ic_phone_cast),
        PHONE_CAST_OFF(R.drawable.ic_phone_cast_off),
    }

    private val density = resources.displayMetrics.density
    private val icon: Drawable? = context.getDrawable(shape.icon)?.mutate()?.apply { setTint(color) }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        val half = (ICON_DP * density / 2).toInt()
        icon?.setBounds(w / 2 - half, h / 2 - half, w / 2 + half, h / 2 + half)
    }

    // A drawable the view only draws is never told its direction, so an auto-mirrored chevron needs it passed on.
    override fun onRtlPropertiesChanged(layoutDirection: Int) {
        super.onRtlPropertiesChanged(layoutDirection)
        icon?.layoutDirection = layoutDirection
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        icon?.draw(canvas)
    }

    private companion object {
        const val ICON_DP = 24f
    }
}
