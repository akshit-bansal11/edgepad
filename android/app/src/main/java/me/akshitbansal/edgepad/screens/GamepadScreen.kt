package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeProvider
import android.widget.LinearLayout
import me.akshitbansal.edgepad.FIT_FLOOR
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.fitText
import me.akshitbansal.edgepad.gamepad.Binding
import me.akshitbansal.edgepad.gamepad.Control
import me.akshitbansal.edgepad.gamepad.ControlKind
import me.akshitbansal.edgepad.gamepad.GamepadLayout
import me.akshitbansal.edgepad.gamepad.PadAxis
import me.akshitbansal.edgepad.gamepad.PadMouse
import me.akshitbansal.edgepad.gamepad.layoutLabel
import me.akshitbansal.edgepad.protocol.DeviceOs
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.PadButton
import me.akshitbansal.edgepad.protocol.PadStatus
import me.akshitbansal.edgepad.stateDescriptionCompat
import me.akshitbansal.edgepad.surface.TrackpadRecognizer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Plays a [GamepadLayout]: draws every control exactly as [GamepadLayoutScreen]'s editor does, but live
 * and multi-touch, so a thumb can hold the stick while other fingers tap buttons.
 *
 * A class rather than a builder, like [ReconnectingScreen], because the laptop's answer to PAD_ATTACH
 * arrives after the screen is already up: [setStatus] is how the activity hands it over without rebuilding
 * the screen under the player's fingers.
 */
class GamepadScreen(
    ui: Ui,
    layout: GamepadLayout,
    status: PadStatus?,
    os: DeviceOs?,
    names: List<String>,
    onPick: (String) -> Unit,
    onEdit: () -> Unit,
    onKey: (code: Int, down: Boolean) -> Unit,
    onPad: (state: Frame.PadState) -> Unit,
    pointerSpeed: Float,
    onMouse: (Frame) -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    guest: Boolean = false,
) {
    private var openOptions: () -> Unit = {}
    private val pad = Surface(ui.context, layout, os, guest, onKey, onPad, pointerSpeed, onMouse) { openOptions() }

    // The options sheet: the layouts to switch between in place, the editor, and the gamepad's settings page.
    val view: View =
        EditorFrame
            .build(
                ui,
                // Player 2 is told why there is only a gamepad.
                if (guest) ui.string(R.string.gamepad_player_two) else layoutLabel(ui.context, layout.name),
                pad,
                onBack,
                onOpener = { openOptions = it },
                centred = true,
            ) { close ->
                LinearLayout(ui.context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(
                        GamepadLayoutScreen.layouts(ui, names, layout.name) { name ->
                            close()
                            onPick(name)
                        },
                    )
                    addView(
                        ui.button(ui.string(R.string.gamepad_edit), Ui.Style.QUIET) {
                            close()
                            onEdit()
                        },
                    )
                    addView(
                        ui.button(ui.string(R.string.settings_title), Ui.Style.QUIET) {
                            close()
                            onSettings()
                        },
                    )
                }
            }.apply {
                keepScreenOn = true
                contentDescription = ui.string(R.string.gamepad_description)
            }

    init {
        setStatus(status)
    }

    /**
     * What the laptop last said about its virtual controller, or null while it has said nothing at all —
     * which is also what a laptop too old to know PAD_ATTACH leaves behind, since it drops the action and
     * never answers. Only READY gives the player a controller; everything else is the keyboard and a line
     * on screen saying which of the two reasons it is.
     */
    fun setStatus(status: PadStatus?) {
        pad.showMode(status)
    }

    /** Stops a held look stick turning the view: the page is being left, or the app is paused. */
    fun stopTurning() {
        pad.stopTurning()
    }

    /**
     * One direction bit per dpad/stick axis; up/down/left/right key indices in a control's keys line up
     * with these positions, as do [Surface.PAD_DIRECTIONS]'s four d-pad masks.
     */
    private object Dir {
        const val UP = 1
        const val DOWN = 2
        const val LEFT = 4
        const val RIGHT = 8
    }

    /**
     * Draws and drives every control at once. Geometry (px centres and sizes) is recomputed only in
     * [onSizeChanged] into pre-sized arrays; [onDraw] and touch handling allocate nothing beyond the one
     * [Frame.PadState] a change actually sends, which is the message itself. A pointer is tracked by its id
     * in [pointerToControl], never by its index, since indices shift when another finger lifts.
     */
    private class Surface(
        context: Context,
        private val layout: GamepadLayout,
        private val os: DeviceOs?,
        private val guest: Boolean,
        private val onKey: (code: Int, down: Boolean) -> Unit,
        private val onPad: (state: Frame.PadState) -> Unit,
        pointerSpeed: Float,
        onMouse: (Frame) -> Unit,
        /** AND-A-11: the keyboard-mode pill was tapped; the options sheet lists the layouts. */
        private val onPill: () -> Unit,
    ) : ViewGroup(context) {
        /** Android lint requires a (Context) constructor on every custom View; nothing inflates this one. */
        constructor(context: Context) :
            this(context, GamepadLayout("", emptyList()), null, false, { _, _ -> }, { }, 1f, { }, { })

        private val density = resources.displayMetrics.density
        private val palette = Palette.of(context)
        private val controls = layout.controls
        private val slackPx = SLACK_DP * density

        private val mouse =
            PadMouse(TrackpadRecognizer.POINTER_GAIN * pointerSpeed, TrackpadRecognizer.SLOP_DP * density, onMouse)

        // A held look stick moves the view once per display frame, and only while it is past its dead zone.
        private var ticking = false
        private var lastFrame = 0L
        private val turn =
            object : Choreographer.FrameCallback {
                override fun doFrame(frameTimeNanos: Long) {
                    // The first frame only starts the clock.
                    if (lastFrame != 0L) mouse.tick(frameTimeNanos - lastFrame)
                    lastFrame = frameTimeNanos
                    Choreographer.getInstance().postFrameCallback(this)
                }
            }

        // Geometry, one slot per control, recomputed in onSizeChanged.
        private val centerX = FloatArray(controls.size)
        private val centerY = FloatArray(controls.size)
        private val sizePx = FloatArray(controls.size)
        private val halfW = FloatArray(controls.size)
        private val halfH = FloatArray(controls.size)

        // Live state, one slot per control.
        private val pressed = BooleanArray(controls.size)
        private val dirBits = IntArray(controls.size)
        private val thumbOffX = FloatArray(controls.size)
        private val thumbOffY = FloatArray(controls.size)
        private val pull = IntArray(controls.size)

        // The whole pad as the laptop will read it, and the last one actually sent. Two fixed arrays rather
        // than two frames, so an event that changes nothing — a finger sliding inside a dead zone — costs
        // a comparison and no allocation at all.
        private val padState = IntArray(PAD_FIELDS)
        private val sentState = IntArray(PAD_FIELDS)

        /** True only while the laptop has a controller plugged in for us; otherwise this is a keyboard. */
        private var padMode = false

        /** Why this is a keyboard, drawn in the middle of the screen, or null when it is not one. */
        private var mode: String? = null

        // Which control (index into [controls], or -1) each pointer id currently holds.
        private val pointerToControl = IntArray(MAX_POINTERS) { NONE }

        private val pillBox = RectF()
        private var pillPointer = NONE
        private val waited = Runnable { showMode(null, waitedOut = true) }
        private val painter = PadPainter(context)

        // One child view per control, so a press redraws that control alone. They only draw: touches and the screen
        // reader's nodes stay with this view.
        private var faces: List<PadFace> = emptyList()
        private val states = Array(controls.size) { PadLook() }
        private val pieces = List(controls.size) { piece(it) }

        private fun piece(i: Int): View =
            object : View(context) {
                override fun onDraw(canvas: Canvas) {
                    val face = faces.getOrNull(i) ?: return
                    painter.draw(canvas, face, states[i], width / 2f, height / 2f)
                }
            }.apply { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

        /** Hands control [i]'s live state to its drawing: the only one redrawn, and pressed sinks it a little. */
        private fun refresh(i: Int) {
            val state = states[i]
            val trigger = controls[i].binding is Binding.Trigger
            state.on = pressed[i]
            state.held = isHeld(i)
            state.pull = if (trigger) pull[i] else 0
            state.bits = dirBits[i]
            val reach = travel(i)
            state.stickX = if (reach > 0f) thumbOffX[i] / reach else 0f
            state.stickY = if (reach > 0f) thumbOffY[i] / reach else 0f
            val view = pieces[i]
            view.invalidate()
            val sinks = controls[i].kind == ControlKind.BUTTON || controls[i].kind == ControlKind.SHOULDER
            if (!sinks || faces.getOrNull(i)?.ruler == true) return
            val scale = if (pressed[i]) SUNK else 1f
            view
                .animate()
                .scaleX(scale)
                .scaleY(scale)
                .setDuration(Motion.ms(if (pressed[i]) PRESS_IN else PRESS_OUT))
        }

        // The keyboard-mode line: bold dim text on a card pill, with the same soft line under it on the
        // light ground as every control.
        private val pillText: TextPaint = Type.pieceLabel(resources.displayMetrics).apply { color = palette.dim }
        private val pillFill =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = palette.card
            }
        private val pillShadow =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = palette.line
            }

        init {
            contentDescription = context.getString(R.string.gamepad_description)
            setWillNotDraw(false)
            pieces.forEach(::addView)
        }

        // AND-A-8: every control is its own node for a screen reader; sticks and the d-pad are touch-only, just named.
        private val nodes =
            ControlNodes(
                this,
                controls.size,
                label = ::spoken,
                bounds = { i, out ->
                    out.set(centerX[i] - halfW[i], centerY[i] - halfH[i], centerX[i] + halfW[i], centerY[i] + halfH[i])
                },
                clickable = ::tappable,
                click = ::tap,
                state = { i -> if (pressed[i]) context.getString(R.string.keyboard_key_on) else null },
            )

        override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = nodes

        private fun spoken(i: Int): String = spokenName(context, controls[i])

        private fun tappable(i: Int): Boolean =
            controls[i].kind == ControlKind.BUTTON || controls[i].kind == ControlKind.SHOULDER

        /** A screen reader's double tap: the control goes down and up, each sent as a touch would have sent it. */
        private fun tap(i: Int) {
            press(i, centerX[i], centerY[i])
            if (padMode) sendPad()
            release(i)
            if (padMode) sendPad()
        }

        /** Takes the laptop's last word on its controller and settles which of the two modes this pad is in. */
        fun showMode(
            status: PadStatus?,
            waitedOut: Boolean = false,
        ) {
            padMode = status == PadStatus.READY
            removeCallbacks(waited)
            // AND-A-11: a laptop that predates PAD_ATTACH never answers, so the waiting line gives way to saying so.
            if (status == null && !waitedOut) postDelayed(waited, WAIT_MS)
            val waitingLine = if (waitedOut) R.string.gamepad_mode_unanswered else R.string.gamepad_mode_waiting
            val line =
                when (status) {
                    PadStatus.READY -> null
                    PadStatus.NO_DRIVER -> context.getString(noDriverLine())
                    PadStatus.ATTACH_FAILED -> context.getString(R.string.gamepad_mode_attach_failed)
                    null -> context.getString(waitingLine)
                }
            // Player 2 has no keyboard, so the line says only what is wrong.
            mode = if (guest) line?.let(::withoutKeyboardMode) else line
            // The state of the view, not its name: a screen reader announces it with the description
            // already set, which is how the player who cannot see the line still hears it.
            stateDescriptionCompat = mode
            invalidate()
        }

        /** AND-A-1: the pill names the fix for this laptop: ViGEmBus on Windows, nothing to install on a Mac. */
        private fun noDriverLine(): Int =
            when (os) {
                DeviceOs.WINDOWS -> R.string.gamepad_mode_no_driver_windows
                DeviceOs.MACOS -> R.string.gamepad_mode_no_driver_mac
                else -> R.string.gamepad_mode_no_driver
            }

        /** A press that sends nothing (a controller button while the laptop has no controller) gets no tick either. */
        private fun sends(i: Int): Boolean = padMode || controls[i].binding.laptopInput

        override fun onSizeChanged(
            w: Int,
            h: Int,
            oldw: Int,
            oldh: Int,
        ) {
            super.onSizeChanged(w, h, oldw, oldh)
            val fitted = layout.fitted(w / density, h / density).controls
            faces = fitted.map(painter::face)
            for (i in controls.indices) {
                val control = fitted[i]
                centerX[i] = control.x * w
                centerY[i] = control.y * h
                sizePx[i] = control.size * density
                halfW[i] = faces[i].halfW
                halfH[i] = faces[i].halfH
                refresh(i)
            }
        }

        override fun onLayout(
            changed: Boolean,
            l: Int,
            t: Int,
            r: Int,
            b: Int,
        ) {
            for (i in faces.indices) {
                val margin = faces[i].margin
                val left = (centerX[i] - halfW[i] - margin).roundToInt()
                val top = (centerY[i] - halfH[i] - margin).roundToInt()
                val width = (2 * (halfW[i] + margin)).roundToInt()
                val height = (2 * (halfH[i] + margin)).roundToInt()
                pieces[i].measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
                )
                pieces[i].layout(left, top, left + width, top + height)
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            painter.ground(canvas, width, height)
            // The middle of the screen is the one place every preset leaves empty, and a pad that has
            // fallen back to the keyboard has to say so somewhere the player is already looking.
            mode?.let { drawMode(canvas, it) }
        }

        /** The keyboard-mode line, on a card pill in the middle of the screen. */
        private fun drawMode(
            canvas: Canvas,
            line: String,
        ) {
            val normal = pillText.textSize
            val room = width - 2 * (Space.L + PILL_SIDE_DP) * density
            val fitted =
                fitText(line, room, normal, FIT_FLOOR) { s, size ->
                    pillText.textSize = size
                    pillText.measureText(s)
                }
            pillText.textSize = fitted.size
            val halfWidth = pillText.measureText(fitted.text) / 2f + PILL_SIDE_DP * density
            val halfHeight = pillText.textSize * PILL_LEADING / 2f + PILL_TOP_DP * density
            val cx = width / 2f
            val cy = height / 2f
            val drop = Space.HAIR * density
            pillBox.set(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight)
            if (!palette.dark) {
                pillBox.offset(0f, drop)
                canvas.drawRoundRect(pillBox, halfHeight, halfHeight, pillShadow)
                pillBox.offset(0f, -drop)
            }
            canvas.drawRoundRect(pillBox, halfHeight, halfHeight, pillFill)
            canvas.drawText(fitted.text, cx, cy + pillText.textSize * Type.CAP_CENTRE, pillText)
            pillText.textSize = normal
        }

        /** Inside the drawn pill, with the room a thumb needs around a pill this thin. */
        private fun pillContains(
            x: Float,
            y: Float,
        ): Boolean {
            if (pillBox.isEmpty) return false
            val slop = PILL_SLOP_DP * density
            return x in (pillBox.left - slop)..(pillBox.right + slop) &&
                y in (pillBox.top - slop)..(pillBox.bottom + slop)
        }

        override fun onDetachedFromWindow() {
            removeCallbacks(waited)
            // A screen replaced mid-touch gets no ACTION_CANCEL once detached: let go of what is held here.
            pillPointer = NONE
            releaseAll()
            if (padMode) sendPad()
            super.onDetachedFromWindow()
        }

        // The notification shade or a popup can take the window while a finger is still down.
        override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
            super.onWindowFocusChanged(hasWindowFocus)
            if (!hasWindowFocus) stopTurning()
        }

        /** Ends every turn until a finger lands again, so one still down on a page being left moves nothing. */
        fun stopTurning() {
            mouse.stop()
            scheduleTurn()
        }

        /** Starts or stops the frame callback to match whether the mouse is turning. */
        private fun scheduleTurn() {
            if (mouse.turning == ticking) return
            ticking = mouse.turning
            if (ticking) {
                lastFrame = 0L
                Choreographer.getInstance().postFrameCallback(turn)
            } else {
                Choreographer.getInstance().removeFrameCallback(turn)
            }
        }

        /** Tells [mouse] how far a look stick's thumb is over, from the same offset it is drawn at. */
        private fun pushLook(
            pointerId: Int,
            i: Int,
        ) {
            if (controls[i].binding != Binding.Look) return
            val reach = travel(i)
            val distance = hypot(thumbOffX[i], thumbOffY[i])
            val dead = reach * RIGHT_STICK_AXIS_DEAD_ZONE
            mouse.push(
                pointerId,
                PadAxis.stick(thumbOffX[i], distance, reach, dead),
                PadAxis.stick(thumbOffY[i], distance, reach, dead),
            )
        }

        /** Whether a finger is on control [i] right now, which is what turns a stick's thumb accent. */
        private fun isHeld(i: Int): Boolean = pointerToControl.any { it == i }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    val idx = event.actionIndex
                    val pointerId = event.getPointerId(idx)
                    // The pill sits in the empty middle of every preset, so a touch on it is never a control's.
                    if (mode != null && pillContains(event.getX(idx), event.getY(idx))) {
                        pillPointer = pointerId
                        return true
                    }
                    if (pointerId < MAX_POINTERS) {
                        val controlIndex = hitTest(event.getX(idx), event.getY(idx))
                        if (controlIndex != NONE && takes(controlIndex)) {
                            pointerToControl[pointerId] = controlIndex
                            turnFrom(pointerId, controlIndex, event.getX(idx), event.getY(idx))
                            press(controlIndex, event.getX(idx), event.getY(idx))
                            pushLook(pointerId, controlIndex)
                        }
                    }
                }

                MotionEvent.ACTION_MOVE -> {
                    for (pointerId in 0 until MAX_POINTERS) {
                        val controlIndex = pointerToControl[pointerId]
                        if (controlIndex == NONE) continue
                        val idx = event.findPointerIndex(pointerId)
                        if (idx == NONE) continue
                        mouse.move(pointerId, event.getX(idx), event.getY(idx))
                        move(controlIndex, event.getX(idx), event.getY(idx))
                        pushLook(pointerId, controlIndex)
                    }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                    val idx = event.actionIndex
                    val pointerId = event.getPointerId(idx)
                    if (pillPointer != NONE && pointerId == pillPointer) {
                        pillPointer = NONE
                        performClick()
                        onPill()
                        return true
                    }
                    if (pointerId < MAX_POINTERS) {
                        val controlIndex = pointerToControl[pointerId]
                        if (controlIndex != NONE) {
                            pointerToControl[pointerId] = NONE
                            mouse.up(pointerId)
                            release(controlIndex)
                        }
                    }
                    performClick()
                }

                MotionEvent.ACTION_CANCEL -> {
                    pillPointer = NONE
                    releaseAll()
                }

                else -> {
                    return false
                }
            }
            scheduleTurn()
            // Once per event, after every control the event touched has been taken in: one frame carries the
            // whole pad, so two fingers landing together are one frame and not two.
            if (padMode) sendPad()
            return true
        }

        /** Whether a new finger on control [i] counts. */
        private fun takes(i: Int): Boolean =
            accepts(controls[i].kind, isHeld(i), controls[i].binding is Binding.Trigger)

        /** A finger on a look stick, or on a mouse button it may slide off, can turn the view. */
        private fun turnFrom(
            pointerId: Int,
            i: Int,
            x: Float,
            y: Float,
        ) {
            val binding = controls[i].binding
            val look = binding == Binding.Look
            if (look || binding is Binding.Mouse) mouse.down(pointerId, x, y, look)
        }

        /** Presses or lets go of control [i]'s mouse button: down while any control bound to it is. */
        private fun clickMouse(i: Int) {
            val side = (controls[i].binding as? Binding.Mouse)?.side ?: return
            mouse.button(side, controls.indices.any { pressed[it] && controls[it].binding == controls[i].binding })
        }

        /** The last (topmost-added) control whose hit area, plus a little slack, contains the point. */
        private fun hitTest(
            x: Float,
            y: Float,
        ): Int {
            for (i in controls.indices.reversed()) {
                val dx = x - centerX[i]
                val dy = y - centerY[i]
                val hit =
                    when (controls[i].kind) {
                        ControlKind.BUTTON, ControlKind.STICK -> {
                            hypot(dx, dy) <= halfW[i] + slackPx
                        }

                        ControlKind.SHOULDER -> {
                            abs(dx) <= halfW[i] + slackPx && abs(dy) <= halfH[i] + slackPx
                        }

                        ControlKind.DPAD -> {
                            val edge = halfW[i] + slackPx
                            val arm = halfW[i] / DPAD_ARM_DIVISOR + slackPx
                            abs(dx) <= edge && abs(dy) <= edge && (abs(dx) <= arm || abs(dy) <= arm)
                        }
                    }
                if (hit) return i
            }
            return NONE
        }

        private fun press(
            i: Int,
            x: Float,
            y: Float,
        ) {
            when (controls[i].kind) {
                ControlKind.BUTTON, ControlKind.SHOULDER -> {
                    val down = pressed[i]
                    pressed[i] = true
                    pull[i] = PadAxis.trigger(y - centerY[i], halfH[i])
                    refresh(i)
                    // A second finger on a control already down presses nothing again.
                    if (down) return
                    keys(i)?.let { onKey(it[0], true) }
                    clickMouse(i)
                    if (sends(i)) buzz(HapticFeedbackConstants.KEYBOARD_TAP)
                }

                ControlKind.DPAD -> {
                    applyBits(i, direction(x - centerX[i], y - centerY[i], sizePx[i] * DPAD_DEAD_ZONE))
                }

                ControlKind.STICK -> {
                    updateThumb(i, x, y)
                    stickKeys(i, x, y)
                }
            }
            refresh(i)
        }

        private fun move(
            i: Int,
            x: Float,
            y: Float,
        ) {
            when (controls[i].kind) {
                ControlKind.DPAD -> {
                    applyBits(i, direction(x - centerX[i], y - centerY[i], sizePx[i] * DPAD_DEAD_ZONE))
                }

                ControlKind.STICK -> {
                    updateThumb(i, x, y)
                    stickKeys(i, x, y)
                }

                ControlKind.SHOULDER -> {
                    // A trigger is squeezed further by sliding down it, so a held finger keeps reporting.
                    val now = PadAxis.trigger(y - centerY[i], halfH[i])
                    if (now == pull[i]) return
                    pull[i] = now
                }

                ControlKind.BUTTON -> {
                    return
                }
            }
            refresh(i)
        }

        /** Lets go of every control a pointer still holds. */
        private fun releaseAll() {
            for (pointerId in 0 until MAX_POINTERS) {
                val controlIndex = pointerToControl[pointerId]
                if (controlIndex == NONE) continue
                pointerToControl[pointerId] = NONE
                mouse.up(pointerId)
                release(controlIndex)
            }
            scheduleTurn()
        }

        /** Lets [i] go, unless another pointer still holds it. */
        private fun release(i: Int) {
            if (isHeld(i)) return
            when (controls[i].kind) {
                ControlKind.BUTTON, ControlKind.SHOULDER -> {
                    pressed[i] = false
                    pull[i] = 0
                    keys(i)?.let { onKey(it[0], false) }
                    clickMouse(i)
                }

                ControlKind.DPAD, ControlKind.STICK -> {
                    applyBits(i, 0)
                    thumbOffX[i] = 0f
                    thumbOffY[i] = 0f
                }
            }
            refresh(i)
        }

        /** The keyboard codes this control presses, or null when it drives the controller instead. */
        private fun keys(i: Int): List<Int>? = (controls[i].binding as? Binding.Keys)?.codes

        /** Half the thumb a stick draws, which is also what the thumb's own travel is short of the rim. */
        private fun thumbRadius(i: Int): Float = sizePx[i] * STICK_THUMB_RATIO / 2f

        private fun travel(i: Int): Float = (halfW[i] - thumbRadius(i)).coerceAtLeast(0f)

        /**
         * A stick bound to keys still answers in eight sectors, because four keys cannot say anything else.
         * A stick bound to the controller skips this entirely: it has a magnitude to send, and a haptic tick
         * at every 45 degrees would fire all the way round a slow circle.
         */
        private fun stickKeys(
            i: Int,
            x: Float,
            y: Float,
        ) {
            if (keys(i) == null) return
            applyBits(i, direction(x - centerX[i], y - centerY[i], sizePx[i] * STICK_DEAD_ZONE))
        }

        private fun updateThumb(
            i: Int,
            x: Float,
            y: Float,
        ) {
            var dx = x - centerX[i]
            var dy = y - centerY[i]
            val maxOffset = travel(i)
            val dist = hypot(dx, dy)
            if (dist > maxOffset && dist > 0f) {
                val scale = maxOffset / dist
                dx *= scale
                dy *= scale
            }
            thumbOffX[i] = dx
            thumbOffY[i] = dy
        }

        /**
         * The whole pad from the current state of every control, sent only when it differs from the last
         * one sent. A PAD_STATE frame is a snapshot and not an edge, so an event that moved nothing is an
         * event with nothing to say.
         */
        private fun sendPad() {
            padState.fill(0)
            for (i in controls.indices) gather(i)
            if (padState.contentEquals(sentState)) return
            padState.copyInto(sentState)
            onPad(
                Frame.PadState(
                    padState[BUTTONS],
                    padState[LT],
                    padState[RT],
                    padState[LX],
                    padState[LY],
                    padState[RX],
                    padState[RY],
                ),
            )
        }

        /** What one control contributes to [padState]. Keyboard and mouse bindings contribute nothing. */
        private fun gather(i: Int) {
            when (val binding = controls[i].binding) {
                is Binding.Keys, is Binding.Mouse, Binding.Look -> {
                    Unit
                }

                is Binding.Button -> {
                    if (pressed[i]) padState[BUTTONS] = padState[BUTTONS] or binding.button.mask
                }

                Binding.Dpad -> {
                    padState[BUTTONS] = padState[BUTTONS] or dpadMask(dirBits[i])
                }

                is Binding.Trigger -> {
                    // Two controls on one trigger is a layout the editor allows, so the harder squeeze wins
                    // rather than whichever control happens to be later in the list.
                    val slot = if (binding.side == Binding.Side.RIGHT) RT else LT
                    padState[slot] = maxOf(padState[slot], pull[i])
                }

                is Binding.Stick -> {
                    // The axes come from the same clamped offset the thumb is drawn at, so what the player
                    // sees and what the laptop is told cannot drift apart. Y is negated because the screen
                    // grows downwards and XInput's axis grows up.
                    val right = binding.side == Binding.Side.RIGHT
                    val slot = if (right) RX else LX
                    val reach = travel(i)
                    val distance = hypot(thumbOffX[i], thumbOffY[i])
                    val dead = reach * if (right) RIGHT_STICK_AXIS_DEAD_ZONE else STICK_AXIS_DEAD_ZONE
                    val floor = if (right) PadAxis.RIGHT_STICK_FLOOR else 0
                    padState[slot] = PadAxis.stick(thumbOffX[i], distance, reach, dead, floor)
                    padState[slot + 1] = PadAxis.stick(-thumbOffY[i], distance, reach, dead, floor)
                }
            }
        }

        /** The d-pad's four XInput bits for the four directions [dirBits] holds. */
        private fun dpadMask(bits: Int): Int {
            var mask = 0
            for (b in DIR_BITS.indices) {
                if (bits and DIR_BITS[b] != 0) mask = mask or PAD_DIRECTIONS[b]
            }
            return mask
        }

        /** The 8-way direction at ([dx], [dy]) from a control's centre, beyond [deadZone] px; 0 inside it. */
        private fun direction(
            dx: Float,
            dy: Float,
            deadZone: Float,
        ): Int {
            if (hypot(dx, dy) < deadZone) return 0
            var degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
            if (degrees < 0) degrees += FULL_TURN
            val sector = ((degrees / SECTOR_DEGREES).roundToInt() % SECTOR_COUNT + SECTOR_COUNT) % SECTOR_COUNT
            return when (sector) {
                0 -> Dir.RIGHT
                1 -> Dir.DOWN or Dir.RIGHT
                2 -> Dir.DOWN
                3 -> Dir.DOWN or Dir.LEFT
                4 -> Dir.LEFT
                5 -> Dir.UP or Dir.LEFT
                6 -> Dir.UP
                7 -> Dir.UP or Dir.RIGHT
                else -> 0
            }
        }

        /**
         * Records the new directions, sends onKey only for the bits that changed since the last call when
         * this control presses keys at all, and ticks once if any did. A d-pad on the controller keeps the
         * bits for the drawing and for [gather]; it has no keys to send.
         */
        private fun applyBits(
            i: Int,
            newBits: Int,
        ) {
            val old = dirBits[i]
            if (old == newBits) return
            val codes = keys(i)
            if (codes != null) {
                for (b in DIR_BITS.indices) {
                    val now = newBits and DIR_BITS[b] != 0
                    val was = old and DIR_BITS[b] != 0
                    if (now != was) onKey(codes[b], now)
                }
            }
            dirBits[i] = newBits
            if (sends(i)) buzz(HapticFeedbackConstants.KEYBOARD_TAP)
        }

        private companion object {
            val DIR_BITS = intArrayOf(Dir.UP, Dir.DOWN, Dir.LEFT, Dir.RIGHT)

            /** The d-pad's XInput masks, in [DIR_BITS]' order. */
            val PAD_DIRECTIONS =
                intArrayOf(
                    PadButton.DPAD_UP.mask,
                    PadButton.DPAD_DOWN.mask,
                    PadButton.DPAD_LEFT.mask,
                    PadButton.DPAD_RIGHT.mask,
                )

            // Where each field of a PadState sits while it is being assembled. LY and RY follow their own X
            // on purpose: a stick writes both of its axes from one slot number.
            const val BUTTONS = 0
            const val LT = 1
            const val RT = 2
            const val LX = 3
            const val LY = 4
            const val RX = 5
            const val RY = 6
            const val PAD_FIELDS = 7

            const val NONE = -1
            const val MAX_POINTERS = 10
            const val SLACK_DP = 12f
            const val DPAD_ARM_DIVISOR = 3f
            const val DPAD_DEAD_ZONE = 0.15f
            const val STICK_DEAD_ZONE = 0.20f

            /**
             * The left analog stick's dead zone, as a fraction of the thumb's travel rather than of the control's
             * size. [STICK_DEAD_ZONE] is measured against a finger that may be anywhere on the screen, while
             * the thumb is clamped to the rim: the same 0.20 of the diameter would be well over half of the
             * travel and the stick would feel like it barely moved.
             */
            const val STICK_AXIS_DEAD_ZONE = 0.15f

            /**
             * The right stick's: small enough to answer early, large enough that a finger landing a few
             * pixels off centre does not jerk the view.
             */
            const val RIGHT_STICK_AXIS_DEAD_ZONE = 0.08f
            const val STICK_THUMB_RATIO = 0.35f

            // A pressed key sinks this far, this fast in and out. The signal never waits for either.
            const val SUNK = 0.94f
            const val PRESS_IN = 60L
            const val PRESS_OUT = 140L
            const val FULL_TURN = 360f
            const val SECTOR_DEGREES = 45f
            const val SECTOR_COUNT = 8

            // The keyboard-mode pill: padding either side of its text and above and below, and its line height.
            const val PILL_SIDE_DP = 14f
            const val PILL_TOP_DP = 7f
            const val PILL_LEADING = 1.35f
            const val PILL_SLOP_DP = 12f
            const val WAIT_MS = 8_000L
        }
    }
}

/** What a screen reader calls [control]: its label, else what kind of control it is. Shared with the layout editor. */
internal fun spokenName(
    context: Context,
    control: Control,
): String {
    if (control.label.isNotBlank()) return control.label
    return context.getString(
        when (control.kind) {
            ControlKind.DPAD -> R.string.gamepad_node_dpad
            ControlKind.STICK -> R.string.gamepad_node_stick
            else -> R.string.gamepad_node_button
        },
    )
}

/**
 * Whether a control takes another finger. A D-pad, a stick or a trigger follows one finger: a second one would
 * overwrite where the first is, and leave it there after lifting. A button, or a bumper, is only held or not.
 */
internal fun accepts(
    kind: ControlKind,
    held: Boolean,
    trigger: Boolean = false,
): Boolean = !held || kind == ControlKind.BUTTON || (kind == ControlKind.SHOULDER && !trigger)

/** A mode line without its "Keyboard mode · " opening. Every language has the separator, which a test holds them to. */
internal fun withoutKeyboardMode(line: String): String =
    line.substringAfter(" · ").replaceFirstChar(Char::uppercaseChar)
