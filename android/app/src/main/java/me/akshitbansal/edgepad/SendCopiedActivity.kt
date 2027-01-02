package me.akshitbansal.edgepad

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import me.akshitbansal.edgepad.link.AndroidClipboard
import me.akshitbansal.edgepad.link.Copied
import me.akshitbansal.edgepad.link.LinkHooks
import me.akshitbansal.edgepad.link.ShareTarget
import me.akshitbansal.edgepad.link.blob.ClipboardContent
import kotlin.concurrent.thread

/**
 * The notification's Send copied: a see-through screen that is there only to have window focus, without which Android
 * hides the clipboard. It reads once, finishes, and sends to the selected laptop; the tap is the request, so this
 * phone's Share clipboard switch is not asked. Not exported, and not shown over the lock screen. Nothing of the
 * clipboard is logged.
 */
class SendCopiedActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val giveUp = Runnable { finish() }
    private var reading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A rebuilt screen is not a new tap.
        if (savedInstanceState != null) {
            finish()
            return
        }
        main.postDelayed(giveUp, FOCUS_MS)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || reading || isFinishing) return
        reading = true
        // A provider that never answers must not leave an unseen screen over the person's app.
        main.removeCallbacks(giveUp)
        main.postDelayed(giveUp, READ_MS)
        // Asked here, on the main thread, where the links live.
        readAndSend(LinkHooks.shareTarget?.invoke())
    }

    override fun onDestroy() {
        main.removeCallbacks(giveUp)
        super.onDestroy()
    }

    private fun readAndSend(target: ShareTarget?) {
        val app = applicationContext
        // Counted from before the thread starts, so a linger running out in between still sees it.
        LinkHooks.sharing.incrementAndGet()
        thread(name = "edgepad-send-copied") {
            try {
                val copied =
                    try {
                        AndroidClipboard(app).copied()
                    } catch (e: RuntimeException) {
                        Log.w("Edgepad", "Send copied could not read: ${e.javaClass.simpleName}")
                        Copied.Empty
                    }
                // Read: the window is no longer needed, and must not block touches while the laptop takes it.
                main.post { finish() }
                val message =
                    try {
                        answer(app, copied, target)
                    } catch (e: RuntimeException) {
                        Log.w("Edgepad", "Send copied could not send: ${e.javaClass.simpleName}")
                        app.getString(R.string.share_send_failed, target?.name.orEmpty())
                    }
                main.post { Toast.makeText(app, message, Toast.LENGTH_SHORT).show() }
            } finally {
                LinkHooks.sharing.decrementAndGet()
            }
        }
    }

    private fun answer(
        context: Context,
        copied: Copied,
        target: ShareTarget?,
    ): String =
        when (copied) {
            Copied.Private -> {
                context.getString(R.string.copied_private)
            }

            Copied.Empty -> {
                context.getString(R.string.copied_nothing)
            }

            Copied.TooLong -> {
                context.getString(R.string.share_text_too_long)
            }

            is Copied.Ready -> {
                sendContent(context, copied.content, target)
            }
        }

    private fun sendContent(
        context: Context,
        content: ClipboardContent,
        target: ShareTarget?,
    ): String {
        if (target == null) return context.getString(R.string.share_no_laptop)
        val send = target.sendCopied ?: return context.getString(R.string.share_clipboard_off, target.name)
        val said = if (send(content.kind, content.data)) R.string.share_sent else R.string.share_send_failed
        return context.getString(said, target.name)
    }

    private companion object {
        const val FOCUS_MS = 2_000L
        const val READ_MS = 10_000L
    }
}
