package me.akshitbansal.edgepad

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import me.akshitbansal.edgepad.MainActivity.Companion.settingsHub
import me.akshitbansal.edgepad.MainActivity.PageSearch
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.screens.AppearanceScreen
import me.akshitbansal.edgepad.screens.Column
import me.akshitbansal.edgepad.screens.SettingDef
import me.akshitbansal.edgepad.screens.SettingGroup
import me.akshitbansal.edgepad.screens.SettingKey
import me.akshitbansal.edgepad.screens.SettingPage
import me.akshitbansal.edgepad.screens.SettingsCatalogue
import me.akshitbansal.edgepad.screens.SettingsScreen
import me.akshitbansal.edgepad.screens.SettingsSearch
import me.akshitbansal.edgepad.screens.SettingsStatus
import me.akshitbansal.edgepad.screens.Tile
import me.akshitbansal.edgepad.screens.Tiles

// Settings and its pages: the rows, the search, and the ways in from the settings buttons.

/** The groups in the first of the two columns a phone held sideways shows. */
private const val FIRST_COLUMN_GROUPS = 2

/** On a tablet: the groups, and Screens' first rows as a run of their own. */
private const val TABLET_COLUMN_RUNS = 3
private const val SCREENS_ROWS_LEFT = 2

/** Opens [page], the screen's own settings or Settings, at its top; Back returns to that screen. */
internal fun MainActivity.openSettings(
    fromControls: Boolean = false,
    page: Screen = settingsFor(screen),
) {
    if (screen != Screen.SETTINGS) settingsReturn = screen
    ownPage = page.takeIf { it != Screen.SETTINGS }
    settingsFromControls = fromControls
    searches.clear()
    childFrom = null
    settingsHub.forEach { ui.forgetScroll(it.name) }
    goTo(page)
}

/** Settings itself, from the foot of a screen's own page: Back from it still returns to that screen. */
private fun MainActivity.openAllSettings() {
    ownPage = null
    childFrom = null
    searches.clear()
    settingsHub.forEach { ui.forgetScroll(it.name) }
    goTo(Screen.SETTINGS)
}

/** Opens a screen under Settings, its search empty. Back returns to the page of the row or result that opened it. */
internal fun MainActivity.openSettingsPage(target: Screen) {
    childFrom = screen.takeIf { inSettings(it) }
    searches.remove(target)
    goTo(target)
}

private fun pageTile(page: SettingPage): Tile =
    when (page) {
        SettingPage.CONNECTION -> Tiles.CONNECTION
        SettingPage.SHARING -> Tiles.SHARING
        SettingPage.TRACKPAD -> Tiles.TRACKPAD
        SettingPage.DIALS -> Tiles.DIALS
        SettingPage.CORNERS -> Tiles.CORNERS
        SettingPage.DIAL_FEEL -> Tiles.DIAL_FEEL
        SettingPage.WIDGETS -> Tiles.WIDGETS
        SettingPage.CONTROLS -> Tiles.CONTROLS
        SettingPage.KEYBOARD -> Tiles.KEYBOARD
        SettingPage.MACROS -> Tiles.MACROS
        SettingPage.CAPTURE -> Tiles.CAPTURE
        SettingPage.PRESENTER -> Tiles.PRESENTER
        SettingPage.APPEARANCE -> Tiles.APPEARANCE
        SettingPage.ACCESSIBILITY -> Tiles.FEEDBACK
        SettingPage.HELP -> Tiles.GUIDE
        SettingPage.ABOUT -> Tiles.ABOUT
    }

/** The rows of one group: its pages, and the settings that sit on Settings itself, in the group's own order. */
private fun MainActivity.groupRows(
    group: SettingGroup,
    hooks: SettingHooks,
): List<() -> View?> {
    fun page(page: SettingPage): () -> View =
        {
            ui.link(ui.string(page.title), null, { openSettingsPage(screenOf(page)) }, tile = pageTile(page))
        }

    fun setting(key: SettingKey): () -> View? = { settingView(SettingsCatalogue.of(key), hooks) }
    return when (group) {
        SettingGroup.CONNECTION -> {
            listOf(setting(SettingKey.DEVICES), page(SettingPage.CONNECTION), page(SettingPage.SHARING))
        }

        SettingGroup.TOUCH -> {
            listOf(page(SettingPage.TRACKPAD), page(SettingPage.DIALS), setting(SettingKey.PROFILES))
        }

        SettingGroup.SCREENS -> {
            listOf(
                page(SettingPage.CONTROLS),
                page(SettingPage.KEYBOARD),
                setting(SettingKey.GAMEPAD_EDIT),
                page(SettingPage.MACROS),
                page(SettingPage.CAPTURE),
                page(SettingPage.PRESENTER),
            )
        }

        SettingGroup.LOOK -> {
            listOf(setting(SettingKey.WIDGETS), page(SettingPage.APPEARANCE), page(SettingPage.ACCESSIBILITY))
        }

        SettingGroup.HELP -> {
            listOf(page(SettingPage.HELP), setting(SettingKey.DEVELOPER), page(SettingPage.ABOUT))
        }
    }
}

/** The page of Settings: the status, the five groups and the search. */
internal fun MainActivity.settingsRoot(): View {
    settingsDrawn = settingsKey()
    val hooks = SettingHooks()
    val linked =
        manager.laptops.filter { it.connected }.map {
            SettingsScreen.Linked(it.id, it.name, it.kind, it.rtt.median())
        }

    fun groupRun(
        label: String?,
        rows: List<() -> View?>,
    ) = SettingsScreen.Group(label) {
        rows.mapNotNull { it() }.forEachIndexed { i, view ->
            if (i > 0) hairline()
            add(view)
        }
    }

    // A tablet's two columns come out about equally high only with the second starting part way down Screens.
    val tablet = ui.landscape && resources.configuration.smallestScreenWidthDp >= TABLET_DP
    val groups =
        SettingGroup.entries.flatMap { group ->
            val label = ui.string(group.label)
            val rows = groupRows(group, hooks)
            if (tablet && group == SettingGroup.SCREENS) {
                listOf(groupRun(label, rows.take(SCREENS_ROWS_LEFT)), groupRun(null, rows.drop(SCREENS_ROWS_LEFT)))
            } else {
                listOf(groupRun(label, rows))
            }
        }
    return SettingsScreen.build(
        ui,
        ui.string(screenTitle(settingsBack())),
        linked,
        settingsRtt,
        onDevices = this::openDevicesFromSettings,
        groups = groups,
        split = if (tablet) TABLET_COLUMN_RUNS else FIRST_COLUMN_GROUPS,
        search = settingsSearch(Screen.SETTINGS),
    ) { navigateBack() }
}

internal fun MainActivity.openDevicesFromSettings() {
    devicesFromSettings = true
    goTo(Screen.PAIRING)
}

/** The number of distinct laptops the phone knows, counted over the rows Devices shows. */
internal fun MainActivity.knownLaptopCount(): Int {
    val addresses = saved.map { it.btAddress }
    val laptops = bonded().filter { isComputer(it) || it.address in addresses }
    // Only a remembered or live row counts: a bonded or found sighting alone is not a known laptop.
    return deviceRows(laptops).count { it.saved != null || it.laptops.isNotEmpty() }
}

/** The number of laptops the phone knows, for the Devices row. */
internal fun MainActivity.laptopCount(): String? =
    SettingsStatus.count(knownLaptopCount())?.let {
        resources.getQuantityString(R.plurals.settings_laptops_count, it, it)
    }

/** The search of the page [at]; [onStale] draws that page's rows again once a result may have changed one. */
private fun MainActivity.settingsSearch(
    at: Screen,
    onStale: (SettingPage) -> Unit = {},
): SettingsScreen.Search {
    val state = searches.getOrPut(at) { PageSearch() }
    val page = SettingPage.entries.firstOrNull { screenOf(it) == at }
    // Both made at the first search and dropped with the page.
    var index: List<SettingsSearch.Entry<SettingDef>>? = null
    val built = HashMap<SettingDef, View?>()
    val hooks = SettingHooks()

    fun entries(): List<SettingsSearch.Entry<SettingDef>> =
        index ?: SettingsCatalogue
            .all()
            .map { def ->
                val words =
                    listOfNotNull(def.page?.title, def.group.label) + SettingsCatalogue.holds(def)
                SettingsSearch.Entry(def, settingName(def), words.joinToString(" ") { ui.string(it) })
            }.also { index = it }

    fun results(
        query: String,
        all: Boolean = state.all,
    ): List<View> =
        SettingsSearch
            .find(query, SettingsSearch.scoped(entries(), page, all) { it.page })
            .mapNotNull { def ->
                val control = built.getOrPut(def) { settingView(def, hooks) } ?: return@mapNotNull null
                (control.parent as? ViewGroup)?.removeView(control)
                resultCard(def, control)
            }

    return SettingsScreen.Search(
        state.query,
        onQuery = { state.query = it },
        results = { results(it) },
        left = state.left,
        onLeft = { state.left = it },
        onCleared = {
            if (page != null && built.keys.any { it.page == page }) onStale(page)
            built.clear()
        },
        scope =
            page?.let {
                SettingsScreen.Scope(
                    all = state.all,
                    onAll = { state.all = it },
                    inAll = { query -> results(query, all = true).size },
                )
            },
    )
}

/** Controls that do not show the setting's name themselves, so a result writes it over them. */
private val UNNAMED =
    setOf(SettingKey.KEY_LAYOUT, SettingKey.CONTROL_COLOUR, SettingKey.BACKGROUND, SettingKey.PATTERN)

/** Rows that share a card with others, so their line stands under the row itself and not under the card. */
private val NOTED_IN_CARD = setOf(SettingKey.CLIPBOARD, SettingKey.TEXT_BOX)

/** A search result: the setting's own control, over its place, which opens its page. */
private fun MainActivity.resultCard(
    def: SettingDef,
    control: View,
): View {
    val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    Column(ui, holder).card(Space.M) {
        if (def.key in UNNAMED) add(AppearanceScreen.header(ui, settingName(def)))
        add(control)
        val page = def.page
        val group = ui.string(def.group.label)
        val place =
            SettingsSearch.place(page?.let { ui.string(it.title) }, group) { title, under ->
                ui.string(R.string.settings_status_join, title, under)
            }
        val line =
            ui.secondary(place, Type.SMALL, if (page == null) ui.palette.dim else ui.palette.accent).apply {
                minimumHeight = ui.dp(Space.TOUCH)
                gravity = Gravity.CENTER_VERTICAL
            }
        if (page != null) ui.tappable(line) { openSettingsPage(screenOf(page)) }
        hairline()
        add(line)
    }
    return holder
}

/** A page's settings, in its cards, each with its header and the lines under it. */
internal fun MainActivity.settingCards(
    column: Column,
    page: SettingPage,
    hooks: SettingHooks,
) {
    SettingsCatalogue.on(page).groupBy { it.card }.entries.forEachIndexed { at, (_, defs) ->
        val shown = defs.mapNotNull { def -> settingView(def, hooks)?.let { def to it } }
        if (shown.isEmpty()) return@forEachIndexed
        val head = defs.firstNotNullOfOrNull { it.head }
        if (head != null) column.section(ui.string(head))
        column.card(if (head == null && at > 0) Space.XL else 0f) {
            shown.forEachIndexed { i, (def, view) ->
                if (i > 0) hairline()
                add(view)
                def.note?.takeIf { def.key in NOTED_IN_CARD }?.let {
                    add(ui.secondary(ui.string(it)).apply { setPadding(0, 0, 0, ui.dp(Space.S)) })
                }
            }
        }
        shown
            .filter { it.first.key !in NOTED_IN_CARD }
            .mapNotNull { it.first.note }
            .forEach { column.footnote(ui.string(it)) }
    }
}

/** A plain page of Settings: the search over its name and cards. */
internal fun MainActivity.settingsPage(page: SettingPage): View =
    searchedPage(page, ui.string(page.title)) { settingCards(this, page, SettingHooks()) }

/** Appearance: the same cards, with the preview of the trackpad's look over its three. */
internal fun MainActivity.appearancePage(): View =
    searchedPage(SettingPage.APPEARANCE, ui.string(R.string.settings_appearance)) {
        val preview = AppearanceScreen.Preview(this@appearancePage, settings)
        add(AppearanceScreen.previewPanel(ui, preview), Space.M)
        add(View(ui.context), height = ui.dp(Space.M))
        settingCards(this, SettingPage.APPEARANCE, SettingHooks(preview = preview))
    }

private fun MainActivity.searchedPage(
    page: SettingPage,
    title: CharSequence,
    fill: Column.() -> Unit,
): View {
    val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    fun draw() {
        Column(ui, list).apply {
            fill()
            if (offersAllSettings(screenOf(page), ownPage)) {
                card(Space.XL) { add(ui.link(ui.string(R.string.settings_all), null, { openAllSettings() })) }
            }
        }
    }
    draw()
    val bar = ui.bar("", { navigateBack() }, backLabel = ui.string(R.string.settings_system))
    val search =
        settingsSearch(screenOf(page)) {
            list.removeAllViews()
            draw()
        }
    return SettingsScreen.searched(ui, bar, title, list, search)
}

/** The setting's name. The string that names a dial takes its name, so it is not read through [Ui.string]. */
internal fun MainActivity.settingName(def: SettingDef): String =
    def.name({ getString(it) }, { id, dial -> getString(id, dial) })
