package me.akshitbansal.edgepad.screens

import android.view.ViewGroup
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type

/**
 * What the update brought, as a modal over the surface, shown once after an update. The lines are string resources
 * the release names in [entries]; the owner notes the version as seen when it opens the sheet.
 */
class WhatsNewSheet(
    ui: Ui,
    private val entries: List<Int>,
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
            ui.button(ui.string(R.string.whats_new_done), Ui.Style.FILLED) { dismiss() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ui.dp(Space.L)
            },
        )
    }

    companion object {
        /** The version [CURRENT] describes. A release that does not update the lines shows no sheet, not old news. */
        const val FOR_VERSION = "6.0.0"

        /** [FOR_VERSION]'s lines. */
        val CURRENT =
            listOf(
                R.string.whats_new_600_screens,
                R.string.whats_new_600_webcam,
                R.string.whats_new_600_gamepads,
                R.string.whats_new_600_transfers,
                R.string.whats_new_600_settings,
            )
    }
}
