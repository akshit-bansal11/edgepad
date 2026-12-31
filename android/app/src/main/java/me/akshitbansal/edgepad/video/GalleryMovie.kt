package me.akshitbansal.edgepad.video

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Log
import me.akshitbansal.edgepad.link.PublicFiles
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

/**
 * An MP4 in Movies/Edgepad, through MediaStore, which needs no storage permission for files this app creates. It is
 * pending until it is closed, so no other app sees half of it. Nothing exists before [begin]. Android 9 writes it aside
 * and moves it there at the end ([PublicFiles]).
 */
internal class GalleryMovie(
    private val context: Context,
    private val name: String,
    private val width: Int,
    private val height: Int,
) : Movie {
    private val resolver = context.contentResolver
    private var staged: File? = null
    private var uri: Uri? = null
    private var shown: ContentValues? = null
    private var file: ParcelFileDescriptor? = null
    private var muxer: MediaMuxer? = null
    private var track = 0
    private val info = MediaCodec.BufferInfo()

    override fun begin(
        sps: ByteArray,
        pps: ByteArray,
    ): Boolean =
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height)
            format.setByteBuffer("csd-0", ByteBuffer.wrap(sps))
            format.setByteBuffer("csd-1", ByteBuffer.wrap(pps))
            val next = newMuxer()
            muxer = next
            track = next.addTrack(format)
            next.start()
            true
        } catch (e: IOException) {
            Log.w(TAG, "Could not start a recording", e)
            false
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Could not start a recording", e)
            false
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Could not start a recording", e)
            false
        }

    private fun newMuxer(): MediaMuxer {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val to = PublicFiles.stage(context)
            staged = to
            return MediaMuxer(to.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        }
        shown = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        val values =
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        val videos = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val created = resolver.insert(videos, values) ?: throw IOException("The gallery made no file")
        uri = created
        val open = resolver.openFileDescriptor(created, "rw") ?: throw IOException("The gallery gave no file")
        file = open
        return MediaMuxer(open.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    override fun write(
        data: ByteArray,
        from: Int,
        key: Boolean,
        us: Long,
    ): Boolean =
        try {
            val flags = if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
            info.set(from, data.size - from, us, flags)
            muxer?.writeSampleData(track, ByteBuffer.wrap(data), info)
            muxer != null
        } catch (e: IllegalStateException) {
            Log.w(TAG, "The recording stopped taking pictures", e)
            false
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "The recording stopped taking pictures", e)
            false
        }

    override fun close(keep: Boolean): Boolean {
        var whole = keep
        muxer?.let {
            try {
                if (keep) it.stop()
            } catch (e: IllegalStateException) {
                // Without its index the file cannot be played.
                Log.w(TAG, "Could not finish a recording", e)
                whole = false
            }
            it.release()
        }
        muxer = null
        try {
            file?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Could not close a recording", e)
        }
        file = null
        staged?.let { return moveIn(it, whole) }
        val made = uri ?: return false
        uri = null
        return try {
            if (whole) {
                resolver.update(made, checkNotNull(shown), null, null) == 1
            } else {
                resolver.delete(made, null, null)
                false
            }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Could not publish or remove a recording", e)
            false
        }
    }

    private fun moveIn(
        from: File,
        whole: Boolean,
    ): Boolean {
        staged = null
        return try {
            if (whole) PublicFiles.publish(context, from, FOLDER, name)
            whole
        } catch (e: IOException) {
            Log.w(TAG, "Could not publish a recording", e)
            false
        } finally {
            from.delete()
        }
    }

    private companion object {
        const val TAG = "Edgepad"
        val FOLDER = "${Environment.DIRECTORY_MOVIES}/Edgepad"
    }
}
