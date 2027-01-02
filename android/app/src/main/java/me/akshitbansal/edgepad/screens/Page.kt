package me.akshitbansal.edgepad.screens

import android.app.AlertDialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Sounds
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.barsAndCutout
import me.akshitbansal.edgepad.imeBottom
import me.akshitbansal.edgepad.legacyImeBottom
import me.akshitbansal.edgepad.useDelegate

private const val SECTION_TOP_DP = 24f
private const val FOCUS_RING_DP = 2f

/** How far a scrolling page fades out at its top and bottom edge. */
const val FADE_EDGE_DP = 24f

private const val CHIP_DP = 32f
private const val BACK_ICON_DP = 26f
private const val LEAD_DP = 24f
private const val MARK_DP = 34f

// A settings row's icon: a rounded square, and the white glyph inside it.
private const val ROW_ICON_DP = 24f
private const val TWO_TONE_ALPHA = 71

// A laptop's row: the Devices list's, and the larger one that heads the Settings hub.
private const val EMPTY_TILE_DP = 56f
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
    // The press shade of a screen that is always dark, where the theme's ink does not show; null is the theme's ink.
    private val pressColor: Int? = null,
) {
    /** Names the page back leads to on every bar built, in place of the one a page gives; null leaves them as given. */
    var backOverride: CharSequence? = null

    /** Names the screen being built, so [page] keeps a scroll position per screen; null remembers nothing. */
    var pageKey: String? = null

    /** Each page's scroll by [pageKey]; carried across a rebuilt activity, or a theme change jumps to the top. */
    internal val scrolled = HashMap<String, Int>()

    enum class Style {
        /** The one main action on a page: an accent fill. */
        FILLED,

        /** A strong secondary action: a tinted accent fill. */
        OUTLINED,

        /** A way out or aside: accent text alone. */
        QUIET,

        /** Something that cannot be taken back: a fill in the danger colour. */
        DANGER,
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
     * down. A [bar] stays put above the scrolling part and a [footer] below it. [scrollBar] keeps a scroll
     * bar drawn, for a page whose text runs past the screen without saying so.
     */
    fun page(
        bar: View? = null,
        centred: Boolean = false,
        footer: (Column.() -> Unit)? = null,
        scrollBar: Boolean = false,
        title: CharSequence? = null,
        mark: View? = null,
        maxWidthDp: Float? = null,
        fill: Column.() -> Unit,
    ): LinearLayout {
        val column =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                if (centred) gravity = Gravity.CENTER_HORIZONTAL
            }
        if (title != null) column.addView(largeTitle(title, mark))
        Column(this, column).fill()
        // A capped page is centred: the room beside it is shared out as its side padding.
        val spare = maxWidthDp?.let { (context.resources.displayMetrics.widthPixels - dp(it)) / 2 } ?: 0
        val side = maxOf(dp(Space.PAGE), spare)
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
        // A title moves only under a bar it can end up in.
        val moves = title?.let { TitleScroll(context, dp(Space.BAR), collapse(bar as NavBar, it)) }
        val scroll =
            (moves ?: ScrollView(context)).apply {
                isFillViewport = true
                isVerticalScrollBarEnabled = scrollBar
                isScrollbarFadingEnabled = !scrollBar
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
            val bars = insets.barsAndCutout()
            // An open keyboard covers the bottom of the page unless the page makes room for it, as the bars' own
            // inset is already inside the keyboard's. Only a page with a text field ever sees one. On Android 10
            // the keyboard is in neither inset (see legacyImeBottom), so its height comes from the visible frame.
            val bottom = maxOf(bars.bottom, insets.imeBottom(), page.legacyImeBottom())
            page.setPadding(bars.left, barsTop(page, insets), bars.right, 0)
            if (pinned == null) {
                column.setPadding(side, top, side, end + bottom)
            } else {
                pinned.setPadding(side, 0, side, dp(Space.S) + bottom)
            }
            // Room alone does not move the field being typed in out from under the keyboard.
            if (bottom > bars.bottom) {
                val covered = if (pinned == null) bottom else 0
                scroll.post { showTyped(scroll, covered) }
            }
            insets
        }
        return root
    }

    /** A page's name, large at the top of what scrolls, as tall as the bar it slides under. */
    private fun largeTitle(
        title: CharSequence,
        mark: View?,
    ): View =
        LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(Space.BAR)
            setPaddingRelative(dp(Space.XS), 0, 0, 0)
            if (mark != null) {
                val side = dp(MARK_DP)
                addView(mark, LinearLayout.LayoutParams(side, side).apply { marginEnd = dp(Space.M) })
            }
            val name =
                FitTitle(context, Type.LARGE_TITLE, Type.TITLE, true).apply {
                    text = title
                    setTextColor(palette.ink)
                    isAccessibilityHeading = true
                    onLayoutSide()
                }
            addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

    /**
     * Gives [nav] the small form of [title] and its hairline, both unseen, and returns what brings them in as the
     * large title leaves: alpha and translation only.
     */
    private fun collapse(
        nav: NavBar,
        title: CharSequence,
    ): (Float) -> Unit {
        val small =
            FitTitle(context, Type.SMALL_TITLE, Type.TITLE_MIN, false).apply {
                text = title
                setTextColor(palette.ink)
                gravity = Gravity.CENTER
                // The large title is the page's one heading; this is its picture.
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                alpha = 0f
            }
        val line = hairline().apply { alpha = 0f }
        nav.collapse(small, line, dp(Space.HAIR))
        val rise = dp(Space.S)
        return { progress ->
            val shown = TitleRules.smallShown(progress)
            small.alpha = shown
            small.translationY = (1f - shown) * rise
            line.alpha = shown
        }
    }

    /** Scrolls the field being typed in above the [covered] bottom of [scroll], when it is under it. */
    private fun showTyped(
        scroll: ScrollView,
        covered: Int,
    ) {
        val field = scroll.findFocus() as? EditText ?: return
        val at = Rect()
        field.getDrawingRect(at)
        scroll.offsetDescendantRectToMyCoords(field, at)
        val under = at.bottom - (scroll.scrollY + scroll.height - covered)
        if (under > 0) scroll.scrollBy(0, under)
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
            val bars = insets.barsAndCutout()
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
                Style.DANGER -> palette.danger to palette.onAccent
            }
        return text(label, Type.LABEL, ink, face = Type.bold).apply {
            gravity = Gravity.CENTER
            minHeight = dp(Space.BUTTON)
            setPadding(dp(Space.L), 0, dp(Space.L), 0)
            background = rounded(fill, Space.CARD_RADIUS)
            pressScales(this)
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
    ): TextView = chip(label, danger, false, onClick)

    /** A chip filled with the accent when [accent] is set: the one way on from where the user is. */
    fun chip(
        label: CharSequence,
        danger: Boolean,
        accent: Boolean,
        onClick: () -> Unit,
    ): TextView =
        text(label, Type.VALUE, palette.ink, face = Type.bold).apply {
            gravity = Gravity.CENTER
            minHeight = dp(Space.TOUCH)
            fillChip(this, danger, accent)
            pressScales(this)
            tappable(this, CHIP_DP / 2, onClick)
        }

    /** Gives a [chip] its colours, again when what it shows changes, so the view and the focus on it stay. */
    fun fillChip(
        chip: TextView,
        danger: Boolean,
        accent: Boolean,
    ) {
        chip.setTextColor(
            when {
                accent -> palette.onAccent
                danger -> palette.danger
                else -> palette.ink
            },
        )
        val fill = if (accent) palette.accent else palette.faint
        val inset = (dp(Space.TOUCH) - dp(CHIP_DP)) / 2
        chip.background = InsetDrawable(rounded(fill, CHIP_DP / 2), 0, inset, 0, inset)
        // After the background: a drawable with insets resets the view's padding to those insets.
        chip.setPadding(dp(Space.L), 0, dp(Space.L), 0)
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
            pressScales(this)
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

    // Two rings: the accent one shows on a plain ground, the one inside it, in the colour drawn on the accent, shows on a
    // control filled with the accent, where the outer one cannot.
    private fun focusRing(corner: Float): Drawable {
        val width = dp(FOCUS_RING_DP)
        val rings =
            listOf(palette.accent, palette.onAccent).mapIndexed { at, colour ->
                GradientDrawable().apply {
                    setStroke(width, colour)
                    cornerRadius = maxOf(corner - at * width, 0f)
                }
            }
        return LayerDrawable(rings.toTypedArray()).apply { setLayerInset(1, width, width, width, width) }
    }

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
                        setColor(pressColor ?: palette.ink)
                        alpha = PRESS_ALPHA
                        cornerRadius = corner
                    },
                )
                addState(intArrayOf(android.R.attr.state_focused), focusRing(corner))
            }
        // The platform's own click would play whenever the phone's touch sounds are on; the Sounds switch decides.
        view.isSoundEffectsEnabled = false
        // A custom-drawn row or chip is plain text to TalkBack unless it says it is a button.
        view.useDelegate(
            object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(
                    host: View,
                    info: AccessibilityNodeInfo,
                ) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                }
            },
        )
        view.setOnClickListener {
            Carry.mark(view)
            Sounds.click(view.context)
            onClick()
        }
    }

    /**
     * A platform switch or check box plays its own click whenever the phone's Touch sounds are on; here the Sounds
     * switch decides instead, as it does for [tappable]. The box has already toggled when its click listener runs.
     */
    internal fun quietPlatformClick(box: CompoundButton) {
        box.isSoundEffectsEnabled = false
        box.setOnClickListener { Sounds.click(box.context) }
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

    /**
     * The one empty state: a tile with [icon], a heavy [title] and at most one line of [hint] that says what to do.
     * Every screen with nothing to show draws this, so none is bare text and none explains more than another.
     */
    fun emptyState(
        icon: Glyph.Shape,
        title: CharSequence,
        hint: CharSequence? = null,
    ): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(Space.L), dp(Space.XL), dp(Space.L), dp(Space.XL))
            val tile =
                FrameLayout(context).apply {
                    background = rounded(palette.faint, Space.TILE_RADIUS)
                    addView(
                        Glyph(context, icon, palette.dim),
                        FrameLayout.LayoutParams(dp(EMPTY_TILE_DP), dp(EMPTY_TILE_DP)),
                    )
                }
            addView(tile, LinearLayout.LayoutParams(dp(EMPTY_TILE_DP), dp(EMPTY_TILE_DP)))
            val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
            addView(
                text(title, Type.LABEL, palette.ink, face = Type.bold).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(Space.M) },
            )
            if (!hint.isNullOrEmpty()) {
                addView(
                    text(hint, Type.SMALL, palette.dim).apply { gravity = Gravity.CENTER },
                    LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(Space.XS) },
                )
            }
        }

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

    /** A [segmentedField] whose label carries the row's own icon, as the rows around it do. */
    fun segmentedField(
        label: CharSequence,
        tile: Tile,
        control: View,
    ): LinearLayout = segmentedField(tiledLabel(label, tile), control)

    /** A row's name with its own icon before it. */
    internal fun tiledLabel(
        label: CharSequence,
        tile: Tile,
    ): LinearLayout =
        LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addTile(tile)
            addView(text(label, Type.BODY, palette.ink))
        }

    /**
     * A settings row's icon, [ROW_ICON_DP] across with its bounds set so it can also be a switch's start drawable: two
     * tones of the row's colour, the light fill under the lines, with nothing behind them.
     */
    fun tileIcon(tile: Tile): Drawable {
        val tone = context.getColor(tile.tone.colour)
        val layers = ArrayList<Drawable>()
        if (tile.fill != 0) layers += context.tinted(tile.fill, tone).apply { alpha = TWO_TONE_ALPHA }
        layers += context.tinted(tile.icon, tone)
        val art = LayerDrawable(layers.toTypedArray())
        val icon = if (tile.rings) MovingIcon(null, art, Move.RING, tone, palette.accent) else art
        val side = dp(ROW_ICON_DP)
        icon.setBounds(0, 0, side, side)
        return icon
    }

    /** Puts the row's own icon at the start of this row. */
    private fun LinearLayout.addTile(tile: Tile) {
        addView(
            View(context).apply {
                background = tileIcon(tile)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            LinearLayout.LayoutParams(dp(ROW_ICON_DP), dp(ROW_ICON_DP)).apply { marginEnd = dp(Space.M) },
        )
    }

    /**
     * A row that only states something: its icon, its name and the [value] beside it, with no chevron because it
     * opens nothing.
     */
    fun info(
        label: CharSequence,
        value: CharSequence,
        tile: Tile,
    ): LinearLayout =
        LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(Space.ROW)
            addTile(tile)
            addView(text(label, Type.BODY, palette.ink))
            addSummary(value, lines = 2)
        }

    /** A row's value at its far side: what is left of the width, cut short with an ellipsis after [lines] lines. */
    private fun LinearLayout.addSummary(
        value: CharSequence,
        lines: Int,
    ): TextView {
        val view =
            secondary(value, Type.VALUE, palette.dim).apply {
                gravity = Gravity.END
                maxLines = lines
                ellipsize = TextUtils.TruncateAt.END
                setPaddingRelative(dp(Space.M), 0, 0, 0)
            }
        addView(view, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return view
    }

    /**
     * A row that opens another screen: its name, a short summary of what is set there, and a chevron.
     * [onSummary] is handed the summary's view, for a row whose summary changes while the page is open. A [tile] puts
     * the row's own icon before its name.
     */
    fun link(
        label: CharSequence,
        summary: CharSequence?,
        onOpen: () -> Unit,
        summaryLines: Int = 1,
        tile: Tile? = null,
        onSummary: (TextView) -> Unit = {},
    ): LinearLayout =
        LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(Space.ROW)
            if (tile != null) addTile(tile)
            // The name keeps its own width and the summary takes what is left, cut short with an ellipsis.
            // The other way round, a long summary squeezed the name until it wrapped mid-word.
            addView(text(label, Type.BODY, palette.ink))
            onSummary(addSummary(summary ?: "", summaryLines))
            addView(
                Glyph(context, Glyph.Shape.CHEVRON_RIGHT, palette.dim),
                LinearLayout.LayoutParams(dp(Space.XL), dp(Space.XL)),
            )
            pressScales(this)
            tappable(this, onOpen)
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
                addView(text(name, if (large) Type.LABEL else Type.BODY, palette.ink, face = Type.bold).onLayoutSide())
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

    internal companion object {
        /** Switch knobs and slider thumbs are white in both themes, as on iOS. */
        const val KNOB_COLOR = Color.WHITE

        /** A press lays ink over the control at this alpha: it shows on a card and the ground, and the label reads. */
        const val PRESS_ALPHA = 31

        const val TICK_ALPHA = 128

        /** How far a control that cannot be used right now fades back. */
        const val DISABLED_ALPHA = 0.4f
    }
}

/**
 * A device or app name, Latin more often than not, starts on the layout's own side. Without this a right-to-left page
 * puts it on the left: a text view resolves "start" against the text's direction, not the view's. Left-to-right
 * pages are not touched, so a name in Arabic there stays where it was.
 */
internal fun TextView.onLayoutSide(): TextView =
    apply {
        if (resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
    }
