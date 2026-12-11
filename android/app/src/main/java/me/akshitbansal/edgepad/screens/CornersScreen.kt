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
import me.akshitbansal.edgepad.surface.Perimeter

/**
 * What each corner of the surface holds: pick a corner, then pick its dial from the list beside or below it.
 * With corners split, the list is the eight slots instead, two to a corner, one on each edge it joins.
 *
 * Both lists change in place. Until 3.2 every pick rebuilt both, so TalkBack lost its place on each one and
 * started again from the top of the page: picking a corner meant finding the list again, and picking a dial
 * meant finding the corner again.
 */
object CornersScreen {
    private const val ICON_DP = 20f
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
        onChanged: () -> Unit,
        onBack: () -> Unit,
    ): View {
        val split = settings.splitCorners
        val count = if (split) Perimeter.SLOTS else Perimeter.CORNERS
        val corners = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        val assign = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        var picked = 0
        val kinds = listOf<DialKind?>(null) + DialKind.entries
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

        for (corner in 0 until count) {
            if (corner > 0) corners.addView(ui.hairline(), LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(Space.HAIR))
            val row =
                row(ui, split, corner, kindName(ui, held(settings, split, corner))) {
                    if (picked != corner) {
                        picked = corner
                        rows.forEachIndexed { i, each -> paint(ui, split, i, each, i == picked) }
                        fillAssign()
                    }
                }
            rows += row
            corners.addView(row.view)
            paint(ui, split, corner, row, corner == picked)
        }
        fillAssign()
        return ui.page(
            ui.bar(ui.string(R.string.corners_title), onBack, backLabel = ui.string(R.string.settings_dials)),
        ) {
            card {
                add(
                    ui.toggle(ui.string(R.string.corner_split), split, Tiles.SPLIT) {
                        if (it) settings.seedSlotsOnce()
                        settings.splitCorners = it
                        onChanged()
                    },
                )
            }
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
        split: Boolean,
        corner: Int,
        value: String,
        onPick: () -> Unit,
    ): Row {
        val icon = View(ui.context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        // A slot's edge is its own line under the corner, so every row of eight is the same two lines whatever the
        // language, rather than one name that wraps in some rows and not in others.
        val title = if (split) ui.string(names[CornerSlots.corner(corner)]) else titleOf(ui, false, corner)
        val name = ui.text(title, Type.BODY, ui.palette.ink)
        val words =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                addView(name)
                if (split) addView(ui.secondary(ui.string(edges[corner]), Type.SMALL, ui.palette.dim))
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
        split: Boolean,
        corner: Int,
        row: Row,
        picked: Boolean,
    ) {
        row.view.isSelected = picked
        row.view.stateDescriptionCompat = if (picked) ui.string(R.string.chosen) else null
        row.name.typeface = if (picked) Type.bold else Type.face
        row.value.setTextColor(if (picked) ui.palette.accent else ui.palette.dim)
        row.icon.background = icon(ui, split, corner, picked)
    }

    /**
     * A tiny phone outline with the stretch of edge where this row's dial sits in the accent; decoration beside the
     * corner's name. A plain corner's dial sits in the half it inherits when the corners are split.
     */
    private fun icon(
        ui: Ui,
        split: Boolean,
        corner: Int,
        picked: Boolean,
    ): Drawable =
        CornerMarker(
            if (picked) ui.palette.ink else ui.palette.dim,
            ui.palette.accent,
            if (split) corner else CornerSlots.inheritedSlot(corner),
            ICON_STROKE_DP * ui.context.resources.displayMetrics.density,
            ui.context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE,
        )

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

    private fun kindName(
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
