package me.akshitbansal.edgepad.video

import android.app.KeyguardManager
import android.media.MediaFormat
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.link.media.MediaSocket
import me.akshitbansal.edgepad.protocol.MediaWire
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** How long the last STATE may take to leave before the socket is closed under it. */
private const val LAST_WORD_MS = 300L
private const val MAX_POSTED = 16
private const val POSTED_WAIT_S = 5L
private const val MIN_ASKED = 160
private const val MAX_ASKED = 4096
private const val U16 = 0xFFFF
private const val U8 = 0xFF
private const val CONFIG_LENGTH = 5
private const val NANOS_PER_US = 1_000

/** How long without a picture before a screen counts as still. */
private const val STILL_MS = 200L

/**
 * The sending end of one media socket, whatever the pictures come from: the encoder, the socket and two threads. The
 * main thread starts and ends it; the encoder and every write are the worker's. [failedLine] and [noEncoderLine] are
 * what the person is told when the pictures cannot be had.
 */
abstract class MediaSender(
    private val socket: MediaSocket,
    private val keyguard: KeyguardManager?,
    name: String,
    private val failedLine: Int,
    private val noEncoderLine: Int,
    /** A shared screen stops at the lock; a camera already running does not. */
    private val endsOnLock: Boolean = true,
) {
    protected val main = Handler(Looper.getMainLooper())
    private val worker = HandlerThread(name).apply { start() }
    protected val handler = Handler(worker.looper)
    private val posted = Semaphore(MAX_POSTED)
    protected val window = ShareWindow()
    private val rate = ShareRate()

    /** The rate rules of a screen; null for a camera, which keeps one rate and takes no RATE. */
    protected open val flex: FlexRate? = null

    /** This end's own choice and state. On the worker. */
    protected open fun ownLimit(): RateLimit = RateLimit(DEFAULT_RATE, fixed = false)

    // The worker's alone: what the sink asked for, and the step the encoder was built for.
    private var sinkLimit = RateLimit(DEFAULT_RATE, fixed = false)
    private var builtStep = 0
    private var builtBits = 0

    @Volatile protected var ended = false
        private set

    /** Whether a CONFIG has left. */
    @Volatile protected var configured = false
        private set

    @Volatile private var opened = false

    /** Set as soon as the screen goes off or the lock shows: nothing still queued is written after it. */
    @Volatile protected var dark = false

    /** The worker's alone. */
    protected var encoder: ScreenEncoder? = null
        private set

    /** Pictures the encoder gave, and those of them that left: the worker writes, anyone reads. */
    @Volatile protected var encoded = 0
        private set

    @Volatile protected var sent = 0
        private set

    private var builtFor: Pair<Int, Int>? = null
    private val stats = ShareStats()
    private var encodedAt = 0L
    private var maxWidth = 0
    private var maxHeight = 0

    /** The size of the picture as it is now, or null when it cannot be told. */
    protected abstract fun sourceSize(): Pair<Int, Int>?

    /** Starts the pictures into [to]'s surface; false when they cannot be had, having said so. */
    protected abstract fun attach(to: ScreenEncoder): Boolean

    /** Moves the pictures to a new encoder's surface, the old one being released next. */
    protected abstract fun replace(to: ScreenEncoder)

    /** For a source that draws only when something moves: draws once more. */
    protected open fun redraw(to: ScreenEncoder) = Unit

    /** On the worker, before the encoder goes. */
    protected open fun releaseSource() = Unit

    /** The share is over, from any thread: end it, tell the laptop [state] if given and the person [line]. */
    protected abstract fun over(
        state: Int?,
        line: Int?,
    )

    fun start() {
        thread(name = "edgepad-media-read") { read() }
    }

    // Sound, on the worker alone but for the queue.
    private val sounds by lazy { SoundCapture.queue() }
    private var capture: SoundCapture? = null
    private val soundOut = Runnable { sendSound() }
    private val sound =
        SoundSwitch(
            allowed = { soundAllowed() },
            say = { send(MediaWire.SOUND, byteArrayOf(soundWord(it, soundElsewhere()))) },
            start = ::startSound,
            stop = ::stopSound,
        )

    /** Whether this stream's sound may be sent now, or null for a stream that has none. */
    protected open fun soundAllowed(): Boolean? = null

    /** Whether this phone can never capture its sound and the sink can take it over Bluetooth. */
    protected open fun soundElsewhere(): Boolean = false

    /** Starts capturing into [into]; null when it cannot be had. Only asked of a stream that has sound. */
    protected open fun captureSound(
        into: SoundQueue,
        onSound: () -> Unit,
        onFailed: () -> Unit,
    ): SoundCapture? = null

    /** On the worker: sound began or stopped being sent. */
    protected open fun soundSending(on: Boolean) = Unit

    /** What is shared went out of sight, or came back; no sound of it goes meanwhile. From any thread. */
    protected fun soundHidden(on: Boolean) {
        handler.post { if (!ended) sound.hide(on) }
    }

    private fun startSound(): Boolean {
        val onFailed = { handler.post { if (!ended) sound.failed() } }
        capture = captureSound(sounds, { handler.post(soundOut) }, { onFailed() })
        if (capture == null) return false
        soundSending(true)
        return true
    }

    private fun stopSound() {
        capture?.stop()
        capture = null
        while (true) sounds.recycle(sounds.poll() ?: break)
        soundSending(false)
    }

    /** What has been captured and not yet sent, ahead of the next picture. */
    private fun sendSound() {
        if (!sound.running) return
        while (true) {
            val next = sounds.poll() ?: return
            if (stopForLock()) {
                sounds.recycle(next)
                return
            }
            try {
                socket.write(next)
            } catch (e: IOException) {
                socket.close()
            }
            sounds.recycle(next)
        }
    }

    /** Whether this stream takes input from the laptop right now, or null for a stream that never does. */
    protected open fun controlAllowed(): Boolean? = null

    /** One input record from this socket, on the main thread. Only asked of a stream that takes input. */
    protected open fun input(record: MediaWire.Record) = Unit

    /** The volume or brightness to tell the laptop, or null where the stream has no levels. Worker thread. */
    protected open fun level(kind: Int): Int? = null

    /** The laptop's value for one of them, 0 to 100. Worker thread. */
    protected open fun setLevel(
        kind: Int,
        value: Int,
    ) = Unit

    private val toldLevels = IntArray(2) { -1 }

    /** Both levels with [all], else only what has changed since it was last told. */
    private fun tellLevels(all: Boolean) {
        for (kind in MediaWire.LEVEL_VOLUME..MediaWire.LEVEL_BRIGHTNESS) {
            val now = level(kind) ?: return
            if (!all && now == toldLevels[kind]) continue
            toldLevels[kind] = now
            send(MediaWire.LEVEL, byteArrayOf(kind.toByte(), now.toByte()))
        }
    }

    /** Tells the laptop again, after [controlAllowed] changed. The first word follows the first CONFIG. */
    fun sayControl() {
        handler.post { if (!ended && encoder != null) control() }
    }

    private fun control() {
        val allowed = controlAllowed() ?: return
        send(MediaWire.CONTROL, byteArrayOf(if (allowed) 1 else 0))
        tellLevels(all = true)
    }

    /** The worker's part of the once-a-second sign of life. */
    fun beat() {
        handler.post {
            if (ended || encoder == null) return@post
            send(MediaWire.ALIVE)
            sound.announce()
            tellLevels(all = false)
            judge()
            // Asked again while one is still owed: the first asking can land before the picture it was meant for.
            if (window.needsKeyframe) keyframe()
        }
    }

    /**
     * Lets everything go. The socket is closed once [state] has left, or after [LAST_WORD_MS] if the link is
     * stalled. A subclass stops its source before calling this.
     */
    open fun end(state: Int?) {
        if (ended) return
        ended = true
        if (state != null && opened) {
            handler.post {
                send(MediaWire.STATE, byteArrayOf(state.toByte()))
                socket.close()
            }
            main.postDelayed(socket::close, LAST_WORD_MS)
        } else {
            socket.close()
        }
        handler.post {
            sound.end()
            releaseSource()
            encoder?.release()
            encoder = null
        }
        worker.quitSafely()
    }

    /** The picture changed shape: a new encoder of the new size. On the worker. */
    protected fun refit() {
        if (ended) return
        val old = encoder ?: return
        if (sourceSize() == builtFor) return
        rebuild(old, encoderFor() ?: return noEncoder())
    }

    private fun rebuild(
        old: ScreenEncoder,
        next: ScreenEncoder,
    ) {
        encoder = next
        window.restart()
        config(next)
        replace(next)
        old.release()
    }

    /** Once a second: what this end allows now, then how the last second went. */
    private fun judge() {
        val flex = flex ?: return
        pace()
        val now = SystemClock.elapsedRealtime()
        flex.tick(now)
        follow()
        stats.line(now, flex.step, flex.bitsPerSecond, window.delayMs)?.let { Log.i("Edgepad", it) }
    }

    private fun pace() {
        val flex = flex ?: return
        val own = ownLimit()
        flex.limit(minOf(own.max, sinkLimit.max), own.fixed || sinkLimit.fixed, own.hot)
    }

    /** Brings the encoder and the window to what the rules now say. A new step needs a new encoder. */
    private fun follow() {
        val flex = flex ?: return
        val current = encoder ?: return
        if (flex.step != builtStep) {
            // A phone that will not make a second encoder keeps the one it has: a new rate never ends a share.
            rebuild(current, encoderFor() ?: return)
        } else if (flex.bitsPerSecond != builtBits) {
            builtBits = flex.bitsPerSecond
            current.bitRate(builtBits)
        }
    }

    private fun read() {
        try {
            if (!socket.open()) {
                over(null, failedLine)
                return
            }
            opened = true
            // The laptop may refuse before asking for anything, with a STATE alone.
            val first = socket.read(fromSink = true)
            if (first.type == MediaWire.STATE) return refused(first)
            if (first.type != MediaWire.REQUEST) throw IOException("No REQUEST")
            val asked = ByteBuffer.wrap(first.payload).order(ByteOrder.LITTLE_ENDIAN)
            val width = asked.short.toInt() and U16
            val height = asked.short.toInt() and U16
            if (width !in MIN_ASKED..MAX_ASKED || height !in MIN_ASKED..MAX_ASKED) throw IOException("Bad REQUEST")
            handler.post { capture(width, height) }
            while (true) {
                val next = socket.read(fromSink = true)
                if (next.type == MediaWire.STATE) return refused(next)
                if (next.type in MediaWire.POINTER..MediaWire.KEY) hand(next) else take(next)
            }
        } catch (e: IOException) {
            // The laptop closed it, or another phone took its place, or it was closed here.
            socket.close()
            over(null, null)
        }
    }

    /** The laptop's last word: capture ends now, the person is told, and nothing tries again. */
    private fun refused(record: MediaWire.Record) {
        val line =
            when (record.payload[0].toInt()) {
                MediaWire.STATE_STOPPED -> R.string.display_stopped
                MediaWire.STATE_BUSY -> R.string.display_window_busy
                else -> null
            }
        socket.close()
        over(null, line)
    }

    private fun hand(record: MediaWire.Record) {
        if (controlAllowed() == null) throw IOException("No input on this stream")
        if (!posted.tryAcquire(POSTED_WAIT_S, TimeUnit.SECONDS)) throw IOException("The phone stopped taking input")
        main.post {
            input(record)
            posted.release()
        }
    }

    private fun take(record: MediaWire.Record) {
        if (!posted.tryAcquire(POSTED_WAIT_S, TimeUnit.SECONDS)) throw IOException("The encoder stopped")
        val seq =
            if (record.type == MediaWire.ACK) {
                ByteBuffer.wrap(record.payload).order(ByteOrder.LITTLE_ENDIAN).int
            } else {
                null
            }
        val type = record.type
        // A camera's rate is its own.
        if (type == MediaWire.RATE && flex == null) throw IOException("No rate for this stream")
        handler.post {
            if (type == MediaWire.SOUND) {
                if (!dark) sound.want(record.payload[0].toInt() == 1)
            } else if (seq != null) {
                val owed = window.acknowledge(seq, SystemClock.elapsedRealtime())
                if (window.delayMs != ShareWindow.UNKNOWN_DELAY) flex?.acknowledged(window.delayMs)
                if (owed) keyframe()
            } else if (type == MediaWire.RATE) {
                sinkLimit = RateLimit(record.payload[0].toInt() and U8, record.payload[1].toInt() == 1)
                pace()
                follow()
            } else if (type == MediaWire.LEVEL) {
                val kind = record.payload[0].toInt()
                val value = record.payload[1].toInt() and U8
                setLevel(kind, value)
                // What the laptop set is not told back to it; where the phone rounds it, the next beat says so.
                toldLevels[kind] = value
            } else if (type == MediaWire.KEYFRAME) {
                window.restart()
                keyframe()
            }
            posted.release()
        }
    }

    private fun capture(
        width: Int,
        height: Int,
    ) {
        if (ended) return
        maxWidth = width
        maxHeight = height
        // A screen's picture is encoded by now, and leaving it out costs a keyframe: the rules' own number is only a
        // target, and this is the limit.
        if (flex != null) window.size = FlexRate.MAX_IN_FLIGHT
        pace()
        val next = encoderFor() ?: return noEncoder()
        encoder = next
        if (!attach(next)) return
        send(MediaWire.STATE, byteArrayOf(MediaWire.STATE_LIVE.toByte()))
        config(next)
        control()
        sound.announce()
    }

    private fun noEncoder() = over(MediaWire.STATE_NO_ENCODER, noEncoderLine)

    private fun encoderFor(): ScreenEncoder? {
        val source = sourceSize() ?: return null
        builtFor = source
        val (sourceWidth, sourceHeight) = source
        val info = ScreenEncoder.hardwareAvc ?: return null
        val video = info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities ?: return null

        fun at(longSide: Int): ScreenEncoder? {
            val (width, height) =
                shareSize(
                    sourceWidth,
                    sourceHeight,
                    maxWidth,
                    maxHeight,
                    video.widthAlignment,
                    video.heightAlignment,
                    longSide,
                )
            val flex = flex
            builtStep = flex?.step ?: ScreenEncoder.FPS
            builtBits = flex?.bitsPerSecond ?: rate.bitsPerSecond
            val fps =
                if (flex == null) {
                    builtStep
                } else {
                    supportedRate(builtStep) { video.areSizeAndRateSupported(width, height, it.toDouble()) }
                }
            return ScreenEncoder.create(width, height, builtBits, fps, flex != null, handler, ::frame) {
                over(MediaWire.STATE_FAILED, failedLine)
            }
        }
        return at(LONG_SIDE) ?: at(SMALL_LONG_SIDE)
    }

    private fun config(of: ScreenEncoder) {
        val payload = ByteBuffer.allocate(CONFIG_LENGTH).order(ByteOrder.LITTLE_ENDIAN)
        payload.putShort(of.width.toShort())
        payload.putShort(of.height.toShort())
        payload.put(of.fps.toByte())
        send(MediaWire.CONFIG, payload.array())
        configured = true
    }

    private fun keyframe() {
        val current = encoder ?: return
        if (window.full) return
        current.requestKeyframe()
        // Only a still screen needs drawing again: taking the surface away from a moving one makes it stutter.
        if (SystemClock.elapsedRealtime() - encodedAt > STILL_MS) redraw(current)
    }

    private fun frame(
        payload: ByteArray,
        key: Boolean,
        picturedUs: Long,
    ) {
        if (ended || dark) return
        encoded++
        // A screen's alone: a camera's pictures are timed by another clock.
        if (flex != null) stats.captured(picturedUs, System.nanoTime() / NANOS_PER_US)
        encodedAt = SystemClock.elapsedRealtime()
        // More than a record may hold: left out, and the pictures after it wait for a keyframe.
        if (payload.size > MediaWire.MAX_LENGTH) {
            window.restart()
            return
        }
        val now = SystemClock.elapsedRealtime()
        val flex = flex
        // Over the target the picture still leaves, and counts for the rules as one that found no room.
        val over = flex != null && window.unacknowledged >= flex.inFlight
        if (flex == null) {
            val change = if (window.full) rate.waited(now) else rate.sent(now)
            change?.let { encoder?.bitRate(it) }
        } else {
            flex.picture(left = !over)
        }
        val seq = window.take(key, now)
        if (flex != null) stats.picture(payload.size, seq != null, over)
        if (seq == null) return
        val header = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(seq)
        header.put((if (key) 1 else 0).toByte())
        header.putShort(window.delayMs.toShort())
        // This phone's own work only: a write waits for the link, which the round trips and the window judge.
        flex?.worked(SystemClock.elapsedRealtime() - now)
        sendSound()
        // Right before the write: nothing from behind a lock leaves, even if the news of the lock is still on its way.
        if (stopForLock()) return
        send(MediaWire.FRAME, payload)
        sent++
    }

    /** True when this picture must not leave: the sending is over, or the lock shows, which ends it. */
    private fun stopForLock(): Boolean {
        if (ended || dark) return true
        if (!endsOnLock) return false
        if (keyguard?.isKeyguardLocked == false) return false
        dark = true
        over(MediaWire.STATE_BLOCKED, null)
        return true
    }

    private fun send(
        type: Int,
        payload: ByteArray = ByteArray(0),
    ) {
        try {
            socket.send(type, payload)
        } catch (e: IOException) {
            // Broken: closing ends the read, which ends the share.
            socket.close()
        }
    }
}
