package me.akshitbansal.edgepad.surface

import android.graphics.Canvas
import android.graphics.RectF
import me.akshitbansal.edgepad.Space

/** The network's styles' content boxes, in design-tile units. Style 1 (index 0) is the classic pair: null. */
object NetworkTiles {
    const val UNIT_DP = 1f

    private val BOUNDS = arrayOfNulls<TileBounds>(Overlay.NETWORK.styles)

    fun bounds(style: Int): TileBounds? = BOUNDS.getOrNull(style)
}

/** Draws the network rates in their chosen style. The upload is amber in every style. */
internal class NetworkStyles(
    private val kit: WidgetKit,
) {
    fun draw(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        style: Int,
        look: OverlayLook,
    ) {
        when (style) {
            else -> style1(canvas, box, slot, look)
        }
    }

    /** The download and the upload that are shown, each an arrow in a small box with its speed, centred in the box. */
    private fun style1(
        canvas: Canvas,
        box: RectF,
        slot: WidgetSlot,
        look: OverlayLook,
    ) {
        val down = look.shows(OverlayPart.DOWNLOAD)
        val up = look.shows(OverlayPart.UPLOAD)
        val gap = if (down && up) kit.dp(Space.L) else 0f
        val first = if (down) kit.cards.rateWidth(slot.primary) else 0f
        val second = if (up) kit.cards.rateWidth(slot.secondary) else 0f
        val left = box.centerX() - (first + gap + second) / 2
        if (down) kit.cards.rate(canvas, left, box.centerY(), false, slot.primary, kit.cardAlpha, true)
        if (up) kit.cards.rate(canvas, left + first + gap, box.centerY(), true, slot.secondary, kit.cardAlpha, true)
    }
}
