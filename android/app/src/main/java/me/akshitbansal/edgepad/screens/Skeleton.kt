package me.akshitbansal.edgepad.screens

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import me.akshitbansal.edgepad.Space

/**
 * UX-D15: [count] placeholder rows for a list that is on its way, each a tile and a line of text the size of a real
 * row ([rowDp] tall, [tileDp] square), with the hairlines between rows a real list has. Static shapes: no shimmer,
 * no animator, no timer, so waiting costs the phone nothing. Hidden from a screen reader, which has the words.
 */
internal fun Ui.skeletonRows(
    count: Int,
    rowDp: Float,
    tileDp: Float,
): LinearLayout =
    LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        repeat(count) { i ->
            if (i > 0) addView(hairline(), ViewGroup.LayoutParams.MATCH_PARENT, dp(Space.HAIR))
            addView(skeletonRow(i, rowDp, tileDp))
        }
    }

private fun Ui.skeletonRow(
    index: Int,
    rowDp: Float,
    tileDp: Float,
): LinearLayout =
    LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(rowDp)
        val tile = View(context).apply { background = rounded(palette.faint, Space.TILE_RADIUS) }
        addView(tile, LinearLayout.LayoutParams(dp(tileDp), dp(tileDp)).apply { marginEnd = dp(Space.M) })
        // Lines of different lengths, so the rows read as names and not as a pattern.
        val bar = View(context).apply { background = rounded(palette.faint, BAR_RADIUS_DP) }
        addView(bar, LinearLayout.LayoutParams(dp(BAR_DP[index % BAR_DP.size]), dp(BAR_HEIGHT_DP)))
    }

/**
 * UX-D15: a macro grid on its way: [count] still tiles in [columns], each [height] tall with a square of [icon] where
 * the picture goes and, when [line] is not 0, a bar where the name goes. The same cells as [Deck] draws, so nothing
 * moves when the real tiles arrive.
 */
internal fun Ui.skeletonTiles(
    count: Int,
    columns: Int,
    height: Int,
    icon: Int,
    line: Int,
): LinearLayout =
    LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val gap = dp(Space.S)
        (0 until count).chunked(columns).forEachIndexed { at, tiles ->
            val row = LinearLayout(context)
            // A short last row is centred under the others, its tiles the same width, as the grid's is.
            val missing = columns - tiles.size
            val edge = missing * gap / 2

            fun spacer(start: Int) =
                row.addView(View(context), LinearLayout.LayoutParams(0, 0, missing / 2f).apply { marginStart = start })
            if (missing > 0) spacer(0)
            tiles.forEachIndexed { column, tile ->
                row.addView(
                    skeletonTile(tile, icon, line),
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        marginStart = if (column == 0) edge else gap
                    },
                )
            }
            if (missing > 0) spacer(edge)
            addView(
                row,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height).apply {
                    if (at > 0) topMargin = gap
                },
            )
        }
    }

private fun Ui.skeletonTile(
    index: Int,
    icon: Int,
    line: Int,
): LinearLayout =
    LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        val picture = View(context).apply { background = rounded(palette.faint, Space.TILE_RADIUS) }
        addView(picture, LinearLayout.LayoutParams(icon, icon))
        if (line == 0) return@apply
        val bar = View(context).apply { background = rounded(palette.faint, BAR_RADIUS_DP) }
        val height = minOf(line, dp(BAR_HEIGHT_DP))
        addView(
            bar,
            LinearLayout.LayoutParams(minOf(icon, dp(BAR_DP[index % BAR_DP.size] / 2)), height).apply {
                topMargin = dp(Space.XS) + (line - height) / 2
                bottomMargin = (line - height) / 2
            },
        )
    }

private val BAR_DP = floatArrayOf(150f, 110f, 170f, 130f)
private const val BAR_HEIGHT_DP = 12f
private const val BAR_RADIUS_DP = 6f
