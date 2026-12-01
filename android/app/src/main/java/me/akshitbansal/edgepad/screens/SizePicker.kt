package me.akshitbansal.edgepad.screens

import android.app.AlertDialog
import android.view.View
import me.akshitbansal.edgepad.R

/**
 * The size list both layout editors open for a control or a widget: [labels] as one choice each with [current] ticked,
 * a tap on one closing the list and handing its index to [onPick]. The dialog closes with [owner].
 */
internal fun showSizePicker(
    owner: View,
    labels: Array<String>,
    current: Int,
    onPick: (Int) -> Unit,
) {
    AlertDialog
        .Builder(owner.context)
        .setTitle(R.string.gamepad_size)
        .setSingleChoiceItems(labels, current) { dialog, which ->
            dialog.dismiss()
            onPick(which)
        }.showOver(owner)
}
