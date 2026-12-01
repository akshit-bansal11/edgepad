package me.akshitbansal.edgepad.screens

import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Sounds
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type

private const val SECTION_TOP_DP = 24f
private const val FOCUS_RING_DP = 2f

/** How far a scrolling page fades out at its top and bottom edge. */
const val FADE_EDGE_DP = 24f

private const val KNOB_DP = 26f
private const val KNOB_GAP_DP = 2f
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

private const val CHIP_DP = 32f
private const val BACK_ICON_DP = 26f
private const val CHECK_DP = 20f
private const val LEAD_DP = 24f

// A laptop's row: the Devices list's, and the larger one that heads the Settings hub.
private const val LAPTOP_ROW_DP = 64f
private const val LAPTOP_ROW_LARGE_DP = 72f
private const val LAPTOP_TILE_DP = 36f
private const val LAPTOP_TILE_LARGE_DP = 44f

/**
 * The screens' shared look, after Edgepad 2.0: iOS-style grouped cards on a soft ground, Lato in three
 * weights, sentence case, a nav bar with an accent back link, rounded buttons, an iOS switch and segmented
 * control, and one accent for what is selected, on or the main action. Builders only; each screen assembles
 * its own page from them.
 */
class Ui(
    val context: Context,
) {
    /** Names the page back leads to on every bar built, in place of the one a page gives; null leaves them as given. */
    var backOverride: CharSequence? = null

    /** Names the screen being built, so [page] keeps a scroll position per screen; null remembers nothing. */
    var pageKey: String? = null
    private val scrolled = HashMap<String, Int>()

    enum class Style {
        /** The one main action on a page: an accent fill. */
        FILLED,

        /** A strong secondary action: a tinted accent fill. */
        OUTLINED,

        /** A way out or aside: accent text alone. */
        QUIET,
    }

    val palette = Palette.of(context)
    private val density = context.resources.displayMetrics.density

    fun dp(value: Float): Int = (value * density).toInt().coerceAtLeast(1)

    fun string(
        resId: Int,
        vararg args: Any,
    ): String = context.getString(resId, *args)

    /**
     * A page that scrolls when it must and otherwise fills the screen, so [Column.grow] can push content
     * down. A [bar] stays put above the scrolling part and a [footer] below it.
     */
    fun page(
        bar: View? = null,
        centred: Boolean = false,
        footer: (Column.() -> Unit)? = null,
        fill: Column.() -> Unit,
    ): LinearLayout {
        val column =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                if (centred) gravity = Gravity.CENTER_HORIZONTAL
            }
        Column(this, column).fill()
        val side = dp(Space.PAGE)
        val end = dp(if (footer == null) Space.XL else Space.M)
        val top = if (bar == null) dp(Space.XL) else 0
        val pinned =
            footer?.let { build ->
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(side, 0, side, dp(Space.S))
                    Column(this@Ui, this).build()
                }
            }
        // The padding is the column's, not the scroll view's: a scroll view draws its fades inside its own padding,
        // so padding there put the bottom fade well above the screen's edge as a band with a hard line under it.
        column.setPadding(side, top, side, end)
        val scroll =
            ScrollView(context).apply {
                isFillViewport = true
                isVerticalScrollBarEnabled = false
                // DES-D26: content fades at an edge it scrolls under; the platform draws nothing when it fits.
                isVerticalFadingEdgeEnabled = true
                setFadingEdgeLength(dp(FADE_EDGE_DP))
                addView(
                    column,
                    ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
                )
            }
        remember(scroll)
        val root =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(palette.background)
                if (bar != null) addView(bar)
                addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
                if (pinned != null) addView(pinned)
            }
        // Edge-to-edge is enforced from targetSdk 35: keep content clear of the system bars and the cutout.
        root.setOnApplyWindowInsetsListener { page, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            // An open keyboard covers the bottom of the page unless the page makes room for it, as the bars' own
            // inset is already inside the keyboard's. Only a page with a text field ever sees one.
            val bottom = maxOf(bars.bottom, insets.getInsets(WindowInsets.Type.ime()).bottom)
            page.setPadding(bars.left, barsTop(page, insets), bars.right, 0)
            if (pinned == null) {
                column.setPadding(side, top, side, end + bottom)
            } else {
                pinned.setPadding(side, 0, side, dp(Space.S) + bottom)
            }
            insets
        }
        return root
    }

    /** Drops the remembered scroll of the page named [key], so it opens at the top next time. */
    fun forgetScroll(key: String) {
        scrolled.remove(key)
    }

    /** Records [scroll]'s offset under [pageKey] and, once the page has laid out, puts it back where it was. */
    private fun remember(scroll: ScrollView) {
        val key = pageKey ?: return
        scroll.setOnScrollChangeListener { _, _, y, _, _ -> scrolled[key] = y }
        val saved = scrolled[key] ?: return
        scroll.addOnLayoutChangeListener(
            object : View.OnLayoutChangeListener {
                override fun onLayoutChange(
                    v: View,
                    left: Int,
                    top: Int,
                    right: Int,
                    bottom: Int,
                    oldLeft: Int,
                    oldTop: Int,
                    oldRight: Int,
                    oldBottom: Int,
                ) {
                    if (scroll.getChildAt(0).height == 0) return
                    scroll.removeOnLayoutChangeListener(this)
                    scroll.scrollTo(0, saved)
                }
            },
        )
    }

    /** Keeps a full-screen view clear of the system bars and the display cutout, which edge-to-edge no longer does. */
    fun padToBars(view: View) {
        view.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(bars.left, barsTop(v, insets), bars.right, bars.bottom)
            insets
        }
        // A screen rebuilt in place (Capture, on the laptop's features) joins a window whose insets were already
        // delivered, so ask again or its title sits under the camera cutout.
        view.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    v.requestApplyInsets()
                }

                override fun onViewDetachedFromWindow(v: View) = Unit
            },
        )
    }

    /**
     * A screen's nav bar. With somewhere to go back to, an accent chevron and [backLabel] (the screen it
     * returns to) sit at the start and [title] is centred; a top-level screen passes no [onBack] and shows its
     * name as a [Column.largeTitle] instead, so [title] is then only read out, not drawn, unless there is a
     * [lead] such as the mark. [actions] sit at the far end.
     */
    fun bar(
        title: CharSequence,
        onBack: (() -> Unit)?,
        vararg actions: View,
        lead: View? = null,
        backLabel: CharSequence? = null,
    ): FrameLayout =
        NavBar(context).apply {
            minimumHeight = dp(Space.BAR)
            setPadding(dp(Space.XS), 0, dp(Space.XS), 0)
            val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
            val match = ViewGroup.LayoutParams.MATCH_PARENT
            val start =
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    if (onBack != null) {
                        val label = backOverride ?: backLabel
                        addView(back(label ?: string(R.string.back), label != null, onBack))
                    } else if (lead != null) {
                        addView(
                            lead,
                            LinearLayout.LayoutParams(dp(LEAD_DP), dp(LEAD_DP)).apply {
                                marginStart = dp(Space.M)
                                marginEnd = dp(Space.S)
                            },
                        )
                    }
                }
            val drawn = onBack != null || lead != null
            val name =
                text(title, Type.LABEL, palette.ink, face = Type.bold).apply {
                    isAccessibilityHeading = true
                    // Never cut short: it wraps on whole words if even alone it does not fit one line.
                    maxLines = 2
                    gravity = Gravity.CENTER
                    visibility = if (drawn && title.isNotEmpty()) View.VISIBLE else View.GONE
                }
            if (lead != null && onBack == null) {
                // Beside the mark the name reads as a label, not a centred title.
                start.addView(name)
            } else {
                addView(name, FrameLayout.LayoutParams(match, wrap, Gravity.CENTER_VERTICAL))
                centred = name
            }
            addView(
                start,
                FrameLayout.LayoutParams(wrap, match).apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                },
            )
            val end =
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    actions.forEach { addView(it) }
                }
            addView(
                end,
                FrameLayout.LayoutParams(wrap, match).apply {
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL
                },
            )
            ends = listOf(start, end)
            // The back link's written name, which is its second child after the chevron.
            if (onBack != null) this.label = (start.getChildAt(0) as ViewGroup).getChildAt(1)
        }

    /** The nav bar's back link: an accent chevron and the name of the screen it returns to. */
    private fun back(
        label: CharSequence,
        named: Boolean,
        onBack: () -> Unit,
    ): LinearLayout =
        LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(Space.TOUCH)
            minimumWidth = dp(Space.TOUCH)
            setPaddingRelative(0, 0, dp(Space.S), 0)
            addView(
                Glyph(context, Glyph.Shape.CHEVRON_LEFT, palette.accent),
                LinearLayout.LayoutParams(dp(BACK_ICON_DP), dp(BACK_ICON_DP)),
            )
            addView(
                text(label, Type.LABEL, palette.accent).apply {
                    maxLines = 1
                    setPaddingRelative(dp(Space.XS), 0, 0, 0)
                },
            )
            // A name that holds the words on screen, and says where Back goes, which sighted users read.
            contentDescription = if (named) string(R.string.back_to, label) else string(R.string.back)
            tappable(this, Space.S, onBack)
        }

    /** An icon-only button in the accent, on a full-size touch target, named for screen readers and long-press alike. */
    fun icon(
        shape: Glyph.Shape,
        label: CharSequence,
        onTap: () -> Unit,
    ): Glyph = icon(shape, label, palette.accent, onTap)

    /** An icon-only button drawn in [color]. */
    fun icon(
        shape: Glyph.Shape,
        label: CharSequence,
        color: Int,
        onTap: () -> Unit,
    ): Glyph =
        Glyph(context, shape, color).apply {
            contentDescription = label
            tooltipText = label
            layoutParams = LinearLayout.LayoutParams(dp(Space.TOUCH), dp(Space.TOUCH))
            tappable(this, Space.TOUCH / 2, onTap)
        }

    fun text(
        value: CharSequence,
        sp: Float,
        color: Int,
        tracking: Float = 0f,
        face: Typeface = Type.face,
    ): TextView =
        TextView(context).apply {
            text = value
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            typeface = face
            letterSpacing = tracking
        }

    /** Secondary text: a sub-line, a value beside a row, a footnote. */
    fun secondary(
        value: CharSequence,
        sp: Float = Type.SMALL,
        color: Int = palette.dim,
        tracking: Float = 0f,
    ): TextView = text(value, sp, color, tracking)

    /** A full-width rounded button. */
    fun button(
        label: CharSequence,
        style: Style,
        onClick: () -> Unit,
    ): TextView {
        val (fill, ink) =
            when (style) {
                Style.FILLED -> palette.accent to palette.onAccent
                Style.OUTLINED -> palette.accentSoft to palette.accent
                Style.QUIET -> Color.TRANSPARENT to palette.accent
            }
        return text(label, Type.LABEL, ink, face = Type.bold).apply {
            gravity = Gravity.CENTER
            minHeight = dp(Space.BUTTON)
            setPadding(dp(Space.L), 0, dp(Space.L), 0)
            background = rounded(fill, Space.CARD_RADIUS)
            tappable(this, Space.CARD_RADIUS, onClick)
        }
    }

    /**
     * A small pill action beside a row, with a full-size touch target around it. [danger] is for something
     * that cannot be taken back from here, such as forgetting the laptop.
     */
    fun chip(
        label: CharSequence,
        onClick: () -> Unit,
    ): TextView = chip(label, false, onClick)

    /** A chip in the danger colour when [danger] is set. */
    fun chip(
        label: CharSequence,
        danger: Boolean,
        onClick: () -> Unit,
    ): TextView =
        text(label, Type.VALUE, if (danger) palette.danger else palette.ink, face = Type.bold).apply {
            gravity = Gravity.CENTER
            minHeight = dp(Space.TOUCH)
            val inset = (dp(Space.TOUCH) - dp(CHIP_DP)) / 2
            background = InsetDrawable(rounded(palette.faint, CHIP_DP / 2), 0, inset, 0, inset)
            // After the background: a drawable with insets resets the view's padding to those insets.
            setPadding(dp(Space.L), 0, dp(Space.L), 0)
            tappable(this, CHIP_DP / 2, onClick)
        }

    /**
     * An on/off [chip]: a CheckBox, so a screen reader says whether it is on, drawn as a pill that fills with the
     * accent and gains a tick when on, so the state is not told by colour alone. [onChange] gets the box, so a refusal
     * can turn it back off.
     */
    fun toggleChip(
        label: CharSequence,
        checked: Boolean,
        onChange: (box: CheckBox, on: Boolean) -> Unit,
    ): CheckBox =
        CheckBox(context).apply {
            buttonDrawable = null
            setTextSize(TypedValue.COMPLEX_UNIT_SP, Type.VALUE)
            typeface = Type.bold
            gravity = Gravity.CENTER
            minHeight = dp(Space.TOUCH)
            // The tick is drawn, not spoken: the checked state already says it.
            contentDescription = label
            val inset = (dp(Space.TOUCH) - dp(CHIP_DP)) / 2
            val dress = { on: Boolean ->
                text = if (on) context.getString(R.string.chip_on, label) else label
                setTextColor(if (on) palette.accent else palette.ink)
                val fill = if (on) palette.accentSoft else palette.faint
                background = InsetDrawable(rounded(fill, CHIP_DP / 2), 0, inset, 0, inset)
                // After the background, which resets the padding to its insets.
                setPadding(dp(Space.L), 0, dp(Space.L), 0)
            }
            isChecked = checked
            dress(checked)
            setOnCheckedChangeListener { _, on ->
                dress(on)
                onChange(this, on)
            }
            quietPlatformClick(this)
        }

    /**
     * Turns [view] on or off: off, it stops answering taps and fades back. Screen readers still reach it and
     * say it is unavailable, so the reason beside it can be found.
     */
    fun enable(
        view: View,
        on: Boolean,
    ) {
        view.isEnabled = on
        view.alpha = if (on) 1f else DISABLED_ALPHA
    }

    /**
     * Asks before something that cannot be taken back from here: [title] and [message] over Cancel and
     * [action], which alone runs [onConfirm]. [owner] is the view the question came from; see [showOver].
     */
    fun confirm(
        owner: View,
        title: CharSequence,
        message: CharSequence,
        action: CharSequence,
        danger: Boolean = true,
        onConfirm: () -> Unit,
    ) {
        AlertDialog
            .Builder(context)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(action) { _, _ -> onConfirm() }
            .setNegativeButton(android.R.string.cancel, null)
            .openOver(owner)
            // AND-B-37: what this asks about cannot be undone, so its button wears the danger colour.
            .getButton(AlertDialog.BUTTON_POSITIVE)
            .takeIf { danger }
            ?.setTextColor(palette.danger)
    }

    /** A filled rounded rectangle: the one shape behind cards, buttons, chips, tiles and keys. */
    fun rounded(
        color: Int,
        radiusDp: Float,
    ): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }

    /** Pressed and focused states for a view drawn without the platform's own button background. */
    fun tappable(
        view: View,
        onClick: () -> Unit,
    ) = tappable(view, 0f, onClick)

    /** As [tappable], with the press and the focus ring rounded to [radius] dp to match the shape they land on. */
    fun tappable(
        view: View,
        radius: Float,
        onClick: () -> Unit,
    ) {
        view.isClickable = true
        view.isFocusable = true
        val corner = if (radius > 0f) dp(radius).toFloat() else 0f
        view.foreground =
            StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_pressed),
                    GradientDrawable().apply {
                        setColor(palette.faint)
                        alpha = PRESS_ALPHA
                        cornerRadius = corner
                    },
                )
                addState(
                    intArrayOf(android.R.attr.state_focused),
                    GradientDrawable().apply {
                        setStroke(dp(FOCUS_RING_DP), palette.accent)
                        cornerRadius = corner
                    },
                )
            }
        // The platform's own click would play whenever the phone's touch sounds are on; the Sounds switch decides.
        view.isSoundEffectsEnabled = false
        view.setOnClickListener {
            Carry.mark(view)
            Sounds.click(view.context)
            onClick()
        }
    }

    /**
     * A labelled on/off row: the platform Switch, so accessibility and focus come with it, drawn as an iOS
     * switch -- an accent track when on, a round white knob.
     */
    fun toggle(
        label: CharSequence,
        checked: Boolean,
        onChange: (Boolean) -> Unit,
    ): Switch =
        Switch(context).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, Type.BODY)
            setTextColor(palette.ink)
            typeface = Type.face
            isChecked = checked
            thumbDrawable = knob()
            trackDrawable = track()
            thumbTintList = null
            trackTintList = null
            minHeight = dp(Space.ROW)
            setOnCheckedChangeListener { _, on -> onChange(on) }
            quietPlatformClick(this)
        }

    /**
     * A platform switch or check box plays its own click whenever the phone's Touch sounds are on; here the Sounds
     * switch decides instead, as it does for [tappable]. The box has already toggled when its click listener runs.
     */
    private fun quietPlatformClick(box: CompoundButton) {
        box.isSoundEffectsEnabled = false
        box.setOnClickListener { Sounds.click(box.context) }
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
    fun segmented(
        options: List<CharSequence>,
        selected: Int,
        onSelect: (Int) -> Unit,
    ): View = segmentedControl(options, selected, false, onSelect)

    /** A [segmented] control that spans the whole width it is given, its options sharing it equally. */
    fun segmentedFull(
        options: List<CharSequence>,
        selected: Int,
        onSelect: (Int) -> Unit,
    ): View = segmentedControl(options, selected, true, onSelect)

    /**
     * Shrinks every label of a segmented control, together, until its longest word fits a segment's [share] of
     * width and its whole text fits two lines, so a label wraps between words and is never cut or split.
     */
    private fun fitLabels(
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

    private fun segmentedControl(
        options: List<CharSequence>,
        selected: Int,
        stretch: Boolean,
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
                background =
                    rounded(if (palette.dark) palette.off else palette.card, SEGMENT_THUMB_RADIUS_DP).apply {
                        if (!palette.dark) setStroke(dp(Space.HAIR), palette.line)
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
            for (i in options.indices) {
                val option = labels.getChildAt(i) as TextView
                val on = i == current
                option.typeface = if (on) Type.bold else Type.face
                option.isSelected = on
                option.stateDescription = if (on) string(R.string.chosen) else null
            }
            // The thumb starts at the start edge, so it slides towards the left in Arabic.
            val x = (current * cell).toFloat() * if (rtl) -1 else 1
            // Slid only once the control has been seen somewhere. The first placement is the control
            // appearing, and a thumb sliding in from the left on every page open would read as the choice
            // having just changed when nothing has. Animations off in system settings means it never slides.
            if (animate && shown && ValueAnimator.areAnimatorsEnabled()) {
                fill
                    .animate()
                    .translationX(x)
                    .setDuration(Motion.PRESS)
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
            background = InsetDrawable(rounded(palette.faint, SEGMENT_TRACK_RADIUS_DP), 0, slack, 0, slack)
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

    /** A plain slider: a rounded track filled in the accent, a dot under each step, and a round white thumb. */
    fun ruler(
        max: Int,
        progress: Int,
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
                        alpha = TICK_ALPHA
                        setSize(dp(TICK_DP), dp(TICK_DP))
                    },
                    0,
                    dp(TICK_BELOW_DP),
                    0,
                    0,
                )
            thumb =
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(KNOB_COLOR)
                    setStroke(dp(Space.HAIR), palette.line)
                    setSize(dp(THUMB_DP), dp(THUMB_DP))
                }
            progressTintList = null
            progressBackgroundTintList = null
            thumbTintList = null
            tickMarkTintList = null
            splitTrack = false
            minimumHeight = dp(Space.TOUCH)
            setPadding(paddingLeft, paddingTop, paddingRight, dp(Space.L))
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

    /** A row: [start] takes the room, [end] sits at the far side. */
    fun row(
        start: View,
        end: View? = null,
    ): LinearLayout =
        LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(Space.ROW)
            addView(start, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (end != null) addView(end)
        }

    /** A separator between two rows in a card. */
    fun hairline(): View = View(context).apply { setBackgroundColor(palette.line) }

    /** True when the screen is wider than tall; pages then split into two columns. */
    val landscape: Boolean
        get() = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    /** A small bold header over a card, in sentence case, lined up with the card's text. */
    fun section(value: CharSequence): TextView =
        text(value, Type.SMALL, palette.dim, face = Type.bold).apply {
            isAccessibilityHeading = true
            setPadding(dp(Space.CARD_PAD), dp(SECTION_TOP_DP), dp(Space.CARD_PAD), dp(Space.S))
        }

    /**
     * A row of a [label] that keeps its own width and a [value] that takes the rest, wrapping on whole words and
     * lined up to the end. For a value too long to share a line, where [field] would squeeze the label.
     */
    fun valueField(
        label: CharSequence,
        value: CharSequence,
    ): LinearLayout =
        LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(Space.TOUCH)
            setPadding(0, dp(Space.S), 0, dp(Space.S))
            addView(text(label, Type.BODY, palette.ink))
            addView(
                secondary(value, Type.VALUE, palette.dim).apply {
                    gravity = Gravity.END
                    setPaddingRelative(dp(Space.M), 0, 0, 0)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
        }

    /** A row with a plain label and [end] at the far side. */
    fun field(
        label: CharSequence,
        end: View? = null,
    ): LinearLayout = row(text(label, Type.BODY, palette.ink), end)

    /**
     * A row of a [label] and a segmented [control]. At large text the two no longer fit side by side, so the
     * label then takes the line above and the control sits under it. [roomy] gives it the height of a [row].
     */
    fun segmentedField(
        label: View,
        control: View,
        roomy: Boolean = true,
    ): LinearLayout =
        StackingRow(context, label, control, dp(Space.M)).apply {
            if (roomy) minimumHeight = dp(Space.ROW)
        }

    fun segmentedField(
        label: CharSequence,
        control: View,
    ): LinearLayout = segmentedField(text(label, Type.BODY, palette.ink), control)

    /**
     * A row that opens another screen: its name, a short summary of what is set there, and a chevron.
     * [onSummary] is handed the summary's view, for a row whose summary changes while the page is open.
     */
    fun link(
        label: CharSequence,
        summary: CharSequence?,
        onOpen: () -> Unit,
        onSummary: (TextView) -> Unit = {},
        summaryLines: Int = 1,
    ): LinearLayout =
        LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(Space.ROW)
            // The name keeps its own width and the summary takes what is left, cut short with an ellipsis.
            // The other way round, a long summary squeezed the name until it wrapped mid-word.
            addView(text(label, Type.BODY, palette.ink))
            addView(
                secondary(summary ?: "", Type.VALUE, palette.dim).apply {
                    gravity = Gravity.END
                    maxLines = summaryLines
                    ellipsize = TextUtils.TruncateAt.END
                    setPaddingRelative(dp(Space.M), 0, 0, 0)
                    onSummary(this)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(
                Glyph(context, Glyph.Shape.CHEVRON_RIGHT, palette.dim),
                LinearLayout.LayoutParams(dp(Space.XL), dp(Space.XL)),
            )
            tappable(this, onOpen)
        }

    /** A labelled slider over [steps] steps, with what the step means written beside the label as it moves. */
    fun slider(
        label: CharSequence,
        steps: Int,
        progress: Int,
        valueOf: (Int) -> CharSequence,
        onChange: (Int) -> Unit,
    ): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val shown = valueOf(progress)
            val value = secondary(shown, Type.VALUE, palette.dim)
            addView(
                field(label, value).apply {
                    minimumHeight = 0
                    setPadding(0, dp(Space.M), 0, 0)
                },
            )
            // A screen reader reads a slider as a percentage of its range unless told otherwise, and "40
            // percent" says nothing about a key size of 1.4x. It is told what the row shows instead.
            lateinit var track: SeekBar
            track =
                ruler(steps, progress) { step ->
                    val now = valueOf(step)
                    value.text = now
                    track.stateDescription = now
                    onChange(step)
                }
            track.contentDescription = label
            track.stateDescription = shown
            addView(track)
        }

    /**
     * One of [names], a row each with a separator between, the chosen one marked with an accent check. Meant
     * to sit in a [Column.card]. [onPick] gets the index.
     */
    fun choices(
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
                    row.stateDescription = if (chosen) string(R.string.chosen) else null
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
                tappable(row) {
                    current = i
                    paint()
                    onPick(i)
                }
                addView(row)
            }
            paint()
        }

    /**
     * A laptop in a card: its icon on an accent tile while [connected] and a faint one otherwise, its [name]
     * in bold over [sub], and [end] at the far side. [large] is the remembered laptop heading the Settings
     * hub; the Devices list's rows are the regular size. One builder for both, so the two cannot drift.
     */
    fun laptop(
        name: CharSequence,
        sub: View?,
        connected: Boolean,
        end: View?,
        large: Boolean = false,
    ): LinearLayout {
        val tile =
            FrameLayout(context).apply {
                background = rounded(if (connected) palette.accent else palette.faint, Space.TILE_RADIUS)
                addView(Glyph(context, Glyph.Shape.LAPTOP, if (connected) palette.onAccent else palette.dim))
            }
        val lines =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(Space.M), 0, dp(Space.M))
                addView(text(name, if (large) Type.LABEL else Type.BODY, palette.ink, face = Type.bold))
                if (sub != null) {
                    addView(
                        sub,
                        LinearLayout
                            .LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            ).apply { topMargin = dp(Space.SUB_GAP) },
                    )
                }
            }
        val side = dp(if (large) LAPTOP_TILE_LARGE_DP else LAPTOP_TILE_DP)
        val start =
            LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(tile, LinearLayout.LayoutParams(side, side).apply { marginEnd = dp(Space.M) })
                addView(lines, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
        return row(start, end).apply { minimumHeight = dp(if (large) LAPTOP_ROW_LARGE_DP else LAPTOP_ROW_DP) }
    }

    private fun track(): Drawable =
        StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), pill(palette.accent))
            addState(intArrayOf(), pill(palette.track))
        }

    // The platform Switch is twice its thumb wide and slides the thumb by one thumb width, so the track is
    // drawn at that size: a 60 by 30 pill whose knob keeps the same 2 dp gap from every edge at both ends.
    private fun pill(color: Int): Drawable =
        rounded(color, (KNOB_DP + 2 * KNOB_GAP_DP) / 2).apply {
            val size = dp(KNOB_DP + 2 * KNOB_GAP_DP)
            setSize(2 * size, size)
        }

    private fun knob(): Drawable {
        val dot =
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(KNOB_COLOR)
                if (!palette.dark) setStroke(dp(Space.HAIR), palette.line)
                setSize(dp(KNOB_DP), dp(KNOB_DP))
            }
        val gap = dp(KNOB_GAP_DP)
        return InsetDrawable(dot, gap, gap, gap, gap)
    }

    /** The track: a rounded line in the track colour, with the part up to the thumb in the accent. */
    private fun sliderTrack(): Drawable {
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

    internal companion object {
        /** Switch knobs and slider thumbs are white in both themes, as on iOS. */
        const val KNOB_COLOR = 0xFFFFFFFF.toInt()

        /** A press darkens by the faint colour at this alpha, so it shows on a card and on the ground alike. */
        const val PRESS_ALPHA = 200

        const val TICK_ALPHA = 128

        /** How far a control that cannot be used right now fades back. */
        const val DISABLED_ALPHA = 0.4f
    }
}

/**
 * A label and a control side by side, or stacked (label above, control under it, both at the start) when
 * together with [gap] they are wider than the row. The orientation is settled in [onMeasure], and only
 * written when it changes.
 */
private class StackingRow(
    context: Context,
    private val label: View,
    private val control: View,
    private val gap: Int,
) : LinearLayout(context) {
    /** For layout tools only (lint ViewConstructor); the app always passes its label and control. */
    constructor(context: Context) : this(context, View(context), View(context), 0)

    private var stacked = false

    init {
        gravity = Gravity.CENTER_VERTICAL
        addView(label)
        addView(control)
        arrange()
    }

    private fun arrange() {
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        if (stacked) {
            orientation = VERTICAL
            label.layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap)
            control.layoutParams = LayoutParams(wrap, wrap).apply { gravity = Gravity.START }
        } else {
            orientation = HORIZONTAL
            label.layoutParams = LayoutParams(0, wrap, 1f)
            control.layoutParams = LayoutParams(wrap, wrap)
        }
    }

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        label.measure(free, free)
        control.measure(free, free)
        val fits =
            label.measuredWidth + control.measuredWidth + gap <=
                MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        if (stacked == fits) {
            stacked = !fits
            arrange()
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

/**
 * The nav bar's frame. Its centred title is kept clear of whatever sits at either end by measuring both ends
 * first, rather than by a fixed margin: at a large font size the back link alone outgrows any margin chosen
 * for the default size, and the title then ran under it.
 */
private class NavBar(
    context: Context,
) : FrameLayout(context) {
    /** What sits at either end: the back link or the mark, and the actions. */
    var ends: List<View> = emptyList()

    /** The title, when it is centred over the whole bar rather than set beside the mark. */
    var centred: View? = null

    /** The back link's written name, hidden when it will not fit beside the title. */
    var label: View? = null

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        centred?.let { title ->
            val room = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            val gap = (resources.displayMetrics.density * Space.S).toInt()
            val atMost = MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST)

            // The ends are measured at their natural width and pinned, so the measure below keeps it.
            fun clear(): Int {
                ends.forEach {
                    it.layoutParams.width = ViewGroup.LayoutParams.WRAP_CONTENT
                    it.measure(atMost, heightMeasureSpec)
                    it.layoutParams.width = it.measuredWidth
                }
                // The same room on both sides, so the title stays centred on the bar and not between its ends.
                return (ends.maxOfOrNull { it.measuredWidth } ?: 0) + gap
            }
            title.measure(atMost, MeasureSpec.UNSPECIFIED)
            label?.visibility = View.VISIBLE
            var side = clear()
            // When the back label and the title cannot both fit, the label gives way to the chevron alone. The
            // back link keeps its full name for TalkBack.
            if (label != null && title.measuredWidth + 2 * side > room) {
                label?.visibility = View.GONE
                side = clear()
            }
            (title.layoutParams as ViewGroup.MarginLayoutParams).apply {
                marginStart = side
                marginEnd = side
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

/**
 * The top clearance [view] needs for the bars and the cutout. Every screen hides the bars, so upright the status bar
 * reports 0 and a waterdrop notch is not always reported as a cutout either: the bar's own height, hidden or not, is
 * kept. Sideways the cutout is a side inset and the bars are not under the content, so it is left as reported.
 */
internal fun barsTop(
    view: View,
    insets: WindowInsets,
): Int {
    val reported = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).top
    if (view.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return reported
    return maxOf(reported, insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top)
}

/**
 * Hides the status and navigation bars on this window; an edge swipe shows them for a moment. A dialog is a window
 * of its own and brings the bars back unless it hides them too, so every dialog goes through [openOver].
 */
fun Window.hideBars() {
    // Through decorView, which builds the decor first: a dialog before show() has none yet, and
    // Window.insetsController then throws instead of returning null. The decor's controller holds
    // the request until the window is attached.
    decorView.windowInsetsController?.let {
        it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        it.hide(WindowInsets.Type.systemBars())
    }
}

/**
 * Lets this window draw under the camera cutout on every edge: with the bars hidden, the default letterboxes a
 * landscape cutout side with a black strip. Pages and editors pad themselves clear of it ([Ui.page], [Ui.padToBars]);
 * the control surface draws under it. Activities only; a dialog stays inside the safe area.
 */
fun Window.fillCutout() {
    // Edge-to-edge is only automatic on Android 15 and newer. Before that the decor fits the window to the bars
    // itself and hands the views insets with the cutout consumed, so pages read 0 and their titles sat under a
    // Galaxy M42's notch on Android 13.
    // NOTE: deprecated only because Android 15 ignores it; there is no platform replacement for 12 to 14.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        @Suppress("DEPRECATION")
        setDecorFitsSystemWindows(false)
    }
    attributes =
        attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
}

/**
 * Shows the dialog, and closes it if [owner] leaves the window first. Left to itself a dialog outlives the
 * page that opened it: a rotation or a theme change rebuilds the activity underneath, and the window the
 * dialog still holds leaks. Nothing it asked about is on screen any more by then, so closing it loses nothing.
 */
fun AlertDialog.Builder.showOver(owner: View) {
    openOver(owner)
}

/** As [showOver], for a caller that shapes the dialog's window once it is up. */
fun AlertDialog.Builder.openOver(owner: View): AlertDialog {
    val dialog = create()
    // The platform's own entrance is swapped for the carry from the tapped control (UX-32).
    dialog.window?.setWindowAnimations(0)
    dialog.window?.hideBars()
    dialog.show()
    dialog.window?.let { Carry.reveal(it, owner) }
    val closer =
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit

            override fun onViewDetachedFromWindow(v: View) = dialog.dismiss()
        }
    owner.addOnAttachStateChangeListener(closer)
    dialog.setOnDismissListener { owner.removeOnAttachStateChangeListener(closer) }
    return dialog
}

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
        card(Space.XL) { add(ui.link(ui.string(R.string.settings_system), null, onOpen)) }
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
