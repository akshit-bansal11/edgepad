package me.akshitbansal.edgepad.screens

import android.content.Context
import android.os.SystemClock
import android.text.format.DateUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.hid.HidPairing
import me.akshitbansal.edgepad.hid.HidProfile
import me.akshitbansal.edgepad.hid.HidReports
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.surface.GestureAction
import me.akshitbansal.edgepad.surface.TrackpadRecognizer

/**
 * The phone as a Bluetooth keyboard and mouse for a computer or TV, with no laptop app and no Edgepad link. Until a
 * host connects the page shows how to pair from the chosen kind of host and Make discoverable; once one has, a
 * touchpad (the surface's own [TrackpadRecognizer]: move, tap, two-finger tap and two-finger scroll), the media keys
 * and Type text, which reuses the keyboard's box.
 *
 * [start] registers with the system and [stop] lets go of everything; the activity calls them on the way in and out
 * and when the app leaves the screen, which also covers the screen going off. Nothing runs in between.
 */
class HidScreen(
    private val ui: Ui,
    private val settings: Settings,
    private val onAsk: () -> Unit,
    private val onDiscoverable: () -> Unit,
    private val onBluetoothSettings: () -> Unit,
    onBack: () -> Unit,
) {
    /** The kinds of host the pairing steps are written for; picking one only swaps the steps. */
    private enum class Target(
        val label: Int,
        val steps: Int,
    ) {
        WINDOWS(R.string.uses_windows, R.string.hid_steps_windows),
        MAC(R.string.uses_mac, R.string.hid_steps_mac),
        TV(R.string.hid_target_tv, R.string.hid_steps_tv),
    }

    private val body = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }

    val view: View =
        ui.page(
            ui.bar("", onBack, backLabel = ui.string(R.string.pairing_title)),
            title = ui.string(R.string.hid_title),
        ) {
            add(body)
        }

    private var target = Target.WINDOWS
    private var profile: HidProfile? = null
    private var cancelOpen: (() -> Unit)? = null
    private var failed = false
    private var host: String? = null
    private var discoverableUntil = 0L
    private var skipped = 0
    private var discover: TextView? = null
    private var skippedLine: TextView? = null
    private var shown: State? = null

    private enum class State { PERMISSION, OFF, FAILED, OPENING, PAIR, CONNECTED }

    private val tick =
        object : Runnable {
            override fun run() {
                showDiscoverable()
                if (secondsLeft() > 0) view.postDelayed(this, DateUtils.SECOND_IN_MILLIS)
            }
        }

    /** Registers with the system, when allowed and Bluetooth is on; otherwise says which is missing. */
    fun start() {
        if (profile == null && cancelOpen == null && HidPairing.granted(ui.context) && HidPairing.enabled(ui.context)) {
            failed = false
            val cancel = HidPairing.open(ui.context, ::opened)
            // An answer can come before open returns, when there is no proxy to wait for.
            if (profile == null && !failed) cancelOpen = cancel
        }
        render()
    }

    /** Unregisters and lets go of the profile: the host loses its keyboard and mouse. */
    fun stop() {
        cancelOpen?.invoke()
        cancelOpen = null
        profile?.close()
        profile = null
        host = null
        view.removeCallbacks(tick)
    }

    /** The system granted [seconds] of being discoverable. */
    fun discoverable(seconds: Int) {
        discoverableUntil = SystemClock.elapsedRealtime() + seconds * DateUtils.SECOND_IN_MILLIS
        view.removeCallbacks(tick)
        view.post(tick)
    }

    private fun opened(port: HidProfile.Port?) {
        cancelOpen = null
        profile?.close()
        profile = null
        host = null
        if (port == null) {
            failed = true
        } else {
            val made = HidProfile(port) { found -> hostChanged(found) }
            profile = made
            failed = !made.start()
        }
        render()
    }

    private fun hostChanged(found: String?) {
        host = found
        render()
    }

    private fun render() {
        val state =
            when {
                !HidPairing.granted(ui.context) -> State.PERMISSION
                !HidPairing.enabled(ui.context) -> State.OFF
                failed -> State.FAILED
                profile == null -> State.OPENING
                host == null -> State.PAIR
                else -> State.CONNECTED
            }
        if (state == shown) return
        shown = state
        body.removeAllViews()
        discover = null
        skippedLine = null
        val column = Column(ui, body)
        when (state) {
            State.PERMISSION -> {
                column.body(ui.string(R.string.hid_permission))
                column.add(ui.button(ui.string(R.string.allow_permission), Ui.Style.FILLED, onAsk), Space.L)
            }

            State.OFF -> {
                column.body(ui.string(R.string.hid_bluetooth_off))
                column.add(
                    ui.button(ui.string(R.string.open_bluetooth_settings), Ui.Style.OUTLINED, onBluetoothSettings),
                    Space.L,
                )
            }

            State.FAILED -> {
                column.body(ui.string(R.string.hid_unsupported))
            }

            State.OPENING -> {
                column.body(ui.string(R.string.hid_opening))
            }

            State.PAIR -> {
                pairing(column)
            }

            State.CONNECTED -> {
                connected(column)
            }
        }
        reveal()
    }

    private fun pairing(column: Column) {
        val steps = ui.text(ui.string(target.steps), Type.VALUE, ui.palette.dim)
        steps.setLineSpacing(0f, Type.LEADING)
        val names = Target.entries.map { ui.string(it.label) }
        column.add(
            ui.segmentedFull(names, target.ordinal) {
                target = Target.entries[it]
                steps.text = ui.string(target.steps)
            },
        )
        column.add(steps, Space.M)
        discover = column.add(ui.button(ui.string(R.string.hid_discoverable), Ui.Style.FILLED, onDiscoverable), Space.L)
        // The countdown picks up where it was, after the screen went off or the page was rebuilt.
        view.removeCallbacks(tick)
        view.post(tick)
    }

    private fun connected(column: Column) {
        val name = profile?.name() ?: ui.string(R.string.transport_bluetooth)
        val line =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = ui.dp(Space.ROW)
                val label = ui.text(ui.string(R.string.hid_connected, name), Type.BODY, ui.palette.ink)
                addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(ui.chip(ui.string(R.string.device_disconnect)) { profile?.disconnect() })
            }
        column.add(line)
        column.add(Pad(ui.context, trackpad()), Space.S, ui.dp(PAD_DP)).apply {
            // Outlined, so where the pad ends shows against the page.
            background =
                ui.rounded(ui.palette.card, Space.CARD_RADIUS).apply {
                    setStroke(ui.dp(Space.HAIR), ui.palette.dim)
                }
            contentDescription = ui.string(R.string.guide_art_trackpad)
        }
        column.add(mediaRow(MEDIA_TOP), Space.M)
        column.add(mediaRow(MEDIA_BOTTOM), Space.S)
        column.add(
            ui.button(ui.string(R.string.keyboard_type_text), Ui.Style.OUTLINED) {
                skipped = 0
                showSkipped()
                askText(
                    ui.context,
                    view,
                    send = { frame ->
                        if (frame is Frame.Text) skipped += profile?.type(frame.text) ?: 0
                        showSkipped()
                    },
                    blocked = { if (profile?.hasHost == true) null else ui.string(R.string.hid_no_host) },
                )
            },
            Space.M,
        )
        skippedLine = column.footnote("")
        showSkipped()
    }

    private fun trackpad(): TrackpadRecognizer =
        TrackpadRecognizer(
            ui.context.resources.displayMetrics.density,
            settings.naturalScroll,
            settings.pointerSpeed,
            settings.scrollSpeed,
            map = { GestureAction.NOTHING },
            tapDrag = true,
            sink = { frame -> profile?.pointer(frame) },
        ).apply {
            // Hold-still dragging needs a timer while a finger rests; tap, then press and move drags instead.
            holdGrips = false
        }

    private fun mediaRow(keys: List<Pair<Int, Int>>): LinearLayout =
        LinearLayout(ui.context).apply {
            keys.forEachIndexed { i, (label, usage) ->
                val key = ui.button(ui.string(label), Ui.Style.OUTLINED) { profile?.media(usage) }
                addView(
                    key,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (i > 0) marginStart = ui.dp(Space.S)
                    },
                )
            }
        }

    private fun secondsLeft(): Long =
        ((discoverableUntil - SystemClock.elapsedRealtime()) / DateUtils.SECOND_IN_MILLIS).coerceAtLeast(0L)

    private fun showDiscoverable() {
        val button = discover ?: return
        val left = secondsLeft()
        button.text =
            if (left > 0) {
                ui.string(R.string.hid_discoverable_left, DateUtils.formatElapsedTime(left))
            } else {
                ui.string(R.string.hid_discoverable)
            }
        ui.enable(button, left == 0L)
    }

    /** UX-03: what Type text could not type is counted, not dropped in silence. */
    private fun showSkipped() {
        val line = skippedLine ?: return
        line.text = ui.string(R.string.hid_skipped, skipped)
        line.visibility = if (skipped > 0) View.VISIBLE else View.GONE
    }

    /** A new state fades in over [Motion.REVEAL]; not at all with animations removed or off. */
    private fun reveal() {
        if (!Motion.enabled()) return
        body.alpha = 0f
        body.animate().alpha(1f).duration = Motion.REVEAL
    }

    /**
     * The touchpad: every finger goes to the recognizer, and the page's scrolling never takes a touch that began here.
     */
    private class Pad(
        context: Context,
        private val trackpad: TrackpadRecognizer,
    ) : View(context) {
        private val xs = FloatArray(MAX_POINTERS)
        private val ys = FloatArray(MAX_POINTERS)

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val action =
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> TrackpadRecognizer.Action.DOWN
                    MotionEvent.ACTION_MOVE -> TrackpadRecognizer.Action.MOVE
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> TrackpadRecognizer.Action.UP
                    MotionEvent.ACTION_CANCEL -> TrackpadRecognizer.Action.CANCEL
                    else -> return super.onTouchEvent(event)
                }
            if (event.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
            val lifted = if (action == TrackpadRecognizer.Action.UP) event.actionIndex else -1
            var n = 0
            for (i in 0 until event.pointerCount) {
                if (i == lifted || n == MAX_POINTERS) continue
                xs[n] = event.getX(i)
                ys[n] = event.getY(i)
                n++
            }
            trackpad.handle(action, xs, ys, event.eventTime, n)
            if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
            return true
        }

        override fun performClick(): Boolean = super.performClick()
    }

    private companion object {
        const val PAD_DP = 280f
        const val MAX_POINTERS = 4

        val MEDIA_TOP =
            listOf(
                R.string.surface_previous to HidReports.PREVIOUS,
                R.string.surface_play_pause to HidReports.PLAY_PAUSE,
                R.string.surface_next to HidReports.NEXT,
            )
        val MEDIA_BOTTOM =
            listOf(
                R.string.surface_volume_down to HidReports.VOLUME_DOWN,
                R.string.surface_mute_toggle to HidReports.MUTE,
                R.string.surface_volume_up to HidReports.VOLUME_UP,
            )
    }
}
