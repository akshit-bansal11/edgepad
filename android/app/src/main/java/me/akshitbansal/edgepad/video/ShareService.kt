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
import android.content.res.Resources
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import android.view.Display
import android.view.Surface
import android.widget.Toast
import me.akshitbansal.edgepad.LanguageResources
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.link.LinkHooks
import me.akshitbansal.edgepad.link.media.MediaSocket
import me.akshitbansal.edgepad.openAppIntent
import me.akshitbansal.edgepad.openBrightnessIntent
import me.akshitbansal.edgepad.openControlIntent
import me.akshitbansal.edgepad.protocol.MediaWire

private const val TAG = "ShareService"
private const val STOP_ACTION = "me.akshitbansal.edgepad.STOP_SHARE"
private const val REPOST_ACTION = "me.akshitbansal.edgepad.SHARE_NOTICE"
private const val CHANNEL = "share"
private const val NOTICE_ID = 7
private const val BRIGHTNESS_NOTICE_ID = 90
private const val TICK_MS = 1_000L

/**
 * This phone's screen, sent to one laptop to look at. It exists only between a tap followed by Android's own capture
 * prompt and the first of: Stop, the screen going off or locking, the laptop closing its socket, the link ending, the
 * app being swiped away or the projection being stopped by the system. Nothing restarts it.
 */
class ShareService : Service() {
    private val language = LanguageResources(this)

    override fun getResources(): Resources = language.of(super.getResources())

    /**
     * One yes from the capture prompt and where it goes. [connect] makes the unopened media socket, and [alive] says
     * on the main thread whether the link it belongs to still stands. Neither may hold an activity.
     */
    class Offer(
        val laptopId: String,
        val laptopName: String,
        val connect: () -> MediaSocket?,
        val alive: () -> Boolean,
        /** A paired laptop over the encrypted network link, not as a guest: the only one whose input is taken. */
        val trusted: () -> Boolean,
        /** Asked for as the whole screen ([asksWholeScreen]); only such a share is ever controllable. */
        val wholeScreen: Boolean,
        val resultCode: Int,
        val data: Intent,
        /** A Windows laptop can be this phone's Bluetooth speaker. */
        val windows: () -> Boolean,
    )

    private var share: Share? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        controlListener = ::controlChanged
    }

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
        controlListener = null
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
            wholeShare = offer.wholeScreen
            share?.begin()
            owner = offer.laptopId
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

    /** The switch, here or Android's own, changed while the screen is being sent. */
    private fun controlChanged() {
        val current = share ?: return
        if (!LaptopControlService.allowed(this)) LaptopControlService.live?.release()
        current.sayControl()
        keyboardFollows()
        if (canNotify(this)) {
            getSystemService(NotificationManager::class.java)?.notify(NOTICE_ID, notice(current.offer))
        }
    }

    private fun say(line: Int) = Toast.makeText(this, line, Toast.LENGTH_LONG).show()

    // The keyguard can still read unlocked for a while after the display goes off.
    private fun locked(): Boolean =
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false ||
            getSystemService(PowerManager::class.java)?.isInteractive != true

    private fun foreground(offer: Offer) {
        channel(this, getString(R.string.display_share_channel))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTICE_ID, notice(offer), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTICE_ID, notice(offer))
        }
    }

    private fun notice(offer: Offer): Notification {
        val stop = action(STOP_ACTION)
        val icon = Icon.createWithResource(this, R.drawable.ic_close)
        val title = if (share?.sounding == true) R.string.display_sharing_sound else R.string.display_sharing
        val builder =
            Notification
                .Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(title))
                .setContentText(offer.laptopName)
                .setContentIntent(openAppIntent(this))
                .setDeleteIntent(action(REPOST_ACTION))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(Notification.Action.Builder(icon, getString(R.string.display_share_stop), stop).build())
        if (!LaptopControlService.allowed(this)) {
            val name = getString(R.string.phone_control)
            builder.addAction(Notification.Action.Builder(icon, name, openControlIntent(this)).build())
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Shown at once, not after Android's ten-second grace.
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    /** A notification whose button leads to Android's page where brightness is allowed, each time the laptop asks. */
    private fun askToDim() {
        if (!canNotify(this)) return
        val icon = Icon.createWithResource(this, R.drawable.ic_notification)
        val open = openBrightnessIntent(this)
        val name = getString(R.string.control_brightness_open)
        val body = getString(R.string.control_brightness_body)
        val notice =
            Notification
                .Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.control_brightness_title))
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .addAction(Notification.Action.Builder(icon, name, open).build())
                .build()
        getSystemService(NotificationManager::class.java)?.notify(BRIGHTNESS_NOTICE_ID, notice)
        say(R.string.control_brightness_title)
    }

    private fun action(name: String): PendingIntent =
        PendingIntent.getService(
            this,
            0,
            Intent(this, ShareService::class.java).setAction(name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** One share: the projection, its virtual display and what watches them; the sending is [MediaSender]'s. */
    private inner class Share(
        val offer: Offer,
        private val projection: MediaProjection,
        socket: MediaSocket,
    ) : MediaSender(
            socket,
            getSystemService(KeyguardManager::class.java),
            "edgepad-share",
            R.string.display_share_failed,
            R.string.display_share_no_encoder,
        ) {
        private var display: VirtualDisplay? = null

        override val flex = FlexRate()
        private val settings = Settings(this@ShareService)
        private val levels = PhoneLevels(this@ShareService)

        /** Read every second, so a change in Settings reaches a running share. */
        override fun ownLimit(): RateLimit = ownRate(settings)

        /** The captured area: the screen, or from Android 14 the one app the person chose. */
        @Volatile private var sourceWidth = 0

        @Volatile private var sourceHeight = 0

        private val projectionCallback =
            object : MediaProjection.Callback() {
                override fun onStop() = finish(MediaWire.STATE_STOPPED)

                override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
                    visible = isVisible
                    soundHidden(!isVisible)
                    if (!isVisible) LaptopControlService.live?.release()
                }

                override fun onCapturedContentResize(
                    width: Int,
                    height: Int,
                ) {
                    handler.post { resized(width, height) }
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
                    handler.post { resized(width, height) }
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
                    beat()
                    main.postDelayed(this, TICK_MS)
                }
            }

        private var visible = true

        override fun controlAllowed(): Boolean =
            offer.wholeScreen && offer.trusted() && LaptopControlService.allowed(this@ShareService)

        // Told and set only while Control from the laptop is on; otherwise neither can be changed from there.
        override fun level(kind: Int): Int = if (controlAllowed()) levels.read(kind) else MediaWire.LEVEL_FIXED

        override fun setLevel(
            kind: Int,
            value: Int,
        ) {
            if (!controlAllowed() || dark || locked()) return
            if (kind == MediaWire.LEVEL_BRIGHTNESS && !levels.mayDim) {
                main.post { askToDim() }
                return
            }
            levels.set(kind, value)
        }

        // The scope is the offer's: true only when Android could give nothing but the whole screen.
        // Android 9 cannot capture what it plays: the laptop is told there is none, and shows no speaker.
        override fun soundAllowed(): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && soundMayBeSent(offer.wholeScreen, maySendSound())

        override fun soundElsewhere(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && offer.windows()

        /** Whether the notification says that sound is being sent. The main thread's. */
        var sounding = false
            private set

        override fun soundSending(on: Boolean) {
            main.post {
                if (share !== this || sounding == on) return@post
                sounding = on
                if (canNotify(this@ShareService)) {
                    getSystemService(NotificationManager::class.java)?.notify(NOTICE_ID, notice(offer))
                }
            }
        }

        override fun captureSound(
            into: SoundQueue,
            onSound: () -> Unit,
            onFailed: () -> Unit,
        ): SoundCapture? = SoundCapture.start(this@ShareService, projection, into, onSound, onFailed)

        override fun input(record: MediaWire.Record) {
            val service = LaptopControlService.live ?: return
            // A stroke goes on piece by piece after its record, so each piece asks again, as a press would.
            val piece = ControlInput.Pointer(Press.DOWN, 0, 0)
            val stillOpen = {
                val closed = gate().closedBy(piece)
                closed?.let(LaptopControlService::note)
                closed == null
            }
            val act = { input: ControlInput -> service.act(input, sourceWidth to sourceHeight, stillOpen) }
            val said = ControlInput.of(record)
            val gate = gate()
            gate.closedBy(said)?.let(LaptopControlService::note)
            gate.pass(said, act, service::release)
        }

        private fun gate(): ControlGate =
            ControlGate(
                switchOn = LaptopControlService.allowed(this@ShareService),
                shareLive = !ended && !dark,
                ownSocket = share === this,
                trusted = offer.trusted(),
                unlocked = !locked(),
                wholeScreen = offer.wholeScreen,
                visible = visible,
                noQuestion = !Consents.showing(),
                settingShown = Consents.settingShown(),
                alive = offer.alive(),
                configured = configured,
            )

        fun begin() {
            LinkHooks.sharing.incrementAndGet()
            // Registered before the virtual display, as Android 14 requires.
            projection.registerCallback(projectionCallback, main)
            registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                getSystemService(DisplayManager::class.java)?.registerDisplayListener(rotated, main)
            }
            main.postDelayed(tick, TICK_MS)
            start()
        }

        /** Capture stops here and now, whatever state the socket is in. */
        override fun end(state: Int?) {
            if (ended) return
            main.removeCallbacks(tick)
            unregisterReceiver(screenOff)
            getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(rotated)
            projection.unregisterCallback(projectionCallback)
            projection.stop()
            LaptopControlService.live?.release()
            levels.putBack()
            super.end(state)
            LinkHooks.sharing.decrementAndGet()
        }

        override fun releaseSource() {
            display?.release()
            display = null
        }

        /** Said from any thread: ends this share if it is still the one running. */
        override fun over(
            state: Int?,
            line: Int?,
        ) {
            main.post {
                if (share !== this) return@post
                if (line != null) say(line)
                finish(state)
            }
        }

        override fun sourceSize(): Pair<Int, Int>? {
            if (sourceWidth == 0) {
                val size = screenSize() ?: return null
                sourceWidth = size.first
                sourceHeight = size.second
            }
            return sourceWidth to sourceHeight
        }

        override fun attach(to: ScreenEncoder): Boolean {
            try {
                display =
                    projection.createVirtualDisplay(
                        "edgepad",
                        to.width,
                        to.height,
                        resources.displayMetrics.densityDpi,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        to.surface,
                        null,
                        handler,
                    )
                return true
            } catch (e: SecurityException) {
                Log.w(TAG, "The screen could not be mirrored", e)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "The screen could not be mirrored", e)
            }
            over(MediaWire.STATE_FAILED, R.string.display_share_failed)
            return false
        }

        override fun replace(to: ScreenEncoder) {
            display?.resize(to.width, to.height, resources.displayMetrics.densityDpi)
            display?.surface = to.surface
        }

        // A still screen gives the encoder nothing to answer with, so the display is told to draw onto it again.
        override fun redraw(to: ScreenEncoder) {
            val surface: Surface = to.surface
            display?.surface = null
            display?.surface = surface
        }

        /** The captured area changed shape. */
        private fun resized(
            width: Int,
            height: Int,
        ) {
            if (width <= 0 || height <= 0 || (width == sourceWidth && height == sourceHeight)) return
            sourceWidth = width
            sourceHeight = height
            refit()
        }

        // The panel's own pixels, turned as the screen is; the same on every Android version this app runs on.
        private fun screenSize(): Pair<Int, Int>? {
            val screen =
                getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
            val mode = screen.mode
            return turned(mode.physicalWidth, mode.physicalHeight, screen.rotation)
        }
    }

    companion object {
        // Handed to the service in memory, so a consent is never stored and cannot outlive the process.
        private var offered: Offer? = null

        /** Whether this phone's screen is being sent; [onChange] is told. Main thread only, as both are. */
        var running = false
            private set

        /** The laptop it is going to while [running]. */
        var owner: String? = null
            private set
        var onChange: (() -> Unit)? = null

        // Set while the service lives, so a change of the control switch reaches the share that is running.
        private var controlListener: (() -> Unit)? = null

        private var wholeShare = true

        /** A share the laptop may control, once its switches are on, is running. */
        val controllable: Boolean get() = running && wholeShare

        // Whether control was live when the keyboard was last looked at.
        private var controlLive = false

        private fun keyboardFollows() {
            val service = LaptopControlService.live
            val now = controllable && service != null && LaptopControlService.allowed(service)
            when (keyboardMove(controlLive, now)) {
                KeyboardMove.TAKE -> service?.takeKeyboard()
                KeyboardMove.LEAVE -> EdgepadKeyboard.live?.leaveIfIdle()
                KeyboardMove.NOTHING -> Unit
            }
            controlLive = now
        }

        /** The running share was not asked for as the whole screen, so control starts with the next one. */
        val controlWaits: Boolean get() = running && !wholeShare

        /** Main thread only. Does nothing while no screen is being sent. */
        fun controlSwitched() {
            controlListener?.invoke()
        }

        private fun changed(on: Boolean) {
            running = on
            val to = owner
            if (!on) owner = null
            if (!on) {
                RemoteStreams.asks.shareEnded()
            } else if (to != null) {
                RemoteStreams.asks.shareStarted(to)
            }
            onChange?.invoke()
            keyboardFollows()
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
            // A laptop that asked would otherwise stay on "starting".
            RemoteStreams.asks.shareEnded()
            Toast.makeText(context, R.string.display_share_failed, Toast.LENGTH_LONG).show()
        }

        fun stop(context: Context) {
            context.startService(Intent(context, ShareService::class.java).setAction(STOP_ACTION))
        }
    }
}
