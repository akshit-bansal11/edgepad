package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type

/**
 * What the update brought, as a modal over the surface, shown once after an update. The lines are string resources
 * the release names in [entries]; [onDone] runs when the button is pressed, so the version is noted as seen.
 */
class WhatsNewSheet(
    ui: Ui,
    private val entries: List<Int>,
    private val onDone: () -> Unit,
) : ListSheet(ui, R.string.whats_new_title, reveal = false) {
    override fun fill() {
        list.removeAllViews()
        list.addView(ui.text(ui.string(R.string.whats_new_title), Type.TITLE, ui.palette.ink, face = Type.bold))
        entries.forEach {
            list.addView(
                ui.text(ui.string(it), Type.BODY, ui.palette.ink).apply {
                    setPadding(0, ui.dp(Space.M), 0, 0)
                },
            )
        }
        list.addView(
            ui.button(ui.string(R.string.whats_new_done), Ui.Style.FILLED) {
                onDone()
                dismiss()
            },
        )
    }

    companion object {
        /** This release's lines. */
        val CURRENT = listOf(R.string.dial_simple, R.string.shapes_hold, R.string.controls_hide_media)
    }
}
