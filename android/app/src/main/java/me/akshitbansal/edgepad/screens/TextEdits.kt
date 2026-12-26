package me.akshitbansal.edgepad.screens

import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

/**
 * Runs [action] with the field's text after every edit. The app has no androidx core-ktx, whose
 * `doAfterTextChanged` this stands in for, and every field here only cares about the text once it has changed.
 */
fun TextView.onEdited(action: (Editable?) -> Unit) {
    addTextChangedListener(
        object : TextWatcher {
            override fun beforeTextChanged(
                text: CharSequence?,
                start: Int,
                count: Int,
                after: Int,
            ) = Unit

            override fun onTextChanged(
                text: CharSequence?,
                start: Int,
                before: Int,
                count: Int,
            ) = Unit

            override fun afterTextChanged(text: Editable?) = action(text)
        },
    )
}

/**
 * Has the keyboard's own action key press [button], under its name. Sideways the keyboard takes the whole screen and
 * shows the field with that key beside it, while the box's button is behind it.
 */
fun EditText.submitsWith(button: Button) {
    imeOptions = imeOptions or EditorInfo.IME_ACTION_DONE
    setImeActionLabel(button.text, EditorInfo.IME_ACTION_DONE)
    setOnEditorActionListener { _, action, _ ->
        val done = action == EditorInfo.IME_ACTION_DONE
        if (done && button.isEnabled) button.performClick()
        done
    }
}
