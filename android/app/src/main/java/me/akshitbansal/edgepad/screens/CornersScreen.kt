package me.akshitbansal.edgepad.screens

import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.stateDescriptionCompat
import me.akshitbansal.edgepad.surface.CornerSlots
import me.akshitbansal.edgepad.surface.DialKind
import me.akshitbansal.edgepad.surface.DialStyle
import me.akshitbansal.edgepad.surface.Perimeter

/**
 * What each corner of the surface holds: pick a corner, then pick its dial from the list beside or below it.
 * Above both is how the dials lie ([DialStyle]). With All 8, the list is the eight slots instead, two to a corner,
 * one on each edge it joins; Vertical and Horizontal list the four corners, each on the edge its dial takes.
 *
 * Both lists change in place. Until 3.2 every pick rebuilt both, so TalkBack lost its place on each one and
 * started again from the top of the page: picking a corner meant finding the list again, and picking a dial
 * meant finding the corner again.
 */
object CornersScreen {
    private const val ICON_DP = 28f
    private const val ICON_STROKE_DP = 1.5f
    private const val ICON_GAP_DP = 14f

    private val names =
        listOf(
            R.string.corner_top_left,
            R.string.corner_top_right,
            R.string.corner_bottom_right,
            R.string.corner_bottom_left,
        )

    /** The edge each slot sits on ([CornerSlots]), clockwise from the left edge of the top left. */
    private val edges =
        listOf(
            R.string.corner_edge_left,
            R.string.corner_edge_top,
            R.string.corner_edge_top,
            R.string.corner_edge_right,
            R.string.corner_edge_right,
            R.string.corner_edge_bottom,
            R.string.corner_edge_bottom,
            R.string.corner_edge_left,
        )

    /** One corner's row, and the three parts of it that change when another corner is picked. */
    private class Row(
        val view: View,
        val icon: View,
        val name: TextView,
        val value: TextView,
    )

    fun build(
        ui: Ui,
        settings: Settings,
        styleControl: View,
        onBack: () -> Unit,
    ): View {
        val split = settings.splitCorners
        val style = settings.dialStyle
        val count = if (split) Perimeter.SLOTS else Perimeter.CORNERS
        val corners = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        val assign = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        var picked = 0
        val rows = ArrayList<Row>(count)

        // The dial list is the one part rebuilt, and only when the corner it is for changes: it is a list
        // for another corner then, with another heading. A dial picked in it moves its own check.
        fun fillAssign() {
            assign.removeAllViews()
            Column(ui, assign).apply {
                section(ui.string(R.string.corner_assign, titleOf(ui, split, picked)))
                card {
                    add(
                        ui.choices(kinds.map { kindName(ui, it) }, kinds.indexOf(held(settings, split, picked))) { i ->
                            if (split) settings.setSlot(picked, kinds[i]) else settings.setCorner(picked, kinds[i])
                            rows[picked].value.text = kindName(ui, kinds[i])
                        },
                    )
                }
            }
        }

        val dialLength = settings.dialLength
        for (corner in 0 until count) {
            if (corner > 0) corners.addView(ui.hairline(), LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(Space.HAIR))
            val row =
                row(ui, style, corner, kindName(ui, held(settings, split, corner))) {
                    if (picked != corner) {
                        picked = corner
                        rows.forEachIndexed { i, each -> paint(ui, style, i, each, i == picked, dialLength) }
                        fillAssign()
                    }
                }
            rows += row
            corners.addView(row.view)
            paint(ui, style, corner, row, corner == picked, dialLength)
        }
        fillAssign()
        return ui.page(
            ui.bar(ui.string(R.string.corners_title), onBack, backLabel = ui.string(R.string.settings_dials)),
            title = ui.string(R.string.corners_title),
        ) {
            card { add(styleControl) }
            columns(
                {
                    section(ui.string(R.string.corners_pick))
                    card { add(corners) }
                },
                { add(assign) },
            )
        }
    }

    private fun row(
        ui: Ui,
        style: DialStyle,
        corner: Int,
        value: String,
        onPick: () -> Unit,
    ): Row {
        val icon = View(ui.context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        // A slot's edge is its own line under the corner, so every row of eight is the same two lines whatever the
        // language, rather than one name that wraps in some rows and not in others.
        val split = style == DialStyle.ALL
        val title = if (split) ui.string(names[CornerSlots.corner(corner)]) else titleOf(ui, false, corner)
        val name = ui.text(title, Type.BODY, ui.palette.ink)
        val words =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                addView(name)
                if (style != DialStyle.CORNERS) {
                    addView(ui.secondary(ui.string(edges[slotOf(style, corner)]), Type.SMALL, ui.palette.dim))
                }
            }
        val start =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    icon,
                    LinearLayout.LayoutParams(ui.dp(ICON_DP), ui.dp(ICON_DP)).apply { marginEnd = ui.dp(ICON_GAP_DP) },
                )
                addView(words)
            }
        val end =
            ui.secondary(value, Type.VALUE).apply {
                gravity = Gravity.END
                // Wraps within two fifths of the screen rather than being cut where the row runs out.
                maxWidth = ui.context.resources.displayMetrics.widthPixels * 2 / 5
            }
        val view = ui.row(start, end).apply { ui.tappable(this, onPick) }
        return Row(view, icon, name, end)
    }

    /** Shows [row] as the picked corner or not: a bold name, an accent value and mark, and TalkBack's "chosen". */
    private fun paint(
        ui: Ui,
        style: DialStyle,
        corner: Int,
        row: Row,
        picked: Boolean,
        dialLength: Float,
    ) {
        row.view.isSelected = picked
        row.view.stateDescriptionCompat = if (picked) ui.string(R.string.chosen) else null
        row.name.typeface = if (picked) Type.bold else Type.face
        row.value.setTextColor(if (picked) ui.palette.accent else ui.palette.dim)
        row.icon.background = icon(ui, style, corner, picked, dialLength)
    }

    /** A tiny phone outline with the stretch where this row's dial really sits drawn in the accent. */
    private fun icon(
        ui: Ui,
        style: DialStyle,
        index: Int,
        picked: Boolean,
        dialLength: Float,
    ): Drawable {
        val metrics = ui.context.resources.displayMetrics
        val landscape = ui.context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val shortDp = minOf(metrics.widthPixels, metrics.heightPixels) / metrics.density
        val longDp = maxOf(metrics.widthPixels, metrics.heightPixels) / metrics.density
        return CornerMarker(
            outline = if (picked) ui.palette.ink else ui.palette.dim,
            accent = ui.palette.accent,
            corner = if (style == DialStyle.ALL) CornerSlots.corner(index) else index,
            slot = slotOf(style, index),
            stroke = ICON_STROKE_DP * metrics.density,
            landscape = landscape,
            screenWidthDp = if (landscape) longDp else shortDp,
            screenHeightDp = if (landscape) shortDp else longDp,
            halfLengthDp = dialLength,
        )
    }

    /** Which slot row [index] stands for, or [me.akshitbansal.edgepad.surface.Dial.WHOLE] for a whole corner. */
    private fun slotOf(
        style: DialStyle,
        index: Int,
    ): Int = if (style == DialStyle.ALL) index else style.slotFor(index)

    /** The dial in row [index]: a corner's, or a slot's while the corners are split. */
    private fun held(
        settings: Settings,
        split: Boolean,
        index: Int,
    ): DialKind? = if (split) settings.slot(index) else settings.corner(index)

    /** "Top left", or "Top left · left edge" for a slot. */
    private fun titleOf(
        ui: Ui,
        split: Boolean,
        index: Int,
    ): String =
        if (split) {
            ui.string(R.string.corner_slot, ui.string(names[CornerSlots.corner(index)]), ui.string(edges[index]))
        } else {
            ui.string(names[index])
        }

    /** What a dial's place can hold, as the list offers it: nothing first. */
    internal val kinds = listOf<DialKind?>(null) + DialKind.entries

    internal fun kindName(
        ui: Ui,
        kind: DialKind?,
    ): String =
        if (kind == null) {
            ui.string(R.string.corner_off)
        } else {
            // The hub's own word first, so the list matches what is drawn in the corner (UX-41).
            ui.string(R.string.corner_kind_name, ui.string(kind.shortRes), ui.string(kind.nameRes))
        }
}
