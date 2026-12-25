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
import me.akshitbansal.edgepad.MainActivity
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.askCameraConsent
import me.akshitbansal.edgepad.askCameraPermission
import me.akshitbansal.edgepad.askCaptureFor
import me.akshitbansal.edgepad.link.LaptopConnections
import me.akshitbansal.edgepad.link.LinkService
import me.akshitbansal.edgepad.link.StreamAsks
import me.akshitbansal.edgepad.mediaSocket
import me.akshitbansal.edgepad.openAppIntent
import me.akshitbansal.edgepad.protocol.StreamKind
import me.akshitbansal.edgepad.protocol.StreamState
import me.akshitbansal.edgepad.protocol.TextKind
import java.lang.ref.WeakReference

private const val STOP_CAMERA = "me.akshitbansal.edgepad.STOP_CAMERA"
private const val CHANNEL_USE = "camera"
private const val CHANNEL_ASK = "camera_ask"
private const val NOTICE_USE = 8
private const val NOTICE_CAMERA_ASK = 9
private const val NOTICE_SCREEN_ASK = 10
private const val CAMERA_STREAM = 3

/** What each laptop was answered about the camera, and its name for the settings page. */
object CameraConsent {
    data class Answer(
        val id: String,
        val name: String,
        val allow: Boolean,
    )

    private fun stored(context: Context) = context.getSharedPreferences("camera_consent", Context.MODE_PRIVATE)

    fun all(context: Context): List<Answer> =
        stored(context)
            .all
            .mapNotNull { (id, value) -> (value as? String)?.let { Answer(id, it.drop(1), it.startsWith('1')) } }
            .sortedBy { it.name }

    fun of(
        context: Context,
        id: String,
    ): Boolean? = stored(context).getString(id, null)?.startsWith('1')

    fun put(
        context: Context,
        id: String,
        name: String,
        allow: Boolean,
    ) {
        stored(context).edit().putString(id, (if (allow) "1" else "0") + name).apply()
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
        asks.shown()
    }

    fun hidden(rebuilding: Boolean) {
        front = WeakReference(null)
        if (rebuilding) asks.rebuilt() else asks.hidden()
    }

    private fun laptop(id: String) = manager?.laptops?.firstOrNull { it.id == id }

    override fun consent(id: String): Boolean? = app?.let { CameraConsent.of(it, id) }

    override fun remember(
        id: String,
        name: String,
        allow: Boolean,
    ) {
        app?.let { CameraConsent.put(it, id, name, allow) }
    }

    override fun forget(id: String) {
        app?.let { CameraConsent.remove(it, id) }
    }

    // Before Edgepad has been on screen nothing is known, so nothing may start.
    override fun locked(): Boolean = app?.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false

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

    override fun askCapture(id: String) {
        screen?.askCaptureFor(id)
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

    override fun report(
        id: String,
        text: String,
    ) {
        manager?.sendTo(id, TextKind.STREAM_STATE.frame(text))
    }

    override fun openCamera(
        id: String,
        front: Boolean,
    ): Boolean {
        val context = app ?: return false
        val laptop = laptop(id) ?: return false
        val link = laptop.link ?: return false
        val notices = context.getSystemService(NotificationManager::class.java) ?: return false
        // The notification holds Stop: a camera nobody can see or stop is not opened.
        if (!notices.areNotificationsEnabled()) return false
        val socket = mediaSocket(context, laptop, CAMERA_STREAM)() ?: return false
        listen(context)
        notices.notify(NOTICE_USE, inUse(context, laptop.name))
        camera =
            PhoneCamera.start(
                context,
                socket,
                null,
                front,
                { laptop.link === link && link.connected },
                asks::cameraLive,
            ) { line ->
                asks.cameraOver(
                    when {
                        locked() -> StreamState.LOCKED
                        line == null || line == R.string.display_stopped -> StreamState.OFF
                        else -> StreamState.ERROR
                    },
                )
            }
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

    // While the camera is open only: the lock, and the notification's Stop.
    private fun listen(context: Context) {
        if (watch != null) return
        val heard =
            object : BroadcastReceiver() {
                override fun onReceive(
                    received: Context,
                    intent: Intent,
                ) {
                    if (intent.action == STOP_CAMERA) asks.stopCamera() else asks.phoneLocked()
                }
            }
        val filter = IntentFilter(STOP_CAMERA).apply { addAction(Intent.ACTION_SCREEN_OFF) }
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
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun inUse(
        context: Context,
        name: String,
    ): Notification {
        channel(context, CHANNEL_USE, R.string.camera_channel, NotificationManager.IMPORTANCE_LOW)
        val tap =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(STOP_CAMERA).setPackage(context.packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val icon = Icon.createWithResource(context, R.drawable.ic_close)
        return Notification
            .Builder(context, CHANNEL_USE)
            .setSmallIcon(R.drawable.ic_laptop)
            .setContentTitle(context.getString(R.string.camera_in_use, name))
            .setContentIntent(openAppIntent(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(icon, context.getString(R.string.camera_stop), tap).build())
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
                .setSmallIcon(R.drawable.ic_laptop)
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
