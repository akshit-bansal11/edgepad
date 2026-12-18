package me.akshitbansal.edgepad.screens

import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.hapticConfirm
import me.akshitbansal.edgepad.link.MacroFolder
import me.akshitbansal.edgepad.link.MacroInfo
import me.akshitbansal.edgepad.link.MacroKind

/** The largest picture accepted from the laptop, which sends at most the 512px this phone can ask for. */
private const val MAX_ICON_PX = 512

/** Which deck this is, to [Settings]: the order and the grid are kept per deck. */
internal const val MACRO_DECK = "macros"

// The empty state: a tile with the macro glyph in it, over a heavy title.
private const val EMPTY_TILE_DP = 64f
private const val EMPTY_ICON_DP = 30f

// A Shortcut or Text macro's card sits inside the picture's box as a smaller tile, the glyph inside that card.
private const val CARD_INSET = 0.2f
private const val GLYPH_INSET = 0.28f

// A scene chip's play button: a solid accent disc with the triangle in it.
private const val SCENE_PLAY_DP = 20f
private const val SCENE_PLAY_INSET = 0.24f

/**
 * The laptop's macro slots, as a grid of buttons. A tap hands back the slot's index and nothing else —
 * what it launches is the laptop's business, and MainActivity.runMacro says why that is worth keeping.
 *
 * The names arrive from the laptop, so the screen is built from whatever it last said; an empty list is
 * an empty state rather than an empty grid, because a grid of nothing looks broken and explains nothing.
 * The icons arrive the same way and later, since they are asked for rather than pushed: a grid drawn
 * before they land is the same grid with labels on it, which is also what a laptop too old to send them
 * leaves behind for good.
 *
 * A page shows [Settings.macrosPerPage] macros, spread over the whole page so a wall-mounted phone has no
 * empty room, and the laptop's rest continue on further pages that a finger slides to. Every page has the same
 * grid, so a tile keeps its size from page to page and a short last page leaves cells empty at the end.
 *
 * What the laptop sends later is handed in rather than rebuilding the screen: [setMacros] redraws the grid
 * inside the page, and [iconArrived] decodes one picture and dresses one button. Until 3.2 each of them
 * built the whole screen again, which threw away where TalkBack was and decoded every picture in the grid
 * once for each picture that arrived. [openChanged] does the same for the crosses on open macros.
 *
 * [onAddFromLaptop] is null unless the laptop can list its apps; the empty state then offers it, and so does
 * [MacroSettingsScreen]. What it opens is [AppListScreen].
 *
 * Arranging the grid (pressing and holding a tile to drag it, the gear for [MacroSettingsScreen]) is
 * [DeckPage]'s. It is all phone-side drawing: a tile's [DeckTile.tag] is the laptop's slot index, so a tap
 * hands back the slot and never the tile's place on screen, and the order can be anything without a macro
 * running the wrong thing.
 */
class MacroScreen(
    private val ui: Ui,
    settings: Settings,
    names: List<String>,
    heard: Boolean,
    private val icon: (Int) -> ByteArray?,
    private val isOpen: (Int) -> Boolean,
    labels: Boolean,
    onRun: (index: Int) -> Unit,
    onClose: (index: Int) -> Unit,
    onSettings: () -> Unit,
    onIconSide: (Int) -> Unit,
    private val onAddFromLaptop: (() -> Unit)? = null,
    /** TEXT 44: a slot's kind and folder, or null from a laptop without folders. */
    private val info: (Int) -> MacroInfo? = { null },
    /** TEXT 45: the laptop's folders; empty from a laptop without them, which leaves today's screen as it was. */
    private val folders: () -> List<MacroFolder> = { emptyList() },
    /** Launch all on a scene: its folder number, 1 up. */
    private val onScene: (Int) -> Unit = {},
    onBack: () -> Unit,
) {
    private var slots: List<IndexedValue<String>> = emptyList()
    private var heard = heard
    private var names = names

    /** The folders the chips were drawn for, and the one chosen: 0 is All. */
    private var shownFolders: List<MacroFolder>? = null
    private var selected = 0

    private val chips = LinearLayout(ui.context).apply { gravity = Gravity.CENTER_VERTICAL }

    // Gone until the laptop names a folder, so a laptop without them draws the grid exactly as before.
    private val header =
        HorizontalScrollView(ui.context).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            addView(chips)
        }

    private var sceneSheet: SceneSheet? = null

    private val page =
        DeckPage(
            ui,
            settings,
            MACRO_DECK,
            title = ui.string(R.string.macros_title),
            backLabel = ui.string(R.string.back_to_surface),
            onBack = onBack,
            labels = labels,
            empty = ::emptyState,
            onSettings = onSettings,
            perPage = settings.macrosPerPage,
            rows = settings.macroRows.takeIf { it != Settings.AUTO_MACRO_ROWS },
            header = header,
            // The laptop's slot, never the tile's place in the deck: the order on screen is only a drawing.
            onTap = { tile -> onRun(tile.tag) },
            onClose = { tile -> onClose(tile.tag) },
            onIconSide = onIconSide,
        )

    val view: View = page.view

    init {
        setMacros(names, heard)
    }

    /** A new list from the laptop. Its icons are gone with it, since a slot number now means another macro. */
    fun setMacros(
        names: List<String>,
        heard: Boolean,
    ) {
        this.heard = heard
        this.names = names
        // A slot with no name is a hole in the laptop's list, not the end of it: it keeps the index its
        // neighbours are counted from and simply is not drawn.
        slots = names.withIndex().filter { it.value.isNotEmpty() }
        val keys = DeckLayout.keys(slots.map { it.value })
        val list = folders()
        if (selected > list.size) selected = 0
        if (list != shownFolders) drawChips(list)
        page.show(
            slots.mapIndexed { at, slot ->
                val decoded = decode(icon(slot.index))
                val glyph = if (decoded == null) kindGlyph(slot.index) else null
                DeckTile(
                    key = keys[at],
                    label = slot.value,
                    tag = slot.index,
                    picture = decoded ?: glyph,
                    closable = isOpen(slot.index),
                    named = glyph != null,
                )
            },
        )
        applyFilter()
    }

    /** TEXT 44 or 45 arrived: the glyphs, the chips and the filter follow the laptop's new word. */
    fun infoChanged() = setMacros(names, heard)

    /** The laptop finished sending [slot]'s picture: that one is decoded and that one button dressed in it. */
    fun iconArrived(slot: Int) {
        if (slots.none { it.index == slot }) return
        page.setPicture(slot, decode(icon(slot)) ?: kindGlyph(slot))
    }

    /** The chip row: All, then each folder in the laptop's order, a scene's with a play glyph. None without folders. */
    private fun drawChips(list: List<MacroFolder>) {
        shownFolders = list
        chips.removeAllViews()
        header.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        if (list.isEmpty()) return
        addChip(ui.string(R.string.macros_all), null, 0)
        list.forEachIndexed { at, folder -> addChip(folder.name, folder, at + 1) }
    }

    private fun addChip(
        label: String,
        folder: MacroFolder?,
        number: Int,
    ) {
        val on = number == selected
        val chip = ui.chip(label, false, on) { select(number) }
        chip.isSelected = on
        if (folder?.scene == true) {
            val play = scenePlay(on)
            chip.setCompoundDrawablesRelative(play, null, null, null)
            chip.compoundDrawablePadding = ui.dp(Space.XS)
            chip.contentDescription = ui.string(R.string.macros_scene_chip, folder.name)
            // A tap runs the scene, every macro in it; a hold offers Launch all or Edit, which shows its tiles.
            chip.setOnClickListener {
                chip.buzz(hapticConfirm)
                onScene(number)
            }
            chip.setOnLongClickListener {
                openScene(chip, folder.name, number)
                true
            }
        }
        val params =
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        if (number > 0) params.marginStart = ui.dp(Space.S)
        chips.addView(chip, params)
    }

    /** A chip was tapped: its folder's macros are drawn, or all of them for All. */
    private fun select(number: Int) {
        selected = number
        shownFolders?.let(::drawChips)
        applyFilter()
    }

    private fun applyFilter() {
        val only =
            if (selected == 0) {
                null
            } else {
                slots
                    .map { it.index }
                    .filter { info(it)?.folder == selected }
                    .toSet()
            }
        page.filter(only)
    }

    /** A scene chip held: Launch all, or Edit, which opens the folder's tiles to be held and moved. */
    private fun openScene(
        owner: View,
        name: String,
        number: Int,
    ) {
        sceneSheet?.dismiss()
        sceneSheet =
            SceneSheet(
                ui,
                name,
                onLaunch = { onScene(number) },
                onEdit = { select(number) },
            ).also { it.show(owner) }
    }

    /**
     * A scene's play button: a solid accent disc with a solid triangle in it. On the chosen chip, itself filled with
     * the accent, the two colours swap so the button still shows.
     */
    private fun scenePlay(chosen: Boolean): Drawable {
        val disc =
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (chosen) ui.palette.onAccent else ui.palette.accent)
            }
        val glyph = checkNotNull(ui.context.getDrawable(R.drawable.ic_play_solid)).mutate()
        glyph.setTint(if (chosen) ui.palette.accent else ui.palette.onAccent)
        val triangle = InsetDrawable(glyph, SCENE_PLAY_INSET)
        val side = ui.dp(SCENE_PLAY_DP)
        return LayerDrawable(arrayOf(disc, triangle)).apply { setBounds(0, 0, side, side) }
    }

    /** A Shortcut, Text or Command macro's glyph when [slot] has no picture; else null. */
    private fun kindGlyph(slot: Int): Drawable? = macroGlyph(ui, info(slot)?.kind)

    /** The laptop said which macros' apps are open: the crosses follow, and only the crosses. */
    fun openChanged() {
        page.setOpen(slots.map { it.index }.filter(isOpen).toSet())
    }

    /** The empty state, drawn into the page's holder. */
    private fun emptyState(holder: LinearLayout) {
        // AND-A-21: a list still on its way is not an empty one.
        val column = macroEmpty(ui, holder, if (heard) R.string.macros_empty_title else R.string.macros_loading)
        if (!heard) return
        // Only for a laptop that lists its apps; the one thing here that fills the grid from this side.
        onAddFromLaptop?.let { open ->
            column.add(ui.button(ui.string(R.string.apps_add_from_laptop), Ui.Style.FILLED, open), Space.XL)
        }
    }

    /** The bitmap for a slot, or null when there is none or the bytes are not a picture after all. */
    private fun decode(png: ByteArray?): BitmapDrawable? = iconDrawable(ui, png)
}

/** A keyboard, T or terminal on a card: the picture of a Shortcut, Text or Command macro with none; else null. */
internal fun macroGlyph(
    ui: Ui,
    kind: MacroKind?,
): Drawable? {
    val icon =
        when (kind) {
            MacroKind.SHORTCUT -> R.drawable.ic_set_keyboard
            MacroKind.TEXT -> R.drawable.ic_set_type
            MacroKind.COMMAND -> R.drawable.ic_set_terminal
            else -> return null
        }
    val glyph = checkNotNull(ui.context.getDrawable(icon)).mutate().apply { setTint(ui.palette.ink) }
    val back = ui.rounded(ui.palette.card, Space.TILE_RADIUS)
    return InsetDrawable(LayerDrawable(arrayOf(back, InsetDrawable(glyph, GLYPH_INSET))), CARD_INSET)
}

/**
 * A macro grid's empty state in [holder]: the macro glyph, dim on a rounded card tile, over the [title] string. The
 * column is returned for a way to fill the grid to go under it.
 */
internal fun macroEmpty(
    ui: Ui,
    holder: LinearLayout,
    title: Int,
): Column =
    Column(ui, holder).apply {
        val tile =
            FrameLayout(ui.context).apply {
                background = ui.rounded(ui.palette.card, Space.PANEL_RADIUS)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                addView(
                    ImageView(ui.context).apply {
                        setImageResource(R.drawable.ic_macro)
                        imageTintList = ColorStateList.valueOf(ui.palette.dim)
                    },
                    FrameLayout.LayoutParams(ui.dp(EMPTY_ICON_DP), ui.dp(EMPTY_ICON_DP), Gravity.CENTER),
                )
            }
        add(tile, width = ui.dp(EMPTY_TILE_DP), height = ui.dp(EMPTY_TILE_DP))
        headline(ui.string(title), Type.TITLE, Space.L).gravity = Gravity.CENTER
    }

/**
 * The picture [png] holds, ready to draw, or null when there is none or the bytes are not a picture after all. Shared
 * by every screen that dresses a tile in an icon the laptop sent.
 */
internal fun iconDrawable(
    ui: Ui,
    png: ByteArray?,
): BitmapDrawable? {
    val bytes = png ?: return null
    // The header first: a few kilobytes of PNG can claim any size, and decoding a claimed 30000px square
    // would take gigabytes. The laptop sends 128px squares, so anything past the cap is not an icon.
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth !in 1..MAX_ICON_PX || bounds.outHeight !in 1..MAX_ICON_PX) return null
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    // Decoded at full size and scaled once, by the tile, to its final bounds with filtering on. A full
    // grid draws the picture smaller than it was sent, and a mip chain keeps that from aliasing.
    bitmap.setHasMipMap(true)
    return BitmapDrawable(ui.context.resources, bitmap).apply { isFilterBitmap = true }
}
