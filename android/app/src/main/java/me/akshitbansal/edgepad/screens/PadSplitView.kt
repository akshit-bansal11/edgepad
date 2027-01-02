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

/** A keyboard that does not fill all it is given: it says how tall it would stand. */
internal interface KeysHeight {
    /** Whether the parent has already given it exactly its height. */
    var fills: Boolean

    fun wanted(
        width: Int,
        room: Int,
    ): Int
}

/** The least a trackpad under the keys is left with. */
private const val PAD_UNDER_LEAST_DP = 160f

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
    private var padTop = 0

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
        val keys = keyboard as? KeysHeight
        keys?.fills = split.place == PadPlace.BELOW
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
                val tall = keys?.wanted(board, height) ?: height
                pad.measure(exactly(width - board - gap), exactly(tall - 2 * gap))
                padTop = height - tall + gap
            }

            PadPlace.BELOW -> {
                // The height the keys leave is the trackpad's.
                val most = height - (PAD_UNDER_LEAST_DP * density).toInt()
                val half = (split.keyboardHeight * density).toInt()
                val board = keys?.wanted(width, maxOf(half, most)) ?: half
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
        val y = if (place == PadPlace.BELOW) keyboard.measuredHeight else padTop
        pad.layout(x, y, x + pad.measuredWidth, y + pad.measuredHeight)
    }

    private fun exactly(size: Int): Int = MeasureSpec.makeMeasureSpec(maxOf(0, size), MeasureSpec.EXACTLY)
}
