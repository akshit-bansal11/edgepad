package me.akshitbansal.edgepad

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.text.format.DateUtils
import java.io.File
import java.time.Instant
import kotlin.system.exitProcess

/**
 * The last crash, kept on this phone so its owner can copy it into a bug report from About. Nothing sends it
 * anywhere: it is one file in app-private storage, which backups and device transfers exclude
 * (data_extraction_rules.xml), at most [CRASH_MAX_CHARS] characters, and the next crash replaces it. Installing costs
 * nothing until a crash: the handler writes the file while the app is already dying, then hands the crash on to the
 * handler that was there before, so Android still shows its own dialog.
 */
internal object CrashLog {
    private const val FILE_NAME = "last-crash.txt"

    /** [android.content.ClipDescription.EXTRA_IS_SENSITIVE] is API 33; the string is the same before it. */
    private const val SENSITIVE_EXTRA = "android.content.extra.IS_SENSITIVE"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Writing the log must never hide the crash it is about.
            runCatching { file(app).writeText(report(app, thread.name, error)) }
            previous?.uncaughtException(thread, error) ?: exitProcess(1)
        }
    }

    /** When the kept crash happened, in this phone's own date and time format; null when none is kept. */
    fun time(context: Context): String? {
        val file = file(context)
        if (!file.isFile) return null
        return DateUtils.formatDateTime(
            context,
            file.lastModified(),
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME,
        )
    }

    /**
     * Puts the kept crash on the clipboard, marked sensitive: Android then shows no preview of it, and the clipboard
     * sync to the laptop skips it (ClipboardBridge). False when none is kept.
     */
    fun copy(context: Context): Boolean {
        val text = runCatching { file(context).readText() }.getOrNull() ?: return false
        val clip = ClipData.newPlainText(context.getString(R.string.crash_copy), text)
        clip.description.extras = PersistableBundle().apply { putBoolean(SENSITIVE_EXTRA, true) }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        return true
    }

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    private fun report(
        context: Context,
        thread: String,
        error: Throwable,
    ): String {
        val head =
            "Edgepad ${context.getString(R.string.app_version)} · Android ${Build.VERSION.RELEASE} " +
                "(API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                "${Instant.now()} · thread $thread\n\n"
        return crashReport(head, error)
    }
}

/** [head] and then the stack trace of [error], cut at [CRASH_MAX_CHARS] so a deep recursion cannot fill storage. */
internal fun crashReport(
    head: String,
    error: Throwable,
): String = (head + error.stackTraceToString()).take(CRASH_MAX_CHARS)

internal const val CRASH_MAX_CHARS = 16_000
