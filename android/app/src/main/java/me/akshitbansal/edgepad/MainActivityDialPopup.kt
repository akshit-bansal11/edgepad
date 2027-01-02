package me.akshitbansal.edgepad

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.screens.CornersScreen
import me.akshitbansal.edgepad.screens.DialFeelScreen
import me.akshitbansal.edgepad.screens.choices
import me.akshitbansal.edgepad.screens.openOver
import me.akshitbansal.edgepad.screens.slider
import me.akshitbansal.edgepad.surface.DialKind
import me.akshitbansal.edgepad.surface.setDialHeight

// The popup a held dial opens: what it can be, its own height, and taking it off.

private const val WIDTH_DP = 232f

/** In from both edges of its corner: past the corner's marks and number at their tallest. */
private const val CLEAR_DP = 96f

/** The popup for the dial at [index] of the surface, beside its corner and clear of it. */
internal fun MainActivity.openDialPopup(index: Int) {
    val pad = surface ?: return
    val dial = pad.dials.getOrNull(index) ?: return
    pad.perimeter.point(pad.centres[index], pad.pt)
    val left = pad.pt[0] < pad.width / 2
    val top = pad.pt[1] < pad.height / 2
    val corner = dial.corner
    val slot = dial.slot
    // An app's profile names the corners' dials: a pick here would change the default, which the profile hides.
    val profiled = !settings.splitCorners && settings.activeProfile?.corners != null
    val column = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
    val dialog = dialDialog(left, top, ui.string(dial.kind.nameRes), column)
    if (profiled) {
        column.addView(ui.secondary(ui.string(R.string.dial_popup_profile)))
    } else {
        val current = ui.secondary(CornersScreen.kindName(ui, dial.kind), Type.VALUE)
        val controls = ui.row(ui.text(ui.string(R.string.controls_title), Type.BODY, ui.palette.ink), current)
        ui.tappable(controls) {
            // The list takes the popup over, under the same title.
            column.removeViews(1, column.childCount - 1)
            val kinds = CornersScreen.kinds
            column.addView(
                ui.choices(kinds.map { CornersScreen.kindName(ui, it) }, kinds.indexOf(dial.kind)) { i ->
                    dialog.dismiss()
                    putDial(corner, slot, kinds[i])
                },
            )
        }
        column.addView(controls)
    }
    val range = DialFeelScreen.heightRange
    column.addView(
        ui.slider(
            ui.string(R.string.dial_popup_height),
            range.steps,
            range.stepOf(pad.heights[index]),
            { step -> ui.string(R.string.multiplier_value, range.valueAt(step)) },
        ) { step -> pad.setDialHeight(index, range.valueAt(step)) },
    )
    if (profiled) return
    val remove = ui.text(ui.string(R.string.dial_popup_remove), Type.BODY, ui.palette.danger)
    remove.gravity = Gravity.CENTER_VERTICAL
    remove.minHeight = ui.dp(Space.TOUCH)
    ui.tappable(remove) {
        dialog.dismiss()
        putDial(corner, slot, null)
        dialRemoved(left, top, ui.string(dial.kind.nameRes)) { putDial(corner, slot, dial.kind) }
    }
    column.addView(remove)
}

/** Stores [kind] in the dial's place and draws the surface again with it. */
private fun MainActivity.putDial(
    corner: Int,
    slot: Int,
    kind: DialKind?,
) {
    if (settings.splitCorners) settings.setSlot(slot, kind) else settings.setCorner(corner, kind)
    goTo(Screen.SURFACE)
}

/** Says where a removed dial is added again, with Undo. */
private fun MainActivity.dialRemoved(
    left: Boolean,
    top: Boolean,
    name: String,
    onUndo: () -> Unit,
) {
    val path =
        listOf(R.string.settings_title, R.string.settings_dials, R.string.corners_title)
            .joinToString(" > ") { ui.string(it) }
    val column = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
    val dialog = dialDialog(left, top, name, column)
    column.addView(ui.secondary(ui.string(R.string.dial_popup_removed, path)))
    val undo = ui.text(ui.string(R.string.annotate_undo), Type.BODY, ui.palette.accent)
    undo.gravity = Gravity.CENTER_VERTICAL
    undo.minHeight = ui.dp(Space.TOUCH)
    ui.tappable(undo) {
        dialog.dismiss()
        onUndo()
    }
    column.addView(undo)
}

/** A small card in from the corner [left] and [top] name, headed [title]; the surface behind it is not dimmed. */
@SuppressLint("RtlHardcoded") // Physical edges: the surface is never mirrored.
private fun MainActivity.dialDialog(
    left: Boolean,
    top: Boolean,
    title: String,
    column: LinearLayout,
): AlertDialog {
    val owner = checkNotNull(surface)
    val pad = ui.dp(Space.L)
    column.setPadding(pad, pad, pad, ui.dp(Space.S))
    column.addView(ui.text(title, Type.BODY, ui.palette.ink, face = Type.bold))
    val scroll = ScrollView(ui.context).apply { addView(column) }
    val dialog = AlertDialog.Builder(ui.context).setView(scroll).openOver(owner, grow = false)
    dialog.window?.apply {
        setTitle(title)
        clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setBackgroundDrawable(ui.rounded(ui.palette.card, Space.PANEL_RADIUS))
        setGravity((if (top) Gravity.TOP else Gravity.BOTTOM) or (if (left) Gravity.LEFT else Gravity.RIGHT))
        attributes =
            attributes.apply {
                x = ui.dp(CLEAR_DP)
                y = ui.dp(CLEAR_DP)
            }
        setLayout(ui.dp(WIDTH_DP), ViewGroup.LayoutParams.WRAP_CONTENT)
    }
    return dialog
}
