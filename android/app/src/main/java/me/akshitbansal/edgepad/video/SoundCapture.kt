package me.akshitbansal.edgepad.video

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import android.util.Log
import me.akshitbansal.edgepad.protocol.MediaWire
import kotlin.concurrent.thread

private const val TAG = "SoundCapture"
private const val HEADER = 5

/** Whether this phone's sound may be captured at all. The permission is for that alone: no microphone is opened. */
fun Context.maySendSound(): Boolean =
    checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

/**
 * What this phone is playing, captured through the share's own projection from [start] to [stop] as whole AUDIO records
 * in a [SoundQueue]. [onSound] is said after each one and [onFailed] if capture ends by itself, both on the capturing
 * thread. Apps that refuse capture stay silent.
 */
class SoundCapture private constructor(
    private val record: AudioRecord,
    private val queue: SoundQueue,
    private val onSound: () -> Unit,
    private val onFailed: () -> Unit,
) {
    private var stopped = false

    @Synchronized
    fun stop() {
        if (stopped) return
        stopped = true
        // Ends a read that is waiting.
        record.stop()
    }

    @Synchronized
    private fun running(): Boolean = !stopped

    private fun run() {
        while (running()) {
            val next = queue.claim()
            if (record.read(next, HEADER, SOUND_CHUNK, AudioRecord.READ_BLOCKING) != SOUND_CHUNK) {
                queue.recycle(next)
                break
            }
            queue.commit(next)
            onSound()
        }
        synchronized(this) {
            val failed = !stopped
            stopped = true
            record.release()
            if (failed) onFailed()
        }
    }

    companion object {
        /** A queue of records with their header already written. */
        fun queue(): SoundQueue = SoundQueue { MediaWire.encode(MediaWire.AUDIO, ByteArray(SOUND_CHUNK)) }

        /** Null when Android gives no capture: no permission, or a projection that is over. */
        fun start(
            context: Context,
            projection: MediaProjection,
            queue: SoundQueue,
            onSound: () -> Unit,
            onFailed: () -> Unit,
        ): SoundCapture? {
            // Capturing what the phone plays came with Android 10.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            // Asked here rather than through maySendSound(), so that lint sees it.
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                return null
            }
            val format =
                AudioFormat
                    .Builder()
                    .setSampleRate(SOUND_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                    .build()
            val least =
                AudioRecord.getMinBufferSize(SOUND_RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            var record: AudioRecord? = null
            try {
                val what =
                    AudioPlaybackCaptureConfiguration
                        .Builder(projection)
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                        .build()
                record =
                    AudioRecord
                        .Builder()
                        .setAudioPlaybackCaptureConfig(what)
                        .setAudioFormat(format)
                        .setBufferSizeInBytes(maxOf(least, SOUND_TARGET))
                        .build()
                record.startRecording()
                if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val capture = SoundCapture(record, queue, onSound, onFailed)
                    thread(name = "edgepad-capture") { capture.run() }
                    return capture
                }
            } catch (e: UnsupportedOperationException) {
                Log.w(TAG, "The sound could not be captured", e)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "The sound could not be captured", e)
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "The sound could not be captured", e)
            } catch (e: SecurityException) {
                Log.w(TAG, "The sound could not be captured", e)
            }
            record?.release()
            return null
        }
    }
}
