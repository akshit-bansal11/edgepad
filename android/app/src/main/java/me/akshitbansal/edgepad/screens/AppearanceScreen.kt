package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.overlayLook
import me.akshitbansal.edgepad.readsOn
import me.akshitbansal.edgepad.surface.Backdrop
import me.akshitbansal.edgepad.surface.ClockHours
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.SurfaceInks
import java.util.Date
import kotlin.math.roundToInt

/**
 * What the control surface is drawn in: one colour for every control, what sits behind them (the theme,
 * a colour, a gradient or an image), and a pattern over that, with a preview that follows every change.
 * The background and the pattern are each a segmented control, the same one Settings uses.
 *
 * A choice that changes which rows a block shows refills the rows under its control and leaves the control
 * itself alone, so its thumb slides to the new choice rather than being drawn again already there.
 */
object AppearanceScreen {
    private const val PERCENT = 100
    private const val OPACITY_STEPS = 20
    private const val PREVIEW_DP = 160f
    private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val angleRange = StepRange(0f, Settings.MAX_ANGLE, 15f)
    private val sizeRange = StepRange(Settings.MIN_PATTERN_SIZE, Settings.MAX_PATTERN_SIZE, 4f)

    private val backgroundNames =
        mapOf(
            Settings.Background.THEME to R.string.background_theme,
            Settings.Background.COLOR to R.string.background_color,
            Settings.Background.GRADIENT to R.string.background_gradient,
            Settings.Background.IMAGE to R.string.background_image,
        )
    private val patternNames =
        mapOf(
            Settings.Pattern.NONE to R.string.pattern_none,
            Settings.Pattern.SQUARES to R.string.pattern_squares,
            Settings.Pattern.DOTS to R.string.pattern_dots,
            Settings.Pattern.CHECKER to R.string.pattern_checker,
        )

    fun header(
        ui: Ui,
        title: String,
    ): TextView =
        ui.text(title, Type.SMALL, ui.palette.dim, face = Type.bold).apply {
            isAccessibilityHeading = true
            setPadding(0, ui.dp(Space.M), 0, ui.dp(Space.XS))
        }

    /** The preview in a container of its own, its picture rounded a step tighter than the card round it. */
    fun previewPanel(
        ui: Ui,
        preview: Preview,
    ): View =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            background = ui.rounded(ui.palette.card, Space.CARD_RADIUS)
            setPadding(ui.dp(Space.CARD_PAD), 0, ui.dp(Space.CARD_PAD), ui.dp(Space.CARD_PAD))
            preview.background = ui.rounded(ui.palette.background, Space.TILE_RADIUS)
            preview.clipToOutline = true
            addView(header(ui, ui.string(R.string.appearance_preview)))
            addView(preview, LinearLayout.LayoutParams(MATCH, ui.dp(PREVIEW_DP)))
        }

    /** Auto follows the background; custom shows a picker whose colour every control shares. */
    fun controlColor(
        ui: Ui,
        settings: Settings,
    ): View =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            val details = block(ui)
            val fill = {
                details.removeAllViews()
                val chosen = settings.controlColor
                if (chosen != null) {
                    val grounds = Backdrop(settings, resources.displayMetrics.density, ui.palette.background).grounds
                    val note = OverlayControls.unreadableNote(ui)
                    note.visibility = if (readsOn(chosen, grounds)) View.GONE else View.VISIBLE
                    details.addView(line(ui))
                    details.addView(
                        ColorPicker.build(ui, ui.string(R.string.control_color), chosen, editable = true) {
                            settings.controlColor = it
                            note.visibility = if (readsOn(it, grounds)) View.GONE else View.VISIBLE
                        },
                    )
                    details.addView(note)
                }
            }
            val modes = listOf(ui.string(R.string.control_color_auto), ui.string(R.string.control_color_custom))
            addView(
                pills(ui, modes, if (settings.controlColor == null) 0 else 1) { i ->
                    settings.controlColor = if (i == 0) null else ui.palette.ink
                    fill()
                },
            )
            addView(details)
            fill()
        }

    /** The kind of background, then the rows that kind needs. */
    fun background(
        ui: Ui,
        settings: Settings,
        preview: Preview,
        onPickImage: () -> Unit,
    ): View =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            val kinds = Settings.Background.entries
            val names = kinds.map { ui.string(backgroundNames.getValue(it)) }
            val details = block(ui)
            addView(
                pills(ui, names, kinds.indexOf(settings.background)) { i ->
                    settings.background = kinds[i]
                    preview.update()
                    backgroundRows(ui, settings, preview, onPickImage, details)
                },
            )
            addView(details)
            backgroundRows(ui, settings, preview, onPickImage, details)
        }

    /** The rows the chosen kind of background needs, into [into]: none, a colour, a gradient's three, a picture. */
    private fun backgroundRows(
        ui: Ui,
        settings: Settings,
        preview: Preview,
        onPickImage: () -> Unit,
        into: LinearLayout,
    ) {
        into.removeAllViews()
        into.apply {
            val colour = {
                addView(line(ui))
                addView(
                    ColorPicker.build(ui, ui.string(R.string.background_color), settings.backgroundColor, true) {
                        settings.backgroundColor = it
                        preview.update()
                    },
                )
            }
            when (settings.background) {
                Settings.Background.THEME -> {
                    Unit
                }

                Settings.Background.COLOR -> {
                    colour()
                }

                Settings.Background.GRADIENT -> {
                    colour()
                    addView(line(ui))
                    addView(
                        ColorPicker.build(ui, ui.string(R.string.gradient_end), settings.gradientEnd, true) {
                            settings.gradientEnd = it
                            preview.update()
                        },
                    )
                    addView(line(ui))
                    addView(
                        ui.slider(
                            ui.string(R.string.gradient_angle),
                            angleRange.steps,
                            angleRange.stepOf(settings.gradientAngle),
                            { step -> ui.string(R.string.degrees_value, angleRange.valueAt(step).roundToInt()) },
                        ) { step ->
                            settings.gradientAngle = angleRange.valueAt(step)
                            preview.update()
                        },
                    )
                }

                Settings.Background.IMAGE -> {
                    val present = settings.backgroundImage.exists()
                    val state = if (present) R.string.background_image_set else R.string.background_image_none
                    val pick =
                        ui.chip(ui.string(R.string.background_pick_image), onPickImage).apply {
                            // The one action on this card, so it takes the tinted accent rather than a neutral fill.
                            background.setTint(ui.palette.accentSoft)
                            setTextColor(ui.palette.accent)
                        }
                    addView(line(ui))
                    addView(ui.field(ui.string(state), pick))
                }
            }
        }
    }

    /** The pattern over the background, and while there is one, its size, strength and colour. */
    fun pattern(
        ui: Ui,
        settings: Settings,
        preview: Preview,
    ): View =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            val patterns = Settings.Pattern.entries
            val names = patterns.map { ui.string(patternNames.getValue(it)) }
            val details = block(ui)
            addView(
                pills(ui, names, patterns.indexOf(settings.pattern)) { i ->
                    settings.pattern = patterns[i]
                    preview.update()
                    patternRows(ui, settings, preview, details)
                },
            )
            addView(details)
            patternRows(ui, settings, preview, details)
        }

    /** While there is a pattern, its size, strength and colour, into [into]. */
    private fun patternRows(
        ui: Ui,
        settings: Settings,
        preview: Preview,
        into: LinearLayout,
    ) {
        into.removeAllViews()
        if (settings.pattern == Settings.Pattern.NONE) return
        into.apply {
            addView(line(ui))
            addView(
                ui.slider(
                    ui.string(R.string.pattern_size),
                    sizeRange.steps,
                    sizeRange.stepOf(settings.patternSize),
                    { step -> ui.string(R.string.dial_length_value, sizeRange.valueAt(step).roundToInt()) },
                ) { step ->
                    settings.patternSize = sizeRange.valueAt(step)
                    preview.update()
                },
            )
            addView(line(ui))
            addView(
                ui.slider(
                    ui.string(R.string.pattern_opacity),
                    OPACITY_STEPS,
                    (settings.patternOpacity * OPACITY_STEPS).roundToInt(),
                    { step -> ui.string(R.string.percent_value, step * PERCENT / OPACITY_STEPS) },
                ) { step ->
                    settings.patternOpacity = step / OPACITY_STEPS.toFloat()
                    preview.update()
                },
            )
            addView(line(ui))
            addView(
                ColorPicker.build(ui, ui.string(R.string.pattern_color), settings.patternColor, true) {
                    settings.patternColor = it
                    preview.update()
                },
            )
        }
    }

    /**
     * One segment per option, the chosen one on the raised thumb.
     * Until 3.2 this was a row of chips of its own, a second control for the job Settings' segmented control
     * already did; the segmented control moves its own thumb, so [onPick] only has the rows under it to redo.
     * It spans the whole card, its options sharing the width.
     */
    private fun pills(
        ui: Ui,
        names: List<CharSequence>,
        chosen: Int,
        onPick: (Int) -> Unit,
    ): View =
        FrameLayout(ui.context).apply {
            setPadding(0, ui.dp(Space.S), 0, ui.dp(Space.S))
            val at = FrameLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(ui.segmentedFull(names, chosen, onPick), at)
        }

    /** An empty run of rows, filled and refilled by the block it sits in. */
    private fun block(ui: Ui): LinearLayout = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }

    /** A separator between two rows of a block, which sits in a card. */
    private fun line(ui: Ui): View =
        ui.hairline().apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(Space.HAIR))
        }

    /** A strip of the surface's background as the settings now describe it, clipped to its rounded outline. */
    class Preview(
        context: Context,
        private val settings: Settings,
    ) : View(context) {
        /** Android lint requires a (Context) constructor on every custom View; nothing inflates this one. */
        constructor(context: Context) : this(context, Settings(context))

        private val density = resources.displayMetrics.density
        private val palette = Palette.of(context)
        private var backdrop = Backdrop(settings, density, palette.background)
        private val clock = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private val caption = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private val corner = context.getString(R.string.dial_volume_short)

        // In the clock overlay's own 12 or 24 h, which need not be the phone's.
        private val time =
            DateFormat
                .format(
                    DateFormat.getBestDateTimePattern(
                        context.resources.configuration.locales[0],
                        if (settings.overlayLook(Overlay.CLOCK).hours == ClockHours.H12) "hm" else "Hm",
                    ),
                    Date(),
                ).toString()

        init {
            contentDescription = context.getString(R.string.background_preview_description)
            dress()
            load()
        }

        // A picture proves dark or light only once decoded.
        private fun load() {
            backdrop.load(this) {
                dress()
                invalidate()
            }
        }

        /** The hub's own colours over the background, the ones the surface draws with there. */
        private fun dress() {
            val inks = SurfaceInks(palette, backdrop, settings.controlColor)
            clock.color = inks.ink
            clock.typeface = Type.black
            clock.textSize = sp(CLOCK_SP)
            caption.color =
                when {
                    !backdrop.themed -> inks.dim
                    inks.custom -> inks.ink
                    else -> palette.dim
                }
            caption.typeface = Type.bold
            caption.textSize = sp(CAPTION_SP)
        }

        /** Re-reads the settings; the backdrop reads them once, when it is made. */
        fun update() {
            backdrop = Backdrop(settings, density, palette.background)
            dress()
            load()
            // Before the first layout there is no size, and an image cannot be cropped to nothing.
            if (width > 0 && height > 0) backdrop.resize(width, height)
            invalidate()
        }

        override fun onSizeChanged(
            w: Int,
            h: Int,
            oldw: Int,
            oldh: Int,
        ) {
            super.onSizeChanged(w, h, oldw, oldh)
            backdrop.resize(w, h)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            backdrop.draw(canvas)
            // The hub over it, so the contrast of what is drawn there can be judged against the chosen background.
            canvas.drawText(time, width / 2f, height / 2f, clock)
            canvas.drawText(corner, width / 2f, height / 2f + CAPTION_SP * density * 2f, caption)
        }

        private fun sp(value: Float) =
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

        private companion object {
            const val CLOCK_SP = 34f
            const val CAPTION_SP = 12f
        }
    }
}
