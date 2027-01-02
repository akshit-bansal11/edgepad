package me.akshitbansal.edgepad

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import me.akshitbansal.edgepad.MainActivity.Companion.LINGER_MS
import me.akshitbansal.edgepad.MainActivity.Companion.REQUEST_NOTIFICATIONS
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.link.LaptopConnections
import me.akshitbansal.edgepad.link.LinkService
import me.akshitbansal.edgepad.link.PhoneFeatures
import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.blob.BlobSender
import me.akshitbansal.edgepad.link.linkNotice
import me.akshitbansal.edgepad.link.notify.PhoneNotificationRelay
import me.akshitbansal.edgepad.link.notify.PhoneNotificationService
import me.akshitbansal.edgepad.link.xfer.Transfers
import me.akshitbansal.edgepad.overlay.FloatingDials
import me.akshitbansal.edgepad.protocol.BlobKind
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.video.CameraConsent
import me.akshitbansal.edgepad.video.Consents
import me.akshitbansal.edgepad.video.RemoteStreams
import me.akshitbansal.edgepad.widget.OverlayWidgetHub
import android.provider.Settings as SystemSettings

// What keeps the links alive while the app is away, the notification and the floating dials, as extensions on the
// activity.

/** Gives the links [LINGER_MS] and then ends them, unless a rebuild or a start comes first. */
internal fun MainActivity.lingerLinks() {
    handler.removeCallbacks(linger)
    if (!isChangingConfigurations && manager.laptops.any { it.link != null }) {
        handler.postDelayed(linger, LINGER_MS)
    }
}

/**
 * Brings [LinkService] in line with the links: running, with the selected laptop named, while one is connected and
 * Stay connected is on; stopped otherwise. It is only ever started while the activity is on screen, because
 * Android 12 and later refuse a foreground service start from the background, so a laptop that connects while
 * minimized waits for the next onStart. Stopping is allowed from anywhere, and when it happens with the app away
 * the links that remain get the usual wait.
 */
internal fun MainActivity.syncService() {
    syncLinkService()
    syncFloating()
    OverlayWidgetHub.onSelectionOrLinkChanged(applicationContext)
}

/** The title, the player, the cover or the play state changed: the notification and the widget follow. */
internal fun MainActivity.nowPlayingChanged() {
    syncLinkService()
    OverlayWidgetHub.onSelectionOrLinkChanged(applicationContext)
}

/**
 * The floating dials are up only while the app is away, the service holds the process, a laptop is connected
 * and the permission is held; any other state takes them down. Nothing is built while the switch is off.
 */
internal fun MainActivity.syncFloating() {
    val want = settings.floatingDials && !started && serviceUp && connected && SystemSettings.canDrawOverlays(this)
    if (!want) {
        floating?.hide()
        return
    }
    val dials = floating ?: FloatingDials(this, settings, state, { frame -> selected?.link?.send(frame) })
    floating = dials
    dials.show()
}

// Some connected laptop is allowed the camera, and Android has granted it to Edgepad.
private fun MainActivity.cameraWanted(): Boolean =
    settings.phoneCamera &&
        checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
        manager.laptops.any {
            it.connected && !it.state.guest && it.kind != Transport.BLUETOOTH &&
                CameraConsent.has(applicationContext, it.id)
        }

internal fun MainActivity.syncLinkService() {
    val kept = settings.stayConnected || RemoteStreams.asks.holdsLink
    val notice =
        if (kept) {
            linkNotice(
                manager.laptops,
                manager.selected,
                settings.clipboardSync,
                settings.seekBack,
                settings.seekForward,
                remoteEnabled = resources.getBoolean(R.bool.remote_enabled),
            )
        } else {
            null
        }
    if (notice == null) {
        if (!serviceUp) return
        serviceUp = false
        shownNotice = null
        LinkService.stop(applicationContext)
        manager.keepAlive = false
        ScreenWatch.stop(applicationContext, manager)
        if (!started) lingerLinks()
        return
    }
    if (!started && !serviceUp) return
    // Asked for only from the screen; in the background the service keeps what it has.
    val camera = if (started) cameraWanted() else LinkService.cameraHeld
    val retype = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && camera != LinkService.cameraHeld
    if (serviceUp && notice == shownNotice && !retype) return
    // Asked for when the service is first needed. A denial costs only the notification: the service runs anyway.
    if (!serviceUp) askNotifications()
    // Refused, the links get the usual linger and the next onStart tries again.
    val starting = !serviceUp
    if (!LinkService.show(applicationContext, notice, serviceUp, camera)) return
    serviceUp = true
    // A start carries no cover (see LinkService), so the next word from the laptop rewrites it with one.
    shownNotice = if (starting) notice.copy(cover = null) else notice
    // The process is held, so a laptop that drops in the background is still won back; see LaptopConnections.
    manager.keepAlive = true
    ScreenWatch.start(applicationContext, manager)
}

/**
 * Turning the laptop-notifications switch on or off: the laptop is told at once, and turning it on is what asks
 * Android 13 and later for the permission. Nothing is ever posted without it, so a refusal only leaves it silent.
 */
internal fun MainActivity.notifyChanged(on: Boolean) {
    for (laptop in manager.laptops) {
        if (laptop.connected && Feature.NOTIFY in laptop.state.features) {
            laptop.link?.send(ControlId.NOTIFY.set(if (on) 1 else 0))
        }
    }
    if (on) askNotifications(forced = true)
}

/** Developer mode as the selected laptop reports it, or as the last one reported it while none is connected. */
internal fun MainActivity.developerOn(): Boolean =
    if (connected) Feature.DEVELOPER in state.features else settings.developerMode

/**
 * The Developer mode switch: the laptop keeps the value, so it is only told, and its FEATURES that follow are the
 * confirmation. With no laptop connected the switch is disabled and this never runs.
 */
internal fun MainActivity.developerChanged(on: Boolean) {
    if (connected) manager.send(ControlId.DEVELOPER.set(if (on) 1 else 0))
}

/** The selected laptop's FEATURES: the cache follows them, and a page showing developer mode is redrawn. */
internal fun MainActivity.developerReported() {
    val on = Feature.DEVELOPER in state.features
    if (on == settings.developerMode) return
    settings.developerMode = on
    if (screen == Screen.SETTINGS || screen == Screen.OVERLAYS) goTo(screen)
}

// [forced] is the user's own tap, which asks again even when the service already did once.
internal fun MainActivity.askNotifications(forced: Boolean = false) {
    // Below Android 13 notifications need no permission, and the constant does not exist there.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    // One system prompt at a time: while another is up this waits for the next time the service is needed.
    // Not over the guide or the question after the first connection; onFinish and Continue ask once each is over.
    val unanswered = !forced && !settings.sharingAsked
    if (granted || (askedNotifications && !forced) || permissionPending || inIntro() || unanswered) return
    askedNotifications = true
    askPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
}

/**
 * Points every link's clipboard at the selected laptop alone; see
 * [me.akshitbansal.edgepad.link.ClipboardLinks].
 */
internal fun MainActivity.shareClipboard() = clipboard.links.refresh(manager.laptops, manager.selected)

/** Everything a link's blobs feed, brought in line with the laptops: the clipboard and the app lists. */
internal fun MainActivity.refreshBlobLinks() {
    shareClipboard()
    apps.refresh(manager.laptops)
    Transfers.attach(applicationContext, manager.laptops)
    syncPhoneNotify()
}

/** Whether the owner has let [PhoneNotificationService] read this phone's notifications. */
internal fun MainActivity.phoneNotifyAccess(): Boolean = phoneNotifyAccess(this)

private fun phoneNotifyAccess(context: Context): Boolean {
    val notifications = context.getSystemService(NotificationManager::class.java) ?: return false
    val service = ComponentName(context, PhoneNotificationService::class.java)
    return notifications.isNotificationListenerAccessGranted(service)
}

/**
 * The Send phone notifications switch. Turned on without access, the system's Notification access page opens; on the
 * way back [afterStart] syncs again.
 */
internal fun MainActivity.phoneNotifyChanged(on: Boolean) {
    if (on && !phoneNotifyAccess()) openListenerSettings()
    syncPhoneNotify()
}

internal fun MainActivity.openListenerSettings() {
    try {
        startActivity(Intent(SystemSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        Consents.systemAsked(SystemSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    } catch (e: ActivityNotFoundException) {
        openAppSettings()
    }
}

/** Whether Android keeps this app from posting notifications, whatever the app's own switches say. */
internal fun MainActivity.notificationsBlocked(): Boolean {
    val notifications = getSystemService(NotificationManager::class.java) ?: return false
    return !Notifications.canPost(this, notifications)
}

internal fun MainActivity.openNotificationSettings() {
    val intent =
        Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(SystemSettings.EXTRA_APP_PACKAGE, packageName)
    try {
        startActivity(intent)
        Consents.systemAsked(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
    } catch (e: ActivityNotFoundException) {
        openAppSettings()
    }
}

/**
 * Brings phonenotify in line with the switch and the access: every connected laptop hears TEXT 49 again when it
 * changes, and the relay sends to the connected laptops that named it too, and to none otherwise.
 */
internal fun MainActivity.syncPhoneNotify() = syncPhoneNotify(applicationContext, settings, manager)

/** [syncPhoneNotify] with no activity, for links made again while none exists. */
internal fun syncPhoneNotify(
    context: Context,
    settings: Settings,
    manager: LaptopConnections,
) {
    val on = settings.phoneNotify && phoneNotifyAccess(context)
    val textBox = settings.openOnTextBox
    if (on != PhoneFeatures.phoneNotify || textBox != PhoneFeatures.textBox) {
        PhoneFeatures.phoneNotify = on
        PhoneFeatures.textBox = textBox
        for (laptop in manager.laptops) {
            if (laptop.connected) laptop.link?.send(PhoneFeatures.frame())
        }
    }
    val wanted =
        manager.laptops.filter {
            it.connected && !it.state.guest && PhoneFeatures.on(Feature.PHONE_NOTIFY, it.state.features)
        }
    PhoneNotificationRelay.shared.targets =
        wanted.mapNotNull { laptop ->
            val link = laptop.link ?: return@mapNotNull null
            val ended = { !link.connected }
            val sender =
                BlobSender(link::send, laptop.kind, link::lastInputMs, ended, backlog = link::queued, lock = link.id)
            PhoneNotificationRelay.Target({ link.connected }) { label, data ->
                sender.send(BlobKind.PHONE_NOTIFICATION, label, data)
            }
        }
}

/**
 * Tells [LaptopConnections.screenOn] about the phone's screen while Stay connected holds the process. It holds only the
 * manager, never an activity, so it outlives one; start and stop are safe to repeat.
 */
internal object ScreenWatch {
    private var receiver: BroadcastReceiver? = null
    private var bound: LaptopConnections? = null

    fun start(
        app: Context,
        manager: LaptopConnections,
    ) {
        manager.screenOn = (app.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        if (receiver != null && bound === manager) return
        // A new activity with a new manager: the watch moves to it, never left on the one that was shut down.
        receiver?.let(app::unregisterReceiver)
        val watch =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    manager.screenOn = intent.action == Intent.ACTION_SCREEN_ON
                }
            }
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
        app.registerReceiver(watch, filter)
        receiver = watch
        bound = manager
    }

    fun stop(
        app: Context,
        manager: LaptopConnections,
    ) {
        receiver?.let(app::unregisterReceiver)
        receiver = null
        bound = null
        manager.screenOn = true
    }
}
