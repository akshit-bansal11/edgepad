package me.akshitbansal.edgepad.video

import android.app.KeyguardManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.opengl.EGLSurface
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.link.media.MediaSocket
import me.akshitbansal.edgepad.protocol.MediaWire
import java.util.concurrent.ExecutionException

private const val TAG = "CameraSource"
private const val LONG_EDGE = 1280
private const val SHORT_EDGE = 720

/** Looked at twice a second, so that a call or a lost link ends the camera within one. */
private const val TICK_MS = 500L
private const val TICKS_A_MINUTE = 120

/** This many looks without a new picture, three seconds: the camera has gone to someone else or never came. */
private const val SILENT_TICKS = 6
private const val QUARTER = 90

/**
 * This phone's camera, sent to one laptop: the camera, the GPU that turns its picture upright, and [MediaSender]. It
 * lasts from [open] to the first of [end], a call, a lock, a lost link or the camera going away. The same picture that
 * is sent is drawn on [preview]. No microphone, nothing recorded, nothing kept.
 *
 * [alive] says on the main thread whether the link still stands. [onLive] and [onOver] are told on the main thread;
 * [onOver] carries the words for the person, or null when the laptop just went.
 */
class CameraSource(
    private val context: Context,
    socket: MediaSocket,
    /** Where the person sees the picture, or null when nothing shows it. */
    private val preview: Surface?,
    private var front: Boolean,
    @Volatile private var turn: Int,
    private val alive: () -> Boolean,
    private val onLive: () -> Unit,
    private val onOver: (Int?) -> Unit,
    /** Asked on the main thread right before the camera first opens. */
    private val mayOpen: () -> Boolean,
) : MediaSender(
        socket,
        context.getSystemService(KeyguardManager::class.java),
        "edgepad-camera",
        R.string.webcam_unavailable,
        R.string.webcam_no_encoder,
        endsOnLock = false,
    ) {
    // The worker's.
    private var gl: CameraGl? = null
    private var onScreen: EGLSurface? = null
    private var toEncoder: EGLSurface? = null
    private var width = LONG_EDGE
    private var height = SHORT_EDGE

    // As nearly every phone has it; corrected once the camera says.
    private var sensor = 90
    private var facingFront = front

    /** How the page is turned, which a flip from one landscape to the other changes without a word. */
    @Volatile private var previewTurn = pageTurn()

    @Volatile private var pictures = 0

    /** Pictures not encoded because three were still on their way. */
    @Volatile private var skipped = 0
    private var ticks = 0

    // The main thread's.
    private var provider: ProcessCameraProvider? = null
    private var use: Preview? = null
    private var owner: Stand? = null
    private var seen = 0
    private var silent = 0
    private var done = false

    private val tick =
        object : Runnable {
            override fun run() {
                val mode = context.getSystemService(AudioManager::class.java)?.mode
                val now = pictures
                previewTurn = pageTurn()
                if (++ticks % TICKS_A_MINUTE == 0) count()
                silent = if (now == seen && owner != null) silent + 1 else 0
                seen = now
                when {
                    mode != null && mode != AudioManager.MODE_NORMAL -> {
                        over(MediaWire.STATE_STOPPED, R.string.webcam_call)
                    }

                    !alive() -> {
                        over(null, null)
                    }

                    silent >= SILENT_TICKS -> {
                        over(MediaWire.STATE_FAILED, R.string.webcam_unavailable)
                    }

                    else -> {
                        beat()
                        main.postDelayed(this, TICK_MS)
                    }
                }
            }
        }

    fun open() {
        main.postDelayed(tick, TICK_MS)
        start()
    }

    /** The camera stops here and now, whatever state the socket is in. */
    override fun end(state: Int?) {
        if (ended) return
        done = true
        main.removeCallbacks(tick)
        count()
        closeCamera()
        super.end(state)
    }

    // Where pictures get lost, in numbers alone.
    private fun count() {
        val dropped = skipped + encoded - sent
        Log.i(TAG, "Pictures: $pictures from the camera, $encoded encoded, $sent sent, $dropped dropped")
    }

    /** The other camera, on the same socket. */
    fun switchCamera() {
        if (done) return
        front = !front
        val next = front
        // Nothing has been asked for yet: the camera opens as whichever it is by then.
        val open = owner != null
        closeCamera()
        handler.post { facingFront = next }
        if (open) openCamera()
    }

    /** The phone was turned: the sent picture stands up with it. */
    fun turned(to: Int) {
        if (to == turn) return
        turn = to
        handler.post(::refit)
    }

    override fun over(
        state: Int?,
        line: Int?,
    ) {
        main.post {
            if (done) return@post
            end(state)
            onOver(line)
        }
    }

    override fun sourceSize(): Pair<Int, Int> = uprightSize(width, height, sensor, turn)

    override fun attach(to: ScreenEncoder): Boolean {
        try {
            val made = CameraGl()
            gl = made
            onScreen = preview?.let(made::window)
            toEncoder = made.window(to.surface)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "The picture cannot be drawn", e)
        }
        // A page that cannot show the picture sends none.
        if ((preview != null && onScreen == null) || toEncoder == null) {
            over(MediaWire.STATE_FAILED, R.string.webcam_unavailable)
            return false
        }
        main.post {
            if (done) return@post
            if (!mayOpen()) {
                over(MediaWire.STATE_BLOCKED, null)
                return@post
            }
            openCamera()
            onLive()
        }
        return true
    }

    override fun replace(to: ScreenEncoder) {
        val drawing = gl ?: return
        toEncoder?.let(drawing::endWindow)
        toEncoder = drawing.window(to.surface)
    }

    override fun releaseSource() {
        val drawing = gl ?: return
        onScreen?.let(drawing::endWindow)
        toEncoder?.let(drawing::endWindow)
        drawing.release()
        gl = null
    }

    private fun picture() {
        val drawing = gl ?: return
        if (ended || !drawing.latch()) return
        pictures++
        onScreen?.let {
            val (wide, high) = uprightSize(width, height, sensor, previewTurn)
            drawing.draw(it, previewTurn, facingFront, wide, high)
        }
        // With three on their way the next would be thrown away after encoding, so it is not encoded at all.
        if (window.full) {
            skipped++
            return
        }
        toEncoder?.let {
            val (wide, high) = sourceSize()
            drawing.draw(it, turn, facingFront, wide, high)
        }
    }

    private fun pageTurn(): Int {
        val page = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        return (page?.rotation ?: Surface.ROTATION_0) * QUARTER
    }

    private fun openCamera() {
        val stand = Stand()
        owner = stand
        silent = 0
        val wantFront = front
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener(
            {
                if (owner !== stand) return@addListener
                try {
                    val cameras = future.get()
                    provider = cameras
                    val wide = AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                    val wanted =
                        ResolutionStrategy(
                            Size(LONG_EDGE, SHORT_EDGE),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        )
                    val chosen =
                        ResolutionSelector
                            .Builder()
                            .setAspectRatioStrategy(wide)
                            .setResolutionStrategy(wanted)
                            .build()
                    val shape = Preview.Builder().setResolutionSelector(chosen)
                    val asked = lens(wantFront)
                    // A phone without that camera goes on with the one it has, rather than ending the picture.
                    val found = asked.filter(cameras.availableCameraInfos).isNotEmpty()
                    val selector = if (found) asked else lens(!wantFront)
                    handler.post { facingFront = wantFront == found }
                    // Without it a phone lengthens the exposure in the dark, and sends fewer pictures.
                    val info = selector.filter(cameras.availableCameraInfos).firstOrNull()
                    val offered = info?.supportedFrameRateRanges.orEmpty().map { it.lower to it.upper }
                    steadyRange(offered)?.let { shape.setTargetFrameRate(Range(it.first, it.second)) }
                    val picture = shape.build()
                    use = picture
                    stand.run(Lifecycle.State.STARTED)
                    picture.setSurfaceProvider(context.mainExecutor, ::give)
                    val camera = cameras.bindToLifecycle(stand, selector, picture)
                    val mounted = camera.cameraInfo.sensorRotationDegrees
                    handler.post {
                        sensor = mounted
                        refit()
                    }
                } catch (e: ExecutionException) {
                    unavailable(e)
                } catch (e: IllegalArgumentException) {
                    unavailable(e)
                } catch (e: IllegalStateException) {
                    unavailable(e)
                }
            },
            context.mainExecutor,
        )
    }

    private fun lens(front: Boolean) =
        if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA

    private fun unavailable(cause: Exception) {
        Log.w(TAG, "The camera cannot be had", cause)
        over(MediaWire.STATE_FAILED, R.string.webcam_unavailable)
    }

    /** CameraX asks where to draw; the GPU's thread answers. */
    private fun give(request: SurfaceRequest) {
        val asked = request.resolution
        val posted =
            handler.post {
                val drawing = gl
                if (ended || drawing == null) {
                    request.willNotProvideSurface()
                    return@post
                }
                width = asked.width
                height = asked.height
                val made = drawing.newInput(width, height, handler, ::picture)
                // Released only once CameraX has let go of it, even if that is after the drawing ended.
                request.provideSurface(made.surface, context.mainExecutor) {
                    if (!handler.post { gl?.forget(made) ?: made.close() }) made.close()
                }
                refit()
            }
        if (!posted) request.willNotProvideSurface()
    }

    private fun closeCamera() {
        owner?.run(Lifecycle.State.DESTROYED)
        owner = null
        // Only this camera's use: the QR scanner's are its own.
        use?.let { provider?.unbind(it) }
        use = null
    }

    /** What CameraX binds to: the stand-in lifecycle of one open of the camera. */
    private class Stand : LifecycleOwner {
        private val registry = LifecycleRegistry(this)

        // Closed before CameraX is ready it goes straight to DESTROYED, which only a created one may.
        init {
            registry.currentState = Lifecycle.State.CREATED
        }

        override val lifecycle: Lifecycle get() = registry

        fun run(state: Lifecycle.State) {
            registry.currentState = state
        }
    }
}
