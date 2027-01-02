package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextPaint
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.stateDescriptionCompat

private const val SWITCH_WIDTH_DP = 52f
private const val SWITCH_HEIGHT_DP = 32f
private const val KNOB_DP = 24f
private const val KNOB_HELD_DP = 30f
private const val KNOB_GAP_DP = 4f
private const val TRACK_DP = 4f
private const val TICK_DP = 3f
private const val TICK_BELOW_DP = 18f
private const val THUMB_DP = 20f

/** The segmented control's thumb at the default font size; a larger font grows it to fit its text. */
private const val SEGMENT_HEIGHT_DP = 28f

/** Above and below an option's text, inside the thumb, once the font has outgrown [SEGMENT_HEIGHT_DP]. */
private const val SEGMENT_TEXT_PAD_DP = 6f
private const val SEGMENT_INSET_DP = 2f
private const val SEGMENT_PAD_DP = 14f
private const val SEGMENT_FIT_PAD_DP = 4f
private const val SEGMENT_MIN_SP = 9f

/** What the page margins and the card's padding take off the screen's width, at the narrowest, in dp. */
private const val SEGMENT_MARGIN_DP = 72f
private const val SEGMENT_TRACK_RADIUS_DP = 9f
private val SEGMENT_THUMB_RADIUS_DP = Space.inner(SEGMENT_TRACK_RADIUS_DP, SEGMENT_INSET_DP)

private const val CHECK_DP = 20f

/**
 * A labelled on/off row: the platform Switch, so accessibility and focus come with it, drawn as an iOS
 * switch -- an accent track when on, a round white knob.
 */
internal fun Ui.toggle(
    label: CharSequence,
    checked: Boolean,
    tile: Tile? = null,
    onChange: (Boolean) -> Unit,
): Switch =
    Switch(context).apply {
        text = label
        if (tile != null) {
            setCompoundDrawablesRelative(tileIcon(tile), null, null, null)
            compoundDrawablePadding = dp(Space.M)
        }
        setTextSize(TypedValue.COMPLEX_UNIT_SP, Type.BODY)
        setTextColor(palette.ink)
        typeface = Type.face
        isChecked = checked
        // The track draws the knob too; the platform's thumb only gives the switch its width.
        thumbDrawable = clearThumb()
        trackDrawable = switchArt()
        switchMinWidth = dp(SWITCH_WIDTH_DP)
        splitTrack = false
        thumbTintList = null
        trackTintList = null
        minHeight = dp(Space.ROW)
        // A label that wraps keeps clear of the dividers: the height is a minimum, the padding is what it grows by.
        setPaddingRelative(0, dp(Space.S), 0, dp(Space.S))
        setOnCheckedChangeListener { row, on ->
            onChange(on)
            if (on) (row.compoundDrawablesRelative[0] as? MovingIcon)?.play()
        }
        quietPlatformClick(this)
    }

/**
 * An iOS segmented control: options side by side on a tinted track, the selected one on a raised thumb
 * that slides. The thumb is a block behind the labels rather than a background on the chosen one, so it
 * can slide from the old option to the new instead of jumping.
 *
 * It paints itself. Until 3.0.1 it drew the selection once and left it, which was invisible on Theme
 * and Orientation -- both rebuild the activity, so a fresh control was built already showing the new
 * choice -- and plainly broken on Macro buttons, which rebuilds nothing and so never moved at all.
 */
internal fun Ui.segmented(
    options: List<CharSequence>,
    selected: Int,
    /** The unchosen options' label: set it where the track is not the theme's own. */
    offInk: Int = palette.ink,
    onSelect: (Int) -> Unit,
): View = segmentedControl(options, selected, false, offInk, onSelect)

/** A [segmented] control that spans the whole width it is given, its options sharing it equally. */
internal fun Ui.segmentedFull(
    options: List<CharSequence>,
    selected: Int,
    onSelect: (Int) -> Unit,
): View = segmentedControl(options, selected, true, palette.ink, onSelect)

/**
 * Shrinks every label of a segmented control, together, until its longest word fits a segment's [share] of
 * width and its whole text fits two lines, so a label wraps between words and is never cut or split.
 */
private fun Ui.fitLabels(
    labels: LinearLayout,
    options: List<CharSequence>,
    share: Int,
    paint: TextPaint,
) {
    val avail = share - 2 * dp(SEGMENT_FIT_PAD_DP)
    var sp = Type.SMALL
    while (sp > SEGMENT_MIN_SP) {
        paint.textSize =
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, context.resources.displayMetrics)
        val fits =
            options.all { label ->
                val words = label.toString().split(' ')
                words.all { paint.measureText(it) <= avail } && paint.measureText(label.toString()) <= 1.8f * avail
            }
        if (fits) break
        sp -= 0.5f
    }
    for (i in options.indices) (labels.getChildAt(i) as TextView).setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
}

private fun Ui.segmentedControl(
    options: List<CharSequence>,
    selected: Int,
    stretch: Boolean,
    offInk: Int,
    onSelect: (Int) -> Unit,
): View {
    val inset = dp(SEGMENT_INSET_DP)
    // Every option is the width of the widest, measured in the bold face it takes when chosen, rather than
    // left to wrap. Equal widths are what let the thumb move by sliding alone: a thumb that had to change
    // width as it went would set its own layout params mid-slide, and the layout that followed would
    // cancel the animation it was in.
    val paint =
        TextPaint().apply {
            typeface = Type.bold
            textSize =
                TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP,
                    Type.SMALL,
                    context.resources.displayMetrics,
                )
        }
    val natural = options.maxOf { paint.measureText(it.toString()) }.toInt() + 2 * dp(SEGMENT_PAD_DP)
    // Never wider than the screen less the page and card margins: past that the labels share the room and
    // wrap onto a second line, rather than the control running off the card's edge.
    val room = context.resources.displayMetrics.widthPixels - dp(SEGMENT_MARGIN_DP) - 2 * inset
    val width = Squeeze.segmentWidth(natural, options.size, room)
    // The height is worked out the same way, from the text, so a large font size grows the thumb instead
    // of clipping its labels. The whole control is then at least a touch target tall: the room above and
    // below the drawn track is clear, and every option's label reaches through it to take the tap.
    val lines = paint.fontMetricsInt
    // Two rows only when the widest label cannot sit on one line in its segment, so controls whose labels
    // fit share one height even when squeezed.
    val rows = if (natural - 2 * dp(SEGMENT_PAD_DP) > width - 2 * dp(SEGMENT_FIT_PAD_DP)) 2 else 1
    val height = maxOf(dp(SEGMENT_HEIGHT_DP), rows * (lines.bottom - lines.top) + 2 * dp(SEGMENT_TEXT_PAD_DP))
    val touch = maxOf(dp(Space.TOUCH), height + 2 * inset)
    val slack = (touch - height) / 2 - inset
    val labels =
        LinearLayout(context).apply {
            options.forEach { label ->
                addView(
                    text(label, Type.SMALL, palette.ink).apply { gravity = Gravity.CENTER },
                    if (stretch) {
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                    } else {
                        LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT)
                    },
                )
            }
        }
    if (!stretch) fitLabels(labels, options, width, paint)
    // One option's width: fixed when the control is its natural size, measured at layout when it stretches.
    var cell = width
    val fill =
        View(context).apply {
            val raised = if (palette.dark) palette.off else palette.card
            background =
                rounded(raised, SEGMENT_THUMB_RADIUS_DP).apply {
                    if (!palette.dark) setStroke(dp(Space.HAIR), palette.track)
                }
            layoutParams =
                FrameLayout
                    .LayoutParams(width, height, Gravity.CENTER_VERTICAL or Gravity.START)
                    .apply { marginStart = inset }
        }
    val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    var current = selected
    var shown = false

    fun paint(animate: Boolean) {
        // Slid only once the control has been seen somewhere. The first placement is the control
        // appearing, and a thumb sliding in from the left on every page open would read as the choice
        // having just changed when nothing has. Animations off in system settings means it never slides.
        val moves = animate && shown && Motion.enabled()
        for (i in options.indices) {
            val option = labels.getChildAt(i) as TextView
            val on = i == current
            option.typeface = if (on) Type.bold else Type.face
            option.isSelected = on
            option.stateDescriptionCompat = if (on) string(R.string.chosen) else null
            val ink = if (on) palette.ink else offInk
            option.setTextColor(ink)
        }
        // The thumb starts at the start edge, so it slides towards the left in Arabic.
        val x = (current * cell).toFloat() * if (rtl) -1 else 1
        if (moves) {
            fill
                .animate()
                .translationX(x)
                .setDuration(Motion.ms(Motion.PRESS))
                .setInterpolator(controlEase)
                .start()
        } else {
            fill.animate().cancel()
            fill.translationX = x
        }
        shown = true
    }

    for (i in options.indices) {
        val option = labels.getChildAt(i)
        tappable(option, SEGMENT_THUMB_RADIUS_DP) {
            if (current != i) {
                current = i
                paint(animate = true)
                onSelect(i)
            }
        }
        // The press and the focus ring land on the thumb's shape, not on the taller target around it.
        option.foreground = InsetDrawable(option.foreground, 0, slack + inset, 0, slack + inset)
    }
    return FrameLayout(context).apply {
        val trackArt = rounded(palette.faint, SEGMENT_TRACK_RADIUS_DP)
        background = InsetDrawable(trackArt, 0, slack, 0, slack)
        // After the background: a drawable with insets resets the view's padding to those insets.
        setPadding(0, 0, 0, 0)
        addView(fill)
        addView(
            labels,
            FrameLayout
                .LayoutParams(
                    if (stretch) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT,
                    touch,
                ).apply {
                    leftMargin = inset
                    rightMargin = inset
                },
        )
        paint(animate = false)
        if (stretch) {
            addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
                val share = (right - left - 2 * inset) / options.size
                if (share > 0 && share != cell) {
                    cell = share
                    fitLabels(labels, options, share, paint)
                    fill.layoutParams = (fill.layoutParams as FrameLayout.LayoutParams).apply { this.width = share }
                    paint(animate = false)
                }
            }
        }
    }
}

/**
 * A two-way switch whose words are set as large as a row's and never wrap: the options share the width, and stand
 * one above the other where the words do not fit side by side.
 */
internal fun Ui.pairSwitch(
    options: List<CharSequence>,
    selected: Int,
    onSelect: (Int) -> Unit,
): View {
    val row = PairRow(context)
    val inset = dp(SEGMENT_INSET_DP)
    row.setPadding(inset, inset, inset, inset)
    row.background = rounded(palette.faint, SEGMENT_TRACK_RADIUS_DP)
    val raised = if (palette.dark) palette.off else palette.card
    var current = selected

    fun paint() {
        for (i in options.indices) {
            val option = row.getChildAt(i) as TextView
            val on = i == current
            option.typeface = if (on) Type.bold else Type.face
            option.background = if (on) rounded(raised, SEGMENT_THUMB_RADIUS_DP) else null
            // After the background: one with insets would reset the padding.
            option.setPadding(dp(Space.M), 0, dp(Space.M), 0)
            option.isSelected = on
            option.stateDescriptionCompat = if (on) string(R.string.chosen) else null
        }
    }
    options.forEachIndexed { i, label ->
        val option =
            text(label, Type.BODY, palette.ink).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                minHeight = dp(Space.TOUCH)
            }
        row.addView(option, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        tappable(option, SEGMENT_THUMB_RADIUS_DP) {
            if (current != i) {
                current = i
                paint()
                onSelect(i)
            }
        }
    }
    paint()
    return row
}

/** A row of equal options that turns into a column when the widest does not fit its share. */
private class PairRow(
    context: Context,
) : LinearLayout(context) {
    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        var widest = 0
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        for (i in 0 until childCount) {
            getChildAt(i).measure(free, free)
            widest = maxOf(widest, getChildAt(i).measuredWidth)
        }
        val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        val stacked = Squeeze.stacks(widest * childCount, room)
        orientation = if (stacked) VERTICAL else HORIZONTAL
        for (i in 0 until childCount) {
            val params = getChildAt(i).layoutParams as LayoutParams
            params.width = if (stacked) LayoutParams.MATCH_PARENT else 0
            params.weight = if (stacked) 0f else 1f
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

/** A plain slider: a rounded track filled in the accent, a dot under each step, and a round white thumb. */
internal fun Ui.ruler(
    max: Int,
    progress: Int,
    dots: Boolean = true,
    onChange: (Int) -> Unit,
): SeekBar =
    SeekBar(context).apply {
        this.max = max
        this.progress = progress
        progressDrawable = sliderTrack()
        // The dot sits under the track: the inset above it shifts it down by half the inset.
        tickMark =
            InsetDrawable(
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(palette.dim)
                    alpha = Ui.TICK_ALPHA
                    setSize(dp(TICK_DP), dp(TICK_DP))
                },
                0,
                dp(TICK_BELOW_DP),
                0,
                0,
            ).takeIf { dots }
        // A white thumb on the light theme's white card needs a rim that shows: the track's ink, 3:1 on the card.
        val rim = if (palette.dark) palette.line else palette.track
        thumb = HandleArt(dp(THUMB_DP), Ui.KNOB_COLOR, rim, dp(Space.HAIR).toFloat())
        progressTintList = null
        progressBackgroundTintList = null
        thumbTintList = null
        tickMarkTintList = null
        splitTrack = false
        minimumHeight = dp(Space.TOUCH)
        // Owner, 2026-12-03: room above the track, clear of the label and its value, and below the step dots, clear
        // of what follows.
        setPadding(paddingLeft, dp(Space.M), paddingRight, dp(Space.XL))
        setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    seekBar: SeekBar?,
                    value: Int,
                    fromUser: Boolean,
                ) {
                    if (fromUser) onChange(value)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit

                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            },
        )
    }

/** A labelled slider over [steps] steps, with what the step means written beside the label as it moves. */
internal fun Ui.slider(
    label: CharSequence,
    steps: Int,
    progress: Int,
    valueOf: (Int) -> CharSequence,
    tile: Tile? = null,
    /** A dot under each step; off where there are too many to tell apart. */
    dots: Boolean = true,
    onChange: (Int) -> Unit,
): LinearLayout =
    LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val shown = valueOf(progress)
        val value = secondary(shown, Type.VALUE, palette.dim)
        val named = if (tile == null) text(label, Type.BODY, palette.ink) else tiledLabel(label, tile)
        addView(
            row(named, value).apply {
                minimumHeight = 0
                setPadding(0, dp(Space.M), 0, 0)
            },
        )
        // A screen reader reads a slider as a percentage of its range unless told otherwise, and "40
        // percent" says nothing about a key size of 1.4x. It is told what the row shows instead.
        lateinit var track: SeekBar
        track =
            ruler(steps, progress, dots) { step ->
                val now = valueOf(step)
                value.text = now
                track.stateDescriptionCompat = now
                onChange(step)
            }
        track.contentDescription = label
        track.stateDescriptionCompat = shown
        addView(track)
    }

/**
 * One of [names], a row each with a separator between, the chosen one marked with an accent check. Meant
 * to sit in a [Column.card]. [onPick] gets the index.
 */
internal fun Ui.choices(
    names: List<CharSequence>,
    selected: Int,
    onPick: (Int) -> Unit,
): LinearLayout =
    LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        // The check moves itself. A caller that rebuilt the page to move it would throw away the scroll
        // position with it, which on a list longer than the screen puts the user back at the top every
        // time they pick -- the list of things a shape can run is exactly that long.
        val rows = ArrayList<LinearLayout>(names.size)
        val checks = ArrayList<View>(names.size)
        var current = selected

        fun paint() {
            rows.forEachIndexed { i, row ->
                val chosen = i == current
                checks[i].visibility = if (chosen) View.VISIBLE else View.INVISIBLE
                row.isSelected = chosen
                row.stateDescriptionCompat = if (chosen) string(R.string.chosen) else null
            }
        }
        names.forEachIndexed { i, name ->
            if (i > 0) addView(hairline(), ViewGroup.LayoutParams.MATCH_PARENT, dp(Space.HAIR))
            val row = field(name)
            row.minimumHeight = dp(Space.TOUCH)
            val check =
                Glyph(context, Glyph.Shape.CHECK, palette.accent).apply {
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
            row.addView(check, LinearLayout.LayoutParams(dp(CHECK_DP), dp(CHECK_DP)))
            rows += row
            checks += check
            pressScales(row)
            tappable(row) {
                current = i
                paint()
                onPick(i)
            }
            addView(row)
        }
        paint()
    }

private fun Ui.switchArt(): Drawable =
    SwitchArt(
        width = dp(SWITCH_WIDTH_DP),
        height = dp(SWITCH_HEIGHT_DP),
        gap = dp(KNOB_GAP_DP).toFloat(),
        knob = dp(KNOB_DP).toFloat(),
        wide = dp(KNOB_HELD_DP).toFloat(),
        off = palette.track,
        on = palette.accent,
        dot = Ui.KNOB_COLOR,
        rim = if (palette.dark) null else palette.line,
        rimWidth = dp(Space.HAIR).toFloat(),
        rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL,
    )

private fun Ui.clearThumb(): Drawable =
    GradientDrawable().apply {
        setColor(Color.TRANSPARENT)
        setSize(dp(SWITCH_WIDTH_DP) / 2, dp(SWITCH_HEIGHT_DP))
    }

/** The track: a rounded line in the track colour, with the part up to the thumb in the accent. */
private fun Ui.sliderTrack(): Drawable {
    fun bar(color: Int) = rounded(color, TRACK_DP / 2).apply { setSize(0, dp(TRACK_DP)) }
    val layers =
        LayerDrawable(
            arrayOf(bar(palette.track), ClipDrawable(bar(palette.accent), Gravity.START, ClipDrawable.HORIZONTAL)),
        )
    layers.setId(0, android.R.id.background)
    layers.setId(1, android.R.id.progress)
    for (i in 0 until 2) {
        layers.setLayerGravity(i, Gravity.CENTER_VERTICAL)
        layers.setLayerHeight(i, dp(TRACK_DP))
    }
    return layers
}
