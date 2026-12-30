package me.akshitbansal.edgepad.link

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.video.Consents
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

private const val ANSWER_SECONDS = 60L

/**
 * Android 9 asks for storage before anything can be saved. It is asked at the first save and nowhere else, through an
 * activity of its own, as a file can arrive while no page of Edgepad is up (Android 9 lets an app start one then).
 * Android 10 and later need no permission, and every call here says at once that saving may go on.
 */
object SaveAccess {
    private var waiting: CountDownLatch? = null
    private var refused = false

    fun needed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

    /**
     * Puts Android's question up when saving needs it, without waiting; true when it is needed. After a no, only a
     * [tapped] save asks again, so a folder of files does not ask once a file.
     */
    @Synchronized
    fun ask(
        context: Context,
        tapped: Boolean,
    ): Boolean {
        if (!needed(context)) return false
        if (waiting == null && (tapped || !refused)) {
            waiting = CountDownLatch(1)
            val app = context.applicationContext
            app.startActivity(Intent(app, SaveAccessActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        return true
    }

    /** Waits for the answer to a question that is up, and says whether saving may go on. Never on the main thread. */
    fun await(context: Context): Boolean {
        if (!ask(context, tapped = false)) return true
        synchronized(this) { waiting }?.await(ANSWER_SECONDS, TimeUnit.SECONDS)
        return !needed(context)
    }

    @Synchronized
    internal fun answered(granted: Boolean) {
        refused = !granted
        waiting?.countDown()
        waiting = null
    }
}

/** Nothing but Android's storage question, which the laptop may not answer ([Consents]). */
class SaveAccessActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Consents.systemAsked()
        // A rebuilt activity has its question up already.
        if (savedInstanceState == null) requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        Consents.systemAnswered()
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        SaveAccess.answered(granted)
        if (!granted) Toast.makeText(this, R.string.save_access_refused, Toast.LENGTH_LONG).show()
        finish()
    }
}
