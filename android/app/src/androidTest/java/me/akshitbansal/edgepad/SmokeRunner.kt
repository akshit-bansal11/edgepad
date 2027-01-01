package me.akshitbansal.edgepad

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import me.akshitbansal.edgepad.link.GalleryStore
import me.akshitbansal.edgepad.link.LinkNotice
import me.akshitbansal.edgepad.link.LinkService
import me.akshitbansal.edgepad.link.PhoneStats
import me.akshitbansal.edgepad.link.PublicFiles
import me.akshitbansal.edgepad.link.SaveAccess
import me.akshitbansal.edgepad.link.WifiAwake
import me.akshitbansal.edgepad.link.xfer.AndroidXferStore
import me.akshitbansal.edgepad.protocol.FileType
import me.akshitbansal.edgepad.surface.LookFonts
import me.akshitbansal.edgepad.surface.OverlayFont
import me.akshitbansal.edgepad.video.GalleryMovie
import me.akshitbansal.edgepad.video.ownRate
import java.io.File

private const val TAG = "Smoke"
private const val WAIT_MS = 20_000L
private const val STEP_MS = 100L
private const val SCREEN_MS = 700L

// Android kills an app that has not put its notice up by now.
private const val SERVICE_MS = 7_000L
private const val SIDE = 64
private const val FRAME_US = 33_333L
private const val BUTTONS = "com.android.packageinstaller:id/permission_"

/**
 * The Android 9 emulator's check, with nothing but the platform: the storage question refused and then allowed, a
 * picture, a movie and a file saved through the app's own stores, and every screen opened. A crash ends the process,
 * which CI reads as a failure. Android 9 only: the question it answers is not asked later.
 */
class SmokeRunner : Instrumentation() {
    // The latest one: choosing a language builds the activity again.
    @Volatile private lateinit var main: MainActivity

    override fun callActivityOnCreate(
        activity: Activity,
        icicle: Bundle?,
    ) {
        if (activity is MainActivity) main = activity
        super.callActivityOnCreate(activity, icicle)
    }

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val result = Bundle()
        try {
            smoke()
            result.putString("smoke", "passed")
            finish(Activity.RESULT_OK, result)
        } catch (e: Throwable) {
            Log.e(TAG, "Failed", e)
            result.putString("smoke", Log.getStackTraceString(e))
            finish(Activity.RESULT_CANCELED, result)
        }
    }

    private fun smoke() {
        val context = targetContext
        val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = startActivitySync(open) as MainActivity

        check(SaveAccess.ask(context, tapped = true)) { "Android 9 must ask before the first save" }
        tap("deny_button")
        await("the refusal") { !SaveAccess.await(context) }
        check(!picture("refused.jpg")) { "A picture was saved without the permission" }
        SaveAccess.ask(context, tapped = true)
        tap("allow_button")
        await("the permission") { !SaveAccess.needed(context) }

        check(picture("smoke.jpg")) { "The picture was not saved" }
        scanned(File(PublicFiles.folder("Pictures/Edgepad"), "smoke.jpg"))
        movie()
        scanned(File(PublicFiles.folder("Movies/Edgepad"), "smoke.mp4"))
        file()

        for (screen in MainActivity.Screen.entries) {
            Log.i(TAG, "Screen $screen")
            runOnMainSync { activity.goTo(screen) }
            SystemClock.sleep(SCREEN_MS)
        }
        language()
        services(main)
    }

    // Android 9 keeps no language per app: Edgepad's own choice, made on its own row, and taken back.
    private fun language() {
        choose(row = "Language", choice = "Deutsch", then = "Sprache")
        check(targetContext.applicationContext.getString(R.string.settings_language) == "Sprache") {
            "The application's words did not follow"
        }
        choose(row = "Sprache", choice = "Systemstandard", then = "Language")
        check(targetContext.applicationContext.getString(R.string.settings_language) == "Language") {
            "The application's words did not come back"
        }
        Log.i(TAG, "Language chosen and taken back")
    }

    private fun choose(
        row: String,
        choice: String,
        then: String,
    ) {
        val old = main
        runOnMainSync { main.goTo(MainActivity.Screen.SETTINGS_APPEARANCE) }
        await("the $row row") { onMain { labelled(main.window.decorView, row)?.let(::press) == true } }
        await("the choice $choice", ::onScreen) {
            roots().flatMap { it.findAccessibilityNodeInfosByText(choice) }.any(::click)
        }
        await("the rebuilt activity") { main !== old }
        waitForIdleSync()
        runOnMainSync { main.goTo(MainActivity.Screen.SETTINGS_APPEARANCE) }
        await("$then on screen") { onMain { labelled(main.window.decorView, then) != null } }
    }

    private fun <T> onMain(read: () -> T): T {
        var result: T? = null
        runOnMainSync { result = read() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private fun labelled(
        view: View,
        text: String,
    ): View? =
        when {
            view is TextView && view.text.toString() == text && view.isShown -> view
            view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { labelled(view.getChildAt(it), text) }
            else -> null
        }

    // The row a label stands in is what takes the tap.
    private fun press(label: View): Boolean =
        generateSequence(label) { it.parent as? View }.firstOrNull { it.hasOnClickListeners() }?.performClick() == true

    private fun click(node: AccessibilityNodeInfo): Boolean =
        generateSequence(node) { it.parent }.any { it.performAction(AccessibilityNodeInfo.ACTION_CLICK) }

    private fun picture(name: String): Boolean {
        val pending = GalleryStore(targetContext).open(name, FileType.JPEG) ?: return false
        return try {
            pending.write(byteArrayOf(-1, -40, -1, -39))
            pending.publish()
            true
        } catch (e: java.io.IOException) {
            Log.i(TAG, "Not saved", e)
            pending.discard()
            false
        }
    }

    // The smallest H.264 there is to hand the muxer: its parameter sets and two slices it never decodes.
    private fun movie() {
        val movie = GalleryMovie(targetContext, "smoke.mp4", SIDE, SIDE)
        val sps = byteArrayOf(0, 0, 0, 1, 0x67, 0x42, 0x00, 0x0A, -8, 0x41, -94)
        val pps = byteArrayOf(0, 0, 0, 1, 0x68, -50, 0x38, -128)
        val slice = byteArrayOf(0, 0, 0, 1, 0x65, -120, -124, 0x00, 0x33, -1)
        check(movie.begin(sps, pps)) { "The movie did not start" }
        check(movie.write(slice, 0, true, 0)) { "The movie took no picture" }
        check(movie.write(slice, 0, false, FRAME_US)) { "The movie took one picture only" }
        check(movie.close(keep = true)) { "The movie was not saved" }
    }

    private fun file() {
        val store = AndroidXferStore(targetContext, "smoke")
        for (folder in listOf(null, "Top/sub")) {
            val part = store.part("smoke.bin", 4)
            part.writeBytes(byteArrayOf(1, 2, 3, 4))
            val name = checkNotNull(store.publish(part, "smoke.bin", folder)) { "The file was not saved" }
            check(store.saved(name, folder)?.size == 4L) { "The saved file is not there" }
            check(!part.exists()) { "The part was left behind" }
        }
        check(store.folderTaken("Top")) { "The folder is not seen" }
        val saved = PublicFiles.folder("Download/Edgepad").list().orEmpty()
        val hidden = saved.filter { it.startsWith(".") }
        check(hidden.isEmpty()) { "Half files were left: $hidden" }
    }

    // The gallery shows what the media scan has listed.
    @Suppress("DEPRECATION")
    private fun scanned(file: File) {
        await("the media scan of ${file.name}") {
            targetContext.contentResolver
                .query(
                    MediaStore.Files.getContentUri("external"),
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DATA} LIKE ?",
                    arrayOf("%/${file.parentFile?.name}/${file.name}"),
                    null,
                )?.use { it.count > 0 } == true
        }
    }

    // What runs behind the screens and differs on Android 9: the link's service, the Wi-Fi lock, heat, the fonts.
    private fun services(activity: MainActivity) {
        runOnMainSync {
            val awake = WifiAwake(activity)
            awake(true)
            awake(false)
            val stats = PhoneStats(activity) {}
            stats.observe()
            stats.stop()
            activity.ownRate(Settings(activity))
            OverlayFont.entries.forEach { LookFonts.bold(activity, it) }
            check(LinkService.show(activity, LinkNotice("Smoke", 0), running = false, camera = false))
        }
        SystemClock.sleep(SERVICE_MS)
    }

    private fun tap(button: String) {
        val wanted =
            AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        uiAutomation.serviceInfo = uiAutomation.serviceInfo.apply { flags = flags or wanted }
        await("the $button", ::onScreen) {
            roots()
                .flatMap { it.findAccessibilityNodeInfosByViewId(BUTTONS + button) }
                .firstOrNull()
                ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }

    private fun roots(): List<AccessibilityNodeInfo> =
        uiAutomation.windows.mapNotNull { it.root } + listOfNotNull(uiAutomation.rootInActiveWindow)

    // What the emulator shows, for a failure's message.
    private fun onScreen(): String {
        val found = mutableListOf<String>()

        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null) return
            found += "${node.packageName}/${node.viewIdResourceName}/${node.text}"
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        roots().forEach(::walk)
        return found.joinToString("; ")
    }

    private fun await(
        what: String,
        seen: () -> String = { "" },
        done: () -> Boolean,
    ) {
        val end = SystemClock.uptimeMillis() + WAIT_MS
        while (!done()) {
            check(SystemClock.uptimeMillis() < end) { "Timed out waiting for $what ${seen()}" }
            SystemClock.sleep(STEP_MS)
        }
    }
}
