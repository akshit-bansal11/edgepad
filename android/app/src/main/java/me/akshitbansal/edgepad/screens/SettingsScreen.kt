package me.akshitbansal.edgepad.screens

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.Transport

private const val SEARCH_ICON_DP = 20f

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
        val label: CharSequence,
        val fill: Column.() -> Unit,
    )

    /**
     * The search: [query] is what the field holds as the page is built, [onQuery] hears every edit, and [results]
     * makes a card for each setting that matches. [left] is where the page was when the search began, and [onLeft]
     * hears it, so it outlives a rebuild of the page. [onCleared] is told when the field is emptied again.
     */
    class Search(
        val query: String,
        val onQuery: (String) -> Unit,
        val results: (String) -> List<View>,
        val left: Int,
        val onLeft: (Int) -> Unit,
        val onCleared: () -> Unit = {},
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
                    groups.getOrNull(split)?.takeIf { ui.landscape }?.let {
                        add(ui.section(it.label)).apply {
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
        val page =
            ui.page(bar, title = title) {
                add(searchBox)
                add(count)
                add(found)
                add(list)
            }
        val scroll = page.getChildAt(1) as ScrollView
        // Where the rows were when a search began, so clearing the field brings the page back there.
        var left = search.left
        // A page rebuilt with a search showing already has that position: its own scroll is not the rows'.
        var searching = search.query.isNotBlank()

        fun show(query: String) {
            search.onQuery(query)
            found.removeAllViews()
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
            count.text =
                if (results.isEmpty()) {
                    ui.string(R.string.settings_search_none)
                } else {
                    ui.context.resources.getQuantityString(
                        R.plurals.settings_search_results,
                        results.size,
                        results.size,
                    )
                }
            count.visibility = View.VISIBLE
            scroll.scrollTo(0, 0)
        }

        val match = ViewGroup.LayoutParams.MATCH_PARENT
        searchBox.addView(field(ui, search.query, ::show), match, ViewGroup.LayoutParams.WRAP_CONTENT)
        if (search.query.isNotEmpty()) show(search.query)
        return page
    }

    private fun field(
        ui: Ui,
        query: String,
        onText: (String) -> Unit,
    ): View {
        val field = searchField(ui, ui.string(R.string.settings_search_example), onText)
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
                setPadding(ui.dp(Space.CARD_PAD), 0, ui.dp(Space.CARD_PAD), 0)
                addView(
                    icon,
                    LinearLayout.LayoutParams(ui.dp(SEARCH_ICON_DP), ui.dp(SEARCH_ICON_DP)).apply {
                        marginEnd = ui.dp(Space.M)
                    },
                )
                addView(field, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
        return LinearLayout(ui.context).apply {
            setPadding(0, 0, 0, ui.dp(Space.S))
            val wide = ViewGroup.LayoutParams.MATCH_PARENT
            addView(box, LinearLayout.LayoutParams(wide, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun Column.group(group: Group) {
        section(group.label)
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
