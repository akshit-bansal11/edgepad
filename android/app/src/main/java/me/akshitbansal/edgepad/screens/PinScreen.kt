package me.akshitbansal.edgepad.screens

import android.animation.ObjectAnimator
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.hapticReject
import me.akshitbansal.edgepad.protocol.Pin

/**
 * The laptop's PIN, asked for during the handshake. Its own keypad on purpose: no input method sees the
 * digits, so there is no suggestion strip, no learned words and no clipboard history to keep them. The digits
 * live in a [PinEntry] for as long as this screen does and are shown only as filled dots.
 *
 * Six digits send the answer at once; the keypad then stays still until the laptop replies, because a new
 * question rebuilds this screen and an accepted one leaves it. [wrongAnswer] (see [showsWrong]) means the
 * last answer was wrong, which the danger line says with [attemptsLeft]. [answered] is true when this question was already answered
 * before the activity was rebuilt: the screen then stays waiting, since a second answer would use up an attempt.
 */
class PinScreen(
    private val ui: Ui,
    attemptsLeft: Int,
    wrongAnswer: Boolean,
    answered: Boolean,
    private val onAnswer: (Pin) -> Unit,
    onCancel: () -> Unit,
) {
    private val entry = PinEntry()
    private val dots = List(Pin.LENGTH) { View(ui.context) }
    private var sent = answered
    private lateinit var row: LinearLayout
    private lateinit var checking: TextView

    val view: View =
        ui.page(centred = true) {
            val sideways = ui.landscape
            grow()
            val cancel = ui.button(ui.string(R.string.pin_cancel), Ui.Style.QUIET, onCancel)
            if (sideways) {
                // Two columns, the keypad on the right: a phone on its side is too short for one.
                val left = run()
                Column(ui, left).apply {
                    question(attemptsLeft, wrongAnswer, Space.M)
                    add(cancel, Space.S, width = ui.dp(KEYPAD_DP))
                }
                val right = run()
                Column(ui, right).add(keypad(Space.TOUCH), width = ui.dp(KEYPAD_DP))
                val pair = LinearLayout(ui.context).apply { gravity = Gravity.CENTER_VERTICAL }
                listOf(left, right).forEach {
                    pair.addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                }
                add(pair)
            } else {
                question(attemptsLeft, wrongAnswer, Space.XL)
                add(keypad(KEY_DP), Space.XL, width = ui.dp(KEYPAD_DP))
                add(cancel, Space.S, width = ui.dp(KEYPAD_DP))
            }
            grow()
        }

    init {
        view.accessibilityPaneTitle = ui.string(R.string.pin_title)
        showDots()
        // A hardware keyboard types the PIN as well; the digits go nowhere but this entry, as with the keypad.
        view.isFocusableInTouchMode = true
        view.defaultFocusHighlightEnabled = false
        view.setOnKeyListener { _, code, event -> event.action == KeyEvent.ACTION_DOWN && typed(code) }
        view.post { view.requestFocus() }
        if (wrongAnswer) view.post { reject() }
    }

    /** A wrong answer: the system's reject buzz, and the dots shake sideways once (not at all with animations off). */
    private fun reject() {
        view.buzz(hapticReject)
        if (!Motion.enabled()) return
        val reach = ui.dp(SHAKE_DP).toFloat()
        ObjectAnimator
            .ofFloat(row, View.TRANSLATION_X, 0f, -reach, reach, -reach, reach, 0f)
            .setDuration(Motion.ms(SHAKE_MS))
            .start()
    }

    private fun typed(code: Int): Boolean {
        when (code) {
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> press(code - KeyEvent.KEYCODE_0)
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> press(code - KeyEvent.KEYCODE_NUMPAD_0)
            KeyEvent.KEYCODE_DEL -> delete()
            else -> return false
        }
        return true
    }

    private fun run(): LinearLayout =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

    /** The lock, the question and the dots, [gap] dp above the dots. */
    private fun Column.question(
        attemptsLeft: Int,
        wrongAnswer: Boolean,
        gap: Float,
    ) {
        val lock =
            ImageView(ui.context).apply {
                val glyph = ui.context.getDrawable(R.drawable.ic_lock)?.mutate()
                glyph?.setTint(ui.palette.accent)
                setImageDrawable(glyph)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        add(lock, height = ui.dp(LOCK_DP), width = ui.dp(LOCK_DP))
        headline(ui.string(R.string.pin_title), Type.TITLE, Space.M).apply {
            gravity = Gravity.CENTER
            isAccessibilityHeading = true
        }
        body(ui.string(R.string.pin_body), Space.XS).gravity = Gravity.CENTER
        if (wrongAnswer) {
            val line = ui.context.resources.getQuantityString(R.plurals.pin_attempts_left, attemptsLeft, attemptsLeft)
            secondary(line, color = ui.palette.danger, topDp = Space.S).apply {
                gravity = Gravity.CENTER
                // The screen was rebuilt for this answer; the line is read out after the pane title.
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
        }
        row =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                dots.forEach { dot ->
                    dot.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    addView(
                        dot,
                        LinearLayout.LayoutParams(ui.dp(DOT_DP), ui.dp(DOT_DP)).apply {
                            marginStart = ui.dp(DOT_GAP_DP / 2)
                            marginEnd = ui.dp(DOT_GAP_DP / 2)
                        },
                    )
                }
            }
        add(row, gap)
        checking =
            secondary(if (sent) ui.string(R.string.pin_checking) else "", topDp = Space.S).apply {
                gravity = Gravity.CENTER
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
    }

    private fun keypad(keyDp: Float): LinearLayout =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            // A keypad reads 1 2 3 left to right in every language; a right-to-left locale would mirror the rows.
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            // 1 to 9 in three rows, then an empty cell, 0 and Delete, as on a phone's own PIN pad.
            val rows = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(EMPTY, 0, DELETE))
            rows.forEachIndexed { r, keys ->
                val line = LinearLayout(ui.context)
                keys.forEachIndexed { k, value ->
                    line.addView(
                        key(value),
                        LinearLayout.LayoutParams(0, ui.dp(keyDp), 1f).apply {
                            if (k > 0) marginStart = ui.dp(Space.S)
                        },
                    )
                }
                val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(keyDp))
                if (r > 0) params.topMargin = ui.dp(Space.S)
                addView(line, params)
            }
        }

    private fun key(value: Int): View {
        if (value == EMPTY) return View(ui.context)
        val erases = value == DELETE
        val label = if (erases) ui.string(R.string.pin_delete) else value.toString()
        val size = if (erases) Type.LABEL else Type.TITLE
        return ui.text(label, size, ui.palette.ink, face = Type.bold).apply {
            gravity = Gravity.CENTER
            background = ui.rounded(ui.palette.card, Space.CARD_RADIUS)
            contentDescription = label
            ui.tappable(this, Space.CARD_RADIUS) { if (erases) delete() else press(value) }
        }
    }

    private fun press(digit: Int) {
        if (sent) return
        entry.press(digit)
        showDots()
        if (!entry.isComplete) return
        sent = true
        checking.text = ui.string(R.string.pin_checking)
        val pin = entry.pin()
        // The six dots stay filled while the laptop checks; the digits themselves go now.
        entry.clear()
        onAnswer(pin)
    }

    private fun delete() {
        if (sent) return
        entry.delete()
        showDots()
    }

    private fun showDots() {
        // All six once sent, as the screen looked before a rebuild: the entry itself was cleared when they went.
        val filled = if (sent) Pin.LENGTH else entry.length
        dots.forEachIndexed { i, dot ->
            dot.background =
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    // A filled disc or an empty ring: told apart by shape, not by colour alone.
                    if (i < filled) {
                        setColor(ui.palette.accent)
                    } else {
                        setColor(Color.TRANSPARENT)
                        setStroke(ui.dp(Space.SUB_GAP), ui.palette.track)
                    }
                }
        }
        // A count, never the digits, so a screen reader can follow along without saying the PIN aloud.
        row.contentDescription = ui.string(R.string.pin_entered, filled, Pin.LENGTH)
    }

    companion object {
        /** What the laptop allows before a lock-out. */
        private const val ATTEMPTS = 5
        private const val EMPTY = -1
        private const val DELETE = -2
        private const val LOCK_DP = 36f
        private const val DOT_DP = 14f
        private const val DOT_GAP_DP = 14f
        private const val KEY_DP = 56f
        private const val SHAKE_DP = 8f

        /** A refusal, not a move between places: it keeps its length. */
        private const val SHAKE_MS = 160L

        /** The keypad is held to this width rather than stretched across a wide screen. */
        private const val KEYPAD_DP = 300f

        /**
         * Whether the question follows a wrong answer. The laptop counts misses per address, so fewer than five
         * left on a link that has sent nothing yet is an older link's count, not this person's mistake.
         */
        internal fun showsWrong(
            attemptsLeft: Int,
            sentOnLink: Boolean,
        ): Boolean = sentOnLink && attemptsLeft < ATTEMPTS
    }
}
