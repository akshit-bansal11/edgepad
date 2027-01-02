package me.akshitbansal.edgepad.link

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import me.akshitbansal.edgepad.Notifications
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.video.Consents
import me.akshitbansal.edgepad.video.LaptopControlService
import me.akshitbansal.edgepad.video.ShareService
import me.akshitbansal.edgepad.withAppLook
import java.util.concurrent.TimeUnit

private const val ANSWER_SECONDS = 60L
private const val CHANNEL = "save"

// Apart from the link's notice, which is 1, and the update's, 2; the request code likewise from the other intents'.
private const val NOTICE_ID = 3
private const val REQUEST = 3

/**
 * Android 9 asks for storage before anything can be saved. It is asked at the first save and nowhere else, through an
 * activity of its own, as a file can arrive while no page of Edgepad is up (Android 9 lets an app start one then).
 * Android 10 and later need no permission, and every call here says at once that saving may go on. A save that goes
 * ahead without the permission fails: the laptop is told it was not saved, and the part it sent is kept, so sending
 * it again takes it from there.
 */
object SaveAccess {
    private var shared: SaveQuestion? = null

    fun needed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

    /** Asks for it when saving needs it, without waiting; true when it is needed. [SaveQuestion.ask] has the rules. */
    fun ask(
        context: Context,
        tapped: Boolean,
    ): Boolean {
        if (!needed(context)) return false
        question(context).ask(tapped)
        return true
    }

    /** Waits for the answer to a question that is up, and says whether saving may go on. Never on the main thread. */
    fun await(context: Context): Boolean {
        if (!ask(context, tapped = false)) return true
        question(context).pending()?.await(ANSWER_SECONDS, TimeUnit.SECONDS)
        return !needed(context)
    }

    @Synchronized
    internal fun question(context: Context): SaveQuestion {
        shared?.let { return it }
        val app = context.applicationContext
        val main = Handler(Looper.getMainLooper())
        return SaveQuestion(
            post = { main.post(it) },
            // Another question is up, or the laptop's taps reach this screen.
            blocked = { Consents.showing() || (ShareService.running && LaptopControlService.allowed(app)) },
            show = { app.startActivity(screen(app)) },
            notice = { tell(app) },
        ).also { shared = it }
    }

    private fun screen(app: Context): Intent =
        Intent(app, SaveAccessActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    // A tap on it puts the question up, when the person is ready for it.
    private fun tell(app: Context) {
        val line = app.getString(R.string.save_access_refused)
        val notifications = app.getSystemService(NotificationManager::class.java) ?: return
        if (!Notifications.canPost(app, notifications)) {
            Toast.makeText(app, line, Toast.LENGTH_LONG).show()
            return
        }
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, app.getString(R.string.app_name), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val notice =
            Notification
                .Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(app.getString(R.string.app_name))
                .setContentText(line)
                .setStyle(Notification.BigTextStyle().bigText(line))
                .setContentIntent(PendingIntent.getActivity(app, REQUEST, screen(app), flags))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build()
        notifications.notify(NOTICE_ID, notice)
    }
}

/** Nothing but Android's storage question, which the laptop may not answer ([Consents]). */
class SaveAccessActivity : Activity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withAppLook())
    }

    private var answered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SaveAccess.question(this).opened()
        getSystemService(NotificationManager::class.java)?.cancel(NOTICE_ID)
        // A rebuilt activity has its question up already.
        if (savedInstanceState == null) requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), REQUEST)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        answered = true
        // Empty is an ask turned away because another is up: not a no.
        val granted = grantResults.firstOrNull()?.let { it == PackageManager.PERMISSION_GRANTED }
        SaveAccess.question(this).ended(granted)
        if (granted == false) Toast.makeText(this, R.string.save_access_refused, Toast.LENGTH_LONG).show()
        finish()
    }

    // Closed without an answer, as when its task is swiped away. One Android is only rebuilding is not finishing.
    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing && !answered) SaveAccess.question(this).ended(null)
    }
}
