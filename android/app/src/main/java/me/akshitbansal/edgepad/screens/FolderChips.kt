package me.akshitbansal.edgepad.screens

import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Sounds
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.hapticConfirm
import me.akshitbansal.edgepad.link.MacroFolder

// A scene chip's play button: a solid accent disc with the triangle in it.
private const val SCENE_PLAY_DP = 20f
private const val SCENE_PLAY_INSET = 0.24f
private const val SCENE_MARK_DP = 10f

/**
 * The folder chips over the first-15 macro grid ([MacroScreen]):
 * All, then each folder in the laptop's order, a scene's with a play button. Gone while the laptop names no folder,
 * so a laptop without them draws the grid exactly as before. A tap on a folder chip chooses it and tells [onSelect]
 * its number, 0 for All; a tap on a scene chip runs the scene by [onScene], and a hold offers Launch all, Change icon
 * or Show macros, which chooses it. A scene with a chosen [SceneIcon] wears that in place of the play button, with a
 * small play mark after its name.
 */
internal class FolderChips(
    private val ui: Ui,
    private val onSelect: (Int) -> Unit,
    private val onScene: (Int) -> Unit,
    /** Where each scene's chosen icon is kept, and the laptop these folders are. */
    private val icons: SceneIconStore,
    private val laptop: String,
) {
    /** The chip chosen: 0 is All, else the folder's number, 1 up. */
    var selected = 0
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
        // The sheet acts by number, which the new list may give to another folder.
        sceneSheet?.dismiss()
        chips.removeAllViews()
        view.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        if (list.isEmpty()) return
        addChip(ui.string(R.string.macros_all), null, 0)
        list.forEachIndexed { at, folder -> addChip(folder.name, folder, at + 1) }
        dress()
    }

    /** Shows which chip is chosen, on the chips already there: the keyboard's and a screen reader's focus stay. */
    private fun dress() {
        val list = shown ?: return
        for (number in 0 until chips.childCount) {
            val chip = chips.getChildAt(number) as TextView
            val on = number == selected
            ui.fillChip(chip, false, on)
            chip.isSelected = on
            val folder = list.getOrNull(number - 1)
            if (folder?.scene == true) {
                val icon = SceneIcon.of(icons.of(laptop, folder.name))
                val play = icon?.let { sceneGlyph(it, on) } ?: scenePlay(on)
                // With its own icon the chip would read as a filter: a small play mark says a tap runs it.
                chip.setCompoundDrawablesRelative(play, null, icon?.let { playMark(on) }, null)
            }
        }
    }

    private fun addChip(
        label: String,
        folder: MacroFolder?,
        number: Int,
    ) {
        val chip = ui.chip(label) { select(number) }
        if (folder?.scene == true) {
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
        dress()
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
                    dress()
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

    /** The small triangle after the name of a scene that wears its own icon. */
    private fun playMark(chosen: Boolean): Drawable {
        val glyph = checkNotNull(ui.context.getDrawable(R.drawable.ic_play_solid)).mutate()
        glyph.setTint(if (chosen) ui.palette.onAccent else ui.palette.accent)
        val side = ui.dp(SCENE_MARK_DP)
        return glyph.apply { setBounds(0, 0, side, side) }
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
