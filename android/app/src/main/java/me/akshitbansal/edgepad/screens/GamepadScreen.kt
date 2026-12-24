package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeProvider
import android.widget.LinearLayout
import me.akshitbansal.edgepad.FIT_FLOOR
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.drawFitted
import me.akshitbansal.edgepad.fitText
import me.akshitbansal.edgepad.gamepad.Binding
import me.akshitbansal.edgepad.gamepad.Control
import me.akshitbansal.edgepad.gamepad.ControlGeometry
import me.akshitbansal.edgepad.gamepad.ControlKind
import me.akshitbansal.edgepad.gamepad.GamepadLayout
import me.akshitbansal.edgepad.gamepad.PadAxis
import me.akshitbansal.edgepad.gamepad.layoutLabel
import me.akshitbansal.edgepad.protocol.DeviceOs
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.PadButton
import me.akshitbansal.edgepad.protocol.PadStatus
import me.akshitbansal.edgepad.stateDescriptionCompat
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
    onBack: () -> Unit,
    onSettings: () -> Unit,
    guest: Boolean = false,
) {
    private var openOptions: () -> Unit = {}
    private val pad = Surface(ui.context, layout, os, guest, onKey, onPad) { openOptions() }

    // The options sheet: the layouts to switch between in place, the editor, and the gamepad's settings page.
    val view: View =
        EditorFrame
            .build(ui, layoutLabel(ui.context, layout.name), pad, onBack, onOpener = { openOptions = it }) { close ->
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
                        ui.button(ui.string(R.string.gamepad_settings_title), Ui.Style.QUIET) {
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
        /** AND-A-11: the keyboard-mode pill was tapped; the options sheet lists the layouts. */
        private val onPill: () -> Unit,
    ) : View(context) {
        /** Android lint requires a (Context) constructor on every custom View; nothing inflates this one. */
        constructor(context: Context) :
            this(context, GamepadLayout("", emptyList()), null, false, { _, _ -> }, { }, { })

        private val density = resources.displayMetrics.density
        private val palette = Palette.of(context)
        private val controls = layout.controls
        private val slackPx = SLACK_DP * density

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

        private val box = RectF()
        private val pillBox = RectF()
        private var pillPointer = NONE
        private val waited = Runnable { showMode(null, waitedOut = true) }
        private val painter = PadPainter(context)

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
            invalidate()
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
        private fun sends(i: Int): Boolean = padMode || controls[i].binding is Binding.Keys

        override fun onSizeChanged(
            w: Int,
            h: Int,
            oldw: Int,
            oldh: Int,
        ) {
            super.onSizeChanged(w, h, oldw, oldh)
            for (i in controls.indices) {
                val control = controls[i]
                centerX[i] = control.x * w
                centerY[i] = control.y * h
                sizePx[i] = control.size * density
                halfW[i] = sizePx[i] / 2f
                halfH[i] = ControlGeometry.halfHeight(control.kind, halfW[i])
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            for (i in controls.indices) {
                box.set(centerX[i] - halfW[i], centerY[i] - halfH[i], centerX[i] + halfW[i], centerY[i] + halfH[i])
                val control = controls[i]
                // A trigger shows how far it is pulled rather than lighting up whole, because a trigger that
                // looks identical at a tenth and at full is an analog control the player has no way to aim.
                val trigger = control.binding is Binding.Trigger
                val on = pressed[i] && !trigger
                when (control.kind) {
                    ControlKind.BUTTON, ControlKind.SHOULDER -> {
                        painter.body(canvas, control.kind, box, on, if (trigger) pull[i] else 0)
                    }

                    ControlKind.DPAD -> {
                        val bits = dirBits[i]
                        painter.dpad(
                            canvas,
                            box,
                            bits and Dir.UP != 0,
                            bits and Dir.DOWN != 0,
                            bits and Dir.LEFT != 0,
                            bits and Dir.RIGHT != 0,
                        )
                    }

                    ControlKind.STICK -> {
                        painter.body(canvas, control.kind, box, false)
                        painter.thumb(
                            canvas,
                            centerX[i] + thumbOffX[i],
                            centerY[i] + thumbOffY[i],
                            thumbRadius(i),
                            isHeld(i),
                        )
                    }
                }
                painter.label(canvas, control.label, control.kind, box, on)
            }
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
                            press(controlIndex, event.getX(idx), event.getY(idx))
                        }
                    }
                }

                MotionEvent.ACTION_MOVE -> {
                    for (pointerId in 0 until MAX_POINTERS) {
                        val controlIndex = pointerToControl[pointerId]
                        if (controlIndex == NONE) continue
                        val idx = event.findPointerIndex(pointerId)
                        if (idx == NONE) continue
                        move(controlIndex, event.getX(idx), event.getY(idx))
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
            // Once per event, after every control the event touched has been taken in: one frame carries the
            // whole pad, so two fingers landing together are one frame and not two.
            if (padMode) sendPad()
            invalidate()
            return true
        }

        /** Whether a new finger on control [i] counts. */
        private fun takes(i: Int): Boolean =
            accepts(controls[i].kind, isHeld(i), controls[i].binding is Binding.Trigger)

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
                    // A second finger on a control already down presses nothing again.
                    if (down) return
                    keys(i)?.let { onKey(it[0], true) }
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
                    pull[i] = PadAxis.trigger(y - centerY[i], halfH[i])
                }

                ControlKind.BUTTON -> {
                    Unit
                }
            }
        }

        /** Lets go of every control a pointer still holds. */
        private fun releaseAll() {
            for (pointerId in 0 until MAX_POINTERS) {
                val controlIndex = pointerToControl[pointerId]
                if (controlIndex == NONE) continue
                pointerToControl[pointerId] = NONE
                release(controlIndex)
            }
        }

        /** Lets [i] go, unless another pointer still holds it. */
        private fun release(i: Int) {
            if (isHeld(i)) return
            when (controls[i].kind) {
                ControlKind.BUTTON, ControlKind.SHOULDER -> {
                    pressed[i] = false
                    pull[i] = 0
                    keys(i)?.let { onKey(it[0], false) }
                }

                ControlKind.DPAD, ControlKind.STICK -> {
                    applyBits(i, 0)
                    thumbOffX[i] = 0f
                    thumbOffY[i] = 0f
                }
            }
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

        /** What one control contributes to [padState]. A keyboard binding contributes nothing; it sends keys. */
        private fun gather(i: Int) {
            when (val binding = controls[i].binding) {
                is Binding.Keys -> {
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
                    val slot = if (binding.side == Binding.Side.RIGHT) RX else LX
                    val reach = travel(i)
                    val distance = hypot(thumbOffX[i], thumbOffY[i])
                    val dead = reach * STICK_AXIS_DEAD_ZONE
                    padState[slot] = PadAxis.stick(thumbOffX[i], distance, reach, dead)
                    padState[slot + 1] = PadAxis.stick(-thumbOffY[i], distance, reach, dead)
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
             * The analog stick's dead zone, as a fraction of the thumb's travel rather than of the control's
             * size. [STICK_DEAD_ZONE] is measured against a finger that may be anywhere on the screen, while
             * the thumb is clamped to the rim: the same 0.20 of the diameter would be well over half of the
             * travel and the stick would feel like it barely moved.
             */
            const val STICK_AXIS_DEAD_ZONE = 0.15f
            const val STICK_THUMB_RATIO = 0.35f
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

/**
 * How a gamepad control looks, shared by the live pad and its layout editor so a control cannot look one
 * way in the editor and another under the player's thumbs. After the design: a rounded card fill with no
 * outline, a soft line under it on the light ground where a shadow would fall, a bold label, and the
 * accent with on-accent text for whatever is held.
 */
internal class PadPainter(
    context: Context,
) {
    private val palette = Palette.of(context)
    private val metrics = context.resources.displayMetrics
    private val density = metrics.density
    private val corner = ControlGeometry.CORNER_DP * density
    private val drop = Space.HAIR * density
    private val narrow = NARROW_DP * density
    private val smallText = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, Type.SMALL, metrics)
    private val largeText = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, Type.VALUE, metrics)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ring =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = RING_DP * density
            color = palette.accent
        }
    private val text: TextPaint = Type.pieceLabel(metrics)
    private val cell = RectF()

    /**
     * A round button, a stick's base or a shoulder, in the accent while [on]. A trigger's [pull] fills it
     * from the bottom in the tinted accent rather than the accent itself, so the label stays readable over it.
     */
    fun body(
        canvas: Canvas,
        kind: ControlKind,
        box: RectF,
        on: Boolean,
        pull: Int = 0,
    ) {
        if (!palette.dark) {
            box.offset(0f, drop)
            shape(canvas, kind, box, palette.line)
            box.offset(0f, -drop)
        }
        shape(canvas, kind, box, if (on) palette.accent else palette.card)
        if (pull > 0) {
            canvas.save()
            canvas.clipRect(box.left, box.bottom - box.height() * pull / PadAxis.TRIGGER_MAX, box.right, box.bottom)
            shape(canvas, kind, box, palette.accentSoft)
            canvas.restore()
        }
    }

    private fun shape(
        canvas: Canvas,
        kind: ControlKind,
        box: RectF,
        color: Int,
    ) {
        fill.color = color
        if (kind == ControlKind.SHOULDER) {
            canvas.drawRoundRect(box, corner, corner, fill)
        } else {
            canvas.drawOval(box, fill)
        }
    }

    /** A d-pad: five cells meeting as a plus, only each arm's outer corners rounded, a held arm in the accent. */
    fun dpad(
        canvas: Canvas,
        box: RectF,
        up: Boolean,
        down: Boolean,
        left: Boolean,
        right: Boolean,
    ) {
        if (!palette.dark) {
            // The whole plus one step lower; the cells drawn over it leave only the line under each arm.
            val line = palette.line
            box.offset(0f, drop)
            plus(canvas, box, line, line, line, line, line)
            box.offset(0f, -drop)
        }
        plus(canvas, box, palette.card, arm(up), arm(down), arm(left), arm(right))
    }

    private fun arm(held: Boolean): Int = if (held) palette.accent else palette.card

    /** The plus, each cell in the colour given. */
    private fun plus(
        canvas: Canvas,
        box: RectF,
        centre: Int,
        up: Int,
        down: Int,
        left: Int,
        right: Int,
    ) {
        val third = box.width() / ControlGeometry.DPAD_CELLS
        val radius = minOf(corner, third / 2)
        // The centre reaches a pixel under each arm, so no hairline of ground shows where the cells meet.
        fill.color = centre
        place(box, 1, 1, third)
        cell.inset(-1f, -1f)
        canvas.drawRect(cell, fill)
        // Each arm is a rounded cell with its inner half squared off again, which leaves only the two corners
        // on the outside of the plus rounded.
        fill.color = up
        place(box, 0, 1, third)
        canvas.drawRoundRect(cell, radius, radius, fill)
        canvas.drawRect(cell.left, cell.centerY(), cell.right, cell.bottom, fill)
        fill.color = down
        place(box, 2, 1, third)
        canvas.drawRoundRect(cell, radius, radius, fill)
        canvas.drawRect(cell.left, cell.top, cell.right, cell.centerY(), fill)
        fill.color = left
        place(box, 1, 0, third)
        canvas.drawRoundRect(cell, radius, radius, fill)
        canvas.drawRect(cell.centerX(), cell.top, cell.right, cell.bottom, fill)
        fill.color = right
        place(box, 1, 2, third)
        canvas.drawRoundRect(cell, radius, radius, fill)
        canvas.drawRect(cell.left, cell.top, cell.centerX(), cell.bottom, fill)
    }

    /** Sets [cell] to ([row], [col]) of the d-pad's 3x3 grid inside [box]. */
    private fun place(
        box: RectF,
        row: Int,
        col: Int,
        third: Float,
    ) {
        cell.set(
            box.left + col * third,
            box.top + row * third,
            box.left + (col + 1) * third,
            box.top + (row + 1) * third,
        )
    }

    /** A stick's thumb: the off grey at rest, the accent while a finger holds it. */
    fun thumb(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        held: Boolean,
    ) {
        fill.color = if (held) palette.accent else palette.off
        canvas.drawCircle(cx, cy, radius, fill)
    }

    /**
     * What is written on a control, bold, at 13 sp on a small one and 15 sp otherwise: on-accent while [on],
     * dim on a d-pad or a stick, whose label names the control rather than sitting on the part pressed, and
     * ink on the rest.
     */
    fun label(
        canvas: Canvas,
        value: String,
        kind: ControlKind,
        box: RectF,
        on: Boolean,
    ) {
        text.textSize = if (box.width() < narrow) smallText else largeText
        text.color =
            when {
                on -> palette.onAccent
                kind == ControlKind.DPAD || kind == ControlKind.STICK -> palette.dim
                else -> palette.ink
            }
        val y = box.centerY() + text.textSize * Type.CAP_CENTRE
        text.drawFitted(canvas, value, box.centerX(), y, box.width() - Space.S * density)
    }

    /** The accent ring round the control the editor has lifted, just outside its edge. */
    fun ring(
        canvas: Canvas,
        kind: ControlKind,
        box: RectF,
    ) {
        val out = ring.strokeWidth / 2
        box.inset(-out, -out)
        when (kind) {
            ControlKind.BUTTON, ControlKind.STICK -> canvas.drawOval(box, ring)
            ControlKind.SHOULDER -> canvas.drawRoundRect(box, corner + out, corner + out, ring)
            ControlKind.DPAD -> canvas.drawRect(box, ring)
        }
        box.inset(out, out)
    }

    private companion object {
        /** Narrower than this, a control's label drops from 15 sp to 13. */
        const val NARROW_DP = 56f
        const val RING_DP = 2f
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
