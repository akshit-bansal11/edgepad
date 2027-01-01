package me.akshitbansal.edgepad.screens

import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import me.akshitbansal.edgepad.LaserSizes
import me.akshitbansal.edgepad.OPAQUE
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.PenColor
import me.akshitbansal.edgepad.protocol.UnavailableReason
import me.akshitbansal.edgepad.stateDescriptionCompat
import me.akshitbansal.edgepad.surface.PenTool
import me.akshitbansal.edgepad.surface.Strokes

/**
 * Drawing on the laptop's screen from the phone: the pen pad, the pen, highlighter and four shapes, the eraser and
 * the laser pen, the eight colours and a custom one, a width, an opacity and a laser size, undo and clear, and a Sign
 * switch that turns the same pad into a signature. The laptop owns the ink; every button here sends the one action or
 * control value the protocol names for it, and mirrors it in [Strokes] so the preview agrees. The colour, width and
 * opacity are kept in [settings] and sent again each time the pad opens, because the laptop forgets them when its
 * session ends. The activity sends ANNOTATE_BEGIN before this is built and ANNOTATE_END when it is left, so a screen
 * that is rebuilt starts a clean session on both sides.
 *
 * The pad fills the screen. A round-ended toolbar stands on the right edge: Pen, Highlighter, Shapes, Eraser, Laser
 * pen, Colour, Undo and More. Shapes, Colour and More open their choices in one card beside it; picking a tool closes
 * it. A laptop without [Feature.ANNOTATE2] gets no eraser, and its dot laser in place of the laser pen. The lasers
 * never leave ink on the phone: the pad shows what the laptop shows, a glow that is gone again.
 *
 * With [Feature.SCREEN_PEEK] a picture button above the toolbar puts a still of the laptop's screen behind the ink,
 * asked for again every two seconds while it is on, and a refresh button under it asks at once. One picture is kept.
 *
 * Sign mode shows nothing on the laptop and accepts only the pen, so the other tools are hidden rather than left to be
 * dropped. Switching either way begins a new session on the laptop, which throws its strokes away, so the preview
 * clears with it.
 */
class AnnotateScreen(
    private val ui: Ui,
    private val settings: Settings,
    state: LaptopState,
    private val send: (Frame) -> Unit,
    /** Kept by the activity across the gear's trip to the pen defaults, so the undo history survives it. */
    private val strokes: Strokes = Strokes(settings.penRgb, settings.penWidth, settings.penOpacity),
    /** The gear in More: opens the pen defaults (colour, width, opacity) and comes back here. */
    private val onSettings: () -> Unit,
    private val onBack: () -> Unit,
) {
    private val annotate2 = Feature.ANNOTATE2 in state.features
    private val peekable = Feature.SCREEN_PEEK in state.features

    // The laptop has its screen switched off: the button stays, dimmed, and says where to turn it on.
    private val peekOff = state.unavailable[Feature.SCREEN_PEEK.token] == UnavailableReason.OFF
    private val canvas =
        AnnotateCanvas(ui.context, strokes, { state.screenSize }, send).apply { laserSize = settings.laserSize }
    private val shapes = ArrayList<Pair<PenTool, ImageView>>()
    private val swatches = ArrayList<View>()
    private lateinit var customSwatch: View
    private val save =
        ui.button(ui.string(R.string.annotate_save_signature), Ui.Style.OUTLINED) {
            send(ActionId.SIGN_SAVE.frame())
        }

    // The toolbar, top to bottom.
    private val pen = toolButton(R.drawable.ic_tool_pen, toolLabel(R.string.annotate_tool_pen)) { pick(PenTool.PEN) }
    private val highlighter =
        toolButton(R.drawable.ic_tool_highlighter, toolLabel(R.string.annotate_tool_highlighter)) {
            pick(PenTool.HIGHLIGHTER)
        }
    private val shapesButton =
        toolButton(R.drawable.ic_set_shapes, toolLabel(R.string.annotate_tool_shapes)) { toggle(shapesPanel) }
    private val eraser =
        toolButton(R.drawable.ic_tool_eraser, toolLabel(R.string.annotate_tool_eraser)) {
            choose(AnnotateCanvas.Mode.ERASER, ActionId.TOOL_ERASER)
        }
    private val laser =
        if (annotate2) {
            toolButton(R.drawable.ic_tool_laser_pen, toolLabel(R.string.annotate_tool_laser_pen)) {
                choose(AnnotateCanvas.Mode.LASER_PEN, ActionId.TOOL_LASER_PEN)
            }
        } else {
            toolButton(R.drawable.ic_tool_laser, toolLabel(R.string.tool_laser)) {
                choose(AnnotateCanvas.Mode.LASER, ActionId.TOOL_LASER)
            }
        }
    private val colourButton =
        View(ui.context).apply {
            contentDescription = ui.string(R.string.annotate_colour)
            tooltipText = contentDescription
            ui.tappable(this, Space.TOUCH / 2) { toggle(coloursPanel) }
        }
    private val undo =
        toolButton(R.drawable.ic_undo, ui.string(R.string.annotate_undo)) {
            strokes.undo()
            send(ActionId.ANNOTATE_UNDO.frame())
            canvas.refresh()
        }
    private val more = toolButton(R.drawable.ic_more, ui.string(R.string.annotate_more)) { toggle(morePanel) }
    private lateinit var signButton: ImageView

    // The card beside the toolbar shows one of these at a time.
    private val shapesPanel = shapesRow()
    private val coloursPanel = colours()
    private val morePanel = moreOptions()
    private val panels = listOf(shapesPanel, coloursPanel, morePanel)
    private var shown: View? = null
    private val menuScroll =
        scrolling(
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                val pad = ui.dp(Space.S)
                setPadding(pad, pad, pad, pad)
                panels.forEach { addView(it) }
            },
        )

    // The laptop's screen behind the ink.
    private val asks = PeekAsks()
    private var peeking = false
    private var saidLocked = false
    private val peekButton =
        glyph(R.drawable.ic_set_image, ui.string(R.string.annotate_peek)) {
            if (peekOff) sayPeekOff() else peekOn(!peeking)
        }
    private val refreshButton =
        glyph(R.drawable.ic_refresh_cw, ui.string(R.string.annotate_peek_refresh)) { askPeek() }
    private val tick =
        object : Runnable {
            override fun run() {
                if (!peeking) return
                askPeek()
                canvas.postDelayed(this, PeekAsks.EVERY_MS)
            }
        }

    val view: View =
        FrameLayout(ui.context).apply {
            setBackgroundColor(ui.palette.background)
            canvas.contentDescription = ui.string(R.string.annotate_description)
            addView(canvas, FrameLayout.LayoutParams(MATCH, MATCH))
            EditorFrame.addBack(this, ui, onBack)
            addView(
                menuScroll,
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER_VERTICAL or Gravity.END).apply {
                    marginEnd = ui.dp(Space.M + PILL_DP + Space.S)
                },
            )
            addView(
                rightColumn(),
                FrameLayout
                    .LayoutParams(WRAP, MATCH, Gravity.END)
                    .apply { setMargins(ui.dp(Space.M), ui.dp(Space.S), ui.dp(Space.M), ui.dp(Space.M)) },
            )
            ui.padToBars(this)
            // Clear of the toolbar on the right edge.
            val kind = R.drawable.ic_annotate
            TipCard.show(this, settings, "annotate", kind, R.string.tip_annotate, Space.M, endDp = MENU_CLEAR_DP)
            addOnAttachStateChangeListener(
                object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) = Unit

                    // Leaving Annotate stops the asking and lets the picture go.
                    override fun onViewDetachedFromWindow(v: View) = peekOn(false)
                },
            )
        }

    init {
        // A new session starts on the laptop's own pen, so say which one the preview starts on.
        sendStyle()
        paint()
        paintPeek()
        toggle(null)
    }

    /** Redraws the pad, for a laptop display that changed shape under it. */
    fun refresh() = canvas.refresh()

    /**
     * A picture of the laptop's screen, as it came: decoded no larger than the pad and shown behind the ink, in place
     * of the last one. Dropped when the picture was switched off while it was on its way.
     */
    fun peek(data: ByteArray) {
        asks.answered()
        if (!peeking || canvas.width == 0 || canvas.height == 0) return
        // No picture at all is the laptop saying it is locked: the still goes, and it is said once.
        if (data.isEmpty()) {
            canvas.showPeek(null)
            if (!saidLocked) Toast.makeText(ui.context, R.string.display_locked, Toast.LENGTH_SHORT).show()
            saidLocked = true
            return
        }
        saidLocked = false
        // ponytail: decoded on the main thread, one picture every 2 s; move to a worker if it shows as jank.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return
        val options =
            BitmapFactory.Options().apply {
                inSampleSize = PeekAsks.sampleSize(bounds.outWidth, bounds.outHeight, canvas.width, canvas.height)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
        BitmapFactory.decodeByteArray(data, 0, data.size, options)?.let { canvas.showPeek(it) }
    }

    /** The peek and refresh buttons over the toolbar, which takes the rest of the edge and scrolls when short. */
    private fun rightColumn(): View =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            if (peekable || peekOff) {
                addView(peekButton, LinearLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH)))
            }
            if (peekOff) {
                peekButton.alpha = PEEK_OFF_ALPHA
                peekButton.contentDescription = "${ui.string(R.string.annotate_peek)}. ${peekOffLine()}"
            }
            if (peekable) {
                addView(
                    refreshButton,
                    LinearLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH)).apply {
                        topMargin = ui.dp(Space.S)
                    },
                )
            }
            val toolbar =
                LinearLayout(ui.context).apply {
                    orientation = LinearLayout.VERTICAL
                    val pad = ui.dp(Space.XS)
                    setPadding(pad, pad, pad, pad)
                    accessibilityPaneTitle = ui.string(R.string.annotate_menu)
                    listOf(pen, highlighter, shapesButton).forEach { addView(it) }
                    if (annotate2) addView(eraser)
                    addView(laser)
                    addView(colourButton, LinearLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH)))
                    addView(undo)
                    addView(more)
                }
            val pill =
                ScrollView(ui.context).apply {
                    background = ui.rounded(ui.palette.background, PILL_DP / 2)
                    clipToOutline = true
                    elevation = ui.dp(Space.S).toFloat()
                    isVerticalScrollBarEnabled = false
                    addView(toolbar)
                }
            addView(
                FrameLayout(ui.context).apply { addView(pill, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER)) },
                LinearLayout.LayoutParams(WRAP, 0, 1f),
            )
        }

    private fun toolLabel(name: Int): String = ui.string(R.string.annotate_tool_desc, ui.string(name))

    /** Line, arrow, rectangle and ellipse; one tap picks the shape and closes the card. */
    private fun shapesRow(): View =
        row().apply {
            for (tool in PenTool.entries.filter { it.isShape }) {
                val button = glyph(TOOL_ICONS.getValue(tool), toolLabel(TOOL_LABELS.getValue(tool))) { pick(tool) }
                shapes.add(tool to button)
                addView(button)
            }
        }

    /** The eight colours in two rows with the custom one last. */
    private fun colours(): View =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            customSwatch = customSwatch()
            swatches.addAll(PenColor.entries.map { swatch(it) })
            for (row in (swatches + customSwatch).chunked(SWATCHES_PER_ROW)) {
                addView(
                    row().apply {
                        for (swatch in row) {
                            addView(swatch, LinearLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH)))
                        }
                    },
                )
            }
        }

    /** Width, opacity and laser size, then Clear, Sign and the pen defaults, and Save while signing. */
    private fun moreOptions(): View =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            minimumWidth = ui.dp(MORE_WIDTH_DP)
            addView(widthSlider())
            addView(opacitySlider())
            addView(laserSlider())
            addView(actions())
            save.visibility = View.GONE
            addView(
                save,
                LinearLayout
                    .LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = ui.dp(Space.S) },
            )
        }

    /**
     * The card, scrolled, and never taller than the room a short screen leaves it: the sliders made it taller than a
     * phone held sideways. The rounded card is the scroll view's, so it keeps its corners at any height.
     */
    private fun scrolling(content: View): View =
        CappedScroll(ui.context) { (ui.context.resources.displayMetrics.heightPixels * MENU_SCREEN_SHARE).toInt() }
            .apply {
                background = ui.rounded(ui.palette.background, Space.CARD_RADIUS)
                clipToOutline = true
                elevation = ui.dp(Space.S).toFloat()
                isVerticalScrollBarEnabled = false
                addView(content)
            }

    private fun row() =
        LinearLayout(ui.context).apply {
            gravity = Gravity.CENTER_VERTICAL
        }

    private fun actions(): View =
        row().apply {
            val bin =
                MovingIcon(
                    ui.context.tinted(R.drawable.ic_clear_still, ui.palette.ink),
                    ui.context.tinted(R.drawable.ic_clear_accent, ui.palette.ink),
                    Move.LID,
                    ui.palette.ink,
                    ui.palette.accent,
                )
            val clear =
                glyph(R.drawable.ic_clear, ui.string(R.string.annotate_clear)) {
                    clearInk(bin::play)
                }
            clear.setImageDrawable(bin)
            addView(clear)
            signButton = glyph(R.drawable.ic_sign, ui.string(R.string.annotate_sign)) { switchSign() }
            addView(signButton)
            addView(glyph(R.drawable.ic_settings, ui.string(R.string.settings_title), onTap = onSettings))
        }

    /** Shows [panel] in the card beside the toolbar, or with null closes it. */
    private fun toggle(panel: View?) {
        shown = if (panel === shown) null else panel
        panels.forEach { it.visibility = if (it === shown) View.VISIBLE else View.GONE }
        menuScroll.visibility = if (shown != null) View.VISIBLE else View.GONE
        paint()
    }

    /** One of the six ink tools. */
    private fun pick(tool: PenTool) {
        if (!strokes.select(tool)) return
        choose(AnnotateCanvas.Mode.INK, tool.action)
    }

    /**
     * Tells the laptop the tool and the pad what a finger does now. The laptop sizes its laser by the pen width, so the
     * lasers take the laser size with them and the ink gets its own width back.
     */
    private fun choose(
        mode: AnnotateCanvas.Mode,
        action: ActionId,
    ) {
        val wasLaser = lasering()
        canvas.mode = mode
        send(action.frame())
        if (lasering()) {
            send(ControlId.PEN_WIDTH.set(settings.laserSize))
        } else if (wasLaser) {
            send(ControlId.PEN_WIDTH.set(strokes.width))
        }
        toggle(null)
    }

    private fun lasering() = canvas.mode == AnnotateCanvas.Mode.LASER || canvas.mode == AnnotateCanvas.Mode.LASER_PEN

    /** A toolbar button: a 48 dp glyph that sits on an accent disc while chosen. */
    private fun toolButton(
        icon: Int,
        label: String,
        onTap: () -> Unit,
    ): ImageView = glyph(icon, label, Space.TOUCH / 2, onTap)

    /** A 48 dp icon button in the ink, on its own copy of the drawable so tinting it leaves the shared one alone. */
    private fun glyph(
        icon: Int,
        label: String,
        radius: Float = Space.CARD_RADIUS,
        onTap: () -> Unit,
    ): ImageView =
        ImageView(ui.context).apply {
            scaleType = ImageView.ScaleType.CENTER
            setImageDrawable(
                ui.context
                    .getDrawable(icon)
                    ?.mutate()
                    ?.apply { setTint(ui.palette.ink) },
            )
            layoutParams = LinearLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH))
            contentDescription = label
            tooltipText = label
            ui.tappable(this, radius, onTap)
        }

    private fun swatch(colour: PenColor): View =
        View(ui.context).apply {
            contentDescription = ui.string(COLOUR_LABELS[colour.index])
            ui.tappable(this, Space.TOUCH / 2) {
                if (strokes.selectColour(colour.index)) colourChanged()
                toggle(null)
            }
        }

    /** The swatch after the eight: it shows the picked colour when there is one, and opens the picker. */
    private fun customSwatch(): View =
        View(ui.context).apply {
            contentDescription = ui.string(R.string.annotate_colour_custom)
            ui.tappable(this, Space.TOUCH / 2) {
                toggle(null)
                pickColour()
            }
        }

    /** The picker the Appearance settings use, in a dialog; each colour it gives takes effect as it is tapped. */
    private fun pickColour() {
        val picker =
            ColorPicker.build(
                ui,
                ui.string(R.string.annotate_colour_custom),
                OPAQUE or strokes.rgb,
                editable = true,
            ) { colour ->
                if (strokes.selectRgb(colour and RGB_MASK)) colourChanged()
            }
        val body =
            LinearLayout(ui.context).apply {
                setBackgroundColor(ui.palette.background)
                setPadding(ui.dp(Space.L), ui.dp(Space.M), ui.dp(Space.L), 0)
                addView(picker, LinearLayout.LayoutParams(MATCH, WRAP))
            }
        AlertDialog
            .Builder(ui.context)
            .setView(body)
            .setPositiveButton(R.string.editor_done, null)
            .showOver(view)
    }

    private fun colourChanged() {
        settings.penRgb = strokes.rgb
        send(Strokes.colourFrame(strokes.rgb))
        paint()
        canvas.refresh()
    }

    private fun widthSlider(): View =
        ui.slider(
            ui.string(R.string.annotate_width),
            Strokes.WIDTH_STEPS,
            Strokes.widthStep(strokes.width),
            { step -> ui.string(R.string.annotate_width_value, step + 1) },
        ) { step ->
            // While a laser is on, PEN_WIDTH is its size; the ink's width goes out when the ink comes back.
            if (strokes.selectWidth(Strokes.widthAt(step))) {
                settings.penWidth = strokes.width
                if (!lasering()) send(ControlId.PEN_WIDTH.set(strokes.width))
            }
        }

    private fun opacitySlider(): View =
        ui.slider(
            ui.string(R.string.annotate_opacity),
            Strokes.OPACITY_STEPS,
            Strokes.opacityStep(strokes.opacity),
            { step -> ui.string(R.string.percent_value, Strokes.opacityAt(step)) },
        ) { step ->
            if (strokes.selectOpacity(Strokes.opacityAt(step))) {
                settings.penOpacity = strokes.opacity
                send(ControlId.PEN_OPACITY.set(strokes.opacity))
            }
        }

    /** The laser's size, steps 1 to 5, shared with the Presenter, with the glow beside it at that size. */
    private fun laserSlider(): View {
        val preview = LaserPreview(ui.context).apply { size = settings.laserSize }
        val slider =
            ui.slider(
                ui.string(R.string.annotate_laser_size),
                LaserSizes.STEPS.size - 1,
                LaserSizes.step(settings.laserSize),
                { step -> ui.string(R.string.annotate_width_value, step + 1) },
            ) { step ->
                settings.laserSize = LaserSizes.at(step)
                canvas.laserSize = settings.laserSize
                preview.size = settings.laserSize
                if (lasering()) send(ControlId.PEN_WIDTH.set(settings.laserSize))
            }
        return LinearLayout(ui.context).apply {
            gravity = Gravity.BOTTOM
            addView(slider, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(
                preview,
                LinearLayout.LayoutParams(ui.dp(PREVIEW_WIDTH_DP), ui.dp(PREVIEW_HEIGHT_DP)).apply {
                    marginStart = ui.dp(Space.M)
                    bottomMargin = ui.dp(Space.XS)
                },
            )
        }
    }

    /** The pen's colour, width and opacity, which a laptop only keeps for as long as its session. */
    private fun sendStyle() = strokes.styleFrames().forEach(send)

    /** Clear throws every stroke away on both screens, with no redo, so it asks first when there is ink. */
    private fun clearInk(wiped: () -> Unit) {
        val wipe = {
            strokes.clear()
            send(ActionId.ANNOTATE_CLEAR.frame())
            canvas.refresh()
            wiped()
        }
        if (strokes.strokes.isEmpty()) {
            wipe()
        } else {
            ui.confirm(
                view,
                ui.string(R.string.annotate_clear_title),
                ui.string(R.string.annotate_clear_body),
                ui.string(R.string.annotate_clear),
            ) { wipe() }
        }
    }

    /** Sign and back each start a fresh session, which loses the ink; with ink on the pad that is asked first. */
    private fun switchSign() {
        val on = !strokes.signing
        if (strokes.strokes.isEmpty()) {
            sign(on)
        } else {
            val body = if (on) R.string.annotate_to_sign_body else R.string.annotate_from_sign_body
            ui.confirm(
                view,
                ui.string(if (on) R.string.annotate_to_sign_title else R.string.annotate_from_sign_title),
                ui.string(body),
                ui.string(R.string.annotate_continue),
            ) { sign(on) }
        }
    }

    /** Each switch begins a new session on the laptop, which keeps no strokes from the last and starts on the pen. */
    private fun sign(on: Boolean) {
        strokes.clear()
        strokes.signing = on
        canvas.mode = AnnotateCanvas.Mode.INK
        send((if (on) ActionId.SIGN_BEGIN else ActionId.ANNOTATE_BEGIN).frame())
        sendStyle()
        save.visibility = if (on) View.VISIBLE else View.GONE
        paint()
        canvas.refresh()
    }

    /** Switches the laptop's screen behind the ink on, asking for it now and every two seconds, or off. */
    private fun peekOffLine(): String = ui.string(R.string.laptop_turn_on, ui.string(R.string.path_screen))

    private fun sayPeekOff() = Toast.makeText(ui.context, peekOffLine(), Toast.LENGTH_LONG).show()

    private fun peekOn(on: Boolean) {
        peeking = on
        canvas.removeCallbacks(tick)
        asks.answered()
        if (on) tick.run() else canvas.showPeek(null)
        paintPeek()
    }

    /** One ask, unless one is still in flight. */
    private fun askPeek() {
        if (peeking && asks.ask(SystemClock.uptimeMillis())) send(ActionId.SCREEN_PEEK.frame())
    }

    private fun paintPeek() {
        val selected = ui.string(R.string.annotate_selected)
        peekButton.background = ui.rounded(if (peeking) ui.palette.accent else ui.palette.card, Space.TOUCH / 2)
        peekButton.drawable?.setTint(if (peeking) ui.palette.onAccent else ui.palette.ink)
        peekButton.stateDescriptionCompat = if (peeking) selected else null
        refreshButton.background = ui.rounded(ui.palette.card, Space.TOUCH / 2)
        refreshButton.visibility = if (peeking) View.VISIBLE else View.INVISIBLE
    }

    /**
     * Redraws the selection: the chosen tool on its disc, the chosen colour ringed and shown on the toolbar, and no
     * tool but the pen when signing.
     */
    private fun paint() {
        val selected = ui.string(R.string.annotate_selected)
        val mode = canvas.mode
        val ink = mode == AnnotateCanvas.Mode.INK
        val shape = TOOL_ICONS[strokes.tool]?.takeIf { strokes.tool.isShape }
        shapesButton.setImageDrawable(ui.context.getDrawable(shape ?: R.drawable.ic_set_shapes)?.mutate())
        val chosen =
            listOf(
                pen to (ink && strokes.tool == PenTool.PEN),
                highlighter to (ink && strokes.tool == PenTool.HIGHLIGHTER),
                shapesButton to (ink && strokes.tool.isShape),
                eraser to (mode == AnnotateCanvas.Mode.ERASER),
                laser to (!ink && mode != AnnotateCanvas.Mode.ERASER),
                more to (shown === morePanel),
            )
        for ((button, on) in chosen) {
            mark(button, on, Space.TOUCH / 2)
            button.stateDescriptionCompat = if (on) selected else null
        }
        for (button in listOf(highlighter, shapesButton, eraser, laser)) {
            button.visibility = if (strokes.signing) View.GONE else View.VISIBLE
        }
        for ((tool, button) in shapes) {
            val on = ink && tool == strokes.tool
            mark(button, on, Space.CARD_RADIUS)
            button.stateDescriptionCompat = if (on) selected else null
        }
        mark(signButton, strokes.signing, Space.CARD_RADIUS)
        signButton.stateDescriptionCompat = if (strokes.signing) selected else null
        // A picked colour that is one of the eight rings that swatch: the laptop draws the same either way.
        val stock = PenColor.entries.indexOfFirst { it.rgb == strokes.rgb }
        swatches.forEachIndexed { index, swatch ->
            val on = index == stock
            swatch.background = disc(PenColor.entries[index].rgb, on)
            swatch.stateDescriptionCompat = if (on) selected else null
        }
        customSwatch.background = disc(strokes.rgb.takeIf { stock < 0 }, stock < 0)
        customSwatch.stateDescriptionCompat = if (stock < 0) selected else null
        colourButton.background = disc(strokes.rgb, shown === coloursPanel)
    }

    /** A round swatch inset in its touch target, ringed in the accent when chosen; a null [rgb] is the spectrum. */
    private fun disc(
        rgb: Int?,
        on: Boolean,
    ): InsetDrawable {
        val disc =
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                if (rgb != null) {
                    setColor(OPAQUE or rgb)
                } else {
                    setGradientType(GradientDrawable.SWEEP_GRADIENT)
                    setColors(SPECTRUM)
                }
                setStroke(ui.dp(if (on) RING_DP else HAIR_DP), if (on) ui.palette.accent else ui.palette.line)
            }
        return InsetDrawable(disc, (ui.dp(Space.TOUCH) - ui.dp(SWATCH_DP)) / 2)
    }

    /** A chosen icon button: filled in the accent, [radius] round, its glyph on it; otherwise the glyph in the ink. */
    private fun mark(
        button: ImageView,
        on: Boolean,
        radius: Float,
    ) {
        button.background = if (on) ui.rounded(ui.palette.accent, radius) else null
        button.drawable?.setTint(if (on) ui.palette.onAccent else ui.palette.ink)
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val MENU_CLEAR_DP = 72f
        const val SWATCH_DP = 32f
        const val RING_DP = 3f
        const val PEEK_OFF_ALPHA = 0.4f
        const val HAIR_DP = 1f
        const val SWATCHES_PER_ROW = 5

        /** The toolbar's width: a 48 dp button and 4 dp either side. */
        const val PILL_DP = Space.TOUCH + 2 * Space.XS

        /** More's card is at least this wide, so its sliders have room to move. */
        const val MORE_WIDTH_DP = 320f

        /** The laser size's glow preview: a slice of the laptop's screen, 5 by 3. */
        const val PREVIEW_WIDTH_DP = 70f
        const val PREVIEW_HEIGHT_DP = 42f

        /** The card may take this much of the screen's height before it scrolls. */
        const val MENU_SCREEN_SHARE = 0.65f

        /** Round the wheel, for the swatch that has no colour of its own yet. */
        val SPECTRUM =
            listOf(PenColor.RED, PenColor.YELLOW, PenColor.GREEN, PenColor.BLUE, PenColor.PURPLE, PenColor.RED)
                .map { OPAQUE or it.rgb }
                .toIntArray()

        val TOOL_ICONS =
            mapOf(
                PenTool.PEN to R.drawable.ic_tool_pen,
                PenTool.HIGHLIGHTER to R.drawable.ic_tool_highlighter,
                PenTool.LINE to R.drawable.ic_tool_line,
                PenTool.ARROW to R.drawable.ic_tool_arrow,
                PenTool.RECTANGLE to R.drawable.ic_tool_rectangle,
                PenTool.ELLIPSE to R.drawable.ic_tool_ellipse,
            )

        val TOOL_LABELS =
            mapOf(
                PenTool.PEN to R.string.annotate_tool_pen,
                PenTool.HIGHLIGHTER to R.string.annotate_tool_highlighter,
                PenTool.LINE to R.string.annotate_tool_line,
                PenTool.ARROW to R.string.annotate_tool_arrow,
                PenTool.RECTANGLE to R.string.annotate_tool_rectangle,
                PenTool.ELLIPSE to R.string.annotate_tool_ellipse,
            )

        /** Indexed by [PenColor.index], which is also the wire value. */
        val COLOUR_LABELS =
            listOf(
                R.string.annotate_colour_black,
                R.string.annotate_colour_white,
                R.string.annotate_colour_red,
                R.string.annotate_colour_orange,
                R.string.annotate_colour_yellow,
                R.string.annotate_colour_green,
                R.string.annotate_colour_blue,
                R.string.annotate_colour_purple,
            )
    }
}

/** A scroll view that is never taller than [limit] pixels, so its content can outgrow a short screen and scroll. */
private class CappedScroll(
    context: Context,
    private val limit: () -> Int,
) : ScrollView(context) {
    // The constructor lint asks every custom view for; nothing inflates this one.
    constructor(context: Context) : this(context, { Int.MAX_VALUE })

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(limit(), MeasureSpec.AT_MOST))
    }
}
