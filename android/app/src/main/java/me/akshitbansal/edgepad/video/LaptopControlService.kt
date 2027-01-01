package me.akshitbansal.edgepad.video

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import me.akshitbansal.edgepad.Settings
import kotlin.math.min
import android.provider.Settings as SystemSettings

/** How far one wheel notch drags, and how far from the edges a scroll stays, in dp. */
private const val TAG = "Edgepad"

private const val NOTCH_DP = 64f
private const val EDGE_DP = 48f
private const val NOTCH = 120f

/** Far past any screen: a touch there reaches no window. */
private const val AWAY = 100_000f

/**
 * Puts the laptop's input on this phone, the only way Android allows without root. It takes no accessibility events
 * and keeps nothing: it acts when [ShareService] hands it a record that passed [ControlGate]. Android 13 and later
 * type through the service's input method and see no window content; before that through [EdgepadKeyboard] while it
 * is the chosen one, and otherwise the one focused text field is read to be edited, and nothing else.
 */
class LaptopControlService : AccessibilityService() {
    /** The share's gate, asked again before every piece of a stroke. */
    private var open: () -> Boolean = { false }
    private val main = Handler(Looper.getMainLooper())
    private val finger =
        Finger(
            cancel = ::cancelStroke,
            open = { open() },
            holdMs = min(SCROLL_HOLD_MS, ViewConfiguration.getLongPressTimeout() - 100L),
            now = SystemClock::uptimeMillis,
            clear = { from, to -> Consents.settingBoxes().none { it.crosses(from, to) } },
            // Magnified, a box is not where it is seen.
            shut = { Consents.settingShown() && magnified(magnifierScale()) },
            later = { ms, run -> main.postDelayed(run, ms) },
            note = ::note,
            hand = ::stroke,
        )
    private val own: OwnPress =
        OwnPress { at ->
            // Where Android's gestures are refused or a finger of theirs is down, the press is left to that way.
            if (finger.touching || Consents.settingShown() || magnified(magnifierScale())) {
                null
            } else {
                ownDial(at) { own.end() }
            }
        }
    private var last: GestureDescription.StrokeDescription? = null

    // Reading asks no capability. From Android 13 this is either magnifier; before it, the full-screen one only.
    // magnificationController and its scale are API 24, below minSdk, so no version check is needed for them.
    // Gap: Android 12 and 12L have a window magnifier that no public call reads.
    @Suppress("DEPRECATION")
    private fun magnifierScale(): Float? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            magnificationController.magnificationConfig?.scale
        } else {
            magnificationController.scale
        }

    /** The cancel on its way; a stroke sent before it lands would take its place. */
    private var cancelling: GestureDescription? = null

    override fun onServiceConnected() {
        live = this
        ShareService.controlSwitched()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        gone()
        return false
    }

    override fun onDestroy() {
        gone()
        super.onDestroy()
    }

    private fun gone() {
        if (live !== this) return
        live = null
        own.end()
        finger.lost()
        ShareService.controlSwitched()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    fun release() {
        own.end()
        finger.release()
        // It holds the share it was asked through, which may be ending.
        open = { false }
    }

    /** Whether the laptop's own press is on the screen. */
    val touching: Boolean get() = own.down || finger.touching

    /** [captured] is the size of what the share captures. */
    fun act(
        input: ControlInput,
        captured: Pair<Int, Int>,
        stillOpen: () -> Boolean,
    ) {
        open = stillOpen
        when (input) {
            is ControlInput.Pointer -> {
                val (width, height) = screen(captured) ?: return release()
                val at = screenDot(input.x, input.y, width, height)
                // A setting that has appeared since ends it, as a press on one is never given from here.
                if (!own.take(input.press, at) { open() && !Consents.settingShown() }) finger.pointer(input.press, at)
            }

            is ControlInput.Scroll -> {
                val (width, height) = screen(captured) ?: return
                val density = resources.displayMetrics.density
                val pixels = NOTCH_DP * density / NOTCH
                // A pixel more: Android calls it a drag only past the slop, and the first piece should be one.
                val slop = ViewConfiguration.get(this).scaledTouchSlop + 1f
                val at = screenDot(input.x, input.y, width, height)
                // Over Edgepad's own screens a wheel stays a wheel; elsewhere Android only lets a finger do it.
                if (wheelOwnWindow(at, input.dx / NOTCH, input.dy / NOTCH)) return
                // Wheel away moves the content down, as a finger going down does; wheel right, a finger going left.
                finger.scroll(
                    at,
                    -input.dx * pixels,
                    input.dy * pixels,
                    Area(width, height, EDGE_DP * density, slop),
                )
            }

            is ControlInput.Text -> {
                type(input.text)
            }

            is ControlInput.Key -> {
                key(input)
            }
        }
    }

    // The display as it is now, cutouts included, or null when the picture is not of all of it.
    private fun screen(captured: Pair<Int, Int>): Pair<Int, Int>? {
        val size =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
                bounds.width() to bounds.height()
            } else {
                val display =
                    getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY) ?: return null

                // The size gestures use, which a lowered resolution makes smaller than the panel's mode.
                @Suppress("DEPRECATION")
                val real = Point().also(display::getRealSize)
                real.x to real.y
            }
        return size.takeIf { samePicture(captured, it) }
    }

    private fun stroke(
        from: Dot,
        to: Dot,
        ms: Long,
        first: Boolean,
        lift: Boolean,
    ): Boolean {
        val path = Path()
        path.moveTo(from.x, from.y)
        if (to != from) path.lineTo(to.x, to.y)
        val next =
            if (first) {
                GestureDescription.StrokeDescription(path, 0, ms, !lift)
            } else {
                last?.continueStroke(path, 0, ms, !lift) ?: return false
            }
        last = next
        cancelling = null
        val gesture = GestureDescription.Builder().addStroke(next).build()
        val result =
            object : GestureResultCallback() {
                // A callback for a piece that was given up on changes nothing.
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (last === next) finger.done()
                }

                // The person touched the phone, or Android took the screen for itself.
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (last !== next) return
                    note("Android cancelled the stroke")
                    finger.lost()
                }
            }
        return dispatchGesture(gesture, result, null)
    }

    // A new gesture that does not continue the old one is how Android cancels it: the app gets ACTION_CANCEL.
    private fun cancelStroke(): Boolean {
        last = null
        val away = Path()
        away.moveTo(AWAY, AWAY)
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(away, 0, 1)).build()
        cancelling = gesture
        val result =
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cancelling === gesture) finger.done()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cancelling !== gesture) return
                    note("Android cancelled the cancel")
                    finger.lost()
                }
            }
        val sent = dispatchGesture(gesture, result, null)
        if (!sent) note("cancel not taken")
        return sent
    }

    private fun type(text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            inputMethod?.currentInputConnection?.commitText(text, 1, null)
            return
        }
        val keyboard = keyboard()
        if (keyboard != null) {
            keyboard.commit(text)
            return
        }
        val node = field() ?: return
        val now = read(node) ?: return
        write(node, now.type(text))
    }

    // Edgepad's own keyboard, when it is the one to type through.
    private fun keyboard(): Editing? {
        val chosen = EdgepadKeyboard.live
        val editing = chosen?.editing()
        return editing.takeIf { throughKeyboard(Build.VERSION.SDK_INT, chosen != null, it != null) }
    }

    private fun key(input: ControlInput.Key) {
        when (input.key) {
            LaptopKey.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            LaptopKey.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            LaptopKey.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            LaptopKey.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) editorKey(input) else oldKey(input)
        }
    }

    private fun oldKey(input: ControlInput.Key) {
        val keyboard = keyboard()
        if (keyboard != null) keyboard.press(input) else fieldKey(input)
    }

    private fun editorKey(input: ControlInput.Key) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val method = inputMethod ?: return
        val to = method.currentInputConnection ?: return
        val editing =
            object : Editing {
                override val imeOptions: Int?
                    get() = method.currentInputEditorInfo?.imeOptions

                override fun commit(text: String) {
                    to.commitText(text, 1, null)
                }

                override fun send(event: KeyEvent) {
                    to.sendKeyEvent(event)
                }

                override fun action(id: Int) {
                    to.performEditorAction(id)
                }

                override fun menu(id: Int) {
                    to.performContextMenuAction(id)
                }
            }
        editing.press(input)
    }

    /** As control starts, Android 11 and 12 let the service choose Edgepad's keyboard, if it is turned on. */
    fun takeKeyboard() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
        if (EdgepadKeyboard.enabled(this)) softKeyboardController.switchToInputMethod(EdgepadKeyboard.id(this))
    }

    // Before Android 13. Tab is not offered there, nor anything that would rewrite a password.
    private fun fieldKey(input: ControlInput.Key) {
        val node = field() ?: return
        val character = AccessibilityNodeInfo.MOVEMENT_GRANULARITY_CHARACTER
        val across = if (input.ctrl) AccessibilityNodeInfo.MOVEMENT_GRANULARITY_WORD else character
        val line = AccessibilityNodeInfo.MOVEMENT_GRANULARITY_LINE
        val back = AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY
        val on = AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY

        fun move(
            action: Int,
            by: Int,
        ) {
            val with = Bundle()
            with.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_MOVEMENT_GRANULARITY_INT, by)
            with.putBoolean(AccessibilityNodeInfo.ACTION_ARGUMENT_EXTEND_SELECTION_BOOLEAN, input.shift)
            node.performAction(action, with)
        }
        when (input.key) {
            LaptopKey.ENTER -> enter(node, input.shift)
            LaptopKey.BACKSPACE -> read(node)?.erase(false)?.let { write(node, it) }
            LaptopKey.DELETE -> read(node)?.erase(true)?.let { write(node, it) }
            LaptopKey.LEFT -> move(back, across)
            LaptopKey.RIGHT -> move(on, across)
            LaptopKey.UP -> move(back, line)
            LaptopKey.DOWN -> move(on, line)
            LaptopKey.LINE_START -> read(node)?.let { select(node, it.lineEdge(false, input.shift)) }
            LaptopKey.LINE_END -> read(node)?.let { select(node, it.lineEdge(true, input.shift)) }
            LaptopKey.SELECT_ALL -> read(node)?.let { select(node, Field(it.text, 0, it.text.length)) }
            LaptopKey.COPY -> node.performAction(AccessibilityNodeInfo.ACTION_COPY)
            LaptopKey.CUT -> node.performAction(AccessibilityNodeInfo.ACTION_CUT)
            LaptopKey.TAB, LaptopKey.BACK, LaptopKey.HOME, LaptopKey.RECENTS, LaptopKey.NOTIFICATIONS -> Unit
        }
    }

    private fun enter(
        node: AccessibilityNodeInfo,
        shift: Boolean,
    ) {
        if (node.isMultiLine) {
            read(node)?.let { write(node, it.type("\n")) }
        } else if (!shift && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
    }

    private fun field(): AccessibilityNodeInfo? =
        findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.refresh() && it.isEditable }

    // A password reads as dots, so setting the text would replace it with dots: it is left alone.
    private fun read(node: AccessibilityNodeInfo): Field? {
        if (node.isPassword) return null
        val text = if (node.isShowingHintText) "" else node.text?.toString().orEmpty()
        val start = node.textSelectionStart
        val end = node.textSelectionEnd
        return if (start < 0 || end < 0) Field(text, text.length, text.length) else Field(text, start, end)
    }

    private fun write(
        node: AccessibilityNodeInfo,
        next: Field,
    ) {
        val with = Bundle()
        with.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, next.text)
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, with)) select(node, next)
    }

    private fun select(
        node: AccessibilityNodeInfo,
        to: Field,
    ) {
        val with = Bundle()
        with.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, to.start)
        with.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, to.end)
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, with)
    }

    companion object {
        /** The bound service, which exists only while Android's switch for it is on. */
        @Volatile var live: LaptopControlService? = null
            private set

        private val quiet = Quiet { SystemClock.uptimeMillis() }

        /** Why input from the laptop was dropped: a reason only, never a place or a text. Main thread only. */
        fun note(reason: String) {
            if (quiet.due(reason)) Log.w(TAG, "Phone control: $reason")
        }

        /** Android's own switch. */
        fun enabled(context: Context): Boolean =
            serviceListed(
                SystemSettings.Secure.getString(
                    context.contentResolver,
                    SystemSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                ),
                context.packageName,
                LaptopControlService::class.java.name,
            )

        /** Both switches on and the service there to act. */
        fun allowed(context: Context): Boolean = controlSwitchShown(Settings(context).phoneControl, live != null)
    }
}
