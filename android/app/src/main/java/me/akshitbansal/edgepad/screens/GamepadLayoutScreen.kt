package me.akshitbansal.edgepad.screens

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeProvider
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.gamepad.Binding
import me.akshitbansal.edgepad.gamepad.Control
import me.akshitbansal.edgepad.gamepad.ControlGeometry
import me.akshitbansal.edgepad.gamepad.ControlKind
import me.akshitbansal.edgepad.gamepad.ControlSizes
import me.akshitbansal.edgepad.gamepad.GamepadLayout
import me.akshitbansal.edgepad.gamepad.GamepadStore
import me.akshitbansal.edgepad.gamepad.InputNames
import me.akshitbansal.edgepad.gamepad.layoutLabel
import me.akshitbansal.edgepad.gamepad.layoutLabels
import me.akshitbansal.edgepad.protocol.PadButton
import me.akshitbansal.edgepad.surface.OverlayRules

/**
 * Builds the pad the player uses, on a full-size canvas with a snapping grid like [OverlayLayoutScreen]'s
 * editor: a control near the middle snaps to it, and the centre lines light up to say so.
 *
 * Drag moves a control and a double tap opens its menu — what it drives, how big it is, what is written
 * on it, and whether it stays at all. The options popup switches between layouts, adds a control, and
 * keeps the named layouts themselves: save as, rename, delete. Everything but a name is picked from a
 * list, because a list is the only kind of input this app draws; see [Editor.askName] for the one
 * exception and why it is one.
 */
object GamepadLayoutScreen {
    private const val ICON_DP = 18f

    /**
     * How tall the list of layouts may grow inside the popup. The editor is held sideways, so there is
     * only ever a phone's short side of room under the options button, and a list that grows a row per
     * saved game would push Reset and Done off the bottom of it. Past this it scrolls.
     */
    private const val MAX_LIST_DP = 240f

    /** What the panel holds besides that list: its title, buttons and Done. A taller screen gives the list the rest. */
    private const val PANEL_REST_DP = 300f

    /** What Add control offers: a kind, what a fresh one of it drives, and what is written on it. */
    private class Addable(
        val nameRes: Int,
        val kind: ControlKind,
        val binding: Binding,
        val label: String,
    )

    /**
     * A trigger is a shoulder bound to a trigger rather than a kind of its own, which is why the last two
     * share [ControlKind.SHOULDER]. Every one of these is rebindable the moment it lands; what it starts
     * on is only what saves the user a second menu in the common case.
     */
    private val ADDABLE =
        listOf(
            Addable(R.string.gamepad_kind_button, ControlKind.BUTTON, Binding.Button(PadButton.A), "A"),
            Addable(R.string.gamepad_kind_dpad, ControlKind.DPAD, Binding.Dpad, "D"),
            Addable(R.string.gamepad_kind_stick, ControlKind.STICK, Binding.Stick(Binding.Side.LEFT), "L"),
            Addable(
                R.string.gamepad_kind_shoulder,
                ControlKind.SHOULDER,
                Binding.Button(PadButton.LEFT_SHOULDER),
                "LB",
            ),
            Addable(
                R.string.gamepad_kind_trigger,
                ControlKind.SHOULDER,
                Binding.Trigger(Binding.Side.LEFT),
                "LT",
            ),
        )

    /** The four directions of a d-pad or a stick, in the order [Binding.Keys] stores their codes. */
    private val DIRECTIONS =
        listOf(
            R.string.gamepad_bind_key_up,
            R.string.gamepad_bind_key_down,
            R.string.gamepad_bind_key_left,
            R.string.gamepad_bind_key_right,
        )

    fun build(
        ui: Ui,
        store: GamepadStore,
        guest: Boolean,
        onBack: () -> Unit,
    ): View {
        val canvas = Editor(ui.context, store)
        return EditorFrame.build(
            ui,
            ui.string(R.string.gamepad_layout_editing, layoutLabel(ui.context, store.current.name)),
            canvas,
            onBack,
            done = onBack,
            // In a corner, Done sat on the right bumper.
            centred = true,
            onRetitle = { set ->
                canvas.named = { set(ui.string(R.string.gamepad_layout_editing, layoutLabel(ui.context, it))) }
            },
        ) { close ->
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    EditorFrame.resetRow(
                        ui,
                        null,
                        null,
                        {
                            canvas.reset()
                            close()
                        },
                        resetLabel(ui, store),
                        resetConfirm(ui, store),
                    ),
                )
                addView(
                    layouts(ui, GamepadLayout.offered(store.all, guest), store.current.name) { name ->
                        store.choose(name)
                        canvas.reload()
                        close()
                    },
                )
                addView(
                    pair(
                        ui,
                        ui.button(ui.string(R.string.gamepad_add), Ui.Style.QUIET) {
                            close()
                            canvas.addControl()
                        },
                        ui.button(ui.string(R.string.gamepad_layouts), Ui.Style.QUIET) {
                            close()
                            canvas.manageLayouts()
                        },
                    ),
                )
                addView(EditorFrame.doneButton(ui, close))
            }
        }
    }

    /**
     * Every layout as a list of choices, the one called [current] marked, capped at [MAX_LIST_DP] and
     * scrolling past it. Shared with [GamepadScreen], whose options popup offers the same switch.
     */
    fun layouts(
        ui: Ui,
        names: List<String>,
        current: String,
        onPick: (String) -> Unit,
    ): View =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            val section = ui.string(R.string.gamepad_layout_section)
            addView(
                ui.text(section, Type.SMALL, ui.palette.dim, face = Type.bold).apply {
                    isAccessibilityHeading = true
                    setPadding(0, ui.dp(Space.M), 0, ui.dp(Space.XS))
                },
            )
            // The scroll bar is left on, unlike everywhere else in the app: this box is two and a half
            // rows tall inside a popup, and it is the only thing that says the list goes on past it.
            val list =
                ScrollView(ui.context).apply {
                    // At the list's end a drag carries on into the sheet's own scroller, so the list never traps a thumb.
                    isNestedScrollingEnabled = true
                    addView(
                        ui.choices(layoutLabels(ui.context, names), names.indexOf(current)) { i -> onPick(names[i]) },
                    )
                }
            val wanted = names.size * (Space.TOUCH + Space.HAIR)
            val tall = ui.context.resources.configuration.screenHeightDp
            val room = maxOf(MAX_LIST_DP, tall - PANEL_REST_DP)
            addView(
                list,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(minOf(wanted, room))),
            )
        }

    /** AND-A-7: a built-in layout is restored; a layout of the user's own is left saved and the first built-in one is played. */
    private fun resetLabel(
        ui: Ui,
        store: GamepadStore,
    ): String =
        if (store.isBuiltIn(store.current.name)) {
            ui.string(R.string.gamepad_restore, layoutLabel(ui.context, store.current.name))
        } else {
            ui.string(R.string.gamepad_switch_to, layoutLabel(ui.context, GamepadLayout.presets.first().name))
        }

    private fun resetConfirm(
        ui: Ui,
        store: GamepadStore,
    ): String =
        if (store.isBuiltIn(store.current.name)) {
            ui.string(R.string.gamepad_restore_confirm, layoutLabel(ui.context, store.current.name))
        } else {
            ui.string(R.string.gamepad_switch_to_confirm, layoutLabel(ui.context, GamepadLayout.presets.first().name))
        }

    /** Two buttons side by side. */
    private fun pair(
        ui: Ui,
        first: View,
        second: View,
    ): View =
        LinearLayout(ui.context).apply {
            addView(first, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(
                second,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = ui.dp(Space.S)
                },
            )
        }

    /** What a binding is called in a menu: a legend for the two vocabularies, prose for the rest. */
    private fun bindingName(
        context: Context,
        binding: Binding,
    ): String =
        when (binding) {
            is Binding.Keys -> {
                binding.codes.joinToString("/") { InputNames.legendOf(it) }
            }

            is Binding.Button -> {
                InputNames.legendOf(binding.button)
            }

            Binding.Dpad -> {
                context.getString(R.string.gamepad_kind_dpad)
            }

            is Binding.Stick -> {
                if (binding.side == Binding.Side.RIGHT) {
                    context.getString(R.string.gamepad_bind_stick_right)
                } else {
                    context.getString(R.string.gamepad_bind_stick_left)
                }
            }

            is Binding.Trigger -> {
                if (binding.side == Binding.Side.RIGHT) {
                    context.getString(R.string.gamepad_bind_trigger_right)
                } else {
                    context.getString(R.string.gamepad_bind_trigger_left)
                }
            }

            is Binding.Mouse -> {
                if (binding.side == Binding.Side.RIGHT) {
                    context.getString(R.string.action_right_click)
                } else {
                    context.getString(R.string.action_left_click)
                }
            }

            Binding.Look -> {
                context.getString(R.string.gamepad_bind_look)
            }
        }

    /** The surface's own proportions: a control is dragged by its centre and stored as fractions of the size. */
    private class Editor(
        context: Context,
        private val store: GamepadStore,
    ) : LayoutCanvas(context) {
        private var layout = store.current

        // The controls' shapes, made again whenever the layout or the canvas changes, never while drawing.
        private var faces: List<PadFace> = emptyList()
        private val rest = PadLook()
        private val painter = PadPainter(context)
        private var dragging: Control? = null
        private var downX = 0f
        private var downY = 0f
        private var moved = false
        private val taps = DoubleTap(context)

        init {
            contentDescription = context.getString(R.string.gamepad_layout_title)
        }

        /** AND-A-23: told the name of the layout being edited whenever it is loaded again, for the title. */
        var named: (String) -> Unit = {}

        /** The stored layout as this canvas shows it: an untouched Edgepad one is sized to the screen. */
        private fun load() {
            layout = store.current
            if (width > 0) layout = layout.fitted(width / density, height / density)
            remake()
        }

        private fun remake() {
            faces = layout.controls.map(painter::face)
        }

        override fun onSizeChanged(
            w: Int,
            h: Int,
            oldw: Int,
            oldh: Int,
        ) {
            super.onSizeChanged(w, h, oldw, oldh)
            load()
        }

        fun reload() {
            load()
            named(layout.name)
            invalidate()
        }

        fun reset() {
            store.reset()
            reload()
        }

        // ANDU-6: each control is a node a screen reader can open the menu of and move a cell at a time. Controls are
        // added and deleted, so a provider is built for the count it was made with and replaced when that changes.
        private var nodes: ControlNodes? = null
        private var nodesFor = NO_NODES

        override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider {
            val count = layout.controls.size
            val current = nodes
            if (current != null && nodesFor == count) return current
            nodesFor = count
            return ControlNodes(
                this,
                count,
                label = { i -> spokenName(context, layout.controls[i]) },
                bounds = { i, out -> bounds(layout.controls[i], out) },
                clickable = { true },
                click = { i -> showControlMenu(layout.controls[i]) },
                actions = { i -> moveActions(context) { dx, dy -> nudge(i, dx, dy) } },
            ).also { nodes = it }
        }

        /** One grid cell on x ([dx]) or y ([dy]), stored as a drag's end is; false at the canvas edge. */
        private fun nudge(
            i: Int,
            dx: Int,
            dy: Int,
        ): Boolean {
            val control = layout.controls.getOrNull(i) ?: return false
            val x = if (dx == 0) control.x else Nudge.step(control.x, width, dx, density)
            val y = if (dy == 0) control.y else Nudge.step(control.y, height, dy, density)
            if (x == control.x && y == control.y) return false
            commit(control, control.copy(x = x, y = y))
            return true
        }

        private fun bounds(
            control: Control,
            out: RectF,
        ) {
            val cx = control.x * width
            val cy = control.y * height
            val w = ControlGeometry.width(control) * density
            val h = ControlGeometry.height(control) * density
            out.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            for (i in faces.indices) {
                val control = layout.controls[i]
                val face = faces[i]
                bounds(control, box)
                // The control being dragged lifts off the grid on a shadow and wears an accent ring.
                val lifted = control == dragging
                if (lifted) {
                    val round = if (control.kind == ControlKind.DPAD) 0f else minOf(box.width(), box.height()) / 2
                    canvas.drawRoundRect(box, round, round, lift)
                }
                // Drawn at rest, as the pad shows it before a finger lands.
                painter.draw(canvas, face, rest, box.centerX(), box.centerY())
                if (lifted) painter.ring(canvas, face, box)
            }
        }

        // Lint's ClickableViewAccessibility wants this on the same class that overrides onTouchEvent;
        // inheriting it from LayoutCanvas does not satisfy the rule, so both editors carry their own.
        override fun performClick(): Boolean {
            super.performClick()
            return true
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    val control =
                        layout.controls.lastOrNull {
                            bounds(it, box)
                            box.contains(event.x, event.y)
                        }
                    taps.touched(control?.id)
                    dragging = control ?: return false
                    moved = false
                }

                MotionEvent.ACTION_MOVE -> {
                    val control = dragging ?: return false
                    // Nothing moves until the finger has, so a tap never shifts a control.
                    if (!moved && !movedPast(event.x - downX, event.y - downY, TAP_SLOP_DP * density)) return true
                    moved = true
                    val to = control.copy(x = snap(event.x, width), y = snap(event.y, height))
                    replace(control, to)
                    dragging = to
                    setOnCentre(to.x, to.y)
                }

                MotionEvent.ACTION_UP -> {
                    val control = dragging
                    dragging = null
                    clearOnCentre()
                    if (control != null && moved) {
                        taps.reset()
                        store.save(layout)
                    } else if (control != null && taps.tap(control.id, downX, downY, event.downTime, event.eventTime)) {
                        buzz(HapticFeedbackConstants.LONG_PRESS)
                        showControlMenu(control)
                    }
                    performClick()
                }

                MotionEvent.ACTION_CANCEL -> {
                    taps.reset()
                    dragging = null
                    clearOnCentre()
                }

                else -> {
                    return false
                }
            }
            invalidate()
            return true
        }

        private fun replace(
            old: Control,
            new: Control,
        ) {
            layout = layout.copy(controls = layout.controls.map { if (it.id == old.id) new else it })
            // A move keeps the shapes; anything else makes them again.
            if (new != old.copy(x = new.x, y = new.y)) remake()
        }

        /** Replaces [old] with [new], stores the layout it belongs to, and redraws. */
        private fun commit(
            old: Control,
            new: Control,
        ) {
            replace(old, new)
            store.save(layout)
            invalidate()
        }

        private val panel = OverlayPanel()

        /**
         * Everything one control can have done to it, in the side panel Overlay layout uses. Delete control is
         * missing while the layout is down to its last control:
         * a layout with nothing on it cannot be stored — [GamepadLayout.decode] refuses one
         * — and a menu entry that would fail is worse than one that is not there.
         */
        private fun showControlMenu(control: Control) {
            // The control as the slider last left it: every other entry must work from this one.
            var held = control
            val ui = Ui(context)
            val column =
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(ui.dp(Space.L), ui.dp(Space.S), ui.dp(Space.L), ui.dp(Space.L))
                }
            val binding = bindingName(context, control.binding)
            val title =
                ui.text(
                    ControlTitle.of(control.label, binding, context.getString(R.string.gamepad_control_title)),
                    Type.VALUE,
                    ui.palette.ink,
                    face = Type.bold,
                )
            title.isAccessibilityHeading = true
            title.minHeight = ui.dp(Space.TOUCH)
            title.gravity = Gravity.CENTER_VERTICAL
            column.addView(title)
            val rows =
                listOf(
                    R.string.gamepad_bind to { showBindPicker(held) },
                    R.string.gamepad_label to { showLabelPicker(held) },
                )
            for ((name, run) in rows) {
                val open = {
                    panel.dismiss()
                    run()
                }
                column.addView(ui.link(context.getString(name), null, open))
            }
            column.addView(
                sizeRows(ui, control) { size ->
                    val next = held.copy(size = size)
                    commit(held, next)
                    held = next
                },
            )
            if (layout.controls.size > 1) {
                val spaced =
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                spaced.topMargin = ui.dp(Space.XL)
                column.addView(deleteButton(ui) { held }, spaced)
            }
            panel.showRows(this, ui, column, atEnd = control.x < HALF)
        }

        private fun deleteButton(
            ui: Ui,
            control: () -> Control,
        ): View {
            val words = context.getString(R.string.gamepad_delete_control)
            val button =
                ui.button(words, Ui.Style.DANGER) {
                    panel.dismiss()
                    confirmDelete(control())
                }
            context.getDrawable(R.drawable.ic_clear)?.mutate()?.let {
                it.setTint(ui.palette.onAccent)
                button.text = ui.withIcon(it, words, ICON_DP, Space.S)
            }
            return button
        }

        /** AND-A-24: a mis-tap in the menu must not remove a control; it asks first. */
        private fun confirmDelete(control: Control) {
            Ui(context).confirm(
                this,
                context.getString(R.string.gamepad_delete_title, control.label),
                context.getString(R.string.gamepad_delete_body),
                context.getString(R.string.gamepad_delete_control),
            ) { commitLayout(layout.copy(controls = layout.controls - control)) }
        }

        /**
         * The Size heading and its slider, which resizes [control] on the canvas as it moves; the panel stands on the
         * side away from the control. A size stored earlier reads as its nearest step and stays until the slider moves.
         */
        private fun sizeRows(
            ui: Ui,
            control: Control,
            resize: (Float) -> Unit,
        ): View {
            val own = ControlSizes.default(control)
            val start = ControlSizes.step(control)
            val value = ui.text("", Type.SMALL, ui.palette.dim)

            fun show(off: Float) {
                value.text = OverlayControls.signed(ui, off)
            }
            show(OverlayRules.scaleAt(start) - OverlayRules.DEFAULT_SCALE)
            val slider =
                ui.ruler(OverlayRules.SIZE_STEPS, start) { step ->
                    // The largest this control's shape can be and still stand on the canvas.
                    val unit = control.copy(size = own)
                    val wide = width / density / ControlGeometry.width(unit)
                    val high = height / density / ControlGeometry.height(unit)
                    val size = ControlSizes.at(control, step, own * minOf(wide, high))
                    resize(size)
                    show(size / own - OverlayRules.DEFAULT_SCALE)
                }
            slider.contentDescription = context.getString(R.string.gamepad_size)
            val head = LinearLayout(context)
            val name = context.getString(R.string.gamepad_size)
            head.addView(ui.text(name, Type.VALUE, ui.palette.ink, face = Type.bold))
            head.addView(
                value,
                LinearLayout
                    .LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginStart = ui.dp(Space.S) },
            )
            return LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, ui.dp(Space.M), 0, ui.dp(Space.S))
                addView(head)
                addView(slider)
            }
        }

        /**
         * What this control drives: every controller and mouse input its kind can take, then the keyboard, which is
         * last because it is the one entry that opens another picker rather than settling the matter. Both
         * are always offered — a laptop with no controller driver still has a keyboard, and a layout built
         * out of keys is the only kind that works there.
         */
        private fun showBindPicker(control: Control) {
            val options = Binding.controllerOptions(control.kind)
            val labels = options.map { bindingName(context, it) } + context.getString(R.string.gamepad_bind_keys)
            AlertDialog
                .Builder(context)
                .setTitle(R.string.gamepad_bind)
                .setSingleChoiceItems(labels.toTypedArray(), options.indexOf(control.binding)) { dialog, which ->
                    dialog.dismiss()
                    if (which == options.size) {
                        pickKey(control, IntArray(keysNeeded(control.kind)), 0)
                    } else {
                        commit(control, control.copy(binding = options[which]))
                    }
                }.showOver(this)
        }

        /**
         * One key at a time, because a d-pad and a stick each need four of them and a single-choice list
         * is the only picker this app has. Each dialog's title names the direction being chosen, so the
         * fourth one is not a mystery, and the binding is only written once all four are in — a half-bound
         * d-pad would be a control that moves in three directions.
         */
        private fun pickKey(
            control: Control,
            codes: IntArray,
            at: Int,
        ) {
            val title =
                if (codes.size == 1) {
                    context.getString(R.string.gamepad_bind_keys)
                } else {
                    context.getString(DIRECTIONS[at])
                }
            val was = (control.binding as? Binding.Keys)?.codes?.getOrNull(at)
            AlertDialog
                .Builder(context)
                .setTitle(title)
                .setSingleChoiceItems(
                    InputNames.keys.map { it.legend }.toTypedArray(),
                    InputNames.keys.indexOfFirst { it.code == was },
                ) { dialog, which ->
                    dialog.dismiss()
                    codes[at] = InputNames.keys[which].code
                    if (at + 1 < codes.size) {
                        pickKey(control, codes, at + 1)
                    } else {
                        commit(control, control.copy(binding = Binding.Keys(codes.toList())))
                    }
                }.showOver(this)
        }

        private fun keysNeeded(kind: ControlKind): Int =
            if (kind == ControlKind.DPAD || kind == ControlKind.STICK) DIRECTIONS.size else 1

        private fun showLabelPicker(control: Control) {
            askName(R.string.gamepad_label, control.label, GamepadLayout.MAX_LABEL) { label ->
                commit(control, control.copy(label = label))
            }
        }

        /** A fresh control of the chosen kind, in the middle of the canvas where it cannot be missed. */
        fun addControl() {
            AlertDialog
                .Builder(context)
                .setTitle(R.string.gamepad_add_control)
                .setItems(ADDABLE.map { context.getString(it.nameRes) }.toTypedArray()) { _, which ->
                    val addable = ADDABLE[which]
                    val control =
                        Control(
                            freeId(),
                            addable.kind,
                            addable.label,
                            HALF,
                            HALF,
                            sizeOfNew(addable),
                            addable.binding,
                            tall = addable.binding is Binding.Trigger,
                        )
                    commitLayout(layout.copy(controls = layout.controls + control))
                }.showOver(this)
        }

        /** A fresh control's size in dp: a trigger is a ruler, sized by its length. */
        private fun sizeOfNew(addable: Addable): Float =
            if (addable.binding is Binding.Trigger) Control.RULER_SIZE_DP else Control.sizeOf(addable.kind)

        /** An id nothing in this layout already answers to; ids are the store's, never the player's. */
        private fun freeId(): String {
            val taken = layout.controls.map { it.id }.toSet()
            var next = 1
            while ("c$next" in taken) next++
            return "c$next"
        }

        /**
         * Saving a layout under a name, renaming it and deleting it. The last two are offered only for a
         * layout of the user's own: a layout Edgepad ships lives in the code, so it cannot be renamed or
         * removed, and Save as is exactly the way to take a copy of one and make it yours.
         */
        fun manageLayouts() {
            val name = layout.name
            val actions = mutableListOf(R.string.gamepad_save_as)
            if (!store.isBuiltIn(name)) {
                actions += R.string.gamepad_rename
                actions += R.string.gamepad_delete_layout
            }
            AlertDialog
                .Builder(context)
                .setTitle(R.string.gamepad_layouts)
                .setItems(actions.map { context.getString(it) }.toTypedArray()) { _, which ->
                    when (actions[which]) {
                        R.string.gamepad_save_as -> {
                            askName(R.string.gamepad_save_as, name, GamepadLayout.MAX_NAME) {
                                store.saveAs(layout, it)
                                reload()
                            }
                        }

                        R.string.gamepad_rename -> {
                            askName(R.string.gamepad_rename, name, GamepadLayout.MAX_NAME) {
                                store.rename(name, it)
                                reload()
                            }
                        }

                        else -> {
                            confirmDelete(name)
                        }
                    }
                }.showOver(this)
        }

        private fun confirmDelete(name: String) {
            Ui(context).confirm(
                this,
                context.getString(R.string.gamepad_delete_layout),
                context.getString(R.string.gamepad_delete_layout_body, name),
                context.getString(R.string.gamepad_delete),
            ) {
                store.delete(name)
                reload()
            }
        }

        private fun commitLayout(updated: GamepadLayout) {
            layout = updated
            remake()
            store.save(layout)
            invalidate()
        }

        /**
         * The one place this app asks for typed text.
         *
         * Everything else picks from a list, and this would too if it could — but a preset saved "game
         * wise" is a preset named after a game, and no list anyone can write holds the names of games.
         * It is the platform's own [EditText] inside the dialog the size and binding pickers already use,
         * rather than a new control on a page: nothing in [Ui] draws a text field, and one invented here
         * would be the only one in the app. The field opens on the name the layout already has, so the
         * user who does not want to type can take that and the number [GamepadLayout.freeName] adds.
         */
        private fun askName(
            titleRes: Int,
            initial: String,
            max: Int,
            onName: (String) -> Unit,
        ) {
            val field =
                EditText(context).apply {
                    // A name the user chose: the keyboard must not correct it into a word it knows.
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    setSingleLine()
                    filters = arrayOf<InputFilter>(InputFilter.LengthFilter(max))
                    setText(initial)
                    setSelection(length())
                    // A hint rather than a description: a screen reader reads a description instead of
                    // the field's own contents, which on a field the user is editing is the wrong half.
                    hint = context.getString(R.string.gamepad_name_required)
                    // A layout's name is neither a credential nor an address, so nothing an autofill
                    // service holds could ever fill it and offering it would only put a menu over a
                    // field ten characters wide.
                    importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                    val pad = (Space.L * density).toInt()
                    setPadding(pad, pad, pad, pad)
                }
            val dialog =
                AlertDialog
                    .Builder(context)
                    .setTitle(titleRes)
                    .setView(field)
                    .setPositiveButton(R.string.shapes_save) { _, _ ->
                        // Nothing usable typed is nothing done: the name rules live in one place, and this is
                        // the trust boundary they guard — a name carrying a separator would corrupt the store.
                        GamepadLayout.clean(field.text.toString(), max)?.let(onName)
                    }.setNegativeButton(android.R.string.cancel, null)
                    .openOver(this)
            // AND-A-24: OK waits for a usable name, and the empty field says what is wanted.
            val ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            field.submitsWith(ok)
            ok.isEnabled = GamepadLayout.clean(field.text.toString(), max) != null
            field.onEdited { text ->
                ok.isEnabled = GamepadLayout.clean(text.toString(), max) != null
            }
        }

        private companion object {
            const val TAP_SLOP_DP = 12f
            const val NO_NODES = -1
        }
    }
}
