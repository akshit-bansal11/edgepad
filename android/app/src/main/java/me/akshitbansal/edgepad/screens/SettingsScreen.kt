package me.akshitbansal.edgepad.screens

import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.Transport

private const val SEARCH_ICON_DP = 20f
private const val SCOPE_MAX_DP = 132f

/** The widest a page of Settings runs, so a switch stays near its name. */
private const val PAGE_MAX_DP = 840f

/**
 * The app's one Settings: a search under its name, what is connected and how well, then the groups, each a
 * card of rows. While there is something in the search field its results take the groups' place. Every settings
 * button in the app opens this page. Sideways, the groups sit in two columns.
 */
object SettingsScreen {
    /** A connected laptop, as the status card lists it. [rttMs] is NaN until the app has measured one. */
    class Linked(
        val id: String,
        val name: String,
        val via: Transport,
        val rttMs: Double,
    )

    /** A group of rows under its [label]. */
    class Group(
        // Null for a run that carries on a group begun in the other column.
        val label: CharSequence?,
        val fill: Column.() -> Unit,
    )

    /**
     * The search: [query] is what the field holds as the page is built, [onQuery] hears every edit, and [results]
     * makes a card for each setting that matches. [left] is where the page was when the search began, and [onLeft]
     * hears it, so it outlives a rebuild of the page. [onCleared] is told when the field is emptied again. [scope]
     * adds the button that switches between this page and all settings; null leaves the main Settings screen searching
     * everything with no button.
     */
    class Search(
        val query: String,
        val onQuery: (String) -> Unit,
        val results: (String) -> List<View>,
        val left: Int,
        val onLeft: (Int) -> Unit,
        val onCleared: () -> Unit = {},
        val scope: Scope? = null,
    )

    /** A page search's scope: [all] starts at false (this page), [onAll] keeps changes, [inAll] counts all matches. */
    class Scope(
        val all: Boolean,
        val onAll: (Boolean) -> Unit,
        val inAll: (String) -> Int,
    )

    /**
     * [backLabel] names the screen the back link returns to. [linked] are the connected laptops. [tags] is filled with
     * each one's detail line, so a measured round trip can be written into it as it arrives, with no polling of its
     * own. Sideways, the first [split] groups take the first column.
     */
    fun build(
        ui: Ui,
        backLabel: String,
        linked: List<Linked>,
        tags: MutableMap<String, TextView>,
        onDevices: () -> Unit,
        groups: List<Group>,
        split: Int,
        search: Search,
        onBack: () -> Unit,
    ): View {
        val list = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        Column(ui, list).apply {
            columns(
                {
                    // Sideways the second column starts with a header: an unseen one here levels the first cards.
                    groups.getOrNull(split)?.label?.takeIf { ui.landscape }?.let {
                        add(ui.section(it)).apply {
                            visibility = View.INVISIBLE
                            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        }
                    }
                    statusCard(linked, tags, onDevices)
                    groups.take(split).forEach { group(it) }
                },
                { groups.drop(split).forEach { group(it) } },
            )
        }
        val bar = ui.bar("", onBack, backLabel = backLabel)
        return searched(ui, bar, ui.string(R.string.settings_system), list, search)
    }

    /** A page of [list] under [title] with the search over it: while the field has text, its results stand there. */
    fun searched(
        ui: Ui,
        bar: View,
        title: CharSequence,
        list: View,
        search: Search,
    ): View {
        val found = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        // Filled below, once the page's scroll, which a search moves, is there.
        val searchBox = LinearLayout(ui.context)
        val count =
            ui.secondary("").apply {
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                setPadding(ui.dp(Space.CARD_PAD), ui.dp(Space.S), ui.dp(Space.CARD_PAD), 0)
                visibility = View.GONE
            }
        val inAll =
            ui.secondary("", Type.SMALL, ui.palette.accent).apply {
                minimumHeight = ui.dp(Space.TOUCH)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(ui.dp(Space.CARD_PAD), 0, ui.dp(Space.CARD_PAD), 0)
                visibility = View.GONE
            }
        val page =
            // A page of Settings is held to a readable width; Settings itself has two columns and uses it all.
            ui.page(bar, title = title, maxWidthDp = PAGE_MAX_DP.takeIf { search.scope != null }) {
                add(searchBox)
                add(count)
                add(inAll)
                add(found)
                add(list)
            }
        val scroll = page.getChildAt(1) as ScrollView
        val scope = search.scope
        var all = scope?.all == true
        var typed = search.query
        // Where the rows were when a search began, so clearing the field brings the page back there.
        var left = search.left
        // A page rebuilt with a search showing already has that position: its own scroll is not the rows'.
        var searching = search.query.isNotBlank()
        var scopeButton: TextView? = null
        var input: EditText? = null

        fun show(query: String) {
            typed = query
            search.onQuery(query)
            found.removeAllViews()
            inAll.visibility = View.GONE
            if (query.isBlank()) {
                count.visibility = View.GONE
                if (!searching) return
                searching = false
                search.onCleared()
                list.visibility = View.VISIBLE
                scroll.post { scroll.scrollTo(0, left) }
                return
            }
            if (!searching) {
                searching = true
                left = scroll.scrollY
                search.onLeft(left)
            }
            list.visibility = View.GONE
            val results = search.results(query)
            results.forEach { found.addView(it) }
            if (results.isEmpty()) {
                count.text = ui.string(R.string.settings_search_none)
                val other = if (scope != null && !all) scope.inAll(query) else 0
                if (other > 0) {
                    inAll.text = ui.context.resources.getQuantityString(R.plurals.settings_search_in_all, other, other)
                    inAll.visibility = View.VISIBLE
                }
            } else {
                count.text =
                    ui.context.resources.getQuantityString(
                        R.plurals.settings_search_results,
                        results.size,
                        results.size,
                    )
            }
            count.visibility = View.VISIBLE
            scroll.scrollTo(0, 0)
        }

        fun setAll(next: Boolean) {
            if (scope == null || all == next) return
            all = next
            scope.onAll(next)
            scopeButton?.let { paintScope(ui, it, next) }
            input?.hint = hintFor(ui, scope, next)
            if (typed.isNotBlank()) show(typed)
        }

        if (scope != null) {
            scopeButton = scopeToggle(ui, all) { setAll(!all) }
            ui.tappable(inAll) { setAll(true) }
        }
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val box = field(ui, search.query, scopeButton, ::show) { input = it.apply { hint = hintFor(ui, scope, all) } }
        searchBox.addView(box, match, ViewGroup.LayoutParams.WRAP_CONTENT)
        if (search.query.isNotEmpty()) show(search.query)
        return page
    }

    /** What the empty field says: examples while it searches every setting, and only then. */
    private fun hintFor(
        ui: Ui,
        scope: Scope?,
        all: Boolean,
    ): String =
        ui.string(
            if (scope != null && !all) R.string.settings_search_this_page else R.string.settings_search_example,
        )

    private fun scopeToggle(
        ui: Ui,
        all: Boolean,
        onTap: () -> Unit,
    ): TextView =
        ui.button("", Ui.Style.QUIET, onTap).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, Type.VALUE)
            minWidth = ui.dp(Space.TOUCH)
            minimumWidth = ui.dp(Space.TOUCH)
            minHeight = ui.dp(Space.TOUCH)
            minimumHeight = ui.dp(Space.TOUCH)
            maxWidth = ui.dp(SCOPE_MAX_DP)
            setPadding(ui.dp(Space.S), ui.dp(Space.XS), ui.dp(Space.S), ui.dp(Space.XS))
            paintScope(ui, this, all)
        }

    private fun paintScope(
        ui: Ui,
        button: TextView,
        all: Boolean,
    ) {
        button.text = ui.string(if (all) R.string.settings_search_scope_all else R.string.settings_search_scope_page)
        button.setTextColor(if (all) ui.palette.accent else ui.palette.dim)
        button.contentDescription =
            ui.string(if (all) R.string.settings_search_scope_all_desc else R.string.settings_search_scope_page_desc)
    }

    private fun field(
        ui: Ui,
        query: String,
        scopeButton: TextView?,
        onText: (String) -> Unit,
        onField: (EditText) -> Unit,
    ): View {
        val field = searchField(ui, "", onText)
        onField(field)
        field.id = View.generateViewId()
        if (query.isNotEmpty()) field.setText(query)
        // The magnifier is the field's label: the placeholder is only an example of what it finds.
        val icon =
            ImageView(ui.context).apply {
                setImageResource(R.drawable.ic_search)
                setColorFilter(ui.palette.dim)
                contentDescription = ui.string(R.string.settings_search_label)
                labelFor = field.id
            }
        val box =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = ui.rounded(ui.palette.card, Space.CARD_RADIUS)
                setPaddingRelative(
                    ui.dp(Space.CARD_PAD),
                    0,
                    ui.dp(if (scopeButton == null) Space.CARD_PAD else Space.XS),
                    0,
                )
                addView(
                    icon,
                    LinearLayout.LayoutParams(ui.dp(SEARCH_ICON_DP), ui.dp(SEARCH_ICON_DP)).apply {
                        marginEnd = ui.dp(Space.M)
                    },
                )
                addView(field, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (scopeButton != null) {
                    addView(
                        scopeButton,
                        LinearLayout
                            .LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply { marginStart = ui.dp(Space.XS) },
                    )
                }
            }
        return LinearLayout(ui.context).apply {
            setPadding(0, 0, 0, ui.dp(Space.S))
            val wide = ViewGroup.LayoutParams.MATCH_PARENT
            addView(box, LinearLayout.LayoutParams(wide, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun Column.group(group: Group) {
        group.label?.let { section(it) }
        card(fill = group.fill)
    }

    /**
     * How a laptop is reached, then the round trip the app measured when there is one: written when the page is built
     * and again each time the link reports a new round trip.
     */
    fun detail(
        ui: Ui,
        via: Transport,
        rttMs: Double,
    ): String {
        val name = ui.string(via.label)
        val rtt = SettingsStatus.measured(rttMs) { ui.string(R.string.device_rtt, it) } ?: return name
        return ui.string(R.string.settings_status_join, name, rtt)
    }

    /**
     * What is connected, first on the page: a line for each laptop with how it is reached and the round trip the app
     * measured, or, with none, a Connect button to Devices. A value is shown only when the app has measured it.
     */
    private fun Column.statusCard(
        linked: List<Linked>,
        tags: MutableMap<String, TextView>,
        onDevices: () -> Unit,
    ) {
        card {
            if (linked.isEmpty()) {
                val connect = ui.chip(ui.string(R.string.settings_status_connect), false, true, onDevices)
                add(ui.laptop(ui.string(R.string.settings_status_none), null, false, connect))
                return@card
            }
            linked.forEachIndexed { i, laptop ->
                if (i > 0) hairline()
                val sub = ui.secondary(detail(ui, laptop.via, laptop.rttMs), Type.SMALL, ui.palette.dim)
                tags[laptop.id] = sub
                val line = ui.laptop(laptop.name, sub, true, null)
                ui.tappable(line, onDevices)
                add(line)
            }
        }
    }
}
