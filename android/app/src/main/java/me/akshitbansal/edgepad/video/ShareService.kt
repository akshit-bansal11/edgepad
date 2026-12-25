package me.akshitbansal.edgepad.video

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.Surface
import android.widget.Toast
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.link.LinkHooks
import me.akshitbansal.edgepad.link.media.MediaSocket
import me.akshitbansal.edgepad.openAppIntent
import me.akshitbansal.edgepad.protocol.MediaWire
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private const val TAG = "ShareService"
private const val STOP_ACTION = "me.akshitbansal.edgepad.STOP_SHARE"
private const val REPOST_ACTION = "me.akshitbansal.edgepad.SHARE_NOTICE"
private const val CHANNEL = "share"
private const val NOTICE_ID = 7
private const val TICK_MS = 1_000L

/** How long the last STATE may take to leave before the socket is closed under it. */
private const val LAST_WORD_MS = 300L
private const val MAX_POSTED = 16
private const val POSTED_WAIT_S = 5L
private const val MIN_ASKED = 160
private const val MAX_ASKED = 4096
private const val U16 = 0xFFFF

/**
 * This phone's screen, sent to one laptop to look at. It exists only between a tap followed by Android's own capture
 * prompt and the first of: Stop, the screen going off or locking, the laptop closing its socket, the link ending, the
 * app being swiped away or the projection being stopped by the system. Nothing restarts it.
 */
class ShareService : Service() {
    /**
     * One yes from the capture prompt and where it goes. [connect] makes the unopened media socket, and [alive] says
     * on the main thread whether the link it belongs to still stands. Neither may hold an activity.
     */
    class Offer(
        val laptopName: String,
        val connect: () -> MediaSocket?,
        val alive: () -> Boolean,
        val resultCode: Int,
        val data: Intent,
    )

    private val main = Handler(Looper.getMainLooper())
    private var share: Share? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        when (intent?.action) {
            STOP_ACTION -> {
                finish(MediaWire.STATE_STOPPED)
            }

            // Swiped away, which Android 14 allows: it comes back for as long as the screen is being sent.
            REPOST_ACTION -> {
                val current = share
                if (current == null) {
                    stopSelf()
                } else if (canNotify(this)) {
                    getSystemService(NotificationManager::class.java)?.notify(NOTICE_ID, notice(current.offer))
                } else {
                    finish(MediaWire.STATE_STOPPED)
                }
            }

            else -> {
                val next = offered
                offered = null
                if (next == null) stopSelf() else begin(next)
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) = finish(MediaWire.STATE_STOPPED)

    override fun onDestroy() {
        share?.end(null)
        share = null
        changed(false)
        super.onDestroy()
    }

    // The order Android 14 requires: consent, then the foreground service of this type, then the projection.
    private fun begin(offer: Offer) {
        share?.end(MediaWire.STATE_STOPPED)
        share = null
        try {
            foreground(offer)
            val manager = getSystemService(MediaProjectionManager::class.java)
            val projection = manager?.getMediaProjection(offer.resultCode, offer.data)
            val socket = offer.connect()
            if (projection == null || socket == null || locked()) {
                projection?.stop()
                fail()
                return
            }
            share = Share(offer, projection, socket)
            share?.start()
            changed(true)
        } catch (e: SecurityException) {
            Log.w(TAG, "Screen capture was refused", e)
            fail()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Screen capture could not start", e)
            fail()
        }
    }

    private fun fail() {
        say(R.string.display_share_failed)
        finish(null)
    }

    /** Ends the share, telling the laptop [state] if there is one to tell, and the service with it. */
    private fun finish(state: Int?) {
        share?.end(state)
        share = null
        changed(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun say(line: Int) = Toast.makeText(this, line, Toast.LENGTH_LONG).show()

    private fun locked(): Boolean = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false

    private fun foreground(offer: Offer) {
        channel(this, getString(R.string.display_share_channel))
        startForeground(NOTICE_ID, notice(offer), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
    }

    private fun notice(offer: Offer): Notification {
        val stop = action(STOP_ACTION)
        val icon = Icon.createWithResource(this, R.drawable.ic_close)
        val builder =
            Notification
                .Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_laptop)
                .setContentTitle(getString(R.string.display_sharing))
                .setContentText(offer.laptopName)
                .setContentIntent(openAppIntent(this))
                .setDeleteIntent(action(REPOST_ACTION))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(Notification.Action.Builder(icon, getString(R.string.display_share_stop), stop).build())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Shown at once, not after Android's ten-second grace.
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    private fun action(name: String): PendingIntent =
        PendingIntent.getService(
            this,
            0,
            Intent(this, ShareService::class.java).setAction(name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /**
     * One share: the projection, its virtual display, the encoder, the socket and two threads. The main thread starts
     * and ends it; the encoder and every write are the share thread's.
     */
    private inner class Share(
        val offer: Offer,
        private val projection: MediaProjection,
        private val socket: MediaSocket,
    ) {
        private val worker = HandlerThread("edgepad-share").apply { start() }
        private val handler = Handler(worker.looper)
        private val posted = Semaphore(MAX_POSTED)
        private val window = ShareWindow()

        @Volatile private var ended = false

        @Volatile private var opened = false

        /** Set as soon as the screen goes off or the lock shows: nothing still queued is written after it. */
        @Volatile private var dark = false

        private var display: VirtualDisplay? = null
        private var encoder: ScreenEncoder? = null
        private var maxWidth = 0
        private var maxHeight = 0

        /** The captured area: the screen, or from Android 14 the one app the person chose. */
        private var sourceWidth = 0
        private var sourceHeight = 0

        private val projectionCallback =
            object : MediaProjection.Callback() {
                override fun onStop() = finish(MediaWire.STATE_STOPPED)

                override fun onCapturedContentResize(
                    width: Int,
                    height: Int,
                ) {
                    handler.post { resize(width, height) }
                }
            }

        private val screenOff =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    dark = true
                    finish(MediaWire.STATE_BLOCKED)
                }
            }

        // Before Android 14 nothing reports the captured size, so a rotation is watched for.
        private val rotated =
            object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) = Unit

                override fun onDisplayRemoved(displayId: Int) = Unit

                override fun onDisplayChanged(displayId: Int) {
                    if (displayId != Display.DEFAULT_DISPLAY) return
                    val (width, height) = screenSize() ?: return
                    handler.post { resize(width, height) }
                }
            }

        private val tick =
            object : Runnable {
                override fun run() {
                    if (!offer.alive()) {
                        finish(null)
                        return
                    }
                    // Notifications or the channel switched off: Stop is gone, so the share is too.
                    if (!canNotify(this@ShareService)) {
                        finish(MediaWire.STATE_STOPPED)
                        return
                    }
                    handler.post(::beat)
                    main.postDelayed(this, TICK_MS)
                }
            }

        fun start() {
            LinkHooks.sharing.incrementAndGet()
            // Registered before the virtual display, as Android 14 requires.
            projection.registerCallback(projectionCallback, main)
            registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                getSystemService(DisplayManager::class.java)?.registerDisplayListener(rotated, main)
            }
            main.postDelayed(tick, TICK_MS)
            thread(name = "edgepad-share-read") { read() }
        }

        /**
         * Lets everything go. Capture stops here and now, whatever state the socket is in; the socket is closed once
         * [state] has left, or after [LAST_WORD_MS] if the link is stalled.
         */
        fun end(state: Int?) {
            if (ended) return
            ended = true
            main.removeCallbacks(tick)
            unregisterReceiver(screenOff)
            getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(rotated)
            projection.unregisterCallback(projectionCallback)
            projection.stop()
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
                display?.release()
                display = null
                encoder?.release()
                encoder = null
            }
            worker.quitSafely()
            LinkHooks.sharing.decrementAndGet()
        }

        /** Said from the share thread: ends this share if it is still the one running. */
        private fun over(
            state: Int?,
            line: Int?,
        ) {
            main.post {
                if (share !== this) return@post
                if (line != null) say(line)
                finish(state)
            }
        }

        private fun read() {
            try {
                if (!socket.open()) {
                    over(null, R.string.display_share_failed)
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
                    take(next)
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

        private fun take(record: MediaWire.Record) {
            if (!posted.tryAcquire(POSTED_WAIT_S, TimeUnit.SECONDS)) throw IOException("The encoder stopped")
            val seq =
                if (record.type == MediaWire.ACK) {
                    ByteBuffer.wrap(record.payload).order(ByteOrder.LITTLE_ENDIAN).int
                } else {
                    null
                }
            val type = record.type
            handler.post {
                if (seq != null) {
                    if (window.acknowledge(seq, SystemClock.elapsedRealtime())) keyframe()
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
            if (sourceWidth == 0) {
                val size = screenSize() ?: return over(MediaWire.STATE_FAILED, R.string.display_share_failed)
                sourceWidth = size.first
                sourceHeight = size.second
            }
            val next = encoderFor() ?: return noEncoder()
            encoder = next
            try {
                display =
                    projection.createVirtualDisplay(
                        "edgepad",
                        next.width,
                        next.height,
                        resources.displayMetrics.densityDpi,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        next.surface,
                        null,
                        handler,
                    )
            } catch (e: SecurityException) {
                Log.w(TAG, "The screen could not be mirrored", e)
                over(MediaWire.STATE_FAILED, R.string.display_share_failed)
                return
            } catch (e: IllegalStateException) {
                Log.w(TAG, "The screen could not be mirrored", e)
                over(MediaWire.STATE_FAILED, R.string.display_share_failed)
                return
            }
            send(MediaWire.STATE, byteArrayOf(MediaWire.STATE_LIVE.toByte()))
            config(next)
        }

        private fun noEncoder() = over(MediaWire.STATE_NO_ENCODER, R.string.display_share_no_encoder)

        private fun encoderFor(): ScreenEncoder? {
            val info = ScreenEncoder.hardwareAvc ?: return null
            val video = info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities ?: return null
            val (width, height) =
                shareSize(
                    sourceWidth,
                    sourceHeight,
                    maxWidth,
                    maxHeight,
                    video.widthAlignment,
                    video.heightAlignment,
                )
            return ScreenEncoder.create(width, height, handler, ::frame) {
                over(MediaWire.STATE_FAILED, R.string.display_share_failed)
            }
        }

        /** The captured area changed shape: a new encoder of the new size on the same virtual display. */
        private fun resize(
            width: Int,
            height: Int,
        ) {
            if (ended || width <= 0 || height <= 0) return
            if (width == sourceWidth && height == sourceHeight) return
            sourceWidth = width
            sourceHeight = height
            val old = encoder ?: return
            val next = encoderFor() ?: return noEncoder()
            encoder = next
            window.restart()
            config(next)
            display?.resize(next.width, next.height, resources.displayMetrics.densityDpi)
            display?.surface = next.surface
            old.release()
        }

        private fun config(of: ScreenEncoder) {
            val payload = ByteBuffer.allocate(CONFIG_LENGTH).order(ByteOrder.LITTLE_ENDIAN)
            payload.putShort(of.width.toShort())
            payload.putShort(of.height.toShort())
            payload.put(ScreenEncoder.FPS.toByte())
            send(MediaWire.CONFIG, payload.array())
        }

        // A still screen gives the encoder nothing to answer with, so the display is told to draw onto it again.
        private fun keyframe() {
            val current = encoder ?: return
            if (window.full) return
            current.requestKeyframe()
            val surface: Surface = current.surface
            display?.surface = null
            display?.surface = surface
        }

        private fun beat() {
            if (ended || encoder == null) return
            send(MediaWire.ALIVE)
            // Asked again while one is still owed: the first asking can land before the picture it was meant for.
            if (window.needsKeyframe) keyframe()
        }

        private fun frame(
            payload: ByteArray,
            key: Boolean,
        ) {
            // Nothing of a lock screen or a PIN entry leaves, even if the screen-off broadcast is still on its way.
            if (stopForLock()) return
            // More than a record may hold: left out, and the pictures after it wait for a keyframe.
            if (payload.size > MediaWire.MAX_LENGTH) {
                window.restart()
                return
            }
            val seq = window.take(key, SystemClock.elapsedRealtime()) ?: return
            val header = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
            header.putInt(seq)
            header.put((if (key) 1 else 0).toByte())
            header.putShort(window.delayMs.toShort())
            // Looked at once more, right before the write.
            if (stopForLock()) return
            send(MediaWire.FRAME, payload)
        }

        /** True when this picture must not leave: the share is ending, or the lock shows, which ends it. */
        private fun stopForLock(): Boolean {
            if (ended || dark) return true
            if (!locked()) return false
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

        // The panel's own pixels, turned as the screen is; the same on every Android version this app runs on.
        private fun screenSize(): Pair<Int, Int>? {
            val screen =
                getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
            val mode = screen.mode
            val sideways = screen.rotation == Surface.ROTATION_90 || screen.rotation == Surface.ROTATION_270
            return if (sideways) {
                mode.physicalHeight to mode.physicalWidth
            } else {
                mode.physicalWidth to mode.physicalHeight
            }
        }
    }

    companion object {
        private const val CONFIG_LENGTH = 5

        // Handed to the service in memory, so a consent is never stored and cannot outlive the process.
        private var offered: Offer? = null

        /** Which laptop the capture prompt now up was asked for. */
        var askedFor: String? = null

        /** Whether this phone's screen is being sent; [onChange] is told. Main thread only, as both are. */
        var running = false
            private set
        var onChange: (() -> Unit)? = null

        private fun changed(on: Boolean) {
            running = on
            onChange?.invoke()
        }

        private fun channel(
            context: Context,
            name: String,
        ) {
            val channel = NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_LOW)
            channel.setShowBadge(false)
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }

        /** Whether the notification with Stop would be seen; without it nothing is shared. */
        fun canNotify(context: Context): Boolean {
            channel(context, context.getString(R.string.display_share_channel))
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            val muted = manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE
            return manager.areNotificationsEnabled() && !muted
        }

        /** Right after the capture prompt's yes, while the app is on screen. */
        fun start(
            context: Context,
            offer: Offer,
        ) {
            offered = offer
            try {
                context.startForegroundService(Intent(context, ShareService::class.java))
            } catch (e: IllegalStateException) {
                refusedStart(context, e)
            } catch (e: SecurityException) {
                refusedStart(context, e)
            }
        }

        private fun refusedStart(
            context: Context,
            cause: Exception,
        ) {
            Log.w(TAG, "The share could not start", cause)
            offered = null
            Toast.makeText(context, R.string.display_share_failed, Toast.LENGTH_LONG).show()
        }

        fun stop(context: Context) {
            context.startService(Intent(context, ShareService::class.java).setAction(STOP_ACTION))
        }
    }
}
