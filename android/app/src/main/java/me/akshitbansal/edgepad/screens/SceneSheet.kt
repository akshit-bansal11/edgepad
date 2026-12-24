package me.akshitbansal.edgepad.screens

import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type

private const val ICONS_ACROSS = 5
private const val ICON_PAD_DP = 12f

/**
 * A held scene chip: Launch all, which opens every macro of the scene on the laptop, Show macros, which opens the scene's
 * tiles to be held and moved, and Change icon, which turns the sheet into a grid of the icons the chip can wear. Same
 * card and window as [ClipboardSheet], growing from the chip. A choice closes it.
 */
class SceneSheet(
    ui: Ui,
    private val name: String,
    /** The stored icon key, null for the play button. */
    private val icon: String?,
    private val onLaunch: () -> Unit,
    private val onShow: () -> Unit,
    private val onIcon: (String?) -> Unit,
) : ListSheet(ui, R.string.macros_scene_launch, reveal = true) {
    private var picking = false

    override fun fill() {
        list.removeAllViews()
        list.addView(ui.section(name).apply { setPadding(0, 0, 0, ui.dp(Space.S)) })
        if (picking) {
            grid()
            return
        }
        list.addView(
            row(R.drawable.ic_play, R.string.macros_scene_launch) {
                dismiss()
                onLaunch()
            },
        )
        list.addView(
            row(R.drawable.ic_set_grid, R.string.macros_scene_show) {
                dismiss()
                onShow()
            },
        )
        list.addView(
            row(R.drawable.ic_set_image, R.string.macros_scene_icon) {
                picking = true
                fill()
            },
        )
    }

    private fun row(
        icon: Int,
        label: Int,
        run: () -> Unit,
    ): View =
        ui.text(ui.string(label), Type.VALUE, ui.palette.ink, face = Type.bold).apply {
            gravity = Gravity.CENTER_VERTICAL
            minHeight = ui.dp(Space.ROW)
            val side = ui.dp(Space.L)
            val glyph = checkNotNull(ui.context.getDrawable(icon)).mutate()
            glyph.setTint(ui.palette.ink)
            glyph.setBounds(0, 0, side, side)
            setCompoundDrawablesRelative(glyph, null, null, null)
            compoundDrawablePadding = ui.dp(Space.M)
            ui.tappable(this, Space.TILE_RADIUS, run)
        }

    /** The play button first, the default, then every [SceneIcon]. */
    private fun grid() {
        val current = SceneIcon.of(icon)
        val choices = listOf<SceneIcon?>(null) + SceneIcon.entries
        choices.chunked(ICONS_ACROSS).forEach { line ->
            val across = LinearLayout(ui.context)
            for (at in 0 until ICONS_ACROSS) {
                val cell = FrameLayout(ui.context)
                if (at < line.size) {
                    val touch = ui.dp(Space.TOUCH)
                    val view = choice(line[at], line[at] == current)
                    cell.addView(view, FrameLayout.LayoutParams(touch, touch, Gravity.CENTER))
                }
                across.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            list.addView(across)
        }
    }

    /** One icon. The chosen one gets a filled, ringed circle, and is selected for a screen reader. */
    private fun choice(
        choice: SceneIcon?,
        chosen: Boolean,
    ): View =
        ImageView(ui.context).apply {
            setImageResource(choice?.icon ?: R.drawable.ic_play_solid)
            imageTintList = ColorStateList.valueOf(if (chosen) ui.palette.accent else ui.palette.ink)
            val pad = ui.dp(ICON_PAD_DP)
            setPadding(pad, pad, pad, pad)
            if (chosen) {
                background =
                    ui.rounded(ui.palette.accentSoft, Space.TOUCH / 2).apply {
                        setStroke(ui.dp(Space.SUB_GAP), ui.palette.accent)
                    }
            }
            isSelected = chosen
            contentDescription = ui.string(choice?.label ?: R.string.background_theme)
            tooltipText = contentDescription
            ui.tappable(this, Space.TOUCH / 2) {
                dismiss()
                onIcon(choice?.key)
            }
        }
}
