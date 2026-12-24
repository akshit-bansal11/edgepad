package me.akshitbansal.edgepad.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.view.Gravity
import android.view.OrientationEventListener
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.ThemeColours
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.media.MediaSocket
import me.akshitbansal.edgepad.protocol.MediaWire
import me.akshitbansal.edgepad.video.CameraSource
import me.akshitbansal.edgepad.video.turnFor

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val BACKING = 0xB3000000.toInt()
private const val QUARTER = 90

/**
 * This phone's camera in the laptop's window, with a preview of what is sent. [connect] makes the media socket,
 * unopened, or null when there is no network link to open it beside, and [alive] says whether that link still stands.
 * Nothing exists before [start] or after [stop]: the camera, the encoder, the socket and their threads all belong to
 * one [CameraSource]. A note lies over the preview whenever nothing is being sent.
 */
class WebcamScreen(
    private val ui: Ui,
    private val connect: () -> MediaSocket?,
    private val alive: () -> Boolean,
    private val askPermission: () -> Unit,
    openSettings: () -> Unit,
    onBack: () -> Unit,
) {
    private var source: CameraSource? = null
    private var surface: Surface? = null
    private var front = true
    private var asked = false

    /** The laptop had the last word, or this phone cannot: nothing starts again by itself. */
    private var finished = false

    private var turn = 0

    private val turns =
        object : OrientationEventListener(ui.context) {
            override fun onOrientationChanged(orientation: Int) {
                turn = turnFor(orientation, turn)
                source?.turned(turn)
            }
        }

    private val picture = SurfaceView(ui.context)

    private val message =
        ui.text("", Type.LABEL, ThemeColours.DARK_INK).apply {
            gravity = Gravity.CENTER
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
    private val retry =
        ui.button(ui.string(R.string.retry_now), Ui.Style.FILLED) {
            finished = false
            stop()
            start()
        }
    private val settings = ui.button(ui.string(R.string.open_app_settings), Ui.Style.FILLED) { openSettings() }
    private val note =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            val side = ui.dp(Space.XL)
            setPadding(side, side, side, side)
            addView(message, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(retry, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = ui.dp(Space.L) })
            addView(settings, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = ui.dp(Space.L) })
        }

    val view: View =
        FrameLayout(ui.context).apply {
            setBackgroundColor(Color.BLACK)
            // The button has a strip of its own under the preview, so it covers none of what is sent.
            val strip = ui.dp(Space.BUTTON + 2 * Space.S)
            addView(picture, FrameLayout.LayoutParams(MATCH, MATCH).apply { bottomMargin = strip })
            addView(note, FrameLayout.LayoutParams(MATCH, MATCH).apply { bottomMargin = strip })
            val other =
                ui.button(ui.string(R.string.webcam_switch), Ui.Style.FILLED) {
                    front = !front
                    source?.switchCamera()
                }
            val under = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            under.bottomMargin = ui.dp(Space.S)
            addView(other, under)
            val name = ui.string(R.string.back_to_surface)
            val back = ui.icon(Glyph.Shape.CHEVRON_LEFT, name, ThemeColours.DARK_ACCENT, onBack)
            back.background = ui.rounded(BACKING, Space.CARD_RADIUS)
            val corner = ui.dp(Space.S)
            addView(
                back,
                FrameLayout.LayoutParams(ui.dp(Space.TOUCH), ui.dp(Space.TOUCH), Gravity.TOP or Gravity.START).apply {
                    setMargins(corner, corner, corner, corner)
                },
            )
            addOnAttachStateChangeListener(
                object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) = Unit

                    override fun onViewDetachedFromWindow(v: View) = stop()
                },
            )
            ui.padToBars(this)
        }

    init {
        picture.contentDescription = ui.string(R.string.webcam_preview)
        show(R.string.display_connecting)
        picture.holder.addCallback(
            object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) {
                    surface = holder.surface
                    start()
                }

                override fun surfaceChanged(
                    holder: SurfaceHolder,
                    format: Int,
                    width: Int,
                    height: Int,
                ) = Unit

                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    surface = null
                    stop()
                }
            },
        )
    }

    /** Starts sending, if it may and is not already; does nothing before there is a surface to preview on. */
    fun start() {
        if (finished) return
        if (ui.context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            show(R.string.webcam_no_permission, grant = true)
            if (!asked) {
                asked = true
                askPermission()
            }
            return
        }
        val preview = surface ?: return
        if (source != null) return
        show(R.string.display_connecting)
        val socket = connect()
        if (socket == null) {
            show(R.string.display_lost, again = true)
            return
        }
        val held = picture.display?.rotation ?: Surface.ROTATION_0
        val shown = held * QUARTER
        turn = shown
        turns.enable()
        source =
            CameraSource(
                ui.context.applicationContext,
                socket,
                preview,
                front,
                shown,
                turn,
                alive,
                onLive = {
                    note.visibility = View.GONE
                    picture.keepScreenOn = true
                },
                onOver = ::over,
            ).also { it.open() }
    }

    /** Stops the camera and lets everything go. */
    fun stop() {
        turns.disable()
        picture.keepScreenOn = false
        source?.end(MediaWire.STATE_STOPPED)
        source = null
    }

    private fun over(line: Int?) {
        stop()
        // What the laptop said, and what this phone cannot do, stay said until the person asks again.
        finished = true
        show(line ?: R.string.display_lost, again = line != R.string.webcam_no_encoder)
    }

    private fun show(
        line: Int,
        again: Boolean = false,
        grant: Boolean = false,
    ) {
        message.text = ui.string(line)
        retry.visibility = if (again) View.VISIBLE else View.GONE
        settings.visibility = if (grant) View.VISIBLE else View.GONE
        note.visibility = View.VISIBLE
    }
}
