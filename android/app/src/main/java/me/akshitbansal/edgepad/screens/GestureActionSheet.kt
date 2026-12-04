package me.akshitbansal.edgepad.screens

import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.surface.Gesture
import me.akshitbansal.edgepad.surface.GestureAction

/** The [actions] whose name in [names] contains [query], ignoring case and outer spaces; all when blank. */
internal fun matchingActions(
    actions: List<GestureAction>,
    names: Map<GestureAction, String>,
    query: String,
): List<GestureAction> {
    val needle = query.trim()
    if (needle.isEmpty()) return actions
    return actions.filter { names.getValue(it).contains(needle, ignoreCase = true) }
}

/**
 * What a gesture should do, as a modal over the page: a search field over the [actions] that match it, the current
 * one checked. Picking one saves it, closes the sheet and calls [onPicked].
 */
class GestureActionSheet(
    ui: Ui,
    private val settings: Settings,
    private val actions: List<GestureAction>,
    private val onPicked: () -> Unit,
) : ListSheet(ui, R.string.gestures_pick_title, reveal = true) {
    private val names = actions.associateWith { ui.string(it.nameRes) }
    private var gesture: Gesture = Gesture.THREE_TAP

    fun show(
        owner: View,
        gesture: Gesture,
    ) {
        this.gesture = gesture
        show(owner)
    }

    override fun fill() {
        list.removeAllViews()
        list.addView(ui.section(ui.string(gesture.nameRes)).apply { setPadding(0, 0, 0, ui.dp(Space.S)) })
        val results = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }

        fun render(query: String) {
            results.removeAllViews()
            val shown = matchingActions(actions, names, query)
            if (shown.isEmpty()) {
                results.addView(
                    ui.secondary(ui.string(R.string.gestures_no_match), Type.VALUE).apply {
                        setPadding(0, ui.dp(Space.M), 0, ui.dp(Space.M))
                    },
                )
                return
            }
            val current = shown.indexOf(settings.gesture(gesture))
            results.addView(
                ui.choices(shown.map { names.getValue(it) }, current) { pick ->
                    settings.setGesture(gesture, shown[pick])
                    dismiss()
                    onPicked()
                },
            )
        }
        val search =
            EditText(ui.context).apply {
                setSingleLine()
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                // Sideways, a keyboard left to itself takes the whole screen with its own text box, hiding the results.
                imeOptions =
                    EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
                hint = ui.string(R.string.gestures_search_hint)
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                background = ui.rounded(ui.palette.faint, Space.CARD_RADIUS)
                typeface = Type.face
                setTextSize(TypedValue.COMPLEX_UNIT_SP, Type.BODY)
                setTextColor(ui.palette.ink)
                setHintTextColor(ui.palette.dim)
                minimumHeight = ui.dp(Space.TOUCH)
                setPaddingRelative(ui.dp(Space.M), 0, ui.dp(Space.M), 0)
                onEdited { text -> render(text?.toString().orEmpty()) }
            }
        list.addView(search, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        list.addView(results)
        render("")
    }
}
