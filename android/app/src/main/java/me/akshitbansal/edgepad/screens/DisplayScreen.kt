package me.akshitbansal.edgepad.screens

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.StatFs
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.ThemeColours
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.link.GalleryStore
import me.akshitbansal.edgepad.link.SaveAccess
import me.akshitbansal.edgepad.link.media.MediaSocket
import me.akshitbansal.edgepad.protocol.FileType
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.MediaWire
import me.akshitbansal.edgepad.protocol.UnavailableReason
import me.akshitbansal.edgepad.surface.Letterbox
import me.akshitbansal.edgepad.surface.ScreenTouch
import me.akshitbansal.edgepad.surface.TrackpadRecognizer
import me.akshitbansal.edgepad.video.GalleryMovie
import me.akshitbansal.edgepad.video.LatestFrame
import me.akshitbansal.edgepad.video.NewestWins
import me.akshitbansal.edgepad.video.Recording
import me.akshitbansal.edgepad.video.ScreenDecoder
import me.akshitbansal.edgepad.video.ShareService
import me.akshitbansal.edgepad.video.SoundPlayer
import me.akshitbansal.edgepad.video.VideoConfig
import me.akshitbansal.edgepad.video.ownRate
import me.akshitbansal.edgepad.video.soundButtonShown
import me.akshitbansal.edgepad.video.supportedRate
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.reflect.KMutableProperty0

/** A Displays page built before the laptop named what it can do has to be built again. */
internal fun pageIsBehind(
    watches: Boolean,
    shares: Boolean,
    canWatch: Boolean,
    canShare: Boolean,
    films: Boolean = false,
    canFilm: Boolean = false,
): Boolean = (canWatch && !watches) || (canShare && !shares) || (canFilm && !films)

/** The note for a STATE code, or null for live; [camera] is the view of the laptop's camera. */
internal fun stateLine(
    code: Int,
    camera: Boolean,
    offered: Boolean = true,
    second: Boolean = false,
): Int? =
    when {
        code == MediaWire.STATE_LIVE -> null
        code == MediaWire.STATE_FAILED && second -> R.string.second_failed
        code == MediaWire.STATE_BLOCKED -> R.string.display_locked
        code == MediaWire.STATE_NO_ENCODER -> R.string.display_no_encoder
        code == MediaWire.STATE_STOPPED && camera && offered -> R.string.camera_remote_stopped
        code == MediaWire.STATE_STOPPED -> if (camera) R.string.camera_remote_off else R.string.display_stopped
        code == MediaWire.STATE_BUSY -> if (camera) R.string.camera_remote_busy else R.string.display_busy
        code == MediaWire.STATE_NO_CAMERA && camera -> R.string.camera_remote_none
        code == MediaWire.STATE_DENIED && camera -> R.string.camera_remote_denied
        else -> R.string.display_lost
    }

/** A camera can be freed, plugged in or allowed meanwhile. A Stop holds until the phone reconnects. */
internal fun worthRetrying(code: Int): Boolean =
    code == MediaWire.STATE_BUSY || code == MediaWire.STATE_FAILED ||
        code == MediaWire.STATE_NO_CAMERA || code == MediaWire.STATE_DENIED

/** Whether the laptop closes after [code]. Live and locked pass by themselves. */
internal fun isLastWord(
    code: Int,
    camera: Boolean,
): Boolean =
    code in MediaWire.STATE_NO_ENCODER..MediaWire.STATE_FAILED ||
        (camera && (code == MediaWire.STATE_NO_CAMERA || code == MediaWire.STATE_DENIED))

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val DELAY_EVERY_MS = 500L
private const val COUNT_EVERY_MS = 1_000L
private const val UNKNOWN_DELAY = 0xFFFF
private const val U16 = 0xFFFF
private const val ASK_WIDTH = 1920
private const val ASK_HEIGHT = 1080

/** Frames on their way to the video thread; a source that sends faster than they are taken waits here. */
private const val MAX_POSTED = 4

/** How long, in steps, a failure waits for the laptop to say why: its reason comes on the other link. */
private const val REASON_TRIES = 6
private const val REASON_EVERY_MS = 500L

/** Black at 70 %: what keeps the back button and the delay readable over a white picture. */
private const val BACKING = 0xB3000000.toInt()
private const val POSTED_WAIT_S = 5L

/** The second screen's sink says it is there this often; the laptop gives up after 5 seconds without. */
private const val ALIVE_EVERY_MS = 1_000L

/** A recording stops while this much is still free, so that the file can be finished. */
private const val FREE_MARGIN_BYTES = 200L * 1024 * 1024
private const val HINT_MS = 3_000L
private const val JPEG_QUALITY = 95
private const val MICROS = 1_000L

/**
 * The laptop's screen, live, with touch, and under it the button that shows this phone on the laptop when [onShare]
 * is given. [connect] makes the media socket, unopened, or null when there is no network link to open it beside; a
 * null [connect] is a laptop that cannot send its screen. Nothing exists before [start] or after [stop]: the socket, its reading thread, the
 * video thread and the decoder all belong to one [Session].
 *
 * A note lies over the picture whenever it is not live, so an old picture is never taken for the screen now.
 *
 * With [second] the same page is Act as display: the phone as a monitor of the laptop, asked for at the page's own
 * size, with the mode button in place of the share button.
 */
class DisplayScreen(
    private val ui: Ui,
    private val connect: (() -> MediaSocket?)?,
    /** The laptop's own camera, watched in the same view with no touch; null when the laptop does not offer it. */
    private val camera: (() -> MediaSocket?)?,
    private val onShare: (() -> Unit)?,
    private val reason: () -> UnavailableReason?,
    private val heldBack: KMutableProperty0<Boolean>,
    private val send: (Frame) -> Unit,
    /** Which of the two is looked at; kept outside, so a rebuilt page comes back to it. */
    private val atCamera: KMutableProperty0<Boolean>,
    private val second: Boolean = false,
    /** Act as display without the laptop's driver offers Mirror instead. */
    private val onMirror: () -> Unit = {},
    /** Where to turn the laptop's screen on, while the laptop has it switched off; else null. */
    private val screenOff: () -> String? = { null },
    onBack: () -> Unit,
) {
    /** Whether this page was built able to watch the laptop, and to show this phone on it. */
    val watches: Boolean get() = connect != null
    val shares: Boolean get() = onShare != null
    val films: Boolean get() = camera != null

    /** The camera is the one looked at, not the screen. */
    private var lens = camera != null && (connect == null || atCamera.get())

    /** The "Screen | Camera" choice, where the page was built with both. */
    private var choice: View? = null

    /** Whether the laptop has sound to send, as it last said on this session. */
    private var soundAnnounced = false

    /** It has said so once on this page: the speaker keeps its place from then on, so that nothing beside it moves. */
    private var soundHeard = false

    /** The laptop's sound, only while it is switched on. */
    private var player: SoundPlayer? = null

    private val speaker: SoundButton? =
        if (connect == null) null else SoundButton(ui, BACKING) { toggleSound() }

    /** The choice to be made once the note has faded in over the old picture. */
    private val switched = Runnable { start() }

    private val main = Handler(Looper.getMainLooper())
    private var session: Session? = null
    private var surface: Surface? = null
    private var frameWidth = 0
    private var frameHeight = 0
    private var live = false

    /** The note says the laptop is not to be seen for now; why may still arrive, on the other link. */
    private var blocked = false

    /** This phone was shown on the laptop from this page: the view waits to be asked for again. */
    private var mirrored = false

    /** The laptop stopped its camera's view: its line, shown until the person taps again. */
    private var cameraStopped: Int? = null
    private var reasonTries = 0
    private val reasonCheck = Runnable { sayWhy() }

    private val longPressMs = ViewConfiguration.getLongPressTimeout().toLong()

    private val touch =
        ScreenTouch(
            ViewConfiguration.get(ui.context).scaledTouchSlop.toFloat(),
            longPressMs,
            ViewConfiguration.getDoubleTapTimeout().toLong(),
            ViewConfiguration.get(ui.context).scaledDoubleTapSlop.toFloat(),
            TrackpadRecognizer.SCROLL_UNITS_PER_DP / ui.context.resources.displayMetrics.density,
            send,
        ) { pane.buzz(HapticFeedbackConstants.CLOCK_TICK) }
    private val longPress = Runnable { touch.tick(SystemClock.uptimeMillis()) }
    private val coast = Runnable { coastOn() }

    private val settings = Settings(ui.context)

    /** Opened and not stopped: a second screen waits for its size before it asks. */
    private var wanted = false

    /** Whether the running second screen was asked for wider than tall. */
    private var askedWide = false

    private val panel: SecondScreenPanel? =
        if (!second) null else SecondScreenPanel(ui, BACKING, { session?.mode(it) }, ::armHide)

    /** Read by the reading thread, which hands it each frame as it arrives. */
    @Volatile private var recording: Recording? = null
    private var recordingSince = 0L
    private val camBar: CameraBar? = if (camera == null) null else CameraBar(ui, BACKING, ::photo, ::record)
    private val recordingTick =
        object : Runnable {
            override fun run() {
                if (recording == null) return
                if (freeBytes() < FREE_MARGIN_BYTES) return endRecording()
                camBar?.recording((SystemClock.elapsedRealtime() - recordingSince) / COUNT_EVERY_MS)
                main.postDelayed(this, COUNT_EVERY_MS)
            }
        }

    /** A finger that went down at the top while the controls were away: not yet the laptop's. */
    private var held: MotionEvent? = null

    /** A swipe that brought the controls back: the rest of it is nobody's. */
    private var swallowed = false
    private val hide = Runnable { hideControls() }
    private val hint =
        ui.text(ui.string(R.string.screens_bar_hint), Type.LABEL, ThemeColours.DARK_INK).apply {
            background = ui.rounded(BACKING, Space.CARD_RADIUS)
            gravity = Gravity.CENTER
            val side = ui.dp(Space.S)
            setPadding(side, side, side, side)
            visibility = View.GONE
        }
    private val unhint = Runnable { hint.visibility = View.GONE }
    private val chrome = FrameLayout(ui.context)

    private val picture = SurfaceView(ui.context)
    private val pane =
        TouchPane(ui.context).apply {
            contentDescription = ui.string(if (second) R.string.second_screen else R.string.display_screen)
            addView(picture, FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER))
        }

    private val message =
        ui.text("", Type.LABEL, ThemeColours.DARK_INK).apply {
            gravity = Gravity.CENTER
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
    private val retry =
        ui.button(ui.string(R.string.retry_now), Ui.Style.FILLED) {
            if (!lens) {
                mirrored = false
                heldBack.set(false)
            }
            cameraStopped = null
            stop()
            start()
        }
    private val mirrorInstead =
        ui.button(ui.string(R.string.mirror_instead), Ui.Style.FILLED) { onMirror() }.apply { visibility = View.GONE }

    private val note =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            val side = ui.dp(Space.XL)
            setPadding(side, side, side, side)
            // Touches stop here rather than reaching the picture under it.
            isClickable = true
            addView(message, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(retry, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = ui.dp(Space.L) })
            addView(mirrorInstead, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = ui.dp(Space.L) })
        }

    private val delay: TextView =
        ui.secondary("", color = ThemeColours.DARK_INK).apply {
            background = ui.rounded(BACKING, Space.CARD_RADIUS)
            val side = ui.dp(Space.S)
            setPadding(side, ui.dp(Space.XS), side, ui.dp(Space.XS))
            visibility = View.GONE
        }

    // Two buttons in one place: the one that fits what is happening is shown.
    private val share = onShare?.let { tap -> shareButton(Glyph.Shape.PHONE_CAST, R.string.display_share_phone, tap) }
    private val unshare =
        onShare?.let { tap -> shareButton(Glyph.Shape.PHONE_CAST_OFF, R.string.display_share_stop, tap) }

    private val label =
        Runnable {
            camBar?.view?.visibility = if (lens) View.VISIBLE else View.GONE
            share?.visibility = if (lens || ShareService.running) View.GONE else View.VISIBLE
            unshare?.visibility = if (!lens && ShareService.running) View.VISIBLE else View.GONE
            quiet()
            showSpeaker()
        }

    val view: View =
        object : FrameLayout(ui.context) {
            // Every touch, on a button or on the picture, starts the wait again.
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                val handled = super.dispatchTouchEvent(event)
                val action = event.actionMasked
                if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP) armHide()
                return handled
            }
        }.apply {
            setBackgroundColor(Color.BLACK)
            addView(pane, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(note, FrameLayout.LayoutParams(MATCH, MATCH))
            val name = ui.string(R.string.back_to_surface)
            val back = ui.icon(Glyph.Shape.CHEVRON_LEFT, name, ThemeColours.DARK_ACCENT, onBack)
            back.background = ui.rounded(BACKING, Space.CARD_RADIUS)
            val corner = ui.dp(Space.S)
            addView(chrome, FrameLayout.LayoutParams(MATCH, MATCH))
            chrome.addView(
                back,
                FrameLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH), Gravity.TOP or Gravity.START).apply {
                    setMargins(corner, corner, corner, corner)
                },
            )
            // In the corner under Back, where a wide phone leaves the picture black; the picture keeps the full height.
            listOfNotNull(share, unshare).forEach {
                val size = ui.dp(Space.TOUCH)
                val at = FrameLayout.LayoutParams(size, size, Gravity.BOTTOM or Gravity.START)
                at.setMargins(corner, corner, corner, corner)
                chrome.addView(it, at)
            }
            panel?.let {
                val size = ui.dp(Space.TOUCH)
                val at = FrameLayout.LayoutParams(size, size, Gravity.BOTTOM or Gravity.START)
                at.setMargins(corner, corner, corner, corner)
                chrome.addView(it.button, at)
            }
            chrome.addView(
                delay,
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply {
                    setMargins(corner, corner, corner, corner)
                },
            )
            val bar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
            if (connect != null && camera != null) {
                val names = listOf(ui.string(R.string.display_screen_tab), ui.string(R.string.display_camera_tab))
                val both = ui.segmentedBar(names, if (lens) 1 else 0, BACKING) { look(it == 1) }
                choice = both
                bar.addView(both, LinearLayout.LayoutParams(WRAP, WRAP))
            }
            speaker?.let {
                val size = ui.dp(Space.TOUCH)
                val at = LinearLayout.LayoutParams(size, size)
                // With the button's own clear edge, 8 dp from the switch as drawn.
                if (choice != null) at.marginStart = ui.dp(Space.XS)
                it.view.visibility = View.GONE
                bar.addView(it.view, at)
            }
            chrome.addView(
                bar,
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                    setMargins(corner, corner, corner, corner)
                },
            )
            camBar?.let {
                val at = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                at.setMargins(corner, corner, corner, corner)
                it.view.visibility = View.GONE
                chrome.addView(it.view, at)
            }
            panel?.let { addView(it.view, FrameLayout.LayoutParams(MATCH, MATCH)) }
            addView(
                hint,
                FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                    setMargins(corner, corner, corner, corner)
                },
            )
            // A narrow or large-type screen has no room for the delay beside the bar: it goes under it.
            val place =
                View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                    val across = delay.left < bar.right && delay.right > bar.left
                    delay.translationY = if (across && bar.height > 0) (bar.bottom - delay.top).toFloat() else 0f
                }
            bar.addOnLayoutChangeListener(place)
            delay.addOnLayoutChangeListener(place)
            addOnAttachStateChangeListener(
                object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        ShareService.onChange = label::run
                        label.run()
                    }

                    override fun onViewDetachedFromWindow(v: View) {
                        ShareService.onChange = null
                        stop()
                    }
                },
            )
            ui.padToBars(this)
        }

    private fun shareButton(
        shape: Glyph.Shape,
        name: Int,
        tap: () -> Unit,
    ): View {
        val button = ui.icon(shape, ui.string(name), ThemeColours.DARK_ACCENT) { tap() }
        button.background = ui.rounded(BACKING, Space.CARD_RADIUS)
        return button
    }

    init {
        show(R.string.display_connecting)
        pane.onTouch = ::touched
        pane.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            v.post(::fit)
            if (second) v.post(::resized)
        }
        picture.holder.addCallback(
            object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) = surfaceIs(holder.surface)

                override fun surfaceChanged(
                    holder: SurfaceHolder,
                    format: Int,
                    width: Int,
                    height: Int,
                ) = Unit

                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    surfaceIs(null)
                    // The next surface starts empty, so it is covered until a picture reaches it.
                    if (live) show(R.string.display_connecting)
                }
            },
        )
    }

    @Volatile private var cameraNamed = true

    /** The laptop may stop offering its camera: the choice goes, unless it is what is being looked at. */
    fun cameraOffered(offered: Boolean) {
        cameraNamed = offered
        // The stop can arrive before the news that the switch went off.
        val stopped = message.text.toString() == ui.string(R.string.camera_remote_stopped)
        if (!offered && stopped) show(R.string.camera_remote_off)
        choice?.visibility = if (offered || lens) View.VISIBLE else View.GONE
        showSpeaker()
    }

    /** There while it can be tapped; a place kept empty beside the switch once it has been there, so nothing shifts. */
    private fun showSpeaker() {
        val view = speaker?.view ?: return
        view.visibility =
            when {
                soundButtonShown(soundAnnounced, lens) -> View.VISIBLE
                soundHeard && choice?.visibility == View.VISIBLE -> View.INVISIBLE
                else -> View.GONE
            }
    }

    private fun announced(sound: Boolean) {
        soundAnnounced = sound
        if (sound) soundHeard = true else soundOff()
        showSpeaker()
    }

    private fun toggleSound() {
        if (player != null) return soundOff()
        if (!soundAnnounced || lens) return
        val current = session ?: return
        val audio = ui.context.getSystemService(AudioManager::class.java) ?: return
        val next = SoundPlayer.start(audio, main, ::soundOff) ?: return
        player = next
        current.sound(next)
        speaker?.set(true)
    }

    private fun soundOff() {
        val old = player ?: return
        player = null
        session?.sound(null)
        old.stop()
        speaker?.set(false)
    }

    private fun look(next: Boolean) {
        if (next == lens) return
        stop()
        lens = next
        cameraStopped = null
        atCamera.set(next)
        show(R.string.display_connecting)
        label.run()
        if (!Motion.enabled()) return start()
        // The note fades in over the old picture, and only then is the new one set up: none of that work is done
        // while the switch is still sliding.
        note.alpha = 0f
        note
            .animate()
            .alpha(1f)
            .setDuration(Motion.ms(Motion.REVEAL))
            .start()
        pane.postDelayed(switched, Motion.ms(Motion.REVEAL))
    }

    /** Opens the view; nothing to do while one is open. */
    fun start() {
        wanted = true
        val make = if (lens) camera else connect
        if (make == null) {
            if (second) show(R.string.display_lost, again = true) else sayScreenOff()
            return
        }
        // The monitor is made to the page's size, which is not known before it is laid out.
        if (second && pane.width == 0) return
        cameraStopped?.takeIf { lens }?.let {
            show(it)
            return
        }
        if (!lens && heldBack.get()) {
            show(R.string.display_stopped, again = true)
            return
        }
        if (session != null || (!lens && (mirrored || ShareService.running))) {
            quiet()
            return
        }
        show(R.string.display_connecting)
        askedWide = pane.width > pane.height
        val socket = make()
        if (socket == null) {
            show(R.string.display_lost, again = true)
            return
        }
        session = Session(socket, lens).also { it.open(surface) }
    }

    /**
     * Lets go of a held button, closes the socket and ends both threads. A second screen that is left, not only
     * [turning], tells the laptop, so its monitor does not wait for the phone to come back.
     */
    fun stop(turning: Boolean = false) {
        wanted = false
        endRecording()
        panel?.reset()
        main.removeCallbacks(hide)
        main.removeCallbacks(unhint)
        hint.visibility = View.GONE
        dropHeld()
        pane.removeCallbacks(longPress)
        pane.removeCallbacks(reasonCheck)
        pane.removeCallbacks(coast)
        pane.removeCallbacks(switched)
        touch.cancel()
        askScreen(0)
        soundOff()
        soundAnnounced = false
        if (second && !turning) session?.leave() else session?.close()
        session = null
        showSpeaker()
    }

    /** A second screen starts once it has a size, and is made anew when the phone is turned. */
    private fun resized() {
        if (!wanted || pane.width == 0) return
        if (session == null) {
            start()
        } else if (askedWide != pane.width > pane.height) {
            stop(turning = true)
            start()
        }
    }

    private fun screenReader(): Boolean =
        ui.context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

    private fun mayHide(): Boolean =
        !lens && BarRules.mayHide(screenReader(), panel?.open == true, note.visibility == View.VISIBLE)

    /** The controls are there, and the wait to hide them starts over, where they hide at all. */
    private fun armHide() {
        main.removeCallbacks(hide)
        if (mayHide()) main.postDelayed(hide, BarRules.HIDE_MS) else showControls()
    }

    private fun showControls() {
        main.removeCallbacks(unhint)
        unhint.run()
        if (chrome.visibility == View.VISIBLE) return
        chrome.animate().cancel()
        chrome.visibility = View.VISIBLE
        chrome.alpha = 1f
        if (!Motion.enabled()) return
        chrome.alpha = 0f
        chrome
            .animate()
            .alpha(1f)
            .setDuration(Motion.ms(Motion.REVEAL))
            .start()
    }

    private fun hideControls() {
        if (!mayHide()) return
        chrome.animate().cancel()
        if (Motion.enabled()) {
            chrome
                .animate()
                .alpha(0f)
                .setDuration(Motion.ms(Motion.REVEAL))
                .withEndAction { chrome.visibility = View.INVISIBLE }
                .start()
        } else {
            chrome.visibility = View.INVISIBLE
        }
        if (settings.barHints >= BarRules.HINTS) return
        settings.barHints++
        hint.visibility = View.VISIBLE
        main.postDelayed(unhint, HINT_MS)
    }

    private fun freeBytes(): Long {
        val folder = ui.context.getExternalFilesDir(null) ?: ui.context.filesDir
        return StatFs(folder.path).availableBytes
    }

    private fun fileName(extension: String): String {
        val at = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        return "Edgepad-camera-$at.$extension"
    }

    private fun say(line: CharSequence) = Toast.makeText(ui.context, line, Toast.LENGTH_SHORT).show()

    /** The picture of the laptop's camera as it is now, into Pictures/Edgepad. */
    private fun photo() {
        if (!live || !lens || surface?.isValid != true) return
        if (SaveAccess.ask(ui.context, tapped = true)) return
        val shot = Bitmap.createBitmap(frameWidth, frameHeight, Bitmap.Config.ARGB_8888)
        val app = ui.context.applicationContext
        val name = fileName(FileType.JPEG.extension)
        PixelCopy.request(picture, shot, { result ->
            if (result != PixelCopy.SUCCESS) return@request say(ui.string(R.string.screens_save_failed))
            thread(name = "edgepad-photo") {
                val folder = keepPhoto(GalleryStore(app), name, shot)
                main.post {
                    val saved = folder?.let { app.getString(R.string.capture_saved, it) }
                    say(saved ?: ui.string(R.string.screens_save_failed))
                }
            }
        }, main)
    }

    private fun keepPhoto(
        store: GalleryStore,
        name: String,
        shot: Bitmap,
    ): String? {
        val bytes = ByteArrayOutputStream()
        shot.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, bytes)
        shot.recycle()
        val file = store.open(name, FileType.JPEG) ?: return null
        return try {
            file.write(bytes.toByteArray())
            file.publish()
        } catch (e: IOException) {
            file.discard()
            null
        }
    }

    /** Starts a recording of the laptop's camera, or ends the one running. */
    private fun record() {
        if (recording != null) return endRecording()
        if (!live || !lens) return
        if (SaveAccess.ask(ui.context, tapped = true)) return
        if (freeBytes() < FREE_MARGIN_BYTES) return say(ui.string(R.string.screens_save_failed))
        val name = fileName(FileType.MP4.extension)
        val movie = GalleryMovie(ui.context.applicationContext, name, frameWidth, frameHeight)
        recording = Recording(movie)
        recordingSince = SystemClock.elapsedRealtime()
        recordingTick.run()
        // It can only start on a keyframe.
        session?.keyframe()
    }

    private fun endRecording() {
        val old = recording ?: return
        recording = null
        main.removeCallbacks(recordingTick)
        camBar?.recording(null)
        when (old.end()) {
            Recording.End.SAVED -> say(ui.context.getString(R.string.capture_saved, "Movies/Edgepad"))
            Recording.End.FAILED -> say(ui.string(R.string.screens_save_failed))
            Recording.End.EMPTY -> Unit
        }
    }

    /** The finger held back at the top goes to the laptop after all. */
    private fun releaseHeld() {
        val down = held ?: return
        held = null
        press(down)
        down.recycle()
    }

    private fun dropHeld() {
        held?.recycle()
        held = null
        swallowed = false
    }

    /** True when [event] was for the controls, or is not yet the laptop's. */
    private fun takenByTop(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            dropHeld()
            val zone = ui.dp(BarRules.ZONE_DP).toFloat()
            if (chrome.visibility == View.VISIBLE || lens || event.y > zone) return false
            held = MotionEvent.obtain(event)
            return true
        }
        val ended = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
        if (swallowed) {
            if (ended) swallowed = false
            return true
        }
        val down = held ?: return false
        val slop = ViewConfiguration.get(ui.context).scaledTouchSlop.toFloat()
        val swipe = BarRules.swipe(event.x - down.x, event.y - down.y, slop)
        // A cancel here is Android taking the swipe for its own bars: the controls come with them.
        if (action == MotionEvent.ACTION_CANCEL || swipe == BarRules.Swipe.REVEAL) {
            dropHeld()
            swallowed = !ended
            showControls()
            armHide()
            return true
        }
        val long = event.eventTime - down.eventTime >= longPressMs
        val more = action == MotionEvent.ACTION_POINTER_DOWN
        if (action == MotionEvent.ACTION_MOVE && swipe == BarRules.Swipe.WAIT && !long) return true
        if (action == MotionEvent.ACTION_UP || more || action == MotionEvent.ACTION_MOVE) releaseHeld()
        return false
    }

    /** One step of a scroll running out, at most one for each refresh of this screen, and none once it has ended. */
    private fun coastOn() {
        if (touch.coast(SystemClock.uptimeMillis())) pane.postOnAnimation(coast)
    }

    /**
     * Asks the panel to refresh [rate] times a second while the picture is up, or gives the choice back with 0. From
     * Android 11 the surface asks; before it only the window can.
     */
    private fun askScreen(rate: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            val window = (ui.context as? Activity)?.window ?: return
            val asked = window.attributes
            if (asked.preferredRefreshRate == rate.toFloat()) return
            asked.preferredRefreshRate = rate.toFloat()
            window.attributes = asked
            return
        }
        val target = surface ?: return
        if (target.isValid) target.setFrameRate(rate.toFloat(), Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
    }

    private fun surfaceIs(next: Surface?) {
        surface = next
        session?.surface(next)
    }

    /** A note over the picture, which is then not live: nothing is touched and the screen may sleep. */
    private fun show(
        line: Int,
        again: Boolean = false,
    ) {
        live = false
        blocked = false
        askScreen(0)
        endRecording()
        dropHeld()
        panel?.reset()
        main.removeCallbacks(hide)
        showControls()
        pane.removeCallbacks(reasonCheck)
        pane.removeCallbacks(longPress)
        touch.cancel()
        pane.keepScreenOn = false
        soundOff()
        message.text = ui.string(line)
        retry.visibility = if (again) View.VISIBLE else View.GONE
        mirrorInstead.visibility = if (line == R.string.second_no_driver) View.VISIBLE else View.GONE
        // Where no second screen can be, there is no mode to choose.
        val dead = line == R.string.second_no_driver || line == R.string.second_failed
        panel?.button?.visibility = if (dead) View.GONE else View.VISIBLE
        note.animate().cancel()
        note.alpha = 1f
        note.visibility = View.VISIBLE
        delay.visibility = View.GONE
    }

    /** Laptop only has no picture: a short note stands where it was. */
    private fun laptopOnly(only: Boolean) {
        val words = ui.string(R.string.second_laptop_only)
        if (only) {
            message.text = words
            retry.visibility = View.GONE
            note.animate().cancel()
            note.alpha = 1f
            note.visibility = View.VISIBLE
            armHide()
        } else if (message.text.toString() == words.toString()) {
            note.visibility = View.GONE
        }
    }

    /** A permission prompt on the laptop, or else its lock: the picture comes back by itself from either. */
    private fun showBlocked() {
        show(blockedLine())
        blocked = true
    }

    private fun blockedLine(): Int =
        if (reason() == UnavailableReason.ASKING) R.string.display_asking else R.string.display_locked

    /** With no view to show, the line that the laptop's screen is switched off, or nothing at all. */
    private fun sayScreenOff() {
        val line = screenOff().takeUnless { lens }
        message.text = line.orEmpty()
        retry.visibility = View.GONE
        mirrorInstead.visibility = View.GONE
        note.visibility = if (line == null) View.GONE else View.VISIBLE
    }

    /** The laptop named its reasons again. */
    fun reasonChanged() {
        if (!second && connect == null && wanted) sayScreenOff()
        if (blocked) message.text = ui.string(blockedLine())
    }

    /** The laptop failed: its own reason for not sending its screen says more than "lost", once it has named one. */
    private fun failed() {
        if (mirrored && !lens) return
        show(R.string.display_lost, again = true)
        // The laptop's named reason is about its screen.
        if (lens) return
        reasonTries = REASON_TRIES
        sayWhy()
    }

    private fun sayWhy() {
        val why = reason()
        if (why != null) {
            show(reasonText(why), again = true)
        } else if (--reasonTries > 0) {
            pane.postDelayed(reasonCheck, REASON_EVERY_MS)
        }
    }

    /** While this phone is being sent the laptop is not watched, or each would film the other. */
    private fun quiet() {
        // Only the screen would film itself: the camera is watched whatever the phone shows.
        if (connect == null || lens) return
        if (ShareService.running) {
            mirrored = true
            stop()
            show(R.string.display_sharing)
        } else if (mirrored) {
            show(if (second) R.string.controls_second else R.string.controls_mirror, again = true)
        }
    }

    private fun shown() {
        // Said before the surface went, and arriving after: there is no picture to uncover.
        if (surface == null) return
        live = true
        if (!lens) askScreen(session?.asked ?: 0)
        pane.keepScreenOn = true
        uncover()
    }

    /** The picture comes through the note rather than cutting to it. */
    private fun uncover() {
        if (note.visibility != View.VISIBLE || !Motion.enabled()) {
            note.visibility = View.GONE
            armHide()
            return
        }
        note
            .animate()
            .alpha(0f)
            .setDuration(Motion.ms(Motion.REVEAL))
            .withEndAction {
                note.visibility = View.GONE
                note.alpha = 1f
                armHide()
            }.start()
    }

    private fun size(
        width: Int,
        height: Int,
    ) {
        // A CONFIG of the same size is a new rate only, and stops no gesture.
        if (width != frameWidth || height != frameHeight) touch.cancel()
        frameWidth = width
        frameHeight = height
        fit()
    }

    private fun fit() {
        val box = Letterbox.fit(pane.width.toFloat(), pane.height.toFloat(), frameWidth, frameHeight)
        touch.box = box
        if (box == null) return
        val params = picture.layoutParams
        val width = box.width.toInt()
        val height = box.height.toInt()
        if (params.width == width && params.height == height) return
        params.width = width
        params.height = height
        picture.layoutParams = params
    }

    private fun touched(event: MotionEvent) {
        if (live && takenByTop(event)) return
        press(event)
    }

    private fun press(event: MotionEvent) {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_CANCEL) {
            pane.removeCallbacks(longPress)
            pane.removeCallbacks(coast)
            touch.cancel()
        }
        // Nothing to point at in a camera picture.
        if (!live || lens) return
        // Moves as the panel reports them, not held back for this screen's next refresh.
        if (action == MotionEvent.ACTION_DOWN) pane.requestUnbufferedDispatch(event)
        val at = event.actionIndex
        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                touch.down(event.getPointerId(at), event.getX(at), event.getY(at), SystemClock.uptimeMillis())
                if (action == MotionEvent.ACTION_DOWN) pane.postDelayed(longPress, longPressMs)
            }

            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    touch.move(event.getPointerId(i), event.getX(i), event.getY(i), event.eventTime)
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (action == MotionEvent.ACTION_UP) pane.removeCallbacks(longPress)
                touch.up(event.getPointerId(at), event.getX(at), event.getY(at), SystemClock.uptimeMillis())
                if (touch.coasting) {
                    pane.removeCallbacks(coast)
                    pane.postOnAnimation(coast)
                }
            }
        }
    }

    /**
     * One viewing, from its socket to its decoder. The reading thread only reads; the decoder and every other write
     * to the socket are the video thread's. What either says to the screen is dropped once this is not [session].
     */
    private inner class Session(
        private val socket: MediaSocket,
        private val filming: Boolean,
    ) {
        private val video = HandlerThread("edgepad-video").apply { start() }
        private val handler = Handler(video.looper)
        private val posted = Semaphore(MAX_POSTED)
        private val configs = NewestWins()
        private val states = NewestWins()
        private val decoder =
            ScreenDecoder(
                handler,
                rate = { asked },
                ack = ::acknowledge,
                askKeyframe = { write(MediaWire.KEYFRAME) },
                onShown = { tell { shown() } },
                onFailed = { unplayable ->
                    ended = true
                    val line = if (unplayable) R.string.display_no_decoder else R.string.display_lost
                    tell { show(line, again = !unplayable) }
                    socket.close()
                },
            )

        /** Where the laptop's sound goes while it is asked for; the reading thread fills it. */
        @Volatile private var playing: SoundPlayer? = null

        /** The last sound record's bytes, read into again while the size stays. */
        private var spare: ByteArray? = null

        /** Set by a STATE that says why the view ends, so the socket closing after it does not replace the reason. */
        @Volatile private var ended = false

        private var delayAt = 0L

        /** The size in the last CONFIG. The reading thread's. */
        private var sized = 0 to 0

        /** The most pictures a second asked of the laptop; 0 for its camera. */
        @Volatile var asked = 0
            private set

        /** The laptop's present step, from its last CONFIG. The reading thread's, as the counting below is. */
        private var step = 0
        private var countedAt = SystemClock.elapsedRealtime()
        private var counted = 0
        private var perSecond = 0

        // Read here, on the main thread; the reading thread only measures it against the decoder.
        private val own = if (filming) null else ui.context.ownRate(Settings(ui.context))

        fun open(first: Surface?) {
            surface(first)
            val metrics = ui.context.resources.displayMetrics
            val long = maxOf(metrics.widthPixels, metrics.heightPixels).coerceIn(VideoConfig.MIN_SIDE, ASK_WIDTH)
            val short = minOf(metrics.widthPixels, metrics.heightPixels).coerceIn(VideoConfig.MIN_SIDE, ASK_HEIGHT)
            // A monitor is the page's own shape and size, held wide or upright; a video's sides are even.
            val width = if (second) side(pane.width) else long
            val height = if (second) side(pane.height) else short
            thread(name = "edgepad-display") { run(width, height) }
        }

        private fun side(length: Int): Int = length.coerceIn(VideoConfig.MIN_SIDE, VideoConfig.MAX_SIDE) and 1.inv()

        fun keyframe() {
            handler.post { write(MediaWire.KEYFRAME) }
        }

        /** The user's choice of mode, or Keep. */
        fun mode(choice: Int) {
            handler.post { write(MediaWire.MODE, byteArrayOf(choice.toByte())) }
        }

        private val beat =
            object : Runnable {
                override fun run() {
                    if (ended) return
                    write(MediaWire.ALIVE)
                    handler.postDelayed(this, ALIVE_EVERY_MS)
                }
            }

        private fun acknowledge(seq: Int) {
            val number = ByteBuffer.allocate(Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            number.putInt(seq)
            write(MediaWire.ACK, number.array())
        }

        /** Asks the laptop for its sound, to [into], or with null to stop. */
        fun sound(into: SoundPlayer?) {
            playing = into
            handler.post { write(MediaWire.SOUND, byteArrayOf(if (into == null) 0 else 1)) }
        }

        fun surface(next: Surface?) {
            handler.post { decoder.surface(next) }
        }

        /** The user leaves the second screen: Laptop only takes the monitor away at once, then the socket closes. */
        fun leave() {
            ended = true
            handler.post {
                write(MediaWire.MODE, byteArrayOf(MediaWire.MODE_LAPTOP_ONLY.toByte()))
                close()
            }
        }

        fun close() {
            ended = true
            socket.close()
            handler.post { decoder.release() }
            video.quitSafely()
        }

        private fun tell(block: () -> Unit) {
            main.post { if (session === this) block() }
        }

        private fun write(
            type: Int,
            payload: ByteArray = ByteArray(0),
        ) {
            try {
                socket.send(type, payload)
            } catch (e: IOException) {
                // Broken: closing ends the read, which says so.
                socket.close()
            }
        }

        private fun run(
            width: Int,
            height: Int,
        ) {
            if (ScreenDecoder.hardwareAvc == null) {
                tell { show(R.string.display_no_decoder) }
                return
            }
            try {
                if (socket.open()) {
                    val request = ByteBuffer.allocate(2 * Short.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
                    request.putShort(width.toShort())
                    request.putShort(height.toShort())
                    socket.send(MediaWire.REQUEST, request.array())
                    if (second) handler.post(beat)
                    own?.let { limit ->
                        asked = supportedRate(limit.max) { ScreenDecoder.keepsUp(width, height, it) }
                        val fixed = if (limit.fixed) 1 else 0
                        socket.send(MediaWire.RATE, byteArrayOf(asked.toByte(), fixed.toByte()))
                    }
                    while (true) take(socket.read(fromSink = false, spare = spare))
                }
            } catch (e: IOException) {
                // The end of the view, however it came: the note below says so.
                socket.close()
            }
            // Through the video thread, so a "shown" it said earlier cannot land on top of this note.
            if (!ended) {
                handler.post {
                    decoder.block(true)
                    tell { show(R.string.display_lost, again = true) }
                }
            }
        }

        /** Room for one more message to the video thread; a source that floods it is left waiting. */
        private fun room() {
            if (!posted.tryAcquire(POSTED_WAIT_S, TimeUnit.SECONDS)) throw IOException("The decoder stopped")
        }

        private fun take(record: MediaWire.Record) {
            val payload = record.payload
            val bytes = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
            when (record.type) {
                MediaWire.CONFIG -> {
                    val config = VideoConfig.parse(payload) ?: throw IOException("Bad video size")
                    // A file has one size: what is recorded ends before the first picture of another.
                    if (filming && sized.first != 0 && config.width to config.height != sized.first to sized.second) {
                        recording?.end()
                        tell { endRecording() }
                    }
                    sized = config.width to config.height
                    step = config.fps
                    room()
                    val newest = configs.arrived()
                    handler.post {
                        if (newest()) {
                            decoder.config(config.width, config.height)
                            tell { size(config.width, config.height) }
                        }
                        posted.release()
                    }
                }

                MediaWire.FRAME -> {
                    val seq = bytes.int
                    val key = bytes.get().toInt() and 1 != 0
                    readDelay(bytes.short.toInt() and U16)
                    // Every frame as it came, whether or not the decoder keeps up with it.
                    val us = SystemClock.elapsedRealtimeNanos() / MICROS
                    if (filming && recording?.frame(payload, ScreenDecoder.VIDEO_AT, key, us) == false) {
                        tell { endRecording() }
                    }
                    room()
                    val next = LatestFrame.Picture(seq, key, payload)
                    handler.post {
                        decoder.offer(next)
                        posted.release()
                    }
                }

                MediaWire.MODE -> {
                    val mode = payload[0].toInt()
                    val flags = payload[1].toInt()
                    val only = mode == MediaWire.MODE_LAPTOP_ONLY
                    if (flags and MediaWire.MODE_NO_DRIVER != 0) {
                        // The laptop's last word: nothing is shared, and the page says why.
                        ended = true
                        tell { show(R.string.second_no_driver) }
                        socket.close()
                        return
                    }
                    // On the video thread, so no picture from before can uncover the note.
                    handler.post {
                        decoder.block(only)
                        tell {
                            panel?.mode(mode, flags)
                            laptopOnly(only)
                        }
                    }
                }

                // The laptop's screen and camera take no input, so it has no say about it here.
                MediaWire.CONTROL -> {
                    throw IOException("Not a phone screen record")
                }

                MediaWire.STATE -> {
                    state(payload[0].toInt())
                }

                MediaWire.SOUND -> {
                    val offered = payload[0].toInt() == 1
                    // A camera never has sound.
                    if (!filming) tell { announced(offered) }
                }

                // One still on its way after the sound was switched off goes nowhere.
                MediaWire.AUDIO -> {
                    spare = payload
                    playing?.offer(payload)
                }
            }
        }

        private fun readDelay(ms: Int) {
            val now = SystemClock.elapsedRealtime()
            if (ms == UNKNOWN_DELAY || now - delayAt < DELAY_EVERY_MS) return
            delayAt = now
            if (now - countedAt >= COUNT_EVERY_MS) {
                val drawn = decoder.drawn
                perSecond = ((drawn - counted) * COUNT_EVERY_MS / (now - countedAt)).toInt()
                counted = drawn
                countedAt = now
            }
            val pictures = perSecond
            val of = step
            tell {
                delay.text = ui.string(R.string.display_readout, ms, pictures, of)
                delay.visibility = if (live) View.VISIBLE else View.GONE
            }
        }

        private fun state(code: Int) {
            // Live again says nothing: the note from before stays until a new picture is drawn.
            val line = stateLine(code, filming, cameraNamed, second)
            // Locked passes by itself. The rest are the laptop's last word, a failure among them, which offers Try again.
            if (isLastWord(code, filming)) ended = true
            room()
            val newest = states.arrived(always = line != null)
            // Drawing is blocked first and the note said from there, so no "shown" from before can uncover it.
            handler.post {
                if (newest()) {
                    decoder.block(line != null)
                    if (code == MediaWire.STATE_STOPPED && !filming) {
                        tell {
                            heldBack.set(true)
                            show(R.string.display_stopped, again = true)
                        }
                    } else if (code == MediaWire.STATE_FAILED && !second) {
                        tell { failed() }
                    } else if (code == MediaWire.STATE_BLOCKED) {
                        tell { showBlocked() }
                    } else if (line != null) {
                        // A camera can be switched on, freed or plugged in meanwhile, so it offers Try again too.
                        val again =
                            line == R.string.display_lost || line == R.string.second_failed ||
                                (filming && worthRetrying(code))
                        tell {
                            if (code == MediaWire.STATE_STOPPED && filming) cameraStopped = line
                            show(line, again = again)
                        }
                    }
                }
                posted.release()
            }
        }
    }

    /** The picture's frame, taking the touches on it. */
    private class TouchPane(
        context: Context,
    ) : FrameLayout(context) {
        var onTouch: ((MotionEvent) -> Unit)? = null

        override fun onTouchEvent(event: MotionEvent): Boolean {
            onTouch?.invoke(event)
            if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
            return true
        }

        override fun performClick(): Boolean = super.performClick()
    }
}
