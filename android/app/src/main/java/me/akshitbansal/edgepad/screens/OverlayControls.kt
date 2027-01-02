package me.akshitbansal.edgepad.screens

import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import android.text.style.TypefaceSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Switch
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
import me.akshitbansal.edgepad.surface.OverlayPart
import me.akshitbansal.edgepad.surface.OverlayRules
import me.akshitbansal.edgepad.surface.drawn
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
    private const val DRAWN_SLACK = 0.005f
    private const val PERCENT = 100
    private const val PREVIEW_DP = 140f
    private const val CLOCK_ANALOG = 1
    private const val CLOCK_SMALL_DIAL = 7
    private const val MARK_ALPHA = 0x80
    private const val DIMMED = 0.38f

    /**
     * Fills [column], top to bottom: Size, Style with [preview] and its name, Layout, Font, Font size, the hour format
     * (the clock only) and Colours. [changed] hears the stored look after every change. [drawn] is the size a look is
     * really drawn at, smaller than its own where the screen has no room for it.
     */
    fun fill(
        column: LinearLayout,
        ui: Ui,
        start: OverlayLook,
        editor: LookEditor,
        preview: View,
        grounds: IntArray,
        drawn: (OverlayLook) -> Float = { it.scale },
        changed: (OverlayLook) -> Unit,
    ) {
        val o = start.overlay
        var look = start
        val size = ui.text("", Type.SMALL, ui.palette.dim)
        var slider: View? = null

        fun showSize() {
            val room = drawn(look)
            val step = OverlayRules.scaleAt(OverlayRules.sizeStep(look.scale))
            val shown = if (room < look.scale - DRAWN_SLACK) room else step
            size.text = signed(ui, shown - OverlayRules.DEFAULT_SCALE)
            slider?.stateDescriptionCompat = size.text
        }

        fun commit(next: OverlayLook): OverlayLook {
            look = editor.commit(next)
            changed(look)
            showSize()
            return look
        }

        column.addView(header(ui, R.string.media_scale, size))
        val ruler =
            ui.ruler(OverlayRules.SIZE_STEPS, OverlayRules.sizeStep(look.scale)) { step ->
                commit(look.copy(scale = OverlayRules.scaleAt(step)))
            }
        slider = ruler
        showSize()
        column.addView(ruler)

        val layout = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        val hours = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }

        fun fillLayout() {
            layout.removeAllViews()
            val options = listOf(ui.string(R.string.overlay_layout_line), ui.string(R.string.overlay_layout_stacked))
            layout.addView(
                ui.pairSwitch(options, if (look.layout == OverlayLayout.ONE_LINE) 0 else 1) { i ->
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
        val fonts = group(ui)
        fonts.addView(ui.choices(faces, look.font.ordinal) { i -> commit(look.copy(font = OverlayFont.entries[i])) })
        column.addView(fonts)

        val fontRange = StepRange(OverlayRules.MIN_FONT_SIZE, OverlayRules.MAX_FONT_SIZE, FONT_SIZE_STEP)

        fun fontText(value: Float): String = signed(ui, fontRange.valueAt(fontRange.stepOf(value)) - 1f)
        val fontSize = ui.text(fontText(look.fontSize), Type.SMALL, ui.palette.dim)
        column.addView(header(ui, R.string.overlay_font_size, fontSize))
        val fontSlider =
            ui.ruler(fontRange.steps, fontRange.stepOf(look.fontSize)) { step ->
                fontSize.text = fontText(commit(look.copy(fontSize = fontRange.valueAt(step))).fontSize)
            }
        fontSlider.stateDescriptionCompat = fontSize.text
        column.addView(fontSlider)

        if (o == Overlay.CLOCK) {
            hoursSwitch(hours, ui, look.hours) { commit(look.copy(hours = it)) }
            column.addView(hours)
            showHours()
        }

        colours(column, ui, o, grounds, { look }, ::commit)
    }

    /** The clock's "Hour format" heading and its 12 h / 24 h switch, added to [column]. */
    fun hoursSwitch(
        column: LinearLayout,
        ui: Ui,
        hours: ClockHours,
        onPick: (ClockHours) -> Unit,
    ) {
        column.addView(header(ui, R.string.overlay_hours, null))
        val options = listOf(ui.string(R.string.overlay_hours_12), ui.string(R.string.overlay_hours_24))
        column.addView(
            ui.pairSwitch(options, if (hours == ClockHours.H12) 0 else 1) { i ->
                onPick(if (i == 0) ClockHours.H12 else ClockHours.H24)
            },
        )
    }

    /**
     * The Show section, added to [column]: a switch for each part the [look]'s style draws, and under each what
     * [under] gives it, there while the part is on. The [unavailable] parts are dimmed and say why. Returns what
     * rebuilds it after the style changed. A part left out keeps its stored value.
     */
    fun showSection(
        column: LinearLayout,
        ui: Ui,
        look: () -> OverlayLook,
        setHidden: (Int) -> Unit,
        under: (OverlayPart) -> View? = { null },
        unavailable: Set<OverlayPart> = emptySet(),
    ): () -> Unit {
        val section = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        column.addView(section)
        var built: List<OverlayPart>? = null

        fun build() {
            val o = look().overlay
            val parts = OverlayCatalogue.drawn(o, look().style)
            if (parts == built) return
            built = parts
            section.removeAllViews()
            if (parts.isEmpty()) return
            section.addView(header(ui, R.string.overlay_show, null))
            val card = group(ui)
            section.addView(card)
            val toggles = ArrayList<Pair<OverlayPart, Switch>>()

            // The one shown part that may not be hidden (the last stat, the last rate) is dimmed and cannot be switched.
            fun refresh() {
                for ((part, toggle) in toggles) {
                    val allowed =
                        part !in unavailable && (!toggle.isChecked || OverlayRules.canHide(o, look().hidden, part))
                    toggle.isEnabled = allowed
                    toggle.alpha = if (allowed) 1f else DIMMED
                }
            }
            parts.forEachIndexed { i, part ->
                if (i > 0) card.addView(ui.hairline(), ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(Space.HAIR))
                val extra = if (part in unavailable) null else under(part)
                val toggle =
                    ui.toggle(ui.string(part.nameRes), look().shows(part), null) { on ->
                        setHidden(OverlayRules.setShown(o, look().hidden, part, on))
                        extra?.visibility = if (on) View.VISIBLE else View.GONE
                        refresh()
                    }
                toggles.add(part to toggle)
                card.addView(toggle)
                if (part in unavailable) {
                    card.addView(ui.text(ui.string(R.string.stats_unavailable), Type.SMALL, ui.palette.dim))
                }
                if (extra != null) {
                    extra.visibility = if (look().shows(part)) View.VISIBLE else View.GONE
                    card.addView(extra)
                }
            }
            refresh()
        }
        build()
        return ::build
    }

    /** The rounded card Settings pages set a group of rows in. */
    private fun group(ui: Ui): LinearLayout =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            background = ui.rounded(ui.palette.card, Space.CARD_RADIUS)
            setPadding(ui.dp(Space.CARD_PAD), 0, ui.dp(Space.CARD_PAD), 0)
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
        val heading = foldHeader(ui, ui.string(R.string.overlay_colours), Type.LABEL, body)
        column.addView(
            heading,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply {
                topMargin = ui.dp(Space.L)
                bottomMargin = ui.dp(Space.S)
            },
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

    /** A section's heading, larger and heavier than what is under it, and its [value] beside it. */
    private fun header(
        ui: Ui,
        label: Int,
        value: TextView?,
    ): View =
        LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(
                ui.text(ui.string(label), Type.LABEL, ui.palette.ink, face = Type.bold).apply {
                    isAccessibilityHeading = true
                },
            )
            if (value != null) {
                addView(value, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = ui.dp(Space.S) })
            }
            layoutParams =
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply {
                    topMargin = ui.dp(Space.L)
                    bottomMargin = ui.dp(Space.S)
                }
        }

    /** "N of M": the look's style, counted from one. */
    private fun styleOf(
        ui: Ui,
        look: OverlayLook,
    ): String = ui.string(R.string.overlay_style_of, look.style + 1, look.overlay.styles)

    /** [off], a distance from 1, as "0", "+30%" or "−20%". */
    private fun signed(
        ui: Ui,
        off: Float,
    ): String {
        val points = (off * PERCENT).roundToInt()
        if (points == 0) return "0"
        val sign = if (points > 0) "+" else "−"
        return sign + ui.string(R.string.percent_value, abs(points))
    }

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
