package me.akshitbansal.edgepad.video

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.util.Log
import android.view.Surface
import me.akshitbansal.edgepad.inHardware
import java.io.IOException
import java.nio.ByteBuffer

/**
 * The phone's hardware H.264 encoder taking its pictures from [surface], so none is ever copied into the app. There is
 * no software fallback. Every callback runs on the handler it was made with; [onFrame] gets a whole FRAME payload with
 * the video from [ScreenDecoder.VIDEO_AT] on, the header before it left to fill, and the time its picture came with
 * (the display's, in microseconds on [System.nanoTime]'s clock).
 */
class ScreenEncoder private constructor(
    private val codec: MediaCodec,
    val width: Int,
    val height: Int,
    val fps: Int,
    private val onFrame: (ByteArray, Boolean, Long) -> Unit,
    private val onError: () -> Unit,
) {
    lateinit var surface: Surface
        private set

    private var parameters = ByteArray(0)
    private var released = false

    fun requestKeyframe() {
        if (released) return
        try {
            codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        } catch (e: IllegalStateException) {
            broke(e)
        }
    }

    fun bitRate(bitsPerSecond: Int) {
        if (released) return
        try {
            codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, bitsPerSecond) })
        } catch (e: IllegalStateException) {
            broke(e)
        }
    }

    fun release() {
        if (released) return
        released = true
        codec.release()
        if (::surface.isInitialized) surface.release()
    }

    private fun broke(cause: Exception) {
        Log.w(TAG, "The video encoder failed", cause)
        onError()
    }

    private fun emit(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
    ) {
        buffer.position(info.offset)
        buffer.limit(info.offset + info.size)
        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
            parameters = ByteArray(info.size).also(buffer::get)
            return
        }
        val key = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
        var payload = ByteArray(ScreenDecoder.VIDEO_AT + info.size)
        buffer.get(payload, ScreenDecoder.VIDEO_AT, info.size)
        // Every keyframe must stand alone; not every encoder honours the key that asks it to.
        if (key && !startsWithSps(payload, ScreenDecoder.VIDEO_AT)) {
            val whole = ByteArray(payload.size + parameters.size)
            parameters.copyInto(whole, ScreenDecoder.VIDEO_AT)
            payload.copyInto(whole, ScreenDecoder.VIDEO_AT + parameters.size, ScreenDecoder.VIDEO_AT)
            payload = whole
        }
        onFrame(payload, key, info.presentationTimeUs)
    }

    private val callbacks =
        object : MediaCodec.Callback() {
            override fun onInputBufferAvailable(
                from: MediaCodec,
                index: Int,
            ) = Unit

            override fun onOutputBufferAvailable(
                from: MediaCodec,
                index: Int,
                info: MediaCodec.BufferInfo,
            ) {
                if (released) return
                try {
                    val buffer = from.getOutputBuffer(index)
                    if (buffer != null && info.size > 0) emit(buffer, info)
                    if (!released) from.releaseOutputBuffer(index, false)
                } catch (e: IllegalStateException) {
                    broke(e)
                }
            }

            override fun onError(
                from: MediaCodec,
                e: MediaCodec.CodecException,
            ) {
                if (!released) broke(e)
            }

            // What the encoder made of what was asked: what a later change to its speed has to start from.
            override fun onOutputFormatChanged(
                from: MediaCodec,
                format: MediaFormat,
            ) {
                if (released) return
                val latency =
                    if (format.containsKey(MediaFormat.KEY_LATENCY)) {
                        format.getInteger(MediaFormat.KEY_LATENCY).toString()
                    } else {
                        "not told"
                    }
                val can = from.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                Log.i(
                    TAG,
                    "Encoder ${from.name}: latency $latency, complexity ${can.encoderCapabilities?.complexityRange}",
                )
            }
        }

    companion object {
        private const val TAG = "ScreenEncoder"

        /** What the camera is sent at, and a screen until it is told otherwise. */
        const val FPS = 30
        private const val KEYFRAME_EVERY_S = 10

        /** A picture a little early for the rate is kept, not dropped: the panel's own beat is never quite even. */
        private const val EARLY = 1.1f

        // MediaFormat names these three from Android 10. They are written out so that Android 9's encoders are told
        // too: one that does not know a key passes over it, and a missing header is added by [emit].
        private const val MAX_FPS_TO_ENCODER = "max-fps-to-encoder"
        private const val PREPEND_HEADER = "prepend-sps-pps-to-idr-frames"
        private const val MAX_B_FRAMES = "max-bframes"

        /** How coarse a moving screen may get; above this text turns to blocks. */
        private const val WORST_QP = 34

        /** A screen that stops drawing is encoded again this much later, each time sharper; the codec gives up soon. */
        private const val REPEAT_AFTER_US = 100_000L

        /** The phone's hardware H.264 encoder, or null when it has none. Looked up once; not for the main thread. */
        val hardwareAvc: MediaCodecInfo? by lazy {
            MediaCodecList(MediaCodecList.REGULAR_CODECS)
                .codecInfos
                .firstOrNull { info ->
                    info.isEncoder &&
                        info.inHardware &&
                        info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
                }
        }

        /**
         * A started encoder of [width] by [height] at [fps], or null when the phone's will not do it. A [screen] is
         * asked for a steady bit rate, a bound on coarseness and the least delay, and goes without where refused.
         */
        fun create(
            width: Int,
            height: Int,
            bitRate: Int,
            fps: Int,
            screen: Boolean,
            handler: Handler,
            onFrame: (ByteArray, Boolean, Long) -> Unit,
            onError: () -> Unit,
        ): ScreenEncoder? {
            val info = hardwareAvc ?: return null

            fun attempt(
                high: Boolean,
                tuned: Boolean,
            ): ScreenEncoder? {
                val format = format(width, height, bitRate, fps, high)
                if (screen) format.setFloat(MAX_FPS_TO_ENCODER, fps * EARLY)
                if (tuned) tune(format, info)
                return start(info.name, format, width, height, fps, handler, onFrame, onError)
            }
            // High keeps text sharper for its bits; an encoder that will not take the profile picks its own.
            return (if (screen) attempt(high = true, tuned = true) else null)
                ?: attempt(high = true, tuned = false)
                ?: attempt(high = false, tuned = false)
        }

        private fun tune(
            format: MediaFormat,
            info: MediaCodecInfo,
        ) {
            val can = info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
            // Without this a moving screen is given a fraction of what it is allowed.
            val steady = MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR
            if (can.encoderCapabilities?.isBitrateModeSupported(steady) == true) {
                format.setInteger(MediaFormat.KEY_BITRATE_MODE, steady)
            }
            format.setInteger(MediaFormat.KEY_LATENCY, 1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                can.isFeatureSupported(MediaCodecInfo.CodecCapabilities.FEATURE_QpBounds)
            ) {
                format.setInteger(MediaFormat.KEY_VIDEO_QP_MAX, WORST_QP)
            }
        }

        private fun start(
            name: String,
            format: MediaFormat,
            width: Int,
            height: Int,
            fps: Int,
            handler: Handler,
            onFrame: (ByteArray, Boolean, Long) -> Unit,
            onError: () -> Unit,
        ): ScreenEncoder? {
            var made: ScreenEncoder? = null
            return try {
                val codec = MediaCodec.createByCodecName(name)
                val encoder = ScreenEncoder(codec, width, height, fps, onFrame, onError)
                made = encoder
                codec.setCallback(encoder.callbacks, handler)
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                encoder.surface = codec.createInputSurface()
                codec.start()
                encoder
            } catch (e: IOException) {
                refused(made, e)
            } catch (e: IllegalArgumentException) {
                refused(made, e)
            } catch (e: IllegalStateException) {
                refused(made, e)
            }
        }

        private fun refused(
            encoder: ScreenEncoder?,
            cause: Exception,
        ): ScreenEncoder? {
            Log.w(TAG, "The video encoder would not start", cause)
            encoder?.release()
            return null
        }

        // Level 4 ends at 1080p30: a faster picture has to name a higher one.
        private fun level(fps: Int): Int =
            when {
                fps <= FPS -> MediaCodecInfo.CodecProfileLevel.AVCLevel4
                fps <= DEFAULT_RATE -> MediaCodecInfo.CodecProfileLevel.AVCLevel42
                else -> MediaCodecInfo.CodecProfileLevel.AVCLevel51
            }

        private fun format(
            width: Int,
            height: Int,
            bitRate: Int,
            fps: Int,
            high: Boolean,
        ): MediaFormat =
            MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                val surfaceInput = MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                setInteger(MediaFormat.KEY_COLOR_FORMAT, surfaceInput)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, KEYFRAME_EVERY_S)
                setInteger(PREPEND_HEADER, 1)
                // The screen draws faster than this; the surplus is dropped before it is encoded.
                setFloat(MAX_FPS_TO_ENCODER, fps.toFloat())
                setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, REPEAT_AFTER_US)
                // A B-frame waits for the picture after it.
                setInteger(MAX_B_FRAMES, 0)
                // Only above the usual rate: an encoder run flat out costs power.
                if (fps > FPS) {
                    setInteger(MediaFormat.KEY_OPERATING_RATE, fps)
                    setInteger(MediaFormat.KEY_PRIORITY, 0)
                }
                if (high) {
                    setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
                    setInteger(MediaFormat.KEY_LEVEL, level(fps))
                }
            }
    }
}
