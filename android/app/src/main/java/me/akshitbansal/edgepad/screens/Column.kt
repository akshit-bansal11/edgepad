package me.akshitbansal.edgepad.screens

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type

/** A vertical run of views on a page, with the design's spacing built in. */
class Column(
    val ui: Ui,
    private val layout: LinearLayout,
) {
    fun <T : View> add(
        view: T,
        topDp: Float = 0f,
        height: Int = ViewGroup.LayoutParams.WRAP_CONTENT,
        width: Int = ViewGroup.LayoutParams.MATCH_PARENT,
    ): T {
        layout.addView(
            view,
            LinearLayout.LayoutParams(width, height).apply {
                topMargin =
                    if (topDp > 0f) ui.dp(topDp) else 0
            },
        )
        return view
    }

    fun secondary(
        value: CharSequence,
        sp: Float = Type.SMALL,
        color: Int = ui.palette.dim,
        topDp: Float = 0f,
    ): TextView = add(ui.secondary(value, sp, color), topDp)

    fun headline(
        value: CharSequence,
        sp: Float,
        topDp: Float = 0f,
    ): TextView = add(ui.text(value, sp, ui.palette.ink, Type.TRACKING_TIGHT, Type.black), topDp)

    /** A top-level screen's name, large and heavy, under a nav bar that carries only actions. */
    fun largeTitle(value: CharSequence): TextView =
        add(
            ui.text(value, Type.LARGE_TITLE, ui.palette.ink, Type.TRACKING_TIGHT, Type.black).apply {
                isAccessibilityHeading = true
                setPaddingRelative(ui.dp(Space.XS), 0, 0, ui.dp(Space.S))
            },
        )

    fun body(
        value: CharSequence,
        topDp: Float = 0f,
    ): TextView = add(ui.text(value, Type.VALUE, ui.palette.dim).apply { setLineSpacing(0f, Type.LEADING) }, topDp)

    /** A line of explanation under a card, lined up with the card's text. */
    fun footnote(value: CharSequence): TextView =
        add(
            ui.text(value, Type.SMALL, ui.palette.dim).apply {
                setLineSpacing(0f, Type.LEADING)
                setPadding(ui.dp(Space.CARD_PAD), ui.dp(Space.S), ui.dp(Space.CARD_PAD), 0)
            },
        )

    fun section(value: CharSequence) {
        add(ui.section(value))
    }

    /**
     * A grouped card: rows on a rounded [Palette.card] fill with [Space.CARD_PAD] either side. Put a
     * [hairline] between rows, never after the last.
     */
    fun card(
        topDp: Float = 0f,
        fill: Column.() -> Unit,
    ): LinearLayout {
        val inner =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                background = ui.rounded(ui.palette.card, Space.CARD_RADIUS)
                setPadding(ui.dp(Space.CARD_PAD), 0, ui.dp(Space.CARD_PAD), 0)
            }
        Column(ui, inner).fill()
        return add(inner, topDp)
    }

    /** The way on to the app's own settings, ended onto every feature's settings page. */
    fun systemSettings(onOpen: () -> Unit) {
        card(Space.XL) {
            add(ui.link(ui.string(R.string.settings_system), null, onOpen, tile = Tiles.ALL_SETTINGS))
        }
    }

    /** Two runs of rows: side by side when the screen is sideways, one after the other when it is upright. */
    fun columns(
        first: Column.() -> Unit,
        second: Column.() -> Unit,
    ) {
        if (!ui.landscape) {
            first()
            second()
            return
        }
        val pair = LinearLayout(ui.context)
        listOf(first, second).forEachIndexed { i, fill ->
            val run = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
            Column(ui, run).fill()
            pair.addView(
                run,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (i == 1) marginStart = ui.dp(Space.XL)
                },
            )
        }
        add(pair)
    }

    fun hairline(topDp: Float = 0f) {
        add(ui.hairline(), topDp, ui.dp(Space.HAIR))
    }

    /** Takes whatever height is left, so what follows sits at the bottom of a short page. */
    fun grow() {
        layout.addView(View(ui.context), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }
}
