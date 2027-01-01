package me.akshitbansal.edgepad.screens

import android.graphics.Canvas
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.Switch
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.overlayAt
import me.akshitbansal.edgepad.overlayLook
import me.akshitbansal.edgepad.resetOverlay
import me.akshitbansal.edgepad.resetOverlayColours
import me.akshitbansal.edgepad.setOverlayColour
import me.akshitbansal.edgepad.setOverlayFont
import me.akshitbansal.edgepad.setOverlayFontSize
import me.akshitbansal.edgepad.setOverlayHidden
import me.akshitbansal.edgepad.setOverlayHours
import me.akshitbansal.edgepad.setOverlayLayout
import me.akshitbansal.edgepad.setOverlayOn
import me.akshitbansal.edgepad.setOverlayScale
import me.akshitbansal.edgepad.setOverlayStyle
import me.akshitbansal.edgepad.surface.Backdrop
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.OverlayCatalogue
import me.akshitbansal.edgepad.surface.OverlayLook
import me.akshitbansal.edgepad.surface.OverlayPart
import me.akshitbansal.edgepad.surface.OverlayRules

/**
 * The side panel a held overlay opens: its size, style with a live preview, layout, font and colours, which of its
 * parts show, Reset and Turn off. It is a window of its own over the editor, so the canvas and the overlays on it
 * never move, shrink or lay out again; a tap outside it or back closes it. Its content scrolls.
 */
internal class OverlayPanel {
    private var window: PopupWindow? = null

    /** Whether the panel is open, so the editor leaves touches to it. */
    val showing: Boolean get() = window != null

    /**
     * Opens the panel for [item] over [root]. [onChanged] hears every change to the item's look or place, [onTurnOff]
     * that the overlay was switched off, and [previewDraw] paints the preview.
     */
    fun show(
        root: View,
        ui: Ui,
        settings: Settings,
        item: OverlayItem,
        onChanged: () -> Unit,
        onTurnOff: () -> Unit,
        previewDraw: (Canvas, Int, Int) -> Unit,
    ) {
        if (window != null) return
        val popup = PopupWindow(ui.context)
        val column =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(ui.dp(Space.L), ui.dp(Space.S), ui.dp(Space.L), ui.dp(Space.M))
            }

        fun fill() {
            column.removeAllViews()
            content(
                column,
                ui,
                settings,
                item,
                onChanged,
                previewDraw,
                onReset = {
                    settings.resetOverlay(item.overlay)
                    item.look = settings.overlayLook(item.overlay)
                    item.at = settings.overlayAt(item.overlay)
                    onChanged()
                    fill()
                },
                onTurnOff = {
                    settings.setOverlayOn(item.overlay, false)
                    onTurnOff()
                    popup.dismiss()
                },
            )
        }
        fill()
        // Away from the held overlay, so it stays in sight behind the panel.
        open(root, ui, popup, column, atEnd = item.at.first < HALF)
    }

    /** Closes the panel, if one is open. */
    fun dismiss() {
        window?.dismiss()
    }

    /** Opens a panel holding [column], as [show] does, for an editor with rows of its own. */
    fun showRows(
        root: View,
        ui: Ui,
        column: View,
        atEnd: Boolean,
    ) {
        if (window != null) return
        open(root, ui, PopupWindow(ui.context), column, atEnd)
    }

    /** Puts [column] on screen as the panel in [popup]: at the side [atEnd] names when sideways, else the bottom. */
    private fun open(
        root: View,
        ui: Ui,
        popup: PopupWindow,
        column: View,
        atEnd: Boolean,
    ) {
        val scroll = ScrollView(ui.context).apply { addView(column) }
        popup.contentView = scroll
        val sideways = root.width > root.height
        val gravity: Int
        if (sideways) {
            popup.width = (root.width * SIDE_SHARE).toInt()
            popup.height = root.height
            gravity = if (atEnd) Gravity.END else Gravity.START
        } else {
            popup.width = root.width - 2 * ui.dp(Space.M)
            popup.height = (root.height * UPRIGHT_SHARE).toInt()
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        }
        popup.isFocusable = true
        popup.isOutsideTouchable = true
        popup.setBackgroundDrawable(ui.rounded(ui.palette.card, Space.PANEL_RADIUS))
        popup.elevation = ui.dp(ELEVATION_DP).toFloat()
        // A rotation or a theme change rebuilds the activity under an open panel: it goes with the editor.
        val detach =
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) {
                    popup.dismiss()
                }
            }
        root.addOnAttachStateChangeListener(detach)
        popup.setOnDismissListener {
            window = null
            root.removeOnAttachStateChangeListener(detach)
        }
        window = popup
        // Slides in from the edge it sits on; a dismiss is immediate, as a PopupWindow's is.
        if (Motion.enabled()) {
            if (sideways) {
                scroll.translationX = (if (gravity == Gravity.END) popup.width else -popup.width).toFloat()
            } else {
                scroll.translationY = popup.height.toFloat()
            }
        }
        popup.showAtLocation(root, gravity, 0, 0)
        if (Motion.enabled()) {
            scroll
                .animate()
                .translationX(0f)
                .translationY(0f)
                .setDuration(Motion.ms(Motion.REVEAL))
                .start()
        }
    }

    /** Fills [column], top to bottom: name and Turn off, the look controls, Show, Reset. */
    private fun content(
        column: LinearLayout,
        ui: Ui,
        settings: Settings,
        item: OverlayItem,
        onChanged: () -> Unit,
        previewDraw: (Canvas, Int, Int) -> Unit,
        onReset: () -> Unit,
        onTurnOff: () -> Unit,
    ) {
        val o = item.overlay
        val preview =
            OverlayPreview(ui.context).apply {
                paint = previewDraw
                background = ui.rounded(ui.palette.background, Space.TILE_RADIUS)
            }

        fun changed() {
            onChanged()
            preview.invalidate()
        }

        val off =
            ui.text(ui.string(R.string.overlay_turn_off), Type.VALUE, ui.palette.danger, face = Type.bold).apply {
                gravity = Gravity.CENTER
                minHeight = ui.dp(Space.TOUCH)
                setPaddingRelative(ui.dp(Space.S), 0, ui.dp(Space.S), 0)
                ui.tappable(this, Space.TOUCH / 2, onTurnOff)
            }
        val title =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                val name =
                    ui.text(item.label, Type.VALUE, ui.palette.ink, face = Type.bold).apply {
                        isAccessibilityHeading = true
                    }
                addView(name, LinearLayout.LayoutParams(0, WRAP, 1f))
                addView(off)
            }
        column.addView(title)

        val editor = LookEditor { next -> commitLook(settings, o, next) }
        val density = ui.context.resources.displayMetrics.density
        val grounds = Backdrop(settings, density, ui.palette.background).grounds
        OverlayControls.fill(column, ui, item.look, editor, preview, grounds) { look ->
            item.look = look
            changed()
        }

        column.addView(
            ui.text(ui.string(R.string.overlay_show), Type.SMALL, ui.palette.dim),
            LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = ui.dp(Space.L) },
        )
        val toggles = ArrayList<Pair<OverlayPart, Switch>>()

        // The one shown part that may not be hidden (the last stat, the last rate) is dimmed and cannot be switched.
        fun refresh() {
            for ((part, toggle) in toggles) {
                val allowed = !toggle.isChecked || OverlayRules.canHide(o, item.look.hidden, part)
                toggle.isEnabled = allowed
                toggle.alpha = if (allowed) 1f else DIMMED
            }
        }
        for (part in o.hideable) {
            val toggle =
                ui.toggle(ui.string(part.nameRes), item.look.shows(part), null) { on ->
                    settings.setOverlayHidden(o, OverlayRules.setShown(o, item.look.hidden, part, on))
                    item.look = settings.overlayLook(o)
                    changed()
                    refresh()
                }
            toggles.add(part to toggle)
            column.addView(toggle)
        }
        refresh()

        column.addView(EditorFrame.resetRow(ui, null, null, onReset, label = ui.string(R.string.overlay_reset)))
    }

    /** Writes what differs between [next] and what [o] stores, and returns what is stored now. */
    private fun commitLook(
        settings: Settings,
        o: Overlay,
        next: OverlayLook,
    ): OverlayLook {
        var was = settings.overlayLook(o)
        if (next.style != was.style) {
            settings.setOverlayStyle(o, next.style)
            was = settings.overlayLook(o)
        }
        if (next.scale != was.scale) settings.setOverlayScale(o, next.scale)
        if (next.layout != was.layout) settings.setOverlayLayout(o, next.layout)
        if (next.font != was.font) settings.setOverlayFont(o, next.font)
        if (next.fontSize != was.fontSize) settings.setOverlayFontSize(o, next.fontSize)
        if (next.hours != was.hours) settings.setOverlayHours(o, next.hours)
        if (next.colours.all { it == 0 }) {
            if (was.colours.any { it != 0 }) settings.resetOverlayColours(o)
        } else {
            for (i in OverlayCatalogue.colours(o).indices) {
                if (next.colour(i) != was.colour(i)) settings.setOverlayColour(o, i, next.colour(i))
            }
        }
        return settings.overlayLook(o)
    }

    private companion object {
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

        /** Sideways the panel takes this share of the width and all the height; upright, this share of the height. */
        const val SIDE_SHARE = 0.42f
        const val UPRIGHT_SHARE = 0.55f
        const val HALF = 0.5f
        const val ELEVATION_DP = 16f
        const val DIMMED = 0.38f
    }
}
