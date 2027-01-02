package me.akshitbansal.edgepad.screens

import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.AppCatalogState
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.stateDescriptionCompat

/**
 * The apps the laptop listed, to pick one as a macro: a search field over a row for each app, its icon beside its name.
 * A tap asks "Add this to the laptop?" and only a yes calls [onAdd], which sends the app's token and nothing else, so
 * what the macro launches is the laptop's business and not this screen's.
 *
 * It draws [catalog], which the link fills: [listChanged] when a new list lands and [iconArrived] for each picture
 * after it, since the pictures follow the list and a row is drawn without one until its own arrives. The rows are built
 * once a list and a search only hides the ones it does not match, so typing never builds a view.
 *
 * @param catalog The selected laptop's list. Read on the main thread only, like everything here.
 * @param onAdd The person said yes to adding this app.
 * @param onRefresh Asks the laptop for its list again.
 */
class AppListScreen(
    private val ui: Ui,
    private val laptopName: String,
    private val catalog: AppCatalogState,
    /** AND-B-35: the macro names the laptop last sent, so the rows of apps already added can say so. */
    private val macroNames: () -> List<String>,
    /** TEXT 22: how many macros the laptop keeps; [LaptopState.MACRO_SLOTS] until it says. */
    private val macroCap: () -> Int = { LaptopState.MACRO_SLOTS },
    private val onAdd: (AppCatalogState.App) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
) {
    /** One app's row: [view] holds the row and the hairline above it, [line] is that hairline alone. */
    private class Row(
        val app: AppCatalogState.App,
        val view: View,
        val line: View,
        val picture: ImageView,
    )

    private var rows: List<Row> = emptyList()
    private var query = ""
    private var asked: String? = null
    private val addedNow = mutableSetOf<String>()
    private lateinit var list: LinearLayout
    private lateinit var message: TextView

    val view: View =
        ui.page(
            ui.bar(
                ui.string(R.string.apps_title),
                onBack,
                ui.icon(Glyph.Shape.REFRESH, ui.string(R.string.refresh), onRefresh),
                backLabel = ui.string(R.string.macros_title),
            ),
            title = ui.string(R.string.apps_title),
        ) {
            card { add(searchField(ui, ui.string(R.string.apps_search_hint), ::searched)) }
            list = card(Space.M) {}
            message = body("", Space.L).apply { gravity = Gravity.CENTER }
        }

    init {
        listChanged()
    }

    /** A new list, or none yet: the rows are built again from [catalog], and what the search matches is kept. */
    fun listChanged() {
        list.removeAllViews()
        val names = macroNames()
        val have = names.map { it.lowercase() }.toSet()
        // AND-B: the laptop keeps at most MACRO_SLOTS macros (IMacroRunner.MaxMacros), so a full list adds no more.
        val cap = macroCap()
        val full = names.count { it.isNotEmpty() } >= cap
        rows = catalog.apps.map { row(it, it.name.lowercase() in have || it.token in addedNow, full) }
        rows.forEach { list.addView(it.view) }
        // UX-D15: until the list lands, rows the size of the real ones hold its place.
        val waiting = mutableListOf<View>(message)
        if (!catalog.loaded) {
            val skeleton = ui.skeletonRows(SKELETON_ROWS, Space.ROW, TILE_DP)
            list.addView(skeleton)
            waiting += skeleton
        }
        applyFilter()
        // UX-D42: a quick answer replaces the loading state before it shows.
        waiting.forEach { view ->
            view.alpha = if (catalog.loaded) 1f else 0f
            if (!catalog.loaded) view.postDelayed({ view.alpha = 1f }, LOADING_AFTER_MS)
        }
    }

    /** The laptop took the app the last question was about: its row says Added from now on. */
    fun markAdded() {
        val token = asked ?: return
        addedNow += token
        val at = rows.indexOfFirst { it.app.token == token }
        // A list this app filled changes every other row too, so it is built again.
        if (at < 0 || macroNames().count { it.isNotEmpty() } >= macroCap()) {
            listChanged()
            return
        }
        val fresh = row(rows[at].app, added = true, full = false)
        val place = list.indexOfChild(rows[at].view)
        list.removeViewAt(place)
        list.addView(fresh.view, place)
        rows = rows.toMutableList().also { it[at] = fresh }
        applyFilter()
    }

    /** The picture for the app [token] names has arrived: that row is dressed in it and no other is touched. */
    fun iconArrived(token: String) {
        val row = rows.firstOrNull { it.app.token == token } ?: return
        row.picture.setImageDrawable(iconDrawable(ui, catalog.icon(token)))
    }

    private fun applyFilter() {
        val matching = AppCatalogState.filter(catalog.apps, query).map { it.token }.toSet()
        var first = true
        for (row in rows) {
            val shown = row.app.token in matching
            row.view.visibility = if (shown) View.VISIBLE else View.GONE
            row.line.visibility = if (shown && !first) View.VISIBLE else View.GONE
            if (shown) first = false
        }
        list.visibility = if (matching.isEmpty() && catalog.loaded) View.GONE else View.VISIBLE
        val words =
            when {
                !catalog.loaded -> ui.string(R.string.apps_loading, laptopName)
                catalog.apps.isEmpty() -> ui.string(R.string.apps_none, laptopName)
                matching.isEmpty() -> ui.string(R.string.apps_no_match)
                else -> ""
            }
        message.text = words
        message.visibility = if (words.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun row(
        app: AppCatalogState.App,
        added: Boolean,
        full: Boolean,
    ): Row {
        val picture =
            ImageView(ui.context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                val inset = ui.dp(Space.XS)
                setPadding(inset, inset, inset, inset)
                setImageDrawable(iconDrawable(ui, catalog.icon(app.token)))
            }
        // Until its picture arrives, and for an app that never sends one, a plain tile holds the place.
        val tile =
            FrameLayout(ui.context).apply {
                background = ui.rounded(ui.palette.faint, Space.TILE_RADIUS)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                val match = ViewGroup.LayoutParams.MATCH_PARENT
                addView(picture, FrameLayout.LayoutParams(match, match))
            }
        val name =
            ui.text(app.name, Type.BODY, ui.palette.ink).apply {
                onLayoutSide()
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
        val content =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = ui.dp(Space.ROW)
                val side = ui.dp(TILE_DP)
                addView(tile, LinearLayout.LayoutParams(side, side).apply { marginEnd = ui.dp(Space.M) })
                addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (added) {
                    addView(ui.text(ui.string(R.string.apps_row_added), Type.SMALL, ui.palette.dim))
                    contentDescription = ui.string(R.string.apps_row_added_description, app.name)
                } else if (full) {
                    alpha = FULL_ALPHA
                    contentDescription = app.name
                    stateDescriptionCompat = ui.string(R.string.apps_row_full)
                } else {
                    ui.tappable(this) { confirm(app) }
                }
            }
        val line = ui.hairline()
        val holder =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                addView(line, ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(Space.HAIR))
                addView(content)
            }
        return Row(app, holder, line, picture)
    }

    /** Over the list and not the row: a list that arrives while the question is up rebuilds the rows, and it must stay. */
    private fun confirm(app: AppCatalogState.App) {
        asked = app.token
        ui.confirm(
            list,
            ui.string(R.string.apps_confirm_title, app.name, laptopName),
            ui.string(R.string.apps_confirm_body),
            ui.string(R.string.apps_confirm_action),
            danger = false,
        ) { onAdd(app) }
    }

    private fun searched(text: String) {
        query = text
        applyFilter()
    }

    private companion object {
        const val TILE_DP = 36f
        const val SKELETON_ROWS = 5
        const val FULL_ALPHA = 0.45f
        const val LOADING_AFTER_MS = 300L
    }
}

/**
 * The platform's own search field, bare inside a card: nothing in [Ui] draws one, and the card is its frame. [onText]
 * hears every edit. Shared by the app list and the paged macro list.
 */
internal fun searchField(
    ui: Ui,
    hint: String,
    onText: (String) -> Unit,
): EditText =
    EditText(ui.context).apply {
        setSingleLine()
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        // Sideways, a keyboard left to itself takes the whole screen with its own text box, hiding the results.
        imeOptions =
            EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        this.hint = hint
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        background = null
        // Platform EditText keeps uneven background padding after background = null.
        setPadding(0, 0, 0, 0)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        typeface = Type.face
        setTextSize(TypedValue.COMPLEX_UNIT_SP, Type.BODY)
        setTextColor(ui.palette.ink)
        setHintTextColor(ui.palette.dim)
        minimumHeight = ui.dp(Space.ROW)
        onEdited { text -> onText(text?.toString().orEmpty()) }
    }
