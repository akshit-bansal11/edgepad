package me.akshitbansal.edgepad.video

import me.akshitbansal.edgepad.protocol.DeviceOs
import me.akshitbansal.edgepad.protocol.Feature

/** The one shape of sound on a media socket: 48 kHz, stereo, 16 bits, so 192 bytes a millisecond. */
const val SOUND_RATE = 48_000
private const val BYTES_PER_MS = 192

/** The usual AUDIO record: 10 ms. */
const val SOUND_CHUNK = 10 * BYTES_PER_MS

/** What is held before playing starts, and what a full queue is cut back to. */
const val SOUND_TARGET = 60 * BYTES_PER_MS

/** More than this waiting to be played is delay that would never go away. */
const val SOUND_MOST = 200 * BYTES_PER_MS

/**
 * The sound received and not yet given to the player, as a ring of [capacity] bytes. Nothing is given until [target]
 * bytes are held, at the start and again after [dry]; more than [most] drops the oldest down to the target.
 * Not thread-safe: its owner locks.
 */
class JitterBuffer(
    private val target: Int = SOUND_TARGET,
    private val most: Int = SOUND_MOST,
    capacity: Int = SOUND_MOST * 2,
) {
    private val ring = ByteArray(capacity)
    private var start = 0
    private var priming = true

    var size = 0
        private set

    fun offer(data: ByteArray) {
        if (data.size > ring.size) return
        if (size + data.size > ring.size) discard(size + data.size - ring.size)
        val end = (start + size) % ring.size
        val first = minOf(data.size, ring.size - end)
        data.copyInto(ring, end, 0, first)
        data.copyInto(ring, 0, first, data.size)
        size += data.size
        if (size > most) discard(size - target)
    }

    /** Moves up to [into]'s size out; 0 while there is nothing to play yet. */
    fun take(into: ByteArray): Int {
        if (priming && size < target) return 0
        priming = false
        val count = minOf(size, into.size)
        val first = minOf(count, ring.size - start)
        ring.copyInto(into, 0, start, start + first)
        ring.copyInto(into, first, 0, count - first)
        discard(count)
        return count
    }

    /** The player ran out: fill to the target again before going on. */
    fun dry() {
        priming = true
    }

    fun clear() {
        discard(size)
        priming = true
    }

    private fun discard(count: Int) {
        start = (start + count) % ring.size
        size -= count
    }
}

/**
 * The records captured and not yet sent: at most [most] of them, the oldest dropped. Every record is one of a fixed set
 * of buffers: [claim] one, fill it and [commit] it; [poll] one, send it and [recycle] it. For one thread at each end.
 */
class SoundQueue(
    private val most: Int = SOUND_MOST / SOUND_CHUNK,
    create: () -> ByteArray,
) {
    // One more being filled and one more being sent than may wait.
    private val free = ArrayDeque(List(most + 2) { create() })
    private val ready = ArrayDeque<ByteArray>()

    @Synchronized
    fun claim(): ByteArray = free.removeFirstOrNull() ?: ready.removeFirst()

    @Synchronized
    fun commit(record: ByteArray) {
        ready.addLast(record)
        while (ready.size > most) free.addLast(ready.removeFirst())
    }

    @Synchronized
    fun poll(): ByteArray? = ready.removeFirstOrNull()

    @Synchronized
    fun recycle(record: ByteArray) {
        free.addLast(record)
    }
}

/**
 * Whether a share's sound may go. Android hands a capture every app's sound, also when the person agreed to show one
 * app only, so it goes only with a share known to be of the whole screen; [wholeScreen] null is unknown, and a no.
 */
fun soundMayBeSent(
    wholeScreen: Boolean?,
    permitted: Boolean,
): Boolean = wholeScreen == true && permitted

/**
 * When a source captures its sound. [allowed] is asked at every announcement and again as capture starts; null is a
 * stream that has no sound at all. [say] tells the sink, [start] begins capturing and is false when it cannot, [stop]
 * ends it. Not thread-safe: one thread calls it.
 */
class SoundSwitch(
    private val allowed: () -> Boolean?,
    private val say: (Boolean) -> Unit,
    private val start: () -> Boolean,
    private val stop: () -> Unit,
) {
    private var said: Boolean? = null
    private var wanted = false
    private var broken = false
    private var hidden = false

    var running = false
        private set

    /** Once the stream is live, and every second after: tells the sink when the answer has changed. */
    fun announce() {
        val may = (allowed() ?: return) && !broken
        // What was asked for under an earlier yes is not owed after a no.
        if (!may) wanted = false
        follow()
        if (may == said) return
        said = may
        say(may)
    }

    /** What the sink asked. */
    fun want(on: Boolean) {
        wanted = on && said == true
        follow()
    }

    /** What is shared is out of sight, or back. */
    fun hide(on: Boolean) {
        hidden = on
        follow()
    }

    /** Capture ended by itself: none for the rest of this stream. */
    fun failed() {
        broken = true
        follow()
        announce()
    }

    fun end() {
        wanted = false
        follow()
    }

    private fun follow() {
        val should = wanted && !hidden && !broken && allowed() == true
        if (should == running) return
        if (!should) {
            running = false
            stop()
        } else if (start()) {
            running = true
        } else {
            failed()
        }
    }
}

/** What the sink does with its sound when Android moves audio focus. */
enum class FocusSays { OFF, SILENT, PLAY, NOTHING }

// AudioManager's AUDIOFOCUS_ values, so that a JVM test can run this.
private const val FOCUS_GAIN = 1
private const val FOCUS_LOSS = -1
private const val FOCUS_LOSS_TRANSIENT = -2

/** Gone for good switches the sound off; a short loss, a call, is silent. Ducking is Android's own to do. */
fun focusSays(change: Int): FocusSays =
    when (change) {
        FOCUS_LOSS -> FocusSays.OFF
        FOCUS_LOSS_TRANSIENT -> FocusSays.SILENT
        FOCUS_GAIN -> FocusSays.PLAY
        else -> FocusSays.NOTHING
    }

/** Whether the speaker button is there to tap: the laptop has sound, and its screen is what is chosen. */
fun soundButtonShown(
    announced: Boolean,
    camera: Boolean,
): Boolean = announced && !camera

/** What a source says of its sound: 1 it can be asked for, 2 take it over Bluetooth, 0 none. */
fun soundWord(
    may: Boolean,
    elsewhere: Boolean,
): Byte =
    when {
        may -> 1
        elsewhere -> 2
        else -> 0
    }

/**
 * Whether a laptop can play this phone over Bluetooth and understands being told so. Only 6.0 and later do, and they
 * are known by naming textbox, which came with it: an older one ends the whole view on a sound word it does not know.
 */
fun takesPhoneSound(
    os: DeviceOs?,
    features: Set<Feature>,
): Boolean = os == DeviceOs.WINDOWS && Feature.TEXT_BOX in features
