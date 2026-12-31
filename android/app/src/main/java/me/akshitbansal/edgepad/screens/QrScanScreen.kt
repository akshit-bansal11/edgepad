package me.akshitbansal.edgepad.screens

import android.app.Dialog
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.link.net.QrText
import me.akshitbansal.edgepad.video.Consent
import me.akshitbansal.edgepad.video.Consents
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Where the four corner marks of the scanner sit, as a pure function of the preview's size. */
internal object Viewfinder {
    class Box(
        val left: Int,
        val top: Int,
        val side: Int,
    )

    /** A square of [SIDE_PERCENT] of the shorter side, centred in a [width] by [height] area. */
    fun box(
        width: Int,
        height: Int,
    ): Box {
        val side = minOf(width, height) * SIDE_PERCENT / PERCENT
        return Box((width - side) / 2, (height - side) / 2, side)
    }

    /** How long each corner mark's arms run along the square's sides. */
    fun arm(side: Int): Int = side * ARM_PERCENT / PERCENT

    private const val SIDE_PERCENT = 68
    private const val ARM_PERCENT = 16
    private const val PERCENT = 100
}

/**
 * Scan QR: a full-screen page over Devices with the camera's picture, four corner marks and a way back to typing the
 * code. The camera is bound when [show] opens it and unbound whenever it closes, by back, by Type a code, by the
 * activity pausing ([close]) or by a code being read. The first frame that holds a code this version reads ends the
 * scan with [onCode]; frames that hold nothing or something else are dropped without a word, and nothing the camera
 * read is ever written to a log.
 *
 * The activity is not a lifecycle owner, so a small one stands in: started when the camera binds, destroyed when the
 * page closes, which is what unbinds the camera.
 */
class QrScanScreen(
    private val ui: Ui,
    private val onCode: (QrText) -> Unit,
) {
    private var dialog: Dialog? = null
    private var executor: ExecutorService? = null
    private var provider: ProcessCameraProvider? = null
    private var owner: ScanLifecycle? = null
    private val found = AtomicBoolean(false)

    // One frame's brightness plane, reused while the camera keeps the same size: analysis runs on one thread.
    private var luma = ByteArray(0)

    val isOpen: Boolean get() = dialog?.isShowing == true

    fun show() {
        if (isOpen) return
        found.set(false)
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val preview =
            PreviewView(ui.context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        val camera =
            FrameLayout(ui.context).apply {
                addView(preview, FrameLayout.LayoutParams(match, match))
                addView(marks(), FrameLayout.LayoutParams(match, match))
            }
        val typeIt =
            ui.button(ui.string(R.string.type_a_code), Ui.Style.QUIET) { close() }.apply {
                val params = LinearLayout.LayoutParams(wrap, wrap)
                params.gravity = Gravity.CENTER_HORIZONTAL
                params.topMargin = ui.dp(Space.S)
                params.bottomMargin = ui.dp(Space.S)
                layoutParams = params
            }
        val root =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(ui.palette.background)
                addView(ui.bar(ui.string(R.string.scan_qr), onBack = { close() }))
                addView(camera, LinearLayout.LayoutParams(match, 0, 1f))
                addView(typeIt)
            }
        ui.padToBars(root)
        val window =
            Dialog(ui.context, R.style.Theme_Edgepad).apply {
                setContentView(root)
                setOnDismissListener { stop() }
            }
        dialog = window
        window.show()
        Consents.guard(window, Consent.QR)
        window.window?.setLayout(match, match)
        start(preview, root)
    }

    /** Closes the page and with it the camera. */
    fun close() {
        dialog?.dismiss()
    }

    private fun marks(): View {
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = ui.dp(MARK_DP).toFloat()
                strokeCap = Paint.Cap.ROUND
            }
        return object : View(ui.context) {
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val box = Viewfinder.box(width, height)
                val arm = Viewfinder.arm(box.side).toFloat()
                val round = arm / 2
                val left = box.left.toFloat()
                val top = box.top.toFloat()
                val right = left + box.side
                val bottom = top + box.side
                corner(canvas, paint, left, top, 1f, 1f, arm, round)
                corner(canvas, paint, right, top, -1f, 1f, arm, round)
                corner(canvas, paint, left, bottom, 1f, -1f, arm, round)
                corner(canvas, paint, right, bottom, -1f, -1f, arm, round)
            }
        }
    }

    /** One mark: a corner at ([x], [y]) with its two arms running towards ([dx], [dy]), the bend itself rounded. */
    private fun corner(
        canvas: Canvas,
        paint: Paint,
        x: Float,
        y: Float,
        dx: Float,
        dy: Float,
        arm: Float,
        round: Float,
    ) {
        val path =
            Path().apply {
                moveTo(x, y + dy * arm)
                lineTo(x, y + dy * round)
                quadTo(x, y, x + dx * round, y)
                lineTo(x + dx * arm, y)
            }
        canvas.drawPath(path, paint)
    }

    private fun start(
        preview: PreviewView,
        anchor: View,
    ) {
        val stand = ScanLifecycle()
        owner = stand
        val pool = Executors.newSingleThreadExecutor()
        executor = pool
        val reader = QRCodeReader()
        val future = ProcessCameraProvider.getInstance(ui.context)
        future.addListener(
            {
                if (owner !== stand) return@addListener
                try {
                    val camera = future.get()
                    provider = camera
                    val picture = Preview.Builder().build().apply { setSurfaceProvider(preview.surfaceProvider) }
                    val frames =
                        ImageAnalysis
                            .Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .apply { setAnalyzer(pool) { image -> analyse(image, reader, anchor) } }
                    stand.run(Lifecycle.State.STARTED)
                    camera.bindToLifecycle(stand, CameraSelector.DEFAULT_BACK_CAMERA, picture, frames)
                } catch (e: ExecutionException) {
                    // The camera cannot be had: the page goes, and Devices with its typed code is what is left.
                    failed()
                } catch (e: IllegalArgumentException) {
                    // No back camera to bind.
                    failed()
                } catch (e: IllegalStateException) {
                    failed()
                }
            },
            ui.context.mainExecutor,
        )
    }

    private fun failed() {
        Toast.makeText(ui.context, R.string.scan_camera_failed, Toast.LENGTH_LONG).show()
        close()
    }

    private fun stop() {
        found.set(true)
        owner?.run(Lifecycle.State.DESTROYED)
        owner = null
        provider?.unbindAll()
        provider = null
        executor?.shutdown()
        executor = null
        dialog = null
    }

    private fun analyse(
        image: ImageProxy,
        reader: QRCodeReader,
        anchor: View,
    ) {
        try {
            if (found.get()) return
            val code = decode(image, reader)?.let { QrText.read(it) } ?: return
            if (found.compareAndSet(false, true)) {
                anchor.post {
                    close()
                    onCode(code)
                }
            }
        } finally {
            image.close()
        }
    }

    /** The text of the QR code in the picture's brightness plane, or null when there is none to read. */
    private fun decode(
        image: ImageProxy,
        reader: QRCodeReader,
    ): String? {
        val plane = image.planes[0]
        val size = plane.buffer.remaining()
        if (luma.size != size) luma = ByteArray(size)
        plane.buffer.get(luma)
        val source =
            PlanarYUVLuminanceSource(luma, plane.rowStride, image.height, 0, 0, image.width, image.height, false)
        return try {
            reader.decode(BinaryBitmap(HybridBinarizer(source))).text
        } catch (e: ReaderException) {
            null
        } finally {
            reader.reset()
        }
    }

    /** What CameraX binds to: the stand-in lifecycle of one open of the scanner. */
    private class ScanLifecycle : LifecycleOwner {
        private val registry = LifecycleRegistry(this)

        override val lifecycle: Lifecycle get() = registry

        fun run(state: Lifecycle.State) {
            registry.currentState = state
        }
    }

    private companion object {
        const val MARK_DP = 3f
    }
}
