package me.akshitbansal.edgepad.link

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Resources
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import me.akshitbansal.edgepad.LanguageResources
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.RemoteActivity
import me.akshitbansal.edgepad.SendCopiedActivity
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.openAppIntent
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.surface.Seek

private const val DISCONNECT_ACTION = "me.akshitbansal.edgepad.DISCONNECT"

/**
 * Keeps the process, and so the links, alive while Edgepad is minimized: a foreground service that does nothing
 * but exist and show one notification. The links themselves stay [LaptopConnections]'s; this holds no state of
 * their own.
 *
 * It runs while at least one laptop is connected and Stay connected is on. The activity starts it only while it is
 * on screen, because Android 12 and later refuse to start a foreground service from the background, and stops it
 * when the last link goes. The type is connectedDevice, whose Android 14 runtime prerequisite is one of a short
 * list of permissions; CHANGE_WIFI_MULTICAST_STATE, already declared for finding laptops, is on it, as is
 * BLUETOOTH_CONNECT.
 *
 * It also runs while a link that dropped is being won back, with a notification that says so, so that the
 * retries go on with the app minimized; they run out after a few attempts like any others, and the service with them.
 *
 * The notification's Disconnect ends every link through [LinkHooks] and stops this service.
 */
class LinkService : Service() {
    private val language = LanguageResources(this)

    override fun getResources(): Resources = language.of(super.getResources())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent == null || intent.action == DISCONNECT_ACTION) {
            // Whether or not an activity is there to answer, the service has no reason left to run.
            if (intent != null) LinkHooks.disconnectAll?.invoke()
            stopSelf()
            return START_NOT_STICKY
        }
        // A media button is a tap and nothing else: it must not rebuild the notification from extras it lacks.
        val media = NoticeAction.entries.firstOrNull { it.intentAction == intent.action }
        if (media != null) {
            val settings = Settings(this)
            media.frame(settings.seekBack, settings.seekForward)?.let { LinkHooks.sendToSelected?.invoke(it) }
            return START_NOT_STICKY
        }
        // The cover is not carried here: it comes with the next rewrite, which LinkService.show sends straight to the
        // notification once the service runs.
        val notice =
            LinkNotice(
                intent.getStringExtra(EXTRA_NAME).orEmpty(),
                intent.getIntExtra(EXTRA_OTHERS, 0),
                intent.getBooleanExtra(EXTRA_RECONNECTING, false),
                intent.getBooleanExtra(EXTRA_SHARING, false),
                intent.getStringExtra(EXTRA_PLAYING).orEmpty(),
                intent.getStringExtra(EXTRA_APP).orEmpty(),
                isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false),
                seekBack = intent.getIntExtra(EXTRA_SEEK_BACK, 0),
                seekForward = intent.getIntExtra(EXTRA_SEEK_FORWARD, 0),
                fromAway = intent.getBooleanExtra(EXTRA_FROM_AWAY, false),
            )
        hold(build(this, notice), intent.getBooleanExtra(EXTRA_CAMERA, false))
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        cameraHeld = false
        super.onDestroy()
    }

    /**
     * With [camera] the service also takes the camera type, so a laptop the person allowed may use the camera while
     * Edgepad is minimized. Android grants that only to a service started while on screen; the camera stays closed
     * until the laptop asks. Before Android 11 any foreground service may open it.
     */
    private fun hold(
        notification: Notification,
        camera: Boolean,
    ) {
        val typed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        if (camera && typed) {
            try {
                val both =
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                startForeground(NOTICE_ID, notification, both)
                cameraHeld = true
                return
            } catch (e: SecurityException) {
                Log.w("Edgepad", "The camera type was not allowed", e)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTICE_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            // Android 9's services have no type.
            startForeground(NOTICE_ID, notification)
        }
        cameraHeld = !typed
    }

    companion object {
        private val ROW_IDS =
            listOf(
                NoticeAction.VOLUME_DOWN to R.id.notice_volume_down,
                NoticeAction.MUTE to R.id.notice_mute,
                NoticeAction.VOLUME_UP to R.id.notice_volume_up,
                NoticeAction.REMOTE to R.id.notice_remote,
            )
        private const val CHANNEL = "link"
        private const val NOTICE_ID = 1
        private const val EXTRA_NAME = "name"
        private const val EXTRA_OTHERS = "others"
        private const val EXTRA_RECONNECTING = "reconnecting"
        private const val EXTRA_SHARING = "sharing"
        private const val EXTRA_PLAYING = "playing"
        private const val EXTRA_APP = "app"
        private const val EXTRA_IS_PLAYING = "isPlaying"
        private const val EXTRA_SEEK_BACK = "seekBack"
        private const val EXTRA_SEEK_FORWARD = "seekForward"
        private const val EXTRA_FROM_AWAY = "fromAway"
        private const val EXTRA_CAMERA = "camera"

        /** Whether the running service lets the camera open while Edgepad is not on screen. */
        var cameraHeld = false
            private set

        /**
         * Starts the service with [notice], or rewrites its notification when it is already running; [running] is the
         * caller's own knowledge of which. Only from the foreground: the caller checks, as the start is refused
         * otherwise. False when the start was refused all the same: Android 12 and later throw
         * ForegroundServiceStartNotAllowedException, an IllegalStateException, in more cases than the caller can see.
         */
        fun show(
            context: Context,
            notice: LinkNotice,
            running: Boolean,
            camera: Boolean,
        ): Boolean {
            // A running service changes its type only by being started again.
            val typed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
            if (running && (!typed || camera == cameraHeld)) {
                context.getSystemService(NotificationManager::class.java)?.notify(NOTICE_ID, build(context, notice))
                return true
            }
            return try {
                context.startForegroundService(
                    Intent(context, LinkService::class.java)
                        .putExtra(EXTRA_NAME, notice.name)
                        .putExtra(EXTRA_OTHERS, notice.others)
                        .putExtra(EXTRA_RECONNECTING, notice.reconnecting)
                        .putExtra(EXTRA_SHARING, notice.sharing)
                        .putExtra(EXTRA_PLAYING, notice.playing)
                        .putExtra(EXTRA_APP, notice.app)
                        .putExtra(EXTRA_IS_PLAYING, notice.isPlaying)
                        .putExtra(EXTRA_SEEK_BACK, notice.seekBack)
                        .putExtra(EXTRA_SEEK_FORWARD, notice.seekForward)
                        .putExtra(EXTRA_FROM_AWAY, notice.fromAway)
                        .putExtra(EXTRA_CAMERA, camera),
                )
                true
            } catch (e: RuntimeException) {
                Log.w("Edgepad", "The link service was not allowed to start", e)
                false
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LinkService::class.java))
        }

        private fun tap(
            context: Context,
            action: NoticeAction,
        ): PendingIntent {
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            // Send copied and Remote open a screen, which Android shows only on an unlocked phone; the rest stay in
            // the service and work from the lock screen.
            val screen =
                when (action) {
                    NoticeAction.SEND_COPIED -> {
                        Intent(context, SendCopiedActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    }

                    NoticeAction.REMOTE -> {
                        Intent(context, RemoteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }

                    else -> {
                        null
                    }
                }
            if (screen != null) return PendingIntent.getActivity(context, 0, screen, flags)
            val service = Intent(context, LinkService::class.java).setAction(action.intentAction)
            return PendingIntent.getService(context, 0, service, flags)
        }

        /** [noticeRow]'s buttons; those it leaves out are hidden. Icons only, so large text changes no size. */
        private fun row(
            context: Context,
            notice: LinkNotice,
            title: CharSequence,
            text: CharSequence,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.notice_row)
            views.setTextViewText(R.id.notice_title, title)
            views.setTextViewText(R.id.notice_text, text)
            val shown = noticeRow(notice)
            for ((action, id) in ROW_IDS) {
                if (action !in shown) {
                    views.setViewVisibility(id, View.GONE)
                    continue
                }
                views.setViewVisibility(id, View.VISIBLE)
                views.setContentDescription(id, action.text(context, notice))
                views.setOnClickPendingIntent(id, tap(context, action))
            }
            return views
        }

        private fun build(
            context: Context,
            notice: LinkNotice,
        ): Notification {
            // Low importance: no sound and no peek, because this is a status and never news.
            val name = context.getString(R.string.link_channel)
            val channel = NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_LOW)
            channel.setShowBadge(false)
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
            val title =
                when {
                    notice.reconnecting -> {
                        context.getString(R.string.link_notice_reconnecting, notice.name)
                    }

                    notice.others > 0 -> {
                        context.resources
                            .getQuantityString(R.plurals.link_notice_more, notice.others, notice.name, notice.others)
                    }

                    notice.fromAway -> {
                        context.getString(R.string.link_notice_from_away)
                    }

                    else -> {
                        context.getString(R.string.link_notice, notice.name)
                    }
                }
            val open = openAppIntent(context)
            // The Disconnect button ends every link, and a laptop being won back too, so it says all of that.
            val disconnectLabel =
                when {
                    notice.reconnecting -> R.string.lost_stop
                    notice.others > 0 -> R.string.device_disconnect_all
                    else -> R.string.device_disconnect
                }
            val actions =
                noticeActions(notice).map {
                    val disconnect = it == NoticeAction.DISCONNECT
                    val label = if (disconnect) context.getString(disconnectLabel) else it.text(context, notice)
                    Notification.Action
                        .Builder(Icon.createWithResource(context, it.icon(notice)), label, tap(context, it))
                        .build()
                }
            val text =
                context.getString(
                    when {
                        notice.reconnecting -> R.string.link_notice_reconnecting_text
                        notice.sharing -> R.string.link_notice_text_clipboard
                        else -> R.string.link_notice_text
                    },
                )
            val playing = !notice.reconnecting && notice.playing.isNotEmpty()
            val shownTitle = if (playing) notice.playing else title
            val shownText = if (playing) notice.app.ifEmpty { text } else text
            val builder =
                Notification
                    .Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(shownTitle)
                    .setContentText(shownText)
                    .setContentIntent(open)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setCategory(Notification.CATEGORY_SERVICE)
            // What plays, for the lock screen: the song over its app, the connection moved to the line above.
            if (playing) {
                builder
                    .setSubText(title)
                    .setLargeIcon(notice.cover)
            }
            actions.forEach { builder.addAction(it) }
            // Three media buttons show collapsed; while reconnecting the one Stop button is all there is. Android
            // takes five buttons at most, so the rest are a row of Edgepad's own in the opened notification.
            if (actions.size > 1) {
                builder.setCustomBigContentView(row(context, notice, shownTitle, shownText))
                builder.setStyle(Notification.DecoratedMediaCustomViewStyle().setShowActionsInCompactView(0, 1, 2))
            } else {
                builder.setStyle(Notification.BigTextStyle().bigText(text))
            }
            return builder.build()
        }
    }
}

/** The buttons of the notification; [noticeActions] and [noticeRow] say which show where. */
internal enum class NoticeAction(
    val intentAction: String,
    private val fixedIcon: Int,
    private val fixedLabel: Int,
    private val fixedFrame: Frame?,
) {
    SEEK_BACK("me.akshitbansal.edgepad.SEEK_BACK", R.drawable.ic_notice_seek_back, R.plurals.surface_seek_back, null),
    SEEK_FORWARD(
        "me.akshitbansal.edgepad.SEEK_FORWARD",
        R.drawable.ic_notice_seek_forward,
        R.plurals.surface_seek_forward,
        null,
    ),
    MUTE(
        "me.akshitbansal.edgepad.MUTE",
        R.drawable.ic_notice_mute,
        R.string.surface_mute_toggle,
        ActionId.MUTE_TOGGLE.frame(),
    ),
    VOLUME_DOWN(
        "me.akshitbansal.edgepad.VOLUME_DOWN",
        R.drawable.ic_notice_volume_down,
        R.string.notice_volume_down,
        ActionId.VOLUME_DOWN.frame(),
    ),
    PLAY_PAUSE(
        "me.akshitbansal.edgepad.PLAY_PAUSE",
        R.drawable.ic_notice_play,
        R.string.notice_play,
        ActionId.PLAY_PAUSE.frame(),
    ),
    VOLUME_UP(
        "me.akshitbansal.edgepad.VOLUME_UP",
        R.drawable.ic_notice_volume_up,
        R.string.notice_volume_up,
        ActionId.VOLUME_UP.frame(),
    ),
    REMOTE("me.akshitbansal.edgepad.REMOTE", R.drawable.ic_notice_remote, R.string.notice_remote, null),
    SEND_COPIED("me.akshitbansal.edgepad.SEND_COPIED", R.drawable.ic_notice_send, R.string.notice_send_copied, null),
    DISCONNECT(DISCONNECT_ACTION, R.drawable.ic_notice_disconnect, R.string.device_disconnect, null),
    ;

    /** The button's picture for [notice]: only play and pause follow what the laptop does. */
    fun icon(notice: LinkNotice): Int =
        if (this == PLAY_PAUSE && notice.isPlaying) R.drawable.ic_notice_pause else fixedIcon

    fun label(notice: LinkNotice): Int =
        if (this == PLAY_PAUSE && notice.isPlaying) R.string.notice_pause else fixedLabel

    /** [label] in words; the seek buttons' say how many seconds they move by. */
    fun text(
        context: Context,
        notice: LinkNotice,
    ): String =
        when (this) {
            SEEK_BACK -> context.seconds(label(notice), notice.seekBack)
            SEEK_FORWARD -> context.seconds(label(notice), notice.seekForward)
            else -> context.getString(label(notice))
        }

    private fun Context.seconds(
        plural: Int,
        count: Int,
    ): String = resources.getQuantityString(plural, count, count)

    /** What a tap sends, null for the buttons that send nothing; [back] and [forward] are the seek seconds. */
    fun frame(
        back: Int,
        forward: Int,
    ): Frame? =
        when (this) {
            SEEK_BACK -> Seek.frame(-back)
            SEEK_FORWARD -> Seek.frame(forward)
            else -> fixedFrame
        }
}

/**
 * The buttons Android draws, five at most, the first three of them in the collapsed notification: only Disconnect (as
 * Stop) while a laptop is being won back. The two beside play are the seek buttons when the laptop can seek what
 * plays, and the volume buttons when it cannot.
 */
internal fun noticeActions(notice: LinkNotice): List<NoticeAction> {
    if (notice.reconnecting) return listOf(NoticeAction.DISCONNECT)
    val seek = notice.seekBack > 0
    return listOf(
        if (seek) NoticeAction.SEEK_BACK else NoticeAction.VOLUME_DOWN,
        NoticeAction.PLAY_PAUSE,
        if (seek) NoticeAction.SEEK_FORWARD else NoticeAction.VOLUME_UP,
        NoticeAction.SEND_COPIED,
        NoticeAction.DISCONNECT,
    )
}

/** The row of the opened notification: mute, Remote, and the volume buttons when the seek buttons took their place. */
internal fun noticeRow(notice: LinkNotice): List<NoticeAction> {
    if (notice.reconnecting) return emptyList()
    val seek = notice.seekBack > 0
    return listOfNotNull(
        NoticeAction.VOLUME_DOWN.takeIf { seek },
        NoticeAction.MUTE,
        NoticeAction.VOLUME_UP.takeIf { seek },
        NoticeAction.REMOTE,
    )
}
