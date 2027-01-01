package me.akshitbansal.edgepad

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import me.akshitbansal.edgepad.link.LinkHooks
import me.akshitbansal.edgepad.link.canSeek
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.screens.Ui
import me.akshitbansal.edgepad.screens.askText
import me.akshitbansal.edgepad.surface.Seek
import me.akshitbansal.edgepad.surface.TrackpadRecognizer
import me.akshitbansal.edgepad.video.Consent
import me.akshitbansal.edgepad.video.Consents
import me.akshitbansal.edgepad.video.LaptopControlService

private const val SCRIM = 0x66000000
private const val PAD_DP = 180f
private const val BUTTON_DP = 56f
private const val OFF_ALPHA = 0.4f

/**
 * The remote panel: a card at the bottom of the screen, over whatever is open, with what plays on the laptop, the media
 * and volume buttons, a trackpad, the Type text box and a way into Edgepad. It uses the link that is already there and
 * opens none. Not shown over the lock screen, and finished as soon as it is left, so nothing of it runs while closed.
 */
class RemoteActivity : Activity() {
    private lateinit var ui: Ui
    private lateinit var settings: Settings
    private lateinit var root: FrameLayout
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var pad: RemotePad
    private lateinit var seekBack: ImageButton
    private lateinit var play: ImageButton
    private lateinit var seekForward: ImageButton
    private lateinit var mute: ImageButton
    private val controls = ArrayList<View>()
    private val changed: () -> Unit = { refresh() }

    // The Theme and the language, where this Android cannot keep them for the app; see withAppLook.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withAppLook())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Type.load(this)
        ui = Ui(this)
        settings = Settings(this)
        build()
        // While this is up a laptop that controls the phone may only leave it: no taps, no typing into it.
        val decor = window.decorView
        Consents.guard(decor, Consent.REMOTE)
    }

    override fun onStart() {
        super.onStart()
        LinkHooks.panel = changed
        refresh()
    }

    override fun onStop() {
        if (LinkHooks.panel === changed) LinkHooks.panel = null
        pad.cancel(SystemClock.uptimeMillis())
        super.onStop()
        // Left, or the screen locked: closed, not kept.
        if (!isChangingConfigurations) finish()
    }

    // The laptop's own press is refused, as the control surface refuses it.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (LaptopControlService.live?.touching == true) {
            pad.cancel(event.eventTime)
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    private fun locked(): Boolean = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false

    private fun send(frame: Frame) {
        if (!remoteAllows(frame, locked(), LaptopControlService.live?.touching == true)) return
        LinkHooks.sendToSelected?.invoke(frame)
    }

    private fun build() {
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val sheet = RemoteSheet(this)
        sheet.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        sheet.background = ui.rounded(ui.palette.card, Space.CARD_RADIUS)
        sheet.setPadding(ui.dp(Space.L), ui.dp(Space.L), ui.dp(Space.L), ui.dp(Space.L))
        sheet.onSwipeDown = { finish() }

        val left = if (wide) column(sheet, 0, WRAP_CONTENT) else sheet
        val right = if (wide) column(sheet, ui.dp(Space.L), WRAP_CONTENT) else sheet

        title = ui.text("", Type.LABEL, ui.palette.ink, face = Type.bold)
        subtitle = ui.text("", Type.VALUE, ui.palette.dim)
        left.addView(title)
        left.addView(subtitle)

        seekBack = button(R.drawable.ic_seek_back) { send(Seek.frame(-settings.seekBack)) }
        play = button(R.drawable.ic_media_play) { send(ActionId.PLAY_PAUSE.frame()) }
        seekForward = button(R.drawable.ic_seek_forward) { send(Seek.frame(settings.seekForward)) }
        left.addView(row(ui.dp(BUTTON_DP), seekBack, play, seekForward))

        val down = button(R.drawable.ic_volume_down) { send(ActionId.VOLUME_DOWN.frame()) }
        down.contentDescription = getString(R.string.notice_volume_down)
        mute = button(R.drawable.ic_volume_mute) { send(ActionId.MUTE_TOGGLE.frame()) }
        mute.contentDescription = getString(R.string.surface_mute_toggle)
        val up = button(R.drawable.ic_volume_up) { send(ActionId.VOLUME_UP.frame()) }
        up.contentDescription = getString(R.string.notice_volume_up)
        left.addView(row(ui.dp(BUTTON_DP), down, mute, up))

        pad = RemotePad(this)
        pad.recognizer = recognizer()
        pad.background = ui.rounded(ui.palette.faint, Space.CARD_RADIUS)
        pad.contentDescription = getString(R.string.gestures_title)
        controls.add(pad)
        val padHeight = ui.dp(PAD_DP)
        right.addView(pad, if (wide) LinearLayout.LayoutParams(MATCH_PARENT, padHeight) else spaced(padHeight))

        val keyboard = ui.button(getString(R.string.keyboard_type_text), Ui.Style.OUTLINED) { type() }
        controls.add(keyboard)
        val open = ui.button(getString(R.string.remote_open), Ui.Style.QUIET) { openEdgepad() }
        if (!wide) {
            right.addView(keyboard, spaced(WRAP_CONTENT))
            right.addView(open, spaced(WRAP_CONTENT))
        } else {
            right.addView(row(WRAP_CONTENT, keyboard, open))
        }

        val scroll = ScrollView(this)
        scroll.addView(sheet)
        root = FrameLayout(this)
        root.setBackgroundColor(SCRIM)
        // A touch anywhere an overlay window covers is not the person's to send.
        root.filterTouchesWhenObscured = true
        root.addView(scroll, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        root.setOnClickListener { finish() }
        root.contentDescription = getString(R.string.xfer_close)
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.barsAndCutout()
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(root)
    }

    private fun recognizer(): TrackpadRecognizer =
        TrackpadRecognizer(
            resources.displayMetrics.density,
            settings.naturalScroll,
            settings.pointerSpeed,
            settings.scrollSpeed,
            settings::gesture,
            // As on the control surface: Back and Forward go nowhere on a laptop without NAV_KEYS.
            sink = { frame ->
                val navKey =
                    frame is Frame.RunAction &&
                        (frame.id == ActionId.NAV_BACK.id || frame.id == ActionId.NAV_FORWARD.id)
                val features = LinkHooks.selectedState?.invoke()?.features
                if (!navKey || (features != null && Feature.NAV_KEYS in features)) send(frame)
            },
        )

    private fun button(
        icon: Int,
        onTap: () -> Unit,
    ): ImageButton {
        val button = ImageButton(this)
        button.setImageResource(icon)
        button.imageTintList = ColorStateList.valueOf(ui.palette.ink)
        button.background = ui.rounded(ui.palette.faint, Space.CARD_RADIUS)
        ui.tappable(button, Space.CARD_RADIUS) {
            if (settings.haptics) button.buzz(HapticFeedbackConstants.KEYBOARD_TAP)
            onTap()
        }
        controls.add(button)
        return button
    }

    private fun row(
        height: Int,
        vararg buttons: View,
    ): LinearLayout {
        val row = LinearLayout(this)
        buttons.forEach { button ->
            val params = LinearLayout.LayoutParams(0, height, 1f)
            row.addView(button, params)
        }
        // A divider, not a margin: a hidden button leaves no gap.
        row.showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
        row.dividerDrawable = GradientDrawable().apply { setSize(ui.dp(Space.S), 1) }
        row.layoutParams = spaced(WRAP_CONTENT)
        return row
    }

    private fun spaced(height: Int): LinearLayout.LayoutParams {
        val params = LinearLayout.LayoutParams(MATCH_PARENT, height)
        params.topMargin = ui.dp(Space.M)
        return params
    }

    private fun column(sheet: LinearLayout, start: Int, height: Int): LinearLayout {
        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        sheet.addView(column, LinearLayout.LayoutParams(0, height, 1f).apply { marginStart = start })
        return column
    }

    private fun type() {
        askText(this, root, { send(it) }) {
            val blocked = LinkHooks.tileStatus?.invoke() == null || locked()
            if (blocked || LaptopControlService.live?.touching == true) getString(R.string.tile_subtitle_off) else null
        }
    }

    private fun openEdgepad() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun refresh() {
        // Player 2 has a gamepad and nothing else, so it reads as not connected here, as on the tile.
        val state = LinkHooks.selectedState?.invoke()?.takeUnless { it.guest }
        title.text =
            if (state == null) {
                getString(R.string.tile_subtitle_off)
            } else {
                state.nowPlaying.ifEmpty { getString(R.string.surface_nothing_playing) }
            }
        val muted = state?.flag(ControlId.VOLUME) == true
        subtitle.text =
            listOfNotNull(
                state?.app?.takeIf { it.isNotEmpty() },
                LinkHooks.tileStatus
                    ?.invoke()
                    ?.laptopName
                    ?.takeIf { it.isNotEmpty() },
                getString(R.string.surface_mute).takeIf { muted },
            ).joinToString(" · ")
        val playing = state?.flag(ControlId.MEDIA_POSITION) == true
        play.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_media_play)
        play.contentDescription = getString(if (playing) R.string.notice_pause else R.string.notice_play)
        mute.imageTintList = ColorStateList.valueOf(if (muted) ui.palette.accent else ui.palette.ink)
        val seeks = if (state != null && canSeek(state)) View.VISIBLE else View.GONE
        seekBack.visibility = seeks
        seekForward.visibility = seeks
        seekBack.contentDescription = seconds(R.plurals.surface_seek_back, settings.seekBack)
        seekForward.contentDescription = seconds(R.plurals.surface_seek_forward, settings.seekForward)
        for (control in controls) {
            control.isEnabled = state != null
            control.alpha = if (state != null) 1f else OFF_ALPHA
        }
        if (state == null) pad.cancel(SystemClock.uptimeMillis())
    }

    private fun seconds(
        plural: Int,
        count: Int,
    ): String = resources.getQuantityString(plural, count, count)
}
