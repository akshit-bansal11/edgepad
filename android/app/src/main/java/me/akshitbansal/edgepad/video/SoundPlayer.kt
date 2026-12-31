package me.akshitbansal.edgepad.video

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.util.Log
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

private const val TAG = "SoundPlayer"

/**
 * The other device's sound, played here from [start] to [stop]: an AudioTrack and the one thread that writes to it,
 * fed through a [JitterBuffer] so that whoever reads the socket never waits. Audio focus is held for as long; [onLost]
 * is told, on [handler]'s thread, when it is gone for good or nothing more can be played.
 */
class SoundPlayer private constructor(
    private val audio: AudioManager,
    private val track: AudioTrack,
    attributes: AudioAttributes,
    private val handler: Handler,
    private val onLost: () -> Unit,
) {
    private val buffer = JitterBuffer()
    private val lock = ReentrantLock()
    private val arrived = lock.newCondition()
    private var stopped = false
    private var silent = false
    private val focus =
        AudioFocusRequest
            .Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(::focusChanged, handler)
            .build()

    /** From any thread; never blocks on the player. */
    fun offer(data: ByteArray) {
        lock.withLock {
            if (stopped || silent) return
            buffer.offer(data)
            arrived.signalAll()
        }
    }

    fun stop() {
        lock.withLock {
            if (!stopped) {
                stopped = true
                // Ends a write that is waiting for room.
                track.pause()
                arrived.signalAll()
            }
        }
        audio.abandonAudioFocusRequest(focus)
    }

    private fun focusChanged(change: Int) {
        when (focusSays(change)) {
            FocusSays.OFF -> onLost()
            FocusSays.SILENT -> setSilent(true)
            FocusSays.PLAY -> setSilent(false)
            FocusSays.NOTHING -> Unit
        }
    }

    private fun setSilent(on: Boolean) {
        lock.withLock {
            silent = on
            if (on) buffer.clear()
        }
    }

    private fun play() {
        val chunk = ByteArray(SOUND_CHUNK)
        var underruns = 0
        try {
            track.play()
            while (true) {
                val count = next(chunk) { underruns != track.underrunCount }
                if (count == 0) break
                underruns = track.underrunCount
                if (track.write(chunk, 0, count) < 0) break
            }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Sound could not be played", e)
        } finally {
            // Under the lock, so that stop() never pauses a released track.
            lock.withLock {
                if (!stopped) handler.post(onLost)
                stopped = true
                track.release()
            }
        }
    }

    /** The next bytes to write, waiting for them; 0 once stopped. */
    private fun next(
        chunk: ByteArray,
        ranDry: () -> Boolean,
    ): Int {
        var count = 0
        lock.withLock {
            var waited = false
            while (!stopped && count == 0) {
                // The ring ran empty and the track did too: fill to the target again, not one record at a time.
                if (waited && buffer.size > 0 && ranDry()) {
                    buffer.dry()
                    waited = false
                }
                count = buffer.take(chunk)
                if (count == 0) {
                    if (buffer.size == 0) waited = true
                    arrived.await()
                }
            }
        }
        return count
    }

    companion object {
        /** Sound that plays from now on, or null when Android refuses the focus or the track. */
        fun start(
            audio: AudioManager,
            handler: Handler,
            onLost: () -> Unit,
        ): SoundPlayer? {
            val attributes =
                AudioAttributes
                    .Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    // What is played here is never captured, or a share of this phone would send it back.
                    .apply {
                        // Android 9 has no capture of what plays, so nothing to refuse it.
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
                        }
                    }.build()
            val player = SoundPlayer(audio, track(attributes) ?: return null, attributes, handler, onLost)
            if (audio.requestAudioFocus(player.focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                player.track.release()
                return null
            }
            thread(name = "edgepad-sound") { player.play() }
            return player
        }

        private fun track(attributes: AudioAttributes): AudioTrack? {
            val format =
                AudioFormat
                    .Builder()
                    .setSampleRate(SOUND_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            val least =
                AudioTrack.getMinBufferSize(SOUND_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            return try {
                AudioTrack
                    .Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(maxOf(least, SOUND_TARGET))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .build()
            } catch (e: UnsupportedOperationException) {
                Log.w(TAG, "No track for the sound", e)
                null
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "No track for the sound", e)
                null
            }
        }
    }
}
