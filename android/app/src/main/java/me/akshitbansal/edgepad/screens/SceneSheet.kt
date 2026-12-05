package me.akshitbansal.edgepad.screens

import android.view.Gravity
import android.view.View
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type

/**
 * A held scene chip: Launch all, which opens every macro of the scene on the laptop, and Edit, which opens the scene's
 * tiles to be held and moved. Same card and window as [ClipboardSheet], growing from the chip. Either closes it.
 */
class SceneSheet(
    ui: Ui,
    private val name: String,
    private val onLaunch: () -> Unit,
    private val onEdit: () -> Unit,
) : ListSheet(ui, R.string.macros_scene_launch, reveal = true) {
    override fun fill() {
        list.removeAllViews()
        list.addView(ui.section(name).apply { setPadding(0, 0, 0, ui.dp(Space.S)) })
        list.addView(row(R.drawable.ic_play, R.string.macros_scene_launch, onLaunch))
        list.addView(row(R.drawable.ic_tool_pen, R.string.controls_edit, onEdit))
    }

    private fun row(
        icon: Int,
        label: Int,
        run: () -> Unit,
    ): View =
        ui.text(ui.string(label), Type.VALUE, ui.palette.ink, face = Type.bold).apply {
            gravity = Gravity.CENTER_VERTICAL
            minHeight = ui.dp(Space.ROW)
            val side = ui.dp(Space.L)
            val glyph = checkNotNull(ui.context.getDrawable(icon)).mutate()
            glyph.setTint(ui.palette.ink)
            glyph.setBounds(0, 0, side, side)
            setCompoundDrawablesRelative(glyph, null, null, null)
            compoundDrawablePadding = ui.dp(Space.M)
            ui.tappable(this, Space.TILE_RADIUS) {
                dismiss()
                run()
            }
        }
}
