package me.akshitbansal.edgepad.screens

import android.graphics.drawable.InsetDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space

/**
 * How many macros one page shows and how that many are laid out. The grid of a page is worked out from the first, so
 * every page has the same tiles; the macros past it continue on further pages.
 */
internal object MacroGrid {
    /** Chips per line: seven at most (Auto and six grids), which do not fit one line at a readable size. */
    private const val CHIPS_PER_LINE = 4

    /** Half a pill's height: 48 dp of target less 4 dp above and below. */
    private const val PILL_RADIUS = 20f

    fun build(
        ui: Ui,
        settings: Settings,
        label: CharSequence,
    ): View {
        val min = Settings.MIN_MACROS_PER_PAGE
        val layout = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        fillLayout(ui, settings, layout)
        return LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                ui.slider(
                    label,
                    Settings.MAX_MACROS_PER_PAGE - min,
                    settings.macrosPerPage - min,
                    { step -> (step + min).toString() },
                    Tiles.PER_PAGE,
                ) { step ->
                    settings.macrosPerPage = step + min
                    fillLayout(ui, settings, layout)
                },
            )
            addView(layout)
        }
    }

    /**
     * Fills [layout] with Auto and a chip for each grid the current page size offers, wrapped over lines. The
     * chosen row count is kept only while it is still offered, else Auto shows as chosen; the stored value is
     * left alone, so sliding back to a size that offers it again brings the grid back.
     */
    private fun fillLayout(
        ui: Ui,
        settings: Settings,
        layout: LinearLayout,
    ) {
        layout.removeAllViews()
        val choices = DeckLayout.choices(settings.macrosPerPage)
        val chosen = settings.macroRows.takeIf { rows -> choices.any { it.first == rows } } ?: Settings.AUTO_MACRO_ROWS
        val auto = Triple<Int, String, String?>(Settings.AUTO_MACRO_ROWS, ui.string(R.string.macros_layout_auto), null)
        val options =
            listOf(auto) +
                choices.map { (rows, columns) ->
                    Triple(
                        rows,
                        ui.string(R.string.macros_layout_grid, rows, columns),
                        ui.string(R.string.macros_layout_grid_description, rows, columns),
                    )
                }
        options.chunked(CHIPS_PER_LINE).forEach { line ->
            val row = LinearLayout(ui.context).apply { orientation = LinearLayout.HORIZONTAL }
            for ((rows, label, description) in line) {
                val chip =
                    ui.chip(label) {
                        settings.macroRows = rows
                        fillLayout(ui, settings, layout)
                    }
                chip.contentDescription = description ?: label
                chip.isSelected = rows == chosen
                ui.fillChip(chip, false, rows == chosen)
                // A taller pill than a chip's own, so the rows stand 8 dp apart and each keeps its 48 dp target.
                val inset = ui.dp(Space.XS)
                val fill = if (rows == chosen) ui.palette.accent else ui.palette.faint
                chip.background = InsetDrawable(ui.rounded(fill, PILL_RADIUS), 0, inset, 0, inset)
                chip.setPadding(ui.dp(Space.S), 0, ui.dp(Space.S), 0)
                row.addView(
                    chip,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (row.childCount > 0) marginStart = ui.dp(Space.S)
                    },
                )
            }
            // Short last line: spacers keep its chips the width of the others instead of stretching them.
            repeat(CHIPS_PER_LINE - line.size) {
                row.addView(
                    View(ui.context),
                    LinearLayout.LayoutParams(0, 0, 1f).apply { marginStart = ui.dp(Space.S) },
                )
            }
            layout.addView(row)
        }
    }
}
