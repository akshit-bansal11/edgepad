package me.akshitbansal.edgepad.surface

/**
 * Where a whole corner's label and number go so that they keep clear of the buttons or media row at their end of
 * the screen. Worked out for the left-hand corners; the painter mirrors a right-hand one. Pure, so it is tested.
 */
internal object WholeLabel {
    /**
     * [x] and [y] are where the block is centred now, [number] and [label] their widest widths and [tall] their
     * height, all held. The row spans [rowTop] to [rowBottom] and starts at [rowStart], [gap] short of which the
     * block must end; [marks] is how far in the side ruler's longest mark reaches. The text may shrink to
     * [numberLeast] and [labelLeast] of its size; failing that the block leaves the row, downwards if [down].
     * Writes the centre and the scale into [out]. All in pixels.
     */
    fun place(
        x: Float,
        y: Float,
        number: Float,
        label: Float,
        tall: Float,
        rowStart: Float,
        rowTop: Float,
        rowBottom: Float,
        marks: Float,
        gap: Float,
        numberLeast: Float,
        labelLeast: Float,
        down: Boolean,
        out: FloatArray,
    ) {
        val wide = maxOf(number, label)
        val meets = y + tall / 2 > rowTop - gap && y - tall / 2 < rowBottom + gap
        val end = if (meets) rowStart - gap else Float.MAX_VALUE
        var cx = x
        var cy = y
        var scale = 1f
        if (marks + wide <= end) {
            cx = x.coerceIn(marks + wide / 2, maxOf(marks + wide / 2, end - wide / 2))
        } else {
            val room = end - marks
            val fit = room / wide
            val shrunk = maxOf(number * maxOf(fit, numberLeast), label * maxOf(fit, labelLeast))
            if (fit > 0f && shrunk <= room) {
                scale = fit
                cx = marks + shrunk / 2
            } else {
                cx = maxOf(x, marks + wide / 2)
                cy = if (down) rowBottom + gap + tall / 2 else rowTop - gap - tall / 2
            }
        }
        out[0] = cx
        out[1] = cy
        out[2] = scale
    }
}
