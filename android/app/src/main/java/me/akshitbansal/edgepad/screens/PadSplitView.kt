package me.akshitbansal.edgepad.screens

import android.content.Context
import android.view.View
import android.view.ViewGroup

/** The keyboard with the trackpad beside or under it as [padSplit] says, or alone under [note] when neither fits. */
internal fun padSplitView(
    context: Context,
    keyboard: View,
    pad: View,
    note: View,
    units: Float,
    gap: Int,
): ViewGroup = PadSplitView(context, keyboard, pad, note, units, gap)

private class PadSplitView(
    context: Context,
    private val keyboard: View,
    private val pad: View,
    private val note: View,
    private val units: Float,
    private val gap: Int,
) : ViewGroup(context) {
    /** For layout tools only (lint ViewConstructor); the app always passes its three views. */
    constructor(context: Context) : this(context, View(context), View(context), View(context), 0f, 0)

    private val widestUnits = KeyboardSize.entries.maxOf { layoutFor(it).width }
    private var place = PadPlace.NONE

    init {
        addView(note)
        addView(keyboard)
        addView(pad)
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val density = resources.displayMetrics.density
        val split = padSplit(width / density, height / density, units, widestUnits)
        place = split.place
        when (place) {
            PadPlace.NONE -> {
                note.measure(exactly(width), MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST))
                keyboard.measure(exactly(width), exactly(height - note.measuredHeight))
                pad.measure(exactly(0), exactly(0))
            }

            PadPlace.SIDE -> {
                val board = (split.keyboardWidth * density).toInt()
                note.measure(exactly(0), exactly(0))
                keyboard.measure(exactly(board), exactly(height))
                pad.measure(exactly(width - board - gap), exactly(height - 2 * gap))
            }

            PadPlace.BELOW -> {
                val board = (split.keyboardHeight * density).toInt()
                note.measure(exactly(0), exactly(0))
                keyboard.measure(exactly(width), exactly(board))
                pad.measure(exactly(width - 2 * gap), exactly(height - board - gap))
            }
        }
        setMeasuredDimension(width, height)
    }

    override fun onLayout(
        changed: Boolean,
        l: Int,
        t: Int,
        r: Int,
        b: Int,
    ) {
        val top = if (place == PadPlace.NONE) note.measuredHeight else 0
        note.layout(0, 0, note.measuredWidth, note.measuredHeight)
        keyboard.layout(0, top, keyboard.measuredWidth, top + keyboard.measuredHeight)
        val x = if (place == PadPlace.SIDE) keyboard.measuredWidth else gap
        val y = if (place == PadPlace.BELOW) keyboard.measuredHeight else gap
        pad.layout(x, y, x + pad.measuredWidth, y + pad.measuredHeight)
    }

    private fun exactly(size: Int): Int = MeasureSpec.makeMeasureSpec(maxOf(0, size), MeasureSpec.EXACTLY)
}
