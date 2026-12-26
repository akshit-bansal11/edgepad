package me.akshitbansal.edgepad.video

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.OrientationEventListener
import android.view.Surface
import me.akshitbansal.edgepad.link.media.MediaSocket
import me.akshitbansal.edgepad.protocol.MediaWire

private const val QUARTER = 90

/**
 * The one camera being sent, for the Webcam page and for a laptop that asked: starting one ends the other. Nothing
 * exists, and no sensor is listened to, while none is. Main thread only.
 */
object PhoneCamera {
    class Session internal constructor(
        context: Context,
        socket: MediaSocket,
        preview: Surface?,
        front: Boolean,
        alive: () -> Boolean,
        onLive: () -> Unit,
        private val ended: (Int?) -> Unit,
        mayOpen: () -> Boolean,
    ) {
        private var turn = held(context)

        private val source = CameraSource(context, socket, preview, front, turn, alive, onLive, ::over, mayOpen)

        // The picture stands up as the phone is held, whatever any page does.
        private val turns =
            object : OrientationEventListener(context) {
                override fun onOrientationChanged(orientation: Int) {
                    turn = turnFor(orientation, turn)
                    source.turned(turn)
                }
            }

        internal fun open() {
            turns.enable()
            source.open()
        }

        fun switchCamera() = source.switchCamera()

        fun stop() {
            if (current === this) current = null
            turns.disable()
            source.end(MediaWire.STATE_STOPPED)
        }

        /** Over by itself, or because another start took the camera. */
        internal fun over(line: Int?) {
            stop()
            ended(line)
        }

        private fun held(context: Context): Int {
            val screen = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            return (screen?.rotation ?: Surface.ROTATION_0) * QUARTER
        }
    }

    private var current: Session? = null

    fun start(
        app: Context,
        socket: MediaSocket,
        preview: Surface?,
        front: Boolean,
        alive: () -> Boolean,
        onLive: () -> Unit,
        onOver: (Int?) -> Unit,
        mayOpen: () -> Boolean = { true },
    ): Session {
        current?.over(null)
        val next = Session(app, socket, preview, front, alive, onLive, onOver, mayOpen)
        current = next
        next.open()
        return next
    }
}
