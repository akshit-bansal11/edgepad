package me.akshitbansal.edgepad.screens

import android.view.Gravity
import android.view.View
import android.widget.Toast
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.stateDescriptionCompat

private const val DIMMED_ALPHA = 0.4f

/**
 * What Send sends: files or a folder, a row each, for Android has no one picker for both. A folder needs a laptop that
 * takes folders; without one its row is dimmed and a tap says why.
 */
class SendSheet(
    ui: Ui,
    private val folders: Boolean,
    private val onFiles: () -> Unit,
    private val onFolder: () -> Unit,
) : ListSheet(ui, R.string.share_send, reveal = true) {
    override fun fill() {
        list.removeAllViews()
        list.addView(row(StencilIcon.Kind.SEND, R.string.send_files, null, onFiles))
        val why = if (folders) null else R.string.xfer_folders_need_both
        list.addView(row(StencilIcon.Kind.FOLDER, R.string.send_folder, why, onFolder))
    }

    private fun row(
        icon: StencilIcon.Kind,
        label: Int,
        why: Int?,
        run: () -> Unit,
    ): View =
        ui.text(ui.string(label), Type.BODY, ui.palette.ink, face = Type.bold).apply {
            gravity = Gravity.CENTER_VERTICAL
            minHeight = ui.dp(Space.ROW)
            val side = ui.dp(Space.XL)
            val picture = StencilIcon(icon, ui.palette.ink, ui.palette.accent)
            picture.setBounds(0, 0, side, side)
            setCompoundDrawablesRelative(picture, null, null, null)
            compoundDrawablePadding = ui.dp(Space.M)
            if (why != null) {
                alpha = DIMMED_ALPHA
                stateDescriptionCompat = ui.string(why)
            }
            pressScales(this)
            ui.tappable(this, Space.TILE_RADIUS) {
                if (why != null) {
                    Toast.makeText(ui.context, why, Toast.LENGTH_LONG).show()
                } else {
                    dismiss()
                    run()
                }
            }
        }
}
