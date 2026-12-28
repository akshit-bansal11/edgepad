package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.SHADE
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type

/**
 * What the media and gamepad layout editors and the gamepad itself share, after the design: the canvas
 * fills the screen and the way back, the title and an options button float over it. Options open in a
 * card sheet over a dimmed screen, which a tap outside or back closes.
 *
 * Two ways back, as the design has them. With a [build] `backLabel` it is the nav bar every other
 * sub-screen has, an accent "‹ Settings" link and a centred title, over the canvas. Without one, for the
 * gamepad and its editor, where the whole screen is controls, it is a round card-filled button in each
 * corner and a small title between them. Each round button is drawn smaller than the touch target it
 * answers to.
 */
object EditorFrame {
    /** A round button's drawn size, and where it is drawn from the corner. */
    private const val ROUND_DP = 40f
    private const val EDGE_DP = 8f
    private const val TOP_DP = 6f
    private const val TITLE_TOP_DP = 15f
    private const val NAME_MAX_DP = 200f
    private const val EDIT_NAME_MAX_DP = 150f
    private const val UNDERLINE_DP = 28f
    private const val UNDERLINE_TALL_DP = 3f

    // The options sheet: half the width and all the height below its button sideways; upright, three quarters of
    // the width and half the height. Its options scroll inside it.
    private const val POPUP_WIDE_SIDEWAYS = 0.5f
    private const val POPUP_WIDE_UPRIGHT = 0.75f
    private const val POPUP_TALL_UPRIGHT = 0.5f
    private const val POPUP_LEFT_DP = 14f
    private const val POPUP_TOP_PAD_DP = 10f
    private const val POPUP_RIGHT_DP = 12f
    private const val POPUP_GAP_DP = 8f
    private const val POPUP_ELEVATION_DP = 16f

    /** A nav bar over an editor canvas: the theme's background at about 90% strength. */
    private const val OPAQUE_MASK = 0x00FFFFFF
    private const val BAR_ALPHA = 0xE6000000.toInt()

    /** The round buttons' soft shadow on the light theme; on the dark one a shadow would not show. */
    private const val ROUND_ELEVATION_DP = 1f

    /** [options] builds the popup's content; the function it is given closes the popup. */
    fun build(
        ui: Ui,
        title: CharSequence,
        canvas: View,
        onBack: () -> Unit,
        backLabel: CharSequence? = null,
        /** Handed a function that opens the options sheet, for a caller with another way to ask for it. */
        onOpener: ((open: () -> Unit) -> Unit)? = null,
        /** Handed a function that changes the title drawn between the round buttons, for a title that follows what is edited. */
        onRetitle: (((CharSequence) -> Unit) -> Unit)? = null,
        /** Shows a Done beside the options button that leaves the editor; every change is saved as it is made. */
        done: (() -> Unit)? = null,
        /**
         * The canvas is the whole surface (Media and Widgets layout): it fills the screen at its real size, and only the
         * corner buttons sit over it. No title, which would cover the battery strip drawn under it.
         */
        wholeScreen: Boolean = false,
        /** Leave, title and options button in one row at the top middle: the gamepad, whose corners are controls. */
        centred: Boolean = false,
        options: (close: () -> Unit) -> View,
    ): FrameLayout {
        val root = BarFrame(ui.context).apply { setBackgroundColor(ui.palette.background) }
        root.addView(canvas, fill())

        var popup: PopupWindow? = null
        val scrim = View(ui.context).apply { setBackgroundColor(SHADE) }
        lateinit var open: Toggle
        open =
            optionsButton(ui, round = backLabel == null, plain = centred) {
                popup?.dismiss() ?: run {
                    val window = PopupWindow(ui.context)
                    val content = options { window.dismiss() }
                    val panel =
                        LinearLayout(ui.context).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(
                                ui.dp(POPUP_LEFT_DP),
                                ui.dp(POPUP_TOP_PAD_DP),
                                ui.dp(POPUP_RIGHT_DP),
                                ui.dp(Space.M),
                            )
                            addView(content)
                        }
                    window.contentView = ScrollView(ui.context).apply { addView(panel) }
                    val screen = root.resources.displayMetrics
                    val sideways = screen.widthPixels > screen.heightPixels
                    window.width =
                        (screen.widthPixels * (if (sideways) POPUP_WIDE_SIDEWAYS else POPUP_WIDE_UPRIGHT)).toInt()
                    // The sheet stops at the screen's edge and scrolls, so Reset and Done are never cut off.
                    val offset = ui.dp(POPUP_GAP_DP) - slack(ui)
                    // Less a gap: in immersive mode the available height runs under the gesture bar to the glass's edge.
                    val room = window.getMaxAvailableHeight(open.view, offset) - ui.dp(Space.L)
                    val tall = (screen.heightPixels * POPUP_TALL_UPRIGHT).toInt()
                    window.height = if (sideways) room else minOf(room, tall)
                    window.isFocusable = true
                    window.isOutsideTouchable = true
                    window.setBackgroundDrawable(ui.rounded(ui.palette.card, Space.PANEL_RADIUS))
                    window.elevation = ui.dp(POPUP_ELEVATION_DP).toFloat()
                    window.setOnDismissListener {
                        popup = null
                        root.removeView(scrim)
                        open.paint(false)
                    }
                    popup = window
                    // Under whatever holds the options button, so the button that closes the sheet stays lit.
                    root.addView(scrim, root.indexOfChild(open.holder), fill())
                    open.paint(true)
                    // Measured from the drawn button, not from the taller target round it.
                    window.showAsDropDown(open.view, 0, offset, Gravity.END)
                }
            }
        onOpener?.invoke { open.view.performClick() }
        // A rotation or a theme change rebuilds the activity under an open sheet. It goes with the page it
        // belongs to, rather than outliving it and leaking its window.
        root.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) {
                    popup?.dismiss()
                }
            },
        )

        if (backLabel != null) {
            val actions = listOfNotNull(done?.let { doneLink(ui, it) }, open.view).toTypedArray()
            val bar = ui.bar(title, onBack, *actions, backLabel = backLabel)
            // A solid bar, so the back link and options never sit on the corner bars drawn under them (UX-43).
            bar.setBackgroundColor(ui.palette.background and OPAQUE_MASK or BAR_ALPHA)
            open.holder = bar
            // The canvas starts under the bar, not behind it, so the bar never covers part of what is edited.
            root.bar = bar
            root.below = canvas
            root.addView(
                bar,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP,
                ),
            )
        } else if (centred) {
            val row = header(ui, title, onBack, open.view, done, onRetitle)
            open.holder = row
            root.addView(
                row,
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL),
            )
        } else {
            addBack(root, ui, onBack)
            val label =
                ui.text(title, Type.VALUE, ui.palette.dim, face = Type.bold).apply {
                    isAccessibilityHeading = true
                }
            onRetitle?.invoke { label.text = it }
            // Owner, 2026-12-04: a bar above shortened the canvas, so pieces placed at its bottom stood off the
            // surface's bottom edge. The whole surface keeps the full screen; screen readers still get the title.
            if (wholeScreen) {
                root.accessibilityPaneTitle = title
            } else {
                root.addView(
                    label,
                    FrameLayout
                        .LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                        ).apply {
                            topMargin = ui.dp(TITLE_TOP_DP)
                        },
                )
            }
            root.addView(open.view, corner(ui, Gravity.TOP or Gravity.END))
            done?.let { finish ->
                root.addView(
                    doneLink(ui, finish),
                    corner(ui, Gravity.TOP or Gravity.END).apply {
                        width = ViewGroup.LayoutParams.WRAP_CONTENT
                        marginEnd += ui.dp(Space.TOUCH)
                    },
                )
            }
        }

        // Keep the floating buttons clear of a cutout or any system bar that is showing.
        ui.padToBars(root)
        return root
    }

    /** The gamepad's header: leave, the layout's name over a short accent line, and the options button. */
    private fun header(
        ui: Ui,
        title: CharSequence,
        onLeave: () -> Unit,
        options: View,
        done: (() -> Unit)?,
        onRetitle: (((CharSequence) -> Unit) -> Unit)?,
    ): View =
        LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            // An editor, which has a Done, goes back; the pad being played is left.
            val back = ui.string(if (done == null) R.string.gamepad_leave else R.string.back)
            val leave = round(ui, Glyph.Shape.CHEVRON_LEFT, back, onLeave, plain = true)
            addView(leave, LinearLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH)))
            val name =
                ui.text(title, Type.LABEL, ui.palette.ink, face = Type.black).apply {
                    isAccessibilityHeading = true
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    // Short enough beside Done to pass between the bumpers of a 640 dp screen.
                    maxWidth = ui.dp(if (done == null) NAME_MAX_DP else EDIT_NAME_MAX_DP)
                }
            onRetitle?.invoke { name.text = it }
            val column =
                LinearLayout(ui.context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPaddingRelative(ui.dp(Space.S), 0, ui.dp(Space.S), 0)
                    // Its own width: a vertical layout's default would give it the underline's.
                    addView(name, LinearLayout.LayoutParams(WRAP, WRAP))
                    addView(
                        View(ui.context).apply { setBackgroundColor(ui.palette.accent) },
                        LinearLayout.LayoutParams(ui.dp(UNDERLINE_DP), ui.dp(UNDERLINE_TALL_DP)),
                    )
                }
            addView(column)
            done?.let { addView(doneLink(ui, it)) }
            addView(options, LinearLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH)))
        }

    /** Done as a word in the accent on a touch target, which leaves the editor. */
    private fun doneLink(
        ui: Ui,
        onDone: () -> Unit,
    ): View =
        ui.text(ui.string(R.string.editor_done), Type.VALUE, ui.palette.accent, face = Type.bold).apply {
            gravity = Gravity.CENTER
            minHeight = ui.dp(Space.TOUCH)
            setPaddingRelative(ui.dp(Space.M), 0, ui.dp(Space.M), 0)
            ui.tappable(this, Space.TOUCH / 2, onDone)
        }

    /** The round back button in a frame's top-left corner, the same on every full-screen surface. */
    fun addBack(
        root: FrameLayout,
        ui: Ui,
        onBack: () -> Unit,
    ) {
        root.addView(
            round(ui, Glyph.Shape.CHEVRON_LEFT, ui.string(R.string.back), onBack),
            corner(ui, Gravity.TOP or Gravity.START),
        )
    }

    /**
     * The options button and how it shows that its sheet is open. [holder] is the view on the frame that
     * carries it: the button itself in a corner, or the nav bar it sits in.
     */
    private class Toggle(
        val view: View,
        var holder: View,
        val paint: (open: Boolean) -> Unit,
    )

    /**
     * The options button. Round and card-filled in a corner, where it fills with the accent while its sheet
     * is open; in a nav bar a plain accent icon, which gains a tinted disc instead. [Glyph] draws in one
     * colour for good, so the round one stacks an accent icon and an on-accent one and shows whichever fits.
     */
    private fun optionsButton(
        ui: Ui,
        round: Boolean,
        plain: Boolean,
        onTap: () -> Unit,
    ): Toggle {
        val label = ui.string(R.string.editor_options)
        if (!round) {
            val icon = ui.icon(Glyph.Shape.GEAR, label, onTap)
            val tint = disc(ui, ui.palette.accentSoft)
            return Toggle(icon, icon) { on -> icon.background = if (on) tint else null }
        }
        val idle = Glyph(ui.context, Glyph.Shape.GEAR, if (plain) ui.palette.ink else ui.palette.accent)
        val lit = Glyph(ui.context, Glyph.Shape.GEAR, ui.palette.onAccent)
        val button = holder(ui, label, onTap, plain)
        button.addView(idle, fill())
        button.addView(lit, fill())
        val card = button.background
        val accent = disc(ui, ui.palette.accent)

        fun show(on: Boolean) {
            idle.visibility = if (on) View.GONE else View.VISIBLE
            lit.visibility = if (on) View.VISIBLE else View.GONE
            button.background = if (on) accent else card
        }
        show(false)
        return Toggle(button, button, ::show)
    }

    /** A round icon button on the canvas, card-filled so the grid does not show through. */
    private fun round(
        ui: Ui,
        icon: Glyph.Shape,
        label: CharSequence,
        onTap: () -> Unit,
        plain: Boolean = false,
    ): View =
        holder(ui, label, onTap, plain).apply {
            addView(Glyph(ui.context, icon, if (plain) ui.palette.ink else ui.palette.accent), fill())
        }

    /** The round button's body, named for screen readers and long-press, with nothing drawn in it yet. */
    private fun holder(
        ui: Ui,
        label: CharSequence,
        onTap: () -> Unit,
        plain: Boolean,
    ): FrameLayout =
        FrameLayout(ui.context).apply {
            background = if (plain) null else disc(ui, ui.palette.card)
            if (!ui.palette.dark && !plain) elevation = ui.dp(ROUND_ELEVATION_DP).toFloat()
            contentDescription = label
            tooltipText = label
            ui.tappable(this, ROUND_DP / 2, onTap)
            // The press and the focus ring land on the drawn circle.
            val room = slack(ui)
            foreground = InsetDrawable(foreground, room, room, room, room)
        }

    private fun fill() =
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

    /** The clear room on each side between a round button's drawn circle and its touch target. */
    private fun slack(ui: Ui) = (ui.dp(Space.TOUCH) - ui.dp(ROUND_DP)) / 2

    /** A filled circle the drawn size of a round button, centred in its touch target. */
    private fun disc(
        ui: Ui,
        color: Int,
    ): InsetDrawable {
        val room = slack(ui)
        val oval =
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
            }
        return InsetDrawable(oval, room, room, room, room)
    }

    /** A round button's touch target in a corner, placed so the circle drawn in it sits where the design has it. */
    private fun corner(
        ui: Ui,
        gravity: Int,
    ) = FrameLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH), gravity).apply {
        topMargin = ui.dp(TOP_DP) - slack(ui)
        marginStart = ui.dp(EDGE_DP) - slack(ui)
        marginEnd = ui.dp(EDGE_DP) - slack(ui)
    }

    /** A slider for [sizePanel]: [valueOf] words each step beside the heading as it moves. */
    class Slider(
        val steps: Int,
        val progress: Int,
        val valueOf: (Int) -> CharSequence,
        val onChange: (Int) -> Unit,
    )

    /**
     * The options panel's content: a header of [title] and its value, then a round reset icon at the far end;
     * the [slider] under it; one filled Done at the foot. The first tap on the icon turns it red and shows the
     * hint, a second within [CONFIRM_MS] calls [onReset], otherwise it goes back. Without a [slider] there is
     * no heading, only the icon.
     */
    fun sizePanel(
        ui: Ui,
        title: CharSequence?,
        slider: Slider?,
        onReset: () -> Unit,
        onDone: () -> Unit,
    ): View =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            addView(resetRow(ui, title, slider, onReset))
            addView(doneButton(ui, onDone))
        }

    /** The Done at the foot of an options panel: filled, 36 dp tall. */
    fun doneButton(
        ui: Ui,
        onDone: () -> Unit,
    ): View =
        ui.text(ui.string(R.string.editor_done), Type.VALUE, ui.palette.onAccent, face = Type.bold).apply {
            gravity = Gravity.CENTER
            background = ui.rounded(ui.palette.accent, Space.TILE_RADIUS)
            ui.tappable(this, Space.TILE_RADIUS, onDone)
            layoutParams =
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(DONE_DP)).apply {
                    topMargin = ui.dp(Space.S)
                }
        }

    /**
     * The top of an options panel: [title] and its value, the reset icon at the far end and its hint under it,
     * then the [slider]. [label] names the icon and [confirm] is the hint, for a reset that is not positions.
     */
    fun resetRow(
        ui: Ui,
        title: CharSequence?,
        slider: Slider?,
        onReset: () -> Unit,
        label: String = ui.string(R.string.media_layout_reset),
        confirm: String = ui.string(R.string.editor_reset_confirm),
    ): View {
        val value = ui.text(slider?.let { it.valueOf(it.progress) } ?: "", Type.SMALL, ui.palette.dim)
        val room = ui.dp(Space.TOUCH) - ui.dp(RESET_DP)
        val hint =
            ui.text(confirm, Type.MICRO, ui.palette.danger).apply {
                maxLines = 1
                gravity = Gravity.END
                visibility = View.INVISIBLE
                setAutoSizeTextTypeUniformWithConfiguration(
                    HINT_MIN_SP,
                    Type.MICRO.toInt(),
                    1,
                    TypedValue.COMPLEX_UNIT_SP,
                )
            }
        val reset = resetIcon(ui, hint, label, onReset)
        // The 48 dp target overlaps the panel's padding by half of what it has over the circle, so the
        // circle stays where the design puts it and the row grows no taller than the target.
        val edge = -room / 2
        val header =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                if (title != null) {
                    addView(ui.text(title, Type.VALUE, ui.palette.ink, face = Type.bold))
                    addView(value, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = ui.dp(Space.S) })
                }
                addView(View(ui.context), LinearLayout.LayoutParams(0, 0, 1f))
                addView(reset, LinearLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH)))
            }
        return LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                header,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply {
                    topMargin = edge
                    marginEnd = edge
                },
            )
            // Full width, so the hint shrinks to fit rather than wrapping.
            addView(
                hint,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = edge },
            )
            if (slider != null) {
                val track =
                    ui.ruler(slider.steps, slider.progress) { step ->
                        value.text = slider.valueOf(step)
                        slider.onChange(step)
                    }
                addView(track)
            }
        }
    }

    /**
     * The round reset button: a 36 dp circle centred in a 48 dp touch target; [hint] is shown while it waits
     * for its second tap.
     */
    private fun resetIcon(
        ui: Ui,
        hint: TextView,
        label: String,
        onReset: () -> Unit,
    ): View {
        val idle = Glyph(ui.context, Glyph.Shape.REFRESH, ui.palette.accent)
        val armed = Glyph(ui.context, Glyph.Shape.REFRESH, ui.palette.danger).apply { visibility = View.GONE }
        val guard = ConfirmTap()
        val button = FrameLayout(ui.context)
        val revert =
            Runnable {
                if (guard.armed) guard.tap()
                idle.visibility = View.VISIBLE
                armed.visibility = View.GONE
                hint.visibility = View.INVISIBLE
                button.contentDescription = label
            }
        val icon = ui.dp(RESET_ICON_DP)
        val centre = FrameLayout.LayoutParams(icon, icon, Gravity.CENTER)
        return button.apply {
            val gap = (ui.dp(Space.TOUCH) - ui.dp(RESET_DP)) / 2
            background = InsetDrawable(ui.rounded(ui.palette.accentSoft, RESET_DP / 2), gap, gap, gap, gap)
            contentDescription = label
            // The second tap is the one that resets, and the hint says so only on screen: a change of description
            // is what a screen reader reads out.
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            tooltipText = label
            addView(idle, centre)
            addView(armed, FrameLayout.LayoutParams(icon, icon, Gravity.CENTER))
            ui.tappable(this, RESET_DP / 2) {
                removeCallbacks(revert)
                if (guard.tap()) {
                    revert.run()
                    onReset()
                } else {
                    idle.visibility = View.GONE
                    armed.visibility = View.VISIBLE
                    hint.visibility = View.VISIBLE
                    contentDescription = "$label. ${hint.text}"
                    postDelayed(revert, CONFIRM_MS)
                }
            }
            // The press and the focus ring land on the drawn circle, not the whole target.
            foreground = InsetDrawable(foreground, gap, gap, gap, gap)
        }
    }

    private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private const val RESET_DP = 36f
    private const val RESET_ICON_DP = 18f
    private const val DONE_DP = 36f
    private const val HINT_MIN_SP = 9

    /** How long the reset icon waits, red, for its second tap. */
    private const val CONFIRM_MS = 3000L
}

/**
 * The editor's root: it measures [bar] first and starts [below] under it in the same pass. Setting the margin from
 * the bar's layout listener instead asked for a second layout from inside the first, on every open ("requestLayout()
 * improperly called" in the log).
 */
private class BarFrame(
    context: Context,
) : FrameLayout(context) {
    var bar: View? = null
    var below: View? = null

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val bar = bar
        val below = below
        if (bar != null && below != null) {
            measureChild(bar, widthMeasureSpec, heightMeasureSpec)
            // The field itself, not setLayoutParams: this pass is about to measure with it, and asking again would be
            // the very second layout this class exists to avoid.
            (below.layoutParams as LayoutParams).topMargin = bar.measuredHeight
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
