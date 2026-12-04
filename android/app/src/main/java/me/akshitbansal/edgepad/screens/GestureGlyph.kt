package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import me.akshitbansal.edgepad.surface.Gesture
import kotlin.math.cos
import kotlin.math.sin

private const val SIZE_DP = 40f
private const val STROKE_DP = 1.75f
private const val DOT_R = 0.07f
private const val DOT_GAP = 2.8f
private const val RING_R = 0.46f
private const val HEAD_LEN = 0.14f
private const val HEAD_ANGLE = 0.7f

/**
 * A small drawing of a gesture: one dot per finger, a ring round them for a tap and an arrow beside them for a
 * swipe. Left and right are the finger's own direction on the glass, as the recogniser reads them,
 * whatever the layout direction, so nothing here is mirrored in a right-to-left language. The shapes
 * are made once the size is known; drawing only reads them.
 */
class GestureGlyph(
    host: Context,
    private val fingers: Int,
    private val kind: Gesture.Kind,
    ink: Int,
    dim: Int,
) : View(host) {
    /** For layout tools only (lint ViewConstructor); the app always passes its gesture and colours. */
    constructor(host: Context) : this(host, 1, Gesture.Kind.TAP, 0, 0)

    private val dots = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
    private val strokes =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dim
            style = Paint.Style.STROKE
            strokeWidth = STROKE_DP * resources.displayMetrics.density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val arrow = Path()
    private val dotX = FloatArray(fingers)
    private var dotY = 0f
    private var dotR = 0f
    private var ringX = 0f
    private var ringY = 0f
    private var ringR = 0f

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val side = (SIZE_DP * resources.displayMetrics.density).toInt()
        setMeasuredDimension(side, side)
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        val cx = w / 2f
        dotR = w * DOT_R
        val gap = dotR * DOT_GAP
        for (i in 0 until fingers) dotX[i] = cx + (i - (fingers - 1) / 2f) * gap
        arrow.reset()
        ringX = cx
        ringY = h / 2f
        ringR = w * RING_R
        when (kind) {
            Gesture.Kind.TAP -> dotY = h / 2f
            Gesture.Kind.LEFT -> horizontal(w, h, -1f)
            Gesture.Kind.RIGHT -> horizontal(w, h, 1f)
            Gesture.Kind.UP -> vertical(w, h, -1f)
            Gesture.Kind.DOWN -> vertical(w, h, 1f)
        }
    }

    private fun horizontal(
        w: Int,
        h: Int,
        sign: Float,
    ) {
        dotY = h * 0.3f
        val y = h * 0.66f
        shaft(w / 2f - sign * w * 0.34f, y, w / 2f + sign * w * 0.34f, y, sign, 0f)
    }

    private fun vertical(
        w: Int,
        h: Int,
        sign: Float,
    ) {
        // The dots sit at the tail of the arrow, so the arrow runs away from them.
        dotY = h * (0.5f - sign * 0.3f)
        val x = w / 2f
        shaft(x, h * (0.5f - sign * 0.2f), x, h * (0.5f + sign * 0.4f), 0f, sign)
    }

    /** A line from the tail to the tip, then the two barbs back from the tip along the direction (ux, uy). */
    private fun shaft(
        tailX: Float,
        tailY: Float,
        tipX: Float,
        tipY: Float,
        ux: Float,
        uy: Float,
    ) {
        arrow.moveTo(tailX, tailY)
        arrow.lineTo(tipX, tipY)
        val len = width * HEAD_LEN
        for (turn in floatArrayOf(HEAD_ANGLE, -HEAD_ANGLE)) {
            val c = cos(turn)
            val s = sin(turn)
            val bx = -ux
            val by = -uy
            arrow.moveTo(tipX, tipY)
            arrow.lineTo(tipX + len * (bx * c - by * s), tipY + len * (bx * s + by * c))
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (kind == Gesture.Kind.TAP) {
            canvas.drawCircle(ringX, ringY, ringR, strokes)
        } else {
            canvas.drawPath(arrow, strokes)
        }
        for (x in dotX) canvas.drawCircle(x, dotY, dotR, dots)
    }
}
