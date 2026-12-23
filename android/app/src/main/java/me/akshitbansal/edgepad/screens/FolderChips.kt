package me.akshitbansal.edgepad.screens

import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Sounds
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.hapticConfirm
import me.akshitbansal.edgepad.link.MacroFolder

// A scene chip's play button: a solid accent disc with the triangle in it.
private const val SCENE_PLAY_DP = 20f
private const val SCENE_PLAY_INSET = 0.24f

/**
 * The folder chips over a macro grid, the first-15 one ([MacroScreen]) and the paged one ([MacroListScreen]) alike:
 * All, then each folder in the laptop's order, a scene's with a play button. Gone while the laptop names no folder,
 * so a laptop without them draws the grid exactly as before. A tap on a folder chip chooses it and tells [onSelect]
 * its number, 0 for All; a tap on a scene chip runs the scene by [onScene], and a hold offers Launch all, Change icon
 * or Show macros, which chooses it. A scene with a chosen [SceneIcon] wears that in place of the play button.
 */
internal class FolderChips(
    private val ui: Ui,
    private val onSelect: (Int) -> Unit,
    private val onScene: (Int) -> Unit,
    /** Where each scene's chosen icon is kept, and the laptop these folders are. */
    private val icons: SceneIconStore,
    private val laptop: String,
    /** The chip chosen at first: a paged list keeps its folder from one visit to the next. */
    selected: Int = 0,
) {
    /** The chip chosen: 0 is All, else the folder's number, 1 up. */
    var selected = selected
        private set

    /** The folders the chips were drawn for. */
    private var shown: List<MacroFolder>? = null

    private var sceneSheet: SceneSheet? = null

    private val chips = LinearLayout(ui.context).apply { gravity = Gravity.CENTER_VERTICAL }

    val view: View =
        HorizontalScrollView(ui.context).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            addView(chips)
        }

    /** The laptop's folders now. The row is drawn again only when they changed; a choice now gone falls back to All. */
    fun show(list: List<MacroFolder>) {
        if (selected > list.size) selected = 0
        if (list != shown) draw(list)
    }

    private fun draw(list: List<MacroFolder>) {
        shown = list
        // A chip tapped draws the row again: the keyboard's focus and the screen reader's stay on the same place.
        val row = (0 until chips.childCount).map(chips::getChildAt)
        val focused = row.indexOfFirst { it.isFocused }
        val read = row.indexOfFirst { it.isAccessibilityFocused }
        chips.removeAllViews()
        view.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        if (list.isEmpty()) return
        addChip(ui.string(R.string.macros_all), null, 0)
        list.forEachIndexed { at, folder -> addChip(folder.name, folder, at + 1) }
        chips.getChildAt(focused)?.requestFocus()
        chips.getChildAt(read)?.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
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
            val icon = SceneIcon.of(icons.of(laptop, folder.name))
            val play = icon?.let { sceneGlyph(it, on) } ?: scenePlay(on)
            chip.setCompoundDrawablesRelative(play, null, null, null)
            chip.compoundDrawablePadding = ui.dp(Space.XS)
            chip.contentDescription = ui.string(R.string.macros_scene_chip, folder.name)
            // A tap runs the scene, every macro in it; a hold offers the rest ([SceneSheet]).
            chip.setOnClickListener {
                // This listener replaced the chip's own, which played the click.
                Sounds.click(chip.context)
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

    /** A chip was tapped: it shows as chosen and the grid is told. */
    private fun select(number: Int) {
        selected = number
        shown?.let(::draw)
        onSelect(number)
    }

    /** A scene chip held: Launch all, or Show macros, which chooses the folder. */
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
                icons.of(laptop, name),
                onLaunch = { onScene(number) },
                onShow = { select(number) },
                onIcon = {
                    icons.set(laptop, name, it)
                    shown?.let(::draw)
                },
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

    /** A scene's chosen icon, on its own: accent, or on the chosen chip, filled with the accent, the other colour. */
    private fun sceneGlyph(
        icon: SceneIcon,
        chosen: Boolean,
    ): Drawable {
        val glyph = checkNotNull(ui.context.getDrawable(icon.icon)).mutate()
        glyph.setTint(if (chosen) ui.palette.onAccent else ui.palette.accent)
        val side = ui.dp(SCENE_PLAY_DP)
        return glyph.apply { setBounds(0, 0, side, side) }
    }
}
