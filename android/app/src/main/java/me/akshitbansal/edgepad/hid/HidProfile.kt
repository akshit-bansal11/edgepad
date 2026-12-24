package me.akshitbansal.edgepad.hid

import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.surface.TrackpadRecognizer
import java.util.concurrent.Executors

/**
 * The phone as one host's Bluetooth keyboard and mouse, for as long as the page that made it is open. Separate from
 * the Edgepad link: no laptop app is involved, and nothing here outlives [close], which unregisters the app and lets
 * go of the profile so nothing keeps running once the page is left.
 *
 * One host at a time. The first to connect is the host; any other that connects meanwhile is disconnected at once.
 * Reports go only to the host, and only while it is connected and this is open.
 */
class HidProfile(
    private val port: Port,
    private val onHost: (String?) -> Unit,
) {
    /** The platform's HID device profile, narrowed to what this uses so a test can stand in for it. */
    interface Port {
        /** Registers the keyboard and mouse with the system; the answer comes to [events]. False if it was refused. */
        fun register(events: Events): Boolean

        fun connect(host: String)

        fun disconnect(host: String)

        fun send(
            host: String,
            id: Int,
            report: ByteArray,
        )

        /** The host's name as Bluetooth knows it, or null. */
        fun name(host: String): String?

        fun unregister()

        fun close()
    }

    /** What the system says back, on the main thread. Hosts are Bluetooth addresses. */
    interface Events {
        fun onRegistered(registered: Boolean)

        fun onConnection(
            host: String,
            connected: Boolean,
        )
    }

    @Volatile private var host: String? = null

    @Volatile private var closed = false

    // One worker, so texts sent close together are typed whole and in order. Its thread starts with the first text.
    private val typist = Executors.newSingleThreadExecutor { Thread(it, "edgepad-hid-type") }
    private var buttons = 0
    private val dx = AxisCarry()
    private val dy = AxisCarry()
    private val wheel = AxisCarry(TrackpadRecognizer.WHEEL_NOTCH)
    private val pan = AxisCarry(TrackpadRecognizer.WHEEL_NOTCH)

    private val events =
        object : Events {
            override fun onRegistered(registered: Boolean) {
                if (closed) return
                if (!registered) {
                    setHost(null)
                    return
                }
                // Back from the screen going off, the host of a moment ago is asked back rather than paired again.
                if (host == null) lastHost?.let(port::connect)
            }

            override fun onConnection(
                host: String,
                connected: Boolean,
            ) {
                if (closed) return
                val current = this@HidProfile.host
                when {
                    connected && current == null -> setHost(host)
                    connected && current != host -> port.disconnect(host)
                    !connected && current == host -> setHost(null)
                }
            }
        }

    /** False when the system refused the registration outright. */
    fun start(): Boolean = port.register(events)

    fun name(): String? = host?.let(port::name)

    /** False with no host: [type] would drop the text. */
    val hasHost: Boolean get() = host != null

    fun disconnect() {
        host?.let(port::disconnect)
        lastHost = null
    }

    /** A frame from [TrackpadRecognizer]: moves, buttons and scrolls become mouse reports; nothing else does. */
    fun pointer(frame: Frame) {
        when (frame) {
            is Frame.Move -> {
                dx.add(frame.dx)
                dy.add(frame.dy)
            }

            is Frame.PointerButton -> {
                val bit = 1 shl frame.id
                buttons = if (frame.down) buttons or bit else buttons and bit.inv()
            }

            is Frame.Scroll -> {
                pan.add(frame.dx)
                wheel.add(frame.dy)
            }

            else -> {
                return
            }
        }
        // A move too big for one report goes as several. A button change is sent even with nothing to move; a scroll
        // short of a whole notch waits for the rest.
        var due = frame is Frame.PointerButton
        while (true) {
            val x = dx.take()
            val y = dy.take()
            val w = wheel.take()
            val p = pan.take()
            if (!due && x == 0 && y == 0 && w == 0 && p == 0) return
            send(HidReports.MOUSE, HidReports.mouse(buttons, x, y, w, p))
            due = false
        }
    }

    /** One press and release of a media key. */
    fun media(usage: Int) {
        send(HidReports.CONSUMER, HidReports.consumer(usage))
        send(HidReports.CONSUMER, HidReports.consumer(0))
    }

    /**
     * Types [text] on the host, key by key on one worker thread paced at [KEY_MS], and returns how many characters
     * a US keyboard cannot type, which are skipped. Stops at once if the page closes or the host goes.
     */
    fun type(text: String): Int {
        val strokes = text.codePoints().toArray().map(HidReports::strokeOf)
        val keys = strokes.filterNotNull().mapNotNull { s -> HidReports.usageOf(s.code)?.let { it to s.shift } }
        // The host typing started on: a different host connecting mid-text gets none of the rest.
        val target = host
        if (keys.isNotEmpty() && target != null) {
            typist.execute {
                for ((usage, shift) in keys) {
                    if (closed || host != target) break
                    send(HidReports.KEYBOARD, HidReports.keyDown(usage, shift), target)
                    Thread.sleep(KEY_MS)
                    send(HidReports.KEYBOARD, HidReports.keysUp(), target)
                    Thread.sleep(KEY_MS)
                }
            }
        }
        return strokes.count { it == null }
    }

    /** Unregisters and lets go of the profile. Nothing is sent after. */
    fun close() {
        if (closed) return
        closed = true
        host = null
        typist.shutdown()
        port.unregister()
        port.close()
    }

    private fun send(
        id: Int,
        report: ByteArray,
        target: String? = null,
    ) {
        val to = host ?: return
        if (!closed && (target == null || to == target)) port.send(to, id, report)
    }

    private fun setHost(value: String?) {
        host = value
        if (value != null) lastHost = value
        onHost(value)
    }

    private companion object {
        /** Each key's hold and the gap after it: slow enough that no host drops a key, quick enough to watch. */
        const val KEY_MS = 8L

        /** The host this process last served, in memory only; Disconnect forgets it. */
        @Volatile var lastHost: String? = null
    }
}
