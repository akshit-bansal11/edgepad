package me.akshitbansal.edgepad.screens

import android.app.AlertDialog
import android.content.Context
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind

/**
 * AND-A-9: the phone's own keyboard, dictation and paste, typed on the laptop as one TEXT frame per 255 bytes.
 * Shared by the keyboard screen and the control surface (#65).
 */
@Suppress("DEPRECATION")
fun askText(
    context: Context,
    owner: View,
    send: (Frame) -> Unit,
    // Why Send cannot go now, or null when it can; with a reason the box stays open and keeps the text.
    blocked: () -> String? = { null },
) {
    val field =
        EditText(context).apply {
            hint = context.getString(R.string.keyboard_type_hint)
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            // Sideways, keep the keyboard beside the dialog instead of replacing it with a full-screen editor.
            imeOptions =
                EditorInfo.IME_ACTION_DONE or
                    EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                    EditorInfo.IME_FLAG_NO_FULLSCREEN
            val pad = (Space.L * resources.displayMetrics.density).toInt()
            setPaddingRelative(paddingStart, pad, paddingEnd, pad)
            // ANDU-13: a half-typed text comes back after a rotation closed the box, which presses neither button.
            setText(TextDraft.text)
            setSelection(text.length)
            onEdited { text ->
                TextDraft.text = text?.toString().orEmpty()
            }
        }
    val row =
        LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            // The dialog title sits at 24dp; subtract the field's own inner inset so the text starts under it.
            val edge = (Space.XL * resources.displayMetrics.density).toInt()
            setPaddingRelative(
                (edge - field.paddingStart).coerceAtLeast(0),
                0,
                (edge - field.paddingEnd).coerceAtLeast(0),
                0,
            )
            addView(field, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (Dictation.available(context)) {
                val side = (Space.TOUCH * resources.displayMetrics.density).toInt()
                val label = context.getString(R.string.keyboard_dictate)
                val mic =
                    Glyph(context, Glyph.Shape.MIC, field.currentTextColor).apply {
                        contentDescription = label
                        tooltipText = label
                        setOnClickListener { _ ->
                            Dictation.start(context) { heard ->
                                field.setText(TextDraft.joined(field.text.toString(), heard))
                                field.setSelection(field.text.length)
                            }
                        }
                    }
                addView(mic, LinearLayout.LayoutParams(side, side))
            }
        }
    val dialog =
        AlertDialog
            .Builder(context)
            .setTitle(R.string.keyboard_type_text)
            .setView(row)
            .setPositiveButton(R.string.keyboard_type_send, null)
            .setNegativeButton(android.R.string.cancel) { _, _ -> TextDraft.text = "" }
            .openOver(owner)
    // Set on the button itself: a listener given to the builder always closes the box.
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val reason = blocked()
        if (reason != null) {
            field.error = reason
            return@setOnClickListener
        }
        TextDraft.text = ""
        TextChunks.split(field.text.toString()).forEach { send(Frame.Text(TextKind.TYPE.id, it)) }
        dialog.dismiss()
    }
    field.submitsWith(dialog.getButton(AlertDialog.BUTTON_POSITIVE))
    dialog.window?.setSoftInputMode(
        WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
            // Keep openOver's resize on Android 10 (see WindowDialogs); setting the state alone clears it.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            } else {
                0
            },
    )
    // The box is only there to be typed in, so it opens with the keyboard up (#65). The window flag's request is an
    // implicit one, which a keyboard running full screen (landscape) refuses: Samsung Keyboard logged
    // "onShowInputRequested: false ... FullscreenMode" (Galaxy M42, 5.4.3). An explicit request works, but only once
    // the dialog's window has focus: asked any earlier, it was cancelled ("servedView != view ... windowFocus=false").
    field.requestFocus()
    val showKeyboard = { context.getSystemService(InputMethodManager::class.java)?.showSoftInput(field, 0) }
    if (field.hasWindowFocus()) {
        showKeyboard()
    } else {
        field.viewTreeObserver.addOnWindowFocusChangeListener(
            object : ViewTreeObserver.OnWindowFocusChangeListener {
                override fun onWindowFocusChanged(hasFocus: Boolean) {
                    if (!hasFocus) return
                    field.viewTreeObserver.removeOnWindowFocusChangeListener(this)
                    field.post { showKeyboard() }
                }
            },
        )
    }
}

/**
 * The mic on the keyboard's top bar: listens first, then opens the Type text box with what was heard filled in. The
 * box is the same as ever, so nothing is sent until the Send press (UX-36).
 */
fun askSpokenText(
    context: Context,
    owner: View,
    send: (Frame) -> Unit,
) {
    Dictation.start(context) { heard ->
        TextDraft.text = TextDraft.joined(TextDraft.text, heard)
        askText(context, owner, send)
    }
}

/** What the Type text box held when it last closed unsent. Process memory only: never stored, never logged. */
internal object TextDraft {
    @Volatile var text: String = ""

    /** Keeps [heard] after what is already there, for the next time the box opens. */
    fun keep(heard: String) {
        text = joined(text, heard)
    }

    /** [added] after what is already typed, one space between. */
    fun joined(
        typed: String,
        added: String,
    ): String = if (typed.isBlank()) added else typed.trimEnd() + " " + added
}
