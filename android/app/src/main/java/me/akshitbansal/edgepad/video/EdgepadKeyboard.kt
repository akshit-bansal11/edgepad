package me.akshitbansal.edgepad.video

import android.content.ComponentName
import android.content.Context
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.screens.Ui
import me.akshitbansal.edgepad.withAppLook

/**
 * Edgepad's own keyboard, below Android 13 only (its manifest switch): with it chosen, what the laptop types goes into
 * the field as a keyboard's would, so Tab, Enter and passwords work. It has no keys. It types only what
 * [LaptopControlService] hands it, after [ControlGate]; of the field it reads only its kind, and it keeps and logs
 * nothing. With no share the laptop may control, it switches back to the keyboard from before.
 */
class EdgepadKeyboard : InputMethodService() {
    // Once for each time there is nothing to do here, so that a refused switch cannot go round.
    private var left = false

    override fun onCreate() {
        super.onCreate()
        live = this
    }

    override fun onDestroy() {
        if (live === this) live = null
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        Type.load(this)
        val ui = Ui(withAppLook())
        return LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(ui.palette.background)
            setPadding(ui.dp(Space.L), ui.dp(Space.XS), ui.dp(Space.L), ui.dp(Space.XS))
            addView(
                ui.secondary(ui.string(R.string.laptop_keyboard_typing)),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(ui.button(ui.string(R.string.laptop_keyboard_switch), Ui.Style.QUIET, ::switchAway))
        }
    }

    // One slim row: never the whole screen with a copy of the field on it.
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(
        info: EditorInfo?,
        restarting: Boolean,
    ) {
        super.onStartInputView(info, restarting)
        leaveIfIdle()
    }

    /** Goes back to the keyboard from before when the laptop has nothing to type with this one. */
    fun leaveIfIdle() {
        if (ShareService.controllable && LaptopControlService.allowed(this)) {
            left = false
            return
        }
        if (left) return
        left = true
        switchAway()
    }

    private fun switchAway() {
        if (!switchToPreviousInputMethod()) getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
    }

    // A window with no text field says TYPE_NULL: a key sent there could press whatever is focused.
    private val field: Boolean
        get() =
            currentInputStarted &&
                (currentInputEditorInfo?.inputType ?: InputType.TYPE_NULL) != InputType.TYPE_NULL

    /** The field to type in, or null when there is none. */
    internal fun editing(): Editing? {
        val to = currentInputConnection ?: return null
        if (!field) return null
        return object : Editing {
            override val imeOptions: Int?
                get() = currentInputEditorInfo?.imeOptions

            override fun commit(text: String) {
                to.commitText(text, 1)
            }

            override fun send(event: KeyEvent) {
                to.sendKeyEvent(event)
            }

            override fun action(id: Int) {
                to.performEditorAction(id)
            }

            override fun menu(id: Int) {
                to.performContextMenuAction(id)
            }
        }
    }

    companion object {
        /** The keyboard while it is the chosen one: Android ends the service when another is picked. */
        @Volatile var live: EdgepadKeyboard? = null
            private set

        /** Android's name for this keyboard. */
        fun id(context: Context): String = ComponentName(context, EdgepadKeyboard::class.java).flattenToShortString()

        /** Turned on in Android's list of keyboards. */
        fun enabled(context: Context): Boolean =
            context
                .getSystemService(InputMethodManager::class.java)
                ?.enabledInputMethodList
                ?.any { it.id == id(context) } == true
    }
}
