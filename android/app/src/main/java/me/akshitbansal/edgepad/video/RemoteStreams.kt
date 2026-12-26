package me.akshitbansal.edgepad.video

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import me.akshitbansal.edgepad.MainActivity
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.askCameraConsent
import me.akshitbansal.edgepad.askCameraPermission
import me.akshitbansal.edgepad.askCapture
import me.akshitbansal.edgepad.askShowScreen
import me.akshitbansal.edgepad.link.LaptopConnections
import me.akshitbansal.edgepad.link.LaptopLink
import me.akshitbansal.edgepad.link.LinkService
import me.akshitbansal.edgepad.link.StreamAsks
import me.akshitbansal.edgepad.link.streamPeer
import me.akshitbansal.edgepad.mediaSocket
import me.akshitbansal.edgepad.openAppIntent
import me.akshitbansal.edgepad.protocol.StreamKind
import me.akshitbansal.edgepad.protocol.StreamState
import me.akshitbansal.edgepad.protocol.TextKind
import me.akshitbansal.edgepad.syncService
import java.lang.ref.WeakReference

private const val STOP_CAMERA = "me.akshitbansal.edgepad.STOP_CAMERA"
private const val SWIPED = "me.akshitbansal.edgepad.CAMERA_NOTICE"
private const val CHANNEL_USE = "camera"
private const val CHANNEL_ASK = "camera_ask"
private const val NOTICE_USE = 8
private const val NOTICE_CAMERA_ASK = 9
private const val NOTICE_SCREEN_ASK = 10
private const val CAMERA_STREAM = 3

/**
 * The name in a stored answer, or null when the answer is not a yes. Builds before this also kept a no ("0"), which
 * now counts as never asked.
 */
internal fun allowedName(stored: Any?): String? = (stored as? String)?.takeIf { it.startsWith('1') }?.drop(1)

/** The laptops allowed the camera, and their names for the settings page. */
object CameraConsent {
    data class Answer(
        val id: String,
        val name: String,
    )

    private fun stored(context: Context) = context.getSharedPreferences("camera_consent", Context.MODE_PRIVATE)

    fun all(context: Context): List<Answer> =
        stored(context)
            .all
            .keys
            .toList()
            .mapNotNull { id -> name(context, id)?.let { Answer(id, it) } }
            .sortedBy { it.name }

    fun has(
        context: Context,
        id: String,
    ): Boolean = name(context, id) != null

    // An old no is dropped as it is read.
    private fun name(
        context: Context,
        id: String,
    ): String? {
        val value = stored(context).all[id] ?: return null
        return allowedName(value) ?: null.also { remove(context, id) }
    }

    fun put(
        context: Context,
        id: String,
        name: String,
    ) {
        stored(context).edit().putString(id, "1$name").apply()
    }

    fun remove(
        context: Context,
        id: String,
    ) {
        stored(context).edit().remove(id).apply()
    }
}

/**
 * [StreamAsks] on a real phone. It outlives the activity, as the links do: [screen] is set only while Edgepad is on
 * screen. Nothing is registered, listened to or shown until a laptop asks.
 */
object RemoteStreams : StreamAsks.Host {
    val asks = StreamAsks(this)

    // Weakly: an object outlives every activity, and must hold none.
    private var held = WeakReference<Context>(null)
    private var front = WeakReference<MainActivity>(null)

    /** The activity last on screen, which may still be there and keeps the service in step while it is away. */
    private var last = WeakReference<MainActivity>(null)
    private var awake: PowerManager.WakeLock? = null
    private val app: Context? get() = held.get()
    private val screen: MainActivity? get() = front.get()
    private var manager: LaptopConnections? = null
    private var camera: PhoneCamera.Session? = null
    private var watch: BroadcastReceiver? = null
    private val main by lazy { Handler(Looper.getMainLooper()) }

    fun shown(
        activity: MainActivity,
        links: LaptopConnections,
    ) {
        held = WeakReference(activity.applicationContext)
        manager = links
        front = WeakReference(activity)
        last = front
        asks.shown()
    }

    fun hidden(rebuilding: Boolean) {
        front = WeakReference(null)
        if (rebuilding) asks.rebuilt() else asks.hidden()
    }

    private fun laptop(id: String) = manager?.laptops?.firstOrNull { it.id == id }

    override fun peer(id: String): StreamAsks.Peer? = laptop(id)?.let(::streamPeer)

    override fun cameraOn(): Boolean = app?.let { Settings(it).phoneCamera } != false

    override fun allowed(id: String): Boolean = app?.let { CameraConsent.has(it, id) } == true

    override fun remember(
        id: String,
        name: String,
    ) {
        app?.let { CameraConsent.put(it, id, name) }
    }

    override fun forget(id: String) {
        app?.let { CameraConsent.remove(it, id) }
    }

    // Before Edgepad has been on screen nothing is known, so nothing may start. The keyguard can still read unlocked
    // for a while after the display goes off, so the display is asked too.
    override fun ready(): Boolean {
        val context = app ?: return false
        val locked = context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false
        return !locked && context.getSystemService(PowerManager::class.java)?.isInteractive == true
    }

    override fun visible(): Boolean = screen != null

    override fun background(): Boolean = LinkService.cameraHeld

    override fun permitted(): Boolean =
        app?.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    override fun askConsent(peer: StreamAsks.Peer) {
        screen?.askCameraConsent(peer)
    }

    override fun dismissConsent() {
        screen?.consentDialog?.dismiss()
    }

    override fun askPermission() {
        screen?.askCameraPermission()
    }

    override fun askShow(peer: StreamAsks.Peer) {
        screen?.askShowScreen(peer)
    }

    override fun dismissShow() {
        screen?.screenDialog?.dismiss()
    }

    override fun askCapture(code: Int) {
        screen?.askCapture(code)
    }

    override fun sharingWith(): String? = ShareService.owner

    override fun stopShare() {
        app?.let(ShareService::stop)
    }

    override fun after(
        ms: Long,
        block: () -> Unit,
    ) {
        main.postDelayed(block, ms)
    }

    override fun stayAwake(ms: Long) {
        val power = app?.getSystemService(PowerManager::class.java) ?: return
        val lock = awake ?: power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "edgepad:camera")
        lock.setReferenceCounted(false)
        lock.acquire(ms)
        awake = lock
    }

    override fun sleep() {
        awake?.takeIf { it.isHeld }?.release()
    }

    // Posted: the controller is in the middle of its own change.
    override fun cameraChanged() {
        Handler(Looper.getMainLooper()).post(::holdLink)
    }

    private fun holdLink() {
        val activity = last.get()
        if (activity != null && !activity.isDestroyed) return activity.syncService()
        // No activity left to do it: with Stay connected off nothing else would ever end the links kept for the camera.
        val context = app ?: return
        if (asks.holdsLink || Settings(context).stayConnected) return
        manager?.closeAll(LaptopLink.Cause.ENDED, goodbye = false)
        LinkService.stop(context)
    }

    override fun report(
        id: String,
        text: String,
    ) {
        manager?.sendTo(id, TextKind.STREAM_STATE.frame(text))
    }

    override fun canShowCamera(): Boolean {
        val context = app ?: return false
        val notices = context.getSystemService(NotificationManager::class.java) ?: return false
        // Made before it is looked at: a channel not yet there reads as nothing.
        channel(context, CHANNEL_USE, R.string.camera_channel, NotificationManager.IMPORTANCE_LOW)
        val importance = notices.getNotificationChannel(CHANNEL_USE)?.importance
        return notices.areNotificationsEnabled() && importance != NotificationManager.IMPORTANCE_NONE
    }

    override fun showCamera(name: String) {
        val context = app ?: return
        listen(context)
        context.getSystemService(NotificationManager::class.java)?.notify(NOTICE_USE, inUse(context, name))
    }

    override fun openCamera(
        id: String,
        front: Boolean,
        resumed: Boolean,
    ): Boolean {
        val context = app ?: return false
        val laptop = laptop(id) ?: return false
        val link = laptop.link ?: return false
        val socket = mediaSocket(context, laptop, CAMERA_STREAM)() ?: return false
        camera =
            PhoneCamera.start(
                context,
                socket,
                null,
                front,
                { laptop.link === link && link.connected },
                asks::cameraLive,
                { line ->
                    asks.cameraOver(
                        when {
                            !ready() -> StreamState.LOCKED
                            line == null || line == R.string.display_stopped -> StreamState.OFF
                            else -> StreamState.ERROR
                        },
                    )
                },
                // A camera that was already running goes on behind the lock; a first opening does not.
                { resumed || ready() },
            )
        return true
    }

    override fun flipCamera(front: Boolean) {
        camera?.switchCamera()
    }

    override fun closeCamera() {
        camera?.stop()
        camera = null
        val context = app ?: return
        watch?.let(context::unregisterReceiver)
        watch = null
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTICE_USE)
    }

    // While the camera runs only: the display, and the notification with its Stop and its switches.
    private fun listen(context: Context) {
        if (watch != null) return
        val heard =
            object : BroadcastReceiver() {
                override fun onReceive(
                    received: Context,
                    intent: Intent,
                ) {
                    if (intent.action == Intent.ACTION_SCREEN_OFF) asks.displayOff() else asks.noticesChanged()
                }
            }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        filter.addAction(NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED)
        filter.addAction(NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(heard, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(heard, filter)
        }
        watch = heard
    }

    private fun channel(
        context: Context,
        id: String,
        name: Int,
        importance: Int,
    ) {
        val channel = NotificationChannel(id, context.getString(name), importance)
        channel.setShowBadge(false)
        channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun own(
        context: Context,
        action: String,
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, CameraNoticeReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun inUse(
        context: Context,
        name: String,
    ): Notification {
        val icon = Icon.createWithResource(context, R.drawable.ic_close)
        val stop = own(context, STOP_CAMERA)
        return Notification
            .Builder(context, CHANNEL_USE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.camera_in_use, name))
            .setContentIntent(openAppIntent(context))
            .setDeleteIntent(own(context, SWIPED))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(Notification.Action.Builder(icon, context.getString(R.string.camera_stop), stop).build())
            .build()
    }

    override fun notify(
        peer: StreamAsks.Peer,
        kind: StreamKind,
    ) {
        val context = app ?: return
        channel(context, CHANNEL_ASK, R.string.camera_ask_channel, NotificationManager.IMPORTANCE_HIGH)
        val line = if (kind == StreamKind.CAMERA) R.string.camera_wants else R.string.screen_wants
        val text = context.getString(line, peer.name)
        val notice =
            Notification
                .Builder(context, CHANNEL_ASK)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(text)
                .setStyle(Notification.BigTextStyle().setBigContentTitle(peer.name).bigText(text))
                .setContentIntent(openAppIntent(context))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build()
        context.getSystemService(NotificationManager::class.java)?.notify(ask(kind), notice)
    }

    override fun clearNotice(kind: StreamKind) {
        app?.getSystemService(NotificationManager::class.java)?.cancel(ask(kind))
    }

    private fun ask(kind: StreamKind): Int = if (kind == StreamKind.CAMERA) NOTICE_CAMERA_ASK else NOTICE_SCREEN_ASK
}

/** Stop and the swipe on the camera's notification. Declared not exported, so no other app can send either. */
class CameraNoticeReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.action) {
            STOP_CAMERA -> RemoteStreams.asks.stopCamera()
            SWIPED -> RemoteStreams.asks.noticeSwiped()
        }
    }
}
