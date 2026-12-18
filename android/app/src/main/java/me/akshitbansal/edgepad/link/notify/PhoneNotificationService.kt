package me.akshitbansal.edgepad.link.notify

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Hears this phone's notifications for Send phone notifications to laptop. Android binds it whenever the owner has
 * granted notification access, so it checks [PhoneNotificationRelay.active] first and does nothing more while the
 * switch is off, no laptop is connected or none named phonenotify. Nothing it reads is stored or logged.
 */
class PhoneNotificationService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val relay = PhoneNotificationRelay.shared
        if (!relay.active) return
        val notice = sbn.notification
        val own = sbn.packageName == packageName
        if (!PhoneNotificationRelay.relayable(sbn.isOngoing, own, notice.flags, notice.visibility)) return
        val extras = notice.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        // The name the notification's own header shows, read from what it carries: no package lookup needed.
        val app = Notification.Builder.recoverBuilder(this, notice).loadHeaderAppName().toString()
        val action = notice.actions?.firstOrNull { it.remoteInputs?.any { input -> input.allowFreeFormInput } == true }
        relay.posted(sbn.key, app, title, body, action?.let(::replier))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val relay = PhoneNotificationRelay.shared
        if (relay.active) relay.removed(sbn.key)
    }

    /** Answers [action] with the text, as its app's own reply box would. */
    private fun replier(action: Notification.Action): (String) -> Unit {
        val app = applicationContext
        return { text ->
            val inputs = action.remoteInputs
            val results = Bundle()
            for (input in inputs) results.putCharSequence(input.resultKey, text)
            val intent = Intent()
            RemoteInput.addResultsToIntent(inputs, intent, results)
            try {
                action.actionIntent.send(app, 0, intent)
            } catch (e: PendingIntent.CanceledException) {
                // The app took its notification back, so the reply has nowhere to go.
            }
        }
    }
}
