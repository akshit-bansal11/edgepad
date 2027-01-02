package me.akshitbansal.edgepad.gamepad

import me.akshitbansal.edgepad.protocol.PadButton
import me.akshitbansal.edgepad.protocol.PadStatus
import me.akshitbansal.edgepad.screens.surfaceScale

/** What shape a control draws as and how its keys are pressed. */
enum class ControlKind {
    /** Round, one key. */
    BUTTON,

    /** A cross; four keys (up, down, left, right); a diagonal press presses two. */
    DPAD,

    /** A round base with a thumb the finger drags; four keys like a dpad, pressed by direction past a dead zone. */
    STICK,

    /** A wide rounded rectangle, one key. */
    SHOULDER,
}

/**
 * What one control drives on the laptop: a real controller input, or keyboard keys.
 *
 * Both, rather than only the controller, because the laptop decides at run time whether it can offer a
 * virtual pad at all. A laptop with no driver still has a keyboard, so a layout built out of [Keys] is the
 * only kind that works everywhere, and it stays the way the four game presets are written. A control bound
 * to anything else simply does nothing while the pad is unavailable. [Mouse] and [Look] drive the laptop's
 * pointer and need no driver either.
 */
sealed interface Binding {
    /** Which one of a pair: the left or the right stick, the left or the right trigger, the left or right bumper. */
    enum class Side { LEFT, RIGHT }

    /**
     * Windows virtual-key codes: one for a button or a shoulder, four as [up, down, left, right] for a
     * d-pad or a stick. The binding that needs nothing of the laptop but a keyboard.
     */
    data class Keys(
        val codes: List<Int>,
    ) : Binding

    /** One controller button, held for exactly as long as the control is. */
    data class Button(
        val button: PadButton,
    ) : Binding

    /**
     * The d-pad's four buttons, pressed by the direction the finger is from the centre. A kind of its own
     * rather than four [Button]s, because XInput fixes which four bits a d-pad is and nothing chooses them.
     */
    data object Dpad : Binding

    /** One analog stick: the thumb's offset from the centre becomes both of that stick's axes. */
    data class Stick(
        val side: Side,
    ) : Binding

    /** One analog trigger: how far down the control the finger sits becomes its 0..255 pull. */
    data class Trigger(
        val side: Side,
    ) : Binding

    /** One mouse button, held for exactly as long as the control is. */
    data class Mouse(
        val side: Side,
    ) : Binding

    /** Turns the mouse for as long as the stick is held over, faster the further: how a mouse game is looked around. */
    data object Look : Binding

    /** Whether this drives the laptop's keyboard or mouse: no controller driver needed, dropped from a guest. */
    val laptopInput: Boolean get() = this is Keys || this is Mouse || this == Look

    /**
     * Whether a control of [kind] can drive this binding. A stick's two axes need a thumb to move, a
     * trigger's travel needs a shoulder's height to measure against, and the d-pad's four bits need four
     * arms to press them, so the kind and the binding are checked together or a stored layout could name
     * a control that cannot possibly work the way it says.
     */
    fun fits(kind: ControlKind): Boolean =
        when (this) {
            is Keys -> codes.size == if (kind == ControlKind.DPAD || kind == ControlKind.STICK) 4 else 1
            is Button -> kind == ControlKind.BUTTON || kind == ControlKind.SHOULDER
            Dpad -> kind == ControlKind.DPAD
            is Stick -> kind == ControlKind.STICK
            is Trigger -> kind == ControlKind.SHOULDER
            is Mouse -> kind == ControlKind.BUTTON || kind == ControlKind.SHOULDER
            Look -> kind == ControlKind.STICK
        }

    /** The stored form: a one-letter tag, then what that tag needs. */
    fun encode(): String =
        when (this) {
            is Keys -> "$KEYS:${codes.joinToString(",")}"
            is Button -> "$BUTTON:${button.name}"
            Dpad -> DPAD
            is Stick -> "$STICK:${side.name}"
            is Trigger -> "$TRIGGER:${side.name}"
            is Mouse -> "$MOUSE:${side.name}"
            Look -> LOOK
        }

    companion object {
        /**
         * Every XInput button a control can hold down, in the order a picker offers them: the four face
         * buttons first because they are what a game names, then the bumpers, the three middle buttons,
         * the two stick clicks, and the d-pad's own four bits last — those are one whole control in every
         * layout that has a d-pad, and are worth offering singly only to someone building one out of four
         * separate arrows. [PadButton.NONE] is the empty mask: it holds nothing down, so it is not
         * something a control can be bound to at all.
         */
        val buttons: List<PadButton> =
            listOf(
                PadButton.A,
                PadButton.B,
                PadButton.X,
                PadButton.Y,
                PadButton.LEFT_SHOULDER,
                PadButton.RIGHT_SHOULDER,
                PadButton.START,
                PadButton.BACK,
                PadButton.GUIDE,
                PadButton.LEFT_THUMB,
                PadButton.RIGHT_THUMB,
                PadButton.DPAD_UP,
                PadButton.DPAD_DOWN,
                PadButton.DPAD_LEFT,
                PadButton.DPAD_RIGHT,
            )

        /**
         * Every fixed binding a control of [kind] can drive, controller inputs first and then the mouse, in the
         * order a picker offers them.
         * Exactly the set [fits] accepts, so a picker cannot offer a pairing the store would later refuse.
         * Keyboard bindings are not here: they are a code the user picks, not a fixed list of choices.
         */
        fun controllerOptions(kind: ControlKind): List<Binding> =
            when (kind) {
                ControlKind.BUTTON -> buttonBindings() + mouseBindings()
                ControlKind.SHOULDER -> buttonBindings() + Trigger(Side.LEFT) + Trigger(Side.RIGHT) + mouseBindings()
                ControlKind.DPAD -> listOf(Dpad)
                ControlKind.STICK -> listOf(Stick(Side.LEFT), Stick(Side.RIGHT), Look)
            }

        private fun buttonBindings(): List<Binding> = buttons.map { Button(it) }

        private fun mouseBindings(): List<Binding> = Side.entries.map { Mouse(it) }

        private const val KEYS = "K"
        private const val BUTTON = "B"
        private const val DPAD = "D"
        private const val STICK = "S"
        private const val TRIGGER = "T"
        private const val MOUSE = "M"
        private const val LOOK = "L"

        /** Parses [encode]'s form. Anything else — an unknown tag, an unknown name, no tag at all — is null. */
        fun decode(text: String): Binding? {
            if (text == DPAD) return Dpad
            if (text == LOOK) return Look
            val payload = text.substringAfter(':', "")
            return when (text.substringBefore(':', "")) {
                KEYS -> Keys(payload.split(",").map { it.toIntOrNull() ?: return null })
                BUTTON -> PadButton.entries.firstOrNull { it.name == payload }?.let(::Button)
                STICK -> side(payload)?.let(::Stick)
                TRIGGER -> side(payload)?.let(::Trigger)
                MOUSE -> side(payload)?.let(::Mouse)
                else -> null
            }
        }

        private fun side(name: String): Side? = Side.entries.firstOrNull { it.name == name }
    }
}

/**
 * One control on the gamepad surface. [x] and [y] are the fractions (0..1) of the screen where its
 * centre sits; [size] is its diameter (BUTTON/STICK/DPAD) or width (SHOULDER) in dp. [binding] is what it
 * drives on the laptop, and always one [Binding.fits] this [kind].
 */
data class Control(
    val id: String,
    val kind: ControlKind,
    val label: String,
    val x: Float,
    val y: Float,
    val size: Float,
    val binding: Binding,
    /** A shoulder standing up as a ruler, [size] being its height. Only a shoulder is ever drawn that way. */
    val tall: Boolean = false,
) {
    companion object {
        const val RULER_SIZE_DP = 200f
        const val BUTTON_SIZE_DP = 64f
        const val DPAD_SIZE_DP = 150f
        const val STICK_SIZE_DP = 150f
        const val SHOULDER_SIZE_DP = 110f

        /** What a control of [kind] is sized at when the editor adds a fresh one. */
        fun sizeOf(kind: ControlKind): Float =
            when (kind) {
                ControlKind.BUTTON -> BUTTON_SIZE_DP
                ControlKind.DPAD -> DPAD_SIZE_DP
                ControlKind.STICK -> STICK_SIZE_DP
                ControlKind.SHOULDER -> SHOULDER_SIZE_DP
            }
    }
}

/** A named set of controls; what the play screen renders and drives the laptop from. */
data class GamepadLayout(
    val name: String,
    val controls: List<Control>,
) {
    /** Whether any control drives the laptop's keyboard or mouse, which the laptop drops from a guest. */
    val hasKeys: Boolean get() = controls.any { it.binding.laptopInput }

    /**
     * This layout on a screen [width] by [height] dp. Edgepad's own controller layouts, while nobody has changed
     * them, are drawn for a 914 by 411 screen and shrink with a smaller one, down to a touch target; any other
     * layout is returned as it is.
     */
    fun fitted(
        width: Float,
        height: Float,
    ): GamepadLayout {
        if (this !in presets || (name != XBOX && name != XBOX_KEYS)) return this
        // A tablet grows them, as far as the top row grows and no further than the drawn screen stretches.
        val most = surfaceScale(minOf(width, height))
        val scale = minOf(most, width / DRAWN_WIDTH_DP, height / DRAWN_HEIGHT_DP)
        return copy(controls = controls.map { it.copy(size = maxOf(it.size * scale, MIN_SIZE_DP)) })
    }

    /** One line per control, `|`-separated fields, the binding in its own encoded form; the name on the first line. */
    fun encode(): String {
        val lines = mutableListOf(name)
        for (c in controls) {
            val line = listOf(c.id, c.kind.name, c.label, c.x, c.y, c.size, c.binding.encode()).joinToString("|")
            lines += if (c.tall) "$line|$TALL" else line
        }
        return lines.joinToString("\n")
    }

    companion object {
        /** The longest a layout's name may be, and the longest a label drawn inside a control may be. */
        const val MAX_NAME = 24

        /** The built-in layouts' names are their ids, stored and selected by; [layoutLabel] is what is shown. */
        const val XBOX = "Xbox"
        const val XBOX_KEYS = "Xbox keys"
        const val PLATFORMER = "Platformer"
        const val RACING = "Racing"
        const val SHOOTER = "Shooter"
        const val MAX_LABEL = 10

        /**
         * [raw] cut down to something a layout's name or a control's label may be, or null when nothing
         * usable is left of it. Both are stored as fields of [encode]'s line format, so no separator may
         * survive inside one: a name carrying a newline or a `|` would rewrite the file around it the next
         * time the set was written, and everything after it would come back as a different layout or as
         * nothing at all. Trimmed after the cut as well as before it, so a name shortened mid-word does
         * not keep the space the cut left behind.
         */
        fun clean(
            raw: String,
            max: Int,
        ): String? =
            raw
                .filter { it >= ' ' && it != '|' }
                .trim()
                .take(max)
                .trim()
                .ifEmpty { null }

        /**
         * [wanted], or the first of "wanted 2", "wanted 3" … that [taken] does not already hold.
         *
         * A name collision therefore costs a number and never a layout. Overwriting whichever layout was
         * already there would throw away an arrangement the user cannot get back, and refusing the save
         * outright would need somewhere to say why — which a popup over a full-screen canvas does not have.
         */
        fun freeName(
            wanted: String,
            taken: Collection<String>,
        ): String {
            if (wanted !in taken) return wanted
            var next = 2
            while ("$wanted $next" in taken) next++
            return "$wanted $next"
        }

        /**
         * Every layout as one text, a blank line between them. [clean] keeps a name from ever being empty
         * or carrying a newline, and a layout with no controls is refused, so a blank line can only ever
         * be the gap between two layouts.
         */
        fun encodeAll(layouts: List<GamepadLayout>): String = layouts.joinToString(GAP) { it.encode() }

        /**
         * Parses [encodeAll]. One unreadable layout refuses the whole set, the way one unreadable line
         * refuses one layout: a set that has gone bad is one the user builds again, not one the pad
         * silently plays half of.
         */
        fun decodeAll(text: String): List<GamepadLayout>? {
            if (text.isEmpty()) return emptyList()
            val layouts = mutableListOf<GamepadLayout>()
            for (record in text.split(GAP)) layouts += decode(record) ?: return null
            return layouts
        }

        private const val GAP = "\n\n"

        private const val FIELD_COUNT = 7
        private const val TALL = "tall"

        private const val DRAWN_WIDTH_DP = 914f
        private const val DRAWN_HEIGHT_DP = 411f
        private const val MIN_SIZE_DP = 48f

        /**
         * Parses [encode]'s format; malformed input of any kind yields null rather than a partial layout.
         *
         * A layout saved by 2.x is malformed input here, deliberately: its last field is a bare list of
         * key codes with no binding tag, so [Binding.decode] refuses it and [GamepadStore] falls back to
         * the first preset. Refused rather than migrated because the migration would be a lie — 3.0.0's
         * first preset is a real controller and a 2.x layout has no controller bindings in it at all, so
         * the honest outcome of reading one is the controller layout the owner would have had to choose
         * anyway. Only the dragged positions are lost, and only once.
         */
        fun decode(text: String): GamepadLayout? {
            val lines = text.split("\n")
            val name = lines.firstOrNull() ?: return null
            // A nameless layout is refused rather than merely odd: [decodeAll] tells one layout from the
            // next by the blank line between them, and a layout whose first line were empty would be
            // indistinguishable from the gap before it.
            if (name.isEmpty()) return null
            val controls = mutableListOf<Control>()
            for (line in lines.drop(1)) {
                if (line.isEmpty()) continue
                val fields = line.split("|")
                val tall = fields.size == FIELD_COUNT + 1 && fields.last() == TALL
                if (fields.size != FIELD_COUNT && !tall) return null
                val id = fields[0]
                val kind = ControlKind.entries.firstOrNull { it.name == fields[1] } ?: return null
                val label = fields[2]
                val x = fields[3].toFloatOrNull() ?: return null
                val y = fields[4].toFloatOrNull() ?: return null
                val size = fields[5].toFloatOrNull() ?: return null
                val binding = Binding.decode(fields[6]) ?: return null
                if (!binding.fits(kind)) return null
                controls += Control(id, kind, label, x, y, size, binding, tall)
            }
            if (controls.isEmpty()) return null
            return GamepadLayout(name, controls)
        }

        // Declared before [presets], which builds the layouts that hold them: a companion initialises its
        // properties in the order they are written, and these are not compile-time constants.
        private val leftStick = Binding.Stick(Binding.Side.LEFT)
        private val rightStick = Binding.Stick(Binding.Side.RIGHT)
        private val leftTrigger = Binding.Trigger(Binding.Side.LEFT)
        private val rightTrigger = Binding.Trigger(Binding.Side.RIGHT)
        private val leftBumper = Binding.Button(PadButton.LEFT_SHOULDER)
        private val rightBumper = Binding.Button(PadButton.RIGHT_SHOULDER)
        private val leftClick = Binding.Mouse(Binding.Side.LEFT)
        private val rightClick = Binding.Mouse(Binding.Side.RIGHT)

        /**
         * The controller layout first: it is what the laptop can now be asked for, and it is also what a
         * refused stored layout falls back to. The four after it are keyboard layouts and stay that way —
         * they are the only thing that works when the laptop cannot offer a pad at all.
         */
        val presets: List<GamepadLayout> = listOf(xbox(), xboxKeys(), platformer(), racing(), shooter())

        /**
         * AND-A-1: what to play when the laptop cannot offer a controller. A layout with no key bound to anything
         * sends nothing in keyboard mode, so it gives way to the first key preset for that session; one that has
         * keys, or a laptop that has not answered yet, is left alone. Nothing is stored. A [guest] (player 2), whose keys the
         * laptop would drop, plays a layout without any: its own, or the controller one.
         */
        fun forStatus(
            layout: GamepadLayout,
            status: PadStatus?,
            guest: Boolean = false,
        ): GamepadLayout {
            val keyboard = status == PadStatus.NO_DRIVER || status == PadStatus.ATTACH_FAILED
            if (guest) return if (layout.hasKeys) presets.first() else layout
            if (!keyboard || layout.hasKeys) return layout
            return presets.first { it.hasKeys }
        }

        /** The names a player can switch between: a guest is offered none that presses keys. */
        fun offered(
            layouts: List<GamepadLayout>,
            guest: Boolean,
        ): List<String> = layouts.filterNot { guest && it.hasKeys }.map { it.name }

        /**
         * XInput's whole standard set, laid out the way the controller it copies is: sticks and d-pad on
         * the left, the four face buttons on the right, bumpers and triggers along the top edge, Start and
         * Back in the middle, and the two stick clicks in the bottom corners where a thumb can reach them
         * without leaving the stick it belongs to.
         *
         * Every binding here is a controller input, so this layout does nothing in keyboard mode. The pad
         * says so on screen when that happens; [forStatus] moves to a keyboard preset when nothing would send.
         */
        private fun xbox(): GamepadLayout =
            GamepadLayout(
                XBOX,
                listOf(
                    stick("lstick", "L stick", LEFT_STICK_X, LEFT_STICK_Y, leftStick),
                    stick("rstick", "R stick", 0.655f, 0.772f, rightStick),
                    Control("dpad", ControlKind.DPAD, "D-pad", 0.316f, 0.795f, PAD_DPAD_DP, Binding.Dpad),
                    face("a", "A", FACE_X, 0.554f, PadButton.A, FACE_DP),
                    face("b", "B", 0.852f, FACE_Y, PadButton.B, FACE_DP),
                    face("x", "X", 0.726f, FACE_Y, PadButton.X, FACE_DP),
                    face("y", "Y", FACE_X, 0.274f, PadButton.Y, FACE_DP),
                    ruler("lt", "LT", RULER_X, leftTrigger),
                    bumper("lb", "LB", BUMPER_X, leftBumper),
                    bumper("rb", "RB", 1f - BUMPER_X, rightBumper),
                    ruler("rt", "RT", 1f - RULER_X, rightTrigger),
                    face("start", "Start", START_X, SYSTEM_Y, PadButton.START, SYSTEM_DP),
                    face("back", "Back", BACK_X, SYSTEM_Y, PadButton.BACK, SYSTEM_DP),
                    face("l3", "L3", CLICK_X, CLICK_Y, PadButton.LEFT_THUMB, CLICK_DP),
                    face("r3", "R3", 1f - CLICK_X, CLICK_Y, PadButton.RIGHT_THUMB, CLICK_DP),
                ),
            )

        /** The same shape as [xbox], bound to keys: what the pad was before the laptop could offer a controller. */
        private fun xboxKeys(): GamepadLayout =
            GamepadLayout(
                XBOX_KEYS,
                listOf(
                    stick("stick", "L stick", LEFT_STICK_X, LEFT_STICK_Y, keys(0x57, 0x53, 0x41, 0x44)),
                    Control(
                        "dpad",
                        ControlKind.DPAD,
                        "D-pad",
                        0.316f,
                        0.795f,
                        PAD_DPAD_DP,
                        keys(0x26, 0x28, 0x25, 0x27),
                    ),
                    Control("a", ControlKind.BUTTON, "A", FACE_X, 0.554f, FACE_DP, keys(0x20)),
                    Control("b", ControlKind.BUTTON, "B", 0.852f, FACE_Y, FACE_DP, keys(0x45)),
                    Control("x", ControlKind.BUTTON, "X", 0.726f, FACE_Y, FACE_DP, keys(0x51)),
                    Control("y", ControlKind.BUTTON, "Y", FACE_X, 0.274f, FACE_DP, keys(0x52)),
                    bumper("lb", "LB", BUMPER_X, keys(0x10)),
                    bumper("rb", "RB", 1f - BUMPER_X, keys(0x46)),
                    ruler("lt", "LT", RULER_X, keys(0x09)),
                    ruler("rt", "RT", 1f - RULER_X, keys(0x0D)),
                    Control("start", ControlKind.BUTTON, "Start", START_X, SYSTEM_Y, SYSTEM_DP, keys(0x1B)),
                    Control("select", ControlKind.BUTTON, "Select", BACK_X, SYSTEM_Y, SYSTEM_DP, keys(0x08)),
                ),
            )

        private fun stick(
            id: String,
            label: String,
            x: Float,
            y: Float,
            binding: Binding,
        ): Control = Control(id, ControlKind.STICK, label, x, y, PAD_STICK_DP, binding)

        private fun bumper(
            id: String,
            label: String,
            x: Float,
            binding: Binding,
        ): Control = Control(id, ControlKind.SHOULDER, label, x, BUMPER_Y, BUMPER_DP, binding)

        private fun ruler(
            id: String,
            label: String,
            x: Float,
            binding: Binding,
        ): Control = Control(id, ControlKind.SHOULDER, label, x, RULER_Y, PAD_RULER_DP, binding, tall = true)

        private fun platformer(): GamepadLayout =
            GamepadLayout(
                PLATFORMER,
                listOf(
                    Control(
                        "dpad",
                        ControlKind.DPAD,
                        "D-pad",
                        0.18f,
                        0.6f,
                        Control.DPAD_SIZE_DP,
                        keys(0x26, 0x28, 0x25, 0x27),
                    ),
                    Control("jump", ControlKind.BUTTON, "Jump", 0.85f, 0.6f, PLATFORMER_BUTTON_DP, keys(0x20)),
                    Control("run", ControlKind.BUTTON, "Run", 0.72f, 0.72f, PLATFORMER_BUTTON_DP, keys(0x58)),
                    Control("pause", ControlKind.BUTTON, "Pause", 0.5f, 0.9f, START_SIZE_DP, keys(0x1B)),
                ),
            )

        private fun racing(): GamepadLayout =
            GamepadLayout(
                RACING,
                listOf(
                    Control(
                        "accelerate",
                        ControlKind.SHOULDER,
                        "Accelerate",
                        0.85f,
                        0.6f,
                        RACING_PEDAL_DP,
                        keys(0x26),
                    ),
                    Control("brake", ControlKind.SHOULDER, "Brake", 0.85f, 0.85f, RACING_PEDAL_DP, keys(0x28)),
                    Control("left", ControlKind.BUTTON, "Left", 0.12f, 0.7f, RACING_STEER_DP, keys(0x25)),
                    Control("right", ControlKind.BUTTON, "Right", 0.28f, 0.7f, RACING_STEER_DP, keys(0x27)),
                    Control("nitro", ControlKind.BUTTON, "Nitro", 0.5f, 0.85f, RACING_NITRO_DP, keys(0x10)),
                ),
            )

        private fun shooter(): GamepadLayout =
            GamepadLayout(
                SHOOTER,
                listOf(
                    Control(
                        "stick",
                        ControlKind.STICK,
                        "L stick",
                        0.14f,
                        0.55f,
                        Control.STICK_SIZE_DP,
                        keys(0x57, 0x53, 0x41, 0x44),
                    ),
                    Control("look", ControlKind.STICK, "Look", 0.62f, 0.74f, Control.STICK_SIZE_DP, Binding.Look),
                    Control("fire", ControlKind.BUTTON, "Fire", 0.85f, 0.6f, SHOOTER_FIRE_DP, leftClick),
                    Control("jump", ControlKind.BUTTON, "Jump", 0.87f, 0.85f, SHOOTER_JUMP_DP, keys(0x20)),
                    Control("reload", ControlKind.BUTTON, "Reload", 0.9f, 0.35f, SHOOTER_SMALL_DP, keys(0x52)),
                    Control("crouch", ControlKind.BUTTON, "Crouch", 0.72f, 0.4f, SHOOTER_SMALL_DP, keys(0x43)),
                    Control("aim", ControlKind.SHOULDER, "Aim", 0.85f, 0.12f, Control.SHOULDER_SIZE_DP, rightClick),
                ),
            )

        /** A round button holding one controller button down. Spelled out because the four face buttons repeat it. */
        private fun face(
            id: String,
            label: String,
            x: Float,
            y: Float,
            button: PadButton,
            size: Float = Control.BUTTON_SIZE_DP,
        ): Control = Control(id, ControlKind.BUTTON, label, x, y, size, Binding.Button(button))

        private fun keys(vararg codes: Int): Binding = Binding.Keys(codes.toList())

        // The controller layouts' places, as fractions of the screen, and sizes in dp.
        private const val LEFT_STICK_X = 0.211f
        private const val LEFT_STICK_Y = 0.414f
        private const val FACE_X = 0.789f
        private const val FACE_Y = 0.414f
        private const val RULER_X = 0.046f
        private const val RULER_Y = 0.497f
        private const val BUMPER_X = 0.1625f
        private const val BUMPER_Y = 0.097f
        private const val BACK_X = 0.44f
        private const val START_X = 0.52f
        private const val SYSTEM_Y = 0.897f
        private const val CLICK_X = 0.124f
        private const val CLICK_Y = 0.861f
        private const val PAD_STICK_DP = 170f
        private const val PAD_DPAD_DP = 140f
        private const val PAD_RULER_DP = 280f
        private const val BUMPER_DP = 104f
        private const val FACE_DP = 62f
        private const val SYSTEM_DP = 50f
        private const val CLICK_DP = 52f

        /** The small buttons of the other layouts: a touch target, 48 dp. Stored layouts keep what they hold. */
        private const val START_SIZE_DP = 48f
        private const val PLATFORMER_BUTTON_DP = 72f
        private const val RACING_PEDAL_DP = 160f
        private const val RACING_STEER_DP = 80f
        private const val RACING_NITRO_DP = 56f
        private const val SHOOTER_FIRE_DP = 80f
        private const val SHOOTER_JUMP_DP = 60f
        private const val SHOOTER_SMALL_DP = 52f
    }
}
