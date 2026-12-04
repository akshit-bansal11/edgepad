package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.Canvas
import android.view.View

/**
 * The overlay side panel's live picture of the held overlay. It draws nothing of its own: [paint] is handed the
 * canvas and this view's width and height, and draws through the same painters the surface uses.
 */
internal class OverlayPreview(
    context: Context,
) : View(context) {
    var paint: ((Canvas, Int, Int) -> Unit)? = null

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        paint?.invoke(canvas, width, height)
    }
}
