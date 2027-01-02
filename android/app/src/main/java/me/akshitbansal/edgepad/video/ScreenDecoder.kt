package me.akshitbansal.edgepad.video

import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import me.akshitbansal.edgepad.inHardware
import java.io.IOException

/**
 * The phone's hardware H.264 decoder drawing straight onto a surface. There is no software fallback. A codec exists
 * only while there is a surface, a picture size and nothing blocking the view.
 *
 * Every method and every callback runs on [handler]'s thread. [onShown] is said once for each codec, when its first
 * picture reaches the surface; [onFailed] when the codec keeps breaking or gives nothing, with `unplayable` true when
 * the video does not fit it.
 */
class ScreenDecoder(
    private val handler: Handler,
    /** The most pictures a second this view asked for. */
    private val rate: () -> Int,
    private val ack: (Int) -> Unit,
    private val askKeyframe: () -> Unit,
    private val onShown: () -> Unit,
    private val onFailed: (unplayable: Boolean) -> Unit,
) {
    private val ledger = AckLedger(ack)
    private val latest = LatestFrame(ledger::dropped, askKeyframe)
    private val inputs = ArrayDeque<Int>()
    private var codec: MediaCodec? = null
    private var surface: Surface? = null
    private var width = 0
    private var height = 0
    private var blocked = false
    private var shown = false
    private var errors = 0
    private var givenUp = false

    /** Pictures put on the surface since the view opened; any thread may read it. */
    @Volatile var drawn = 0
        private set

    // What the first device test asks of this phone's decoder; counts only, said once when the view ends.
    private var inside = 0
    private var held = 0
    private var timedOut = false
    private val stall = Runnable { stalled() }

    fun surface(next: Surface?) {
        close()
        surface = next
        if (open()) askKeyframe()
    }

    /**
     * A new size is a new codec; the source sends a keyframe after it, so none is asked for. The same size is a new
     * rate, and the codec takes it as it is.
     */
    fun config(
        nextWidth: Int,
        nextHeight: Int,
    ) {
        if (codec != null && nextWidth == width && nextHeight == height) return
        close()
        width = nextWidth
        height = nextHeight
        open()
    }

    /** While blocked nothing is decoded, so a picture from before cannot appear afterwards. */
    fun block(on: Boolean) {
        if (on == blocked) return
        blocked = on
        if (on) close() else open()
    }

    fun offer(picture: LatestFrame.Picture) {
        if (codec == null) {
            ack(picture.seq)
            return
        }
        ledger.arrived(picture.seq, SystemClock.uptimeMillis())
        latest.offer(picture)
        feed()
        watch()
    }

    fun release() {
        surface = null
        close()
        Log.i(TAG, "Decoder held back $held pictures; timeout fired: $timedOut")
    }

    private fun open(): Boolean {
        val target = surface ?: return false
        val name = hardwareAvc ?: return false
        if (givenUp || blocked || width == 0 || !target.isValid) return false
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
        // Only above the usual rate: a decoder run flat out costs power.
        val wanted = rate()
        if (wanted > ScreenEncoder.FPS) {
            format.setInteger(MediaFormat.KEY_OPERATING_RATE, wanted)
            format.setInteger(MediaFormat.KEY_PRIORITY, 0)
        }
        return try {
            val next = MediaCodec.createByCodecName(name)
            codec = next
            next.setCallback(callbacks, handler)
            next.configure(format, target, null, 0)
            next.start()
            true
        } catch (e: IOException) {
            failed(e)
        } catch (e: IllegalArgumentException) {
            failed(e)
        } catch (e: IllegalStateException) {
            failed(e)
        }
    }

    private fun failed(cause: Exception): Boolean {
        Log.w(TAG, "The video decoder would not start", cause)
        close()
        onFailed(false)
        return false
    }

    private fun giveUp(unplayable: Boolean) {
        givenUp = true
        close()
        onFailed(unplayable)
    }

    private fun watch() {
        handler.removeCallbacks(stall)
        ledger.deadline?.let { handler.postAtTime(stall, it) }
    }

    private fun stalled() {
        val verdict = ledger.tick(SystemClock.uptimeMillis())
        if (verdict != AckLedger.Stall.NONE) {
            timedOut = true
            // Still inside after half a second of nothing coming out: the decoder is holding them.
            held = maxOf(held, inside)
        }
        when (verdict) {
            AckLedger.Stall.ASK_KEYFRAME -> askKeyframe()
            AckLedger.Stall.GIVE_UP -> giveUp(unplayable = false)
            AckLedger.Stall.NONE -> watch()
        }
    }

    private fun close() {
        val old = codec
        codec = null
        shown = false
        inputs.clear()
        inside = 0
        latest.reset()
        ledger.reset()
        handler.removeCallbacks(stall)
        old?.release()
    }

    private fun feed() {
        val current = codec ?: return
        if (inputs.isEmpty()) return
        val picture = latest.take() ?: return
        val length = picture.payload.size - VIDEO_AT
        try {
            val index = inputs.first()
            val buffer = current.getInputBuffer(index)
            if (buffer == null || buffer.capacity() < length) {
                ledger.dropped(picture.seq)
                latest.reset()
                if (picture.key && ledger.keyframeTooBig()) giveUp(unplayable = true) else askKeyframe()
                return
            }
            inputs.removeFirst()
            buffer.clear()
            buffer.put(picture.payload, VIDEO_AT, length)
            val flags = if (picture.key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
            current.queueInputBuffer(index, 0, length, picture.seq.toLong(), flags)
            inside++
        } catch (e: IllegalStateException) {
            broke(e)
        }
    }

    /** A new codec on the same surface, a few times; then the view is given up. */
    private fun broke(cause: Exception) {
        Log.w(TAG, "The video decoder failed", cause)
        close()
        errors++
        if (errors > MAX_ERRORS) {
            giveUp(unplayable = false)
        } else if (open()) {
            askKeyframe()
        }
    }

    // Callbacks of a codec already released can still be queued, so each is checked against the one in use.
    private val callbacks =
        object : MediaCodec.Callback() {
            override fun onInputBufferAvailable(
                from: MediaCodec,
                index: Int,
            ) {
                if (from !== codec) return
                inputs.addLast(index)
                feed()
            }

            override fun onOutputBufferAvailable(
                from: MediaCodec,
                index: Int,
                info: MediaCodec.BufferInfo,
            ) {
                if (from !== codec) return
                try {
                    from.releaseOutputBuffer(index, true)
                } catch (e: IllegalStateException) {
                    broke(e)
                    return
                }
                ledger.output(info.presentationTimeUs.toInt(), SystemClock.uptimeMillis())
                inside--
                drawn++
                watch()
                errors = 0
                if (!shown) {
                    shown = true
                    onShown()
                }
            }

            override fun onError(
                from: MediaCodec,
                e: MediaCodec.CodecException,
            ) {
                if (from === codec) broke(e)
            }

            override fun onOutputFormatChanged(
                from: MediaCodec,
                format: MediaFormat,
            ) = Unit
        }

    companion object {
        private const val TAG = "ScreenDecoder"

        /** A FRAME payload's video starts after seq u32, flags u8 and delayMs u16. */
        const val VIDEO_AT = 7

        private const val MAX_ERRORS = 3

        /** Whether that decoder supports [width] by [height] at [rate]; false when it does not or will not say. */
        fun takes(
            width: Int,
            height: Int,
            rate: Int,
        ): Boolean {
            val video = capabilities() ?: return false
            val wide = width / video.widthAlignment * video.widthAlignment
            val high = height / video.heightAlignment * video.heightAlignment
            return video.isSizeSupported(wide, high) && video.areSizeAndRateSupported(wide, high, rate.toDouble())
        }

        /** Whether that decoder does [width] by [height] at [rate]; true when it will not say. */
        fun keepsUp(
            width: Int,
            height: Int,
            rate: Int,
        ): Boolean {
            val video = capabilities() ?: return true
            val wide = width / video.widthAlignment * video.widthAlignment
            val high = height / video.heightAlignment * video.heightAlignment
            if (!video.isSizeSupported(wide, high)) return true
            return video.areSizeAndRateSupported(wide, high, rate.toDouble())
        }

        private fun capabilities() =
            MediaCodecList(MediaCodecList.REGULAR_CODECS)
                .codecInfos
                .firstOrNull { it.name == hardwareAvc }
                ?.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                ?.videoCapabilities

        /** The phone's hardware H.264 decoder, or null when it has none. Looked up once; not for the main thread. */
        val hardwareAvc: String? by lazy {
            MediaCodecList(MediaCodecList.REGULAR_CODECS)
                .codecInfos
                .firstOrNull { info ->
                    !info.isEncoder &&
                        info.inHardware &&
                        !info.name.endsWith(".secure") &&
                        info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
                }?.name
        }
    }
}
