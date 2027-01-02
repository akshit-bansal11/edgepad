package me.akshitbansal.edgepad.screens

import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import android.text.style.TypefaceSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.readsOn
import me.akshitbansal.edgepad.stateDescriptionCompat
import me.akshitbansal.edgepad.surface.ACCENT_TOKEN
import me.akshitbansal.edgepad.surface.ClockHours
import me.akshitbansal.edgepad.surface.LookFonts
import me.akshitbansal.edgepad.surface.NO_COLOURS
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.OverlayCatalogue
import me.akshitbansal.edgepad.surface.OverlayFont
import me.akshitbansal.edgepad.surface.OverlayLayout
import me.akshitbansal.edgepad.surface.OverlayLook
import me.akshitbansal.edgepad.surface.OverlayRules
import kotlin.math.abs
import kotlin.math.roundToInt

/** Where a changed look goes: the panel writes it to the overlay's settings, a widget's screen to its own store. */
internal fun interface LookEditor {
    /** Stores [look] and returns what is stored now, with every value clamped and a new style's layout applied. */
    fun commit(look: OverlayLook): OverlayLook
}

/** The look controls an overlay's panel and a widget's configure screen share. */
internal object OverlayControls {
    private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private const val FONT_SIZE_STEP = 0.05f
    private const val PERCENT = 100
    private const val PREVIEW_DP = 140f
    private const val CLOCK_ANALOG = 1
    private const val CLOCK_SMALL_DIAL = 7
    private const val MARK_ALPHA = 0x80

    /**
     * Fills [column], top to bottom: Size, Style with [preview] and its name, Layout, Font, Font size, 12 h / 24 h
     * (the clock only) and Colours. [changed] hears the stored look after every change.
     */
    fun fill(
        column: LinearLayout,
        ui: Ui,
        start: OverlayLook,
        editor: LookEditor,
        preview: View,
        grounds: IntArray,
        changed: (OverlayLook) -> Unit,
    ) {
        val o = start.overlay
        var look = start

        fun commit(next: OverlayLook): OverlayLook {
            look = editor.commit(next)
            changed(look)
            return look
        }

        val size = ui.text(sizeText(ui, look.scale), Type.SMALL, ui.palette.dim)
        column.addView(header(ui, R.string.media_scale, size))
        lateinit var slider: View
        slider =
            ui.ruler(OverlayRules.SIZE_STEPS, OverlayRules.sizeStep(look.scale)) { step ->
                size.text = sizeText(ui, commit(look.copy(scale = OverlayRules.scaleAt(step))).scale)
                slider.stateDescriptionCompat = size.text
            }
        slider.stateDescriptionCompat = size.text
        column.addView(slider)

        // Vertical, so the switch inside takes the full width: a row would shrink it to nothing much.
        val layout = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        val hours = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }

        fun fillLayout() {
            layout.removeAllViews()
            val options = listOf(ui.string(R.string.overlay_layout_line), ui.string(R.string.overlay_layout_stacked))
            layout.addView(
                ui.segmentedFull(options, if (look.layout == OverlayLayout.ONE_LINE) 0 else 1) { i ->
                    commit(look.copy(layout = if (i == 0) OverlayLayout.ONE_LINE else OverlayLayout.STACKED))
                },
            )
        }

        fun showHours() {
            val dial = o == Overlay.CLOCK && (look.style == CLOCK_ANALOG || look.style == CLOCK_SMALL_DIAL)
            hours.visibility = if (o == Overlay.CLOCK && !dial) View.VISIBLE else View.GONE
        }

        val names = ui.context.resources.getStringArray(o.stylesRes)
        val style = ui.text(styleOf(ui, look), Type.SMALL, ui.palette.dim)
        val styleName = ui.text(names.getOrElse(look.style) { "" }, Type.SMALL, ui.palette.dim)
        column.addView(header(ui, R.string.overlay_style, style))
        column.addView(
            ui.ruler(o.styles - 1, look.style) { step ->
                commit(look.copy(style = step, layout = OverlayCatalogue.defaultLayout(o, step)))
                style.text = styleOf(ui, look)
                styleName.text = names.getOrElse(look.style) { "" }
                fillLayout()
                showHours()
            },
        )
        column.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(PREVIEW_DP)))
        column.addView(
            styleName,
            LinearLayout.LayoutParams(WRAP, WRAP).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = ui.dp(Space.S)
            },
        )

        column.addView(header(ui, R.string.overlay_layout, null))
        fillLayout()
        column.addView(layout)

        column.addView(header(ui, R.string.overlay_font, null))
        val faces = OverlayFont.entries.map { fontRow(ui.context, it) }
        column.addView(
            ui.choices(faces, look.font.ordinal) { i -> commit(look.copy(font = OverlayFont.entries[i])) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply {
                topMargin = ui.dp(Space.S)
            },
        )

        val fontRange = StepRange(OverlayRules.MIN_FONT_SIZE, OverlayRules.MAX_FONT_SIZE, FONT_SIZE_STEP)
        val fontSize = ui.text(percent(ui, look.fontSize), Type.SMALL, ui.palette.dim)
        column.addView(header(ui, R.string.overlay_font_size, fontSize))
        column.addView(
            ui.ruler(fontRange.steps, fontRange.stepOf(look.fontSize)) { step ->
                fontSize.text = percent(ui, commit(look.copy(fontSize = fontRange.valueAt(step))).fontSize)
            },
        )

        if (o == Overlay.CLOCK) {
            val options = listOf(ui.string(R.string.overlay_hours_12), ui.string(R.string.overlay_hours_24))
            hours.addView(
                ui.segmentedFull(options, if (look.hours == ClockHours.H12) 0 else 1) { i ->
                    commit(look.copy(hours = if (i == 0) ClockHours.H12 else ClockHours.H24))
                },
            )
            column.addView(
                hours,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply {
                    topMargin = ui.dp(Space.M)
                },
            )
            showHours()
        }

        colours(column, ui, o, grounds, { look }, ::commit)
    }

    /** The Colours section: a heading that opens one picker per part, and a link putting every colour back. */
    private fun colours(
        column: LinearLayout,
        ui: Ui,
        o: Overlay,
        grounds: IntArray,
        look: () -> OverlayLook,
        commit: (OverlayLook) -> OverlayLook,
    ) {
        val parts = OverlayCatalogue.colours(o)
        val body = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }

        fun shown(i: Int): Int =
            when (val c = look().colour(i)) {
                0 -> parts[i].defaultRgb
                ACCENT_TOKEN -> ui.palette.accent
                else -> c
            }

        // A faint backing (a panel, a frame) takes any colour; see TileKit.partColour.
        fun unread(i: Int): Boolean {
            val c = look().colour(i)
            return parts[i].alpha >= MARK_ALPHA && c != 0 && c != ACCENT_TOKEN && !readsOn(c, grounds)
        }

        fun fillBody() {
            body.removeAllViews()
            parts.forEachIndexed { i, part ->
                val note = unreadableNote(ui)
                note.visibility = if (unread(i)) View.VISIBLE else View.GONE
                body.addView(
                    ColorPicker.build(ui, ui.string(part.nameRes), shown(i)) { picked ->
                        val next = look().colours.copyOf(parts.size)
                        next[i] = picked
                        commit(look().copy(colours = next))
                        note.visibility = if (unread(i)) View.VISIBLE else View.GONE
                    },
                )
                body.addView(note)
            }
            val reset =
                ui.text(ui.string(R.string.overlay_colours_default), Type.VALUE, ui.palette.accent, face = Type.bold)
            reset.apply {
                minHeight = ui.dp(Space.TOUCH)
                gravity = Gravity.CENTER_VERTICAL
                ui.tappable(this, Space.TOUCH / 2) {
                    commit(look().copy(colours = NO_COLOURS))
                    fillBody()
                }
            }
            body.addView(reset)
        }
        fillBody()
        val heading = foldHeader(ui, ui.string(R.string.overlay_colours), Type.VALUE, body)
        column.addView(
            heading,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = ui.dp(Space.M) },
        )
        column.addView(body)
    }

    /** The line beside a picker whose colour is too close to what is behind it to be drawn. */
    fun unreadableNote(ui: Ui): TextView = ui.text(ui.string(R.string.colour_unreadable), Type.SMALL, ui.palette.dim)

    /** A font's name set in that font. */
    private fun fontRow(
        context: Context,
        font: OverlayFont,
    ): CharSequence =
        SpannableString(context.getString(fontName(font))).apply {
            setSpan(TypefaceSpan(LookFonts.regular(context, font)), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

    private fun fontName(font: OverlayFont): Int =
        when (font) {
            OverlayFont.LATO -> R.string.overlay_font_lato
            OverlayFont.INTER -> R.string.overlay_font_inter
            OverlayFont.MANROPE -> R.string.overlay_font_manrope
            OverlayFont.SPACE_GROTESK -> R.string.overlay_font_space_grotesk
            OverlayFont.OUTFIT -> R.string.overlay_font_outfit
            OverlayFont.JETBRAINS_MONO -> R.string.overlay_font_jetbrains_mono
        }

    /** A setting's name in bold and its [value] beside it. */
    private fun header(
        ui: Ui,
        label: Int,
        value: TextView?,
    ): View =
        LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(ui.text(ui.string(label), Type.VALUE, ui.palette.ink, face = Type.bold))
            if (value != null) {
                addView(value, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = ui.dp(Space.S) })
            }
            layoutParams =
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply {
                    topMargin = ui.dp(Space.M)
                }
        }

    /** "N of M": the look's style, counted from one. */
    private fun styleOf(
        ui: Ui,
        look: OverlayLook,
    ): String = ui.string(R.string.overlay_style_of, look.style + 1, look.overlay.styles)

    /** A size as its distance from 1: "0", "+30%" or "−20%", of the slider's nearest step. */
    private fun sizeText(
        ui: Ui,
        scale: Float,
    ): String {
        val off = OverlayRules.scaleAt(OverlayRules.sizeStep(scale)) - OverlayRules.DEFAULT_SCALE
        val points = (off * PERCENT).roundToInt()
        if (points == 0) return "0"
        val sign = if (points > 0) "+" else "−"
        return sign + ui.string(R.string.percent_value, abs(points))
    }

    private fun percent(
        ui: Ui,
        value: Float,
    ): String = ui.string(R.string.percent_value, (value * PERCENT).roundToInt())

    private fun OverlayLook.copy(
        style: Int = this.style,
        scale: Float = this.scale,
        font: OverlayFont = this.font,
        fontSize: Float = this.fontSize,
        layout: OverlayLayout = this.layout,
        hours: ClockHours = this.hours,
        colours: IntArray = this.colours,
    ): OverlayLook = OverlayLook(overlay, style, hidden, scale, font, fontSize, layout, hours, colours)
}
