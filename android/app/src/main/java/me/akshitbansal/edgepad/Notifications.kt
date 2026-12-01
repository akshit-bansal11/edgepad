package me.akshitbansal.edgepad

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** The one check every notification passes before it is posted. */
object Notifications {
    /**
     * Whether a notification may be posted now. The runtime permission exists from Android 13 (TIRAMISU), so an
     * older phone is judged by the app's switch alone; asking for a permission it does not have would drop every
     * notification there.
     */
    fun canPost(
        context: Context,
        notifications: NotificationManager,
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return notifications.areNotificationsEnabled()
    }
}
