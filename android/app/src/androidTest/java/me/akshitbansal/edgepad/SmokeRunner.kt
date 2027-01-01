package me.akshitbansal.edgepad

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.Instrumentation
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.BatteryManager
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings.Secure
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextClock
import android.widget.TextView
import me.akshitbansal.edgepad.link.GalleryStore
import me.akshitbansal.edgepad.link.LinkNotice
import me.akshitbansal.edgepad.link.LinkService
import me.akshitbansal.edgepad.link.MediaWidget
import me.akshitbansal.edgepad.link.PhoneStats
import me.akshitbansal.edgepad.link.PhoneStatsFormat
import me.akshitbansal.edgepad.link.PublicFiles
import me.akshitbansal.edgepad.link.SaveAccess
import me.akshitbansal.edgepad.link.TcpTransport
import me.akshitbansal.edgepad.link.ThermalLevel
import me.akshitbansal.edgepad.link.WifiAwake
import me.akshitbansal.edgepad.link.xfer.AndroidXferStore
import me.akshitbansal.edgepad.protocol.FileType
import me.akshitbansal.edgepad.surface.LookFonts
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.OverlayFont
import me.akshitbansal.edgepad.video.EdgepadKeyboard
import me.akshitbansal.edgepad.video.GalleryMovie
import me.akshitbansal.edgepad.video.ownRate
import me.akshitbansal.edgepad.widget.AiWidget
import me.akshitbansal.edgepad.widget.ClockWidget
import me.akshitbansal.edgepad.widget.MediaButtonsWidget
import me.akshitbansal.edgepad.widget.NetworkWidget
import me.akshitbansal.edgepad.widget.OverlayBitmapRenderer
import me.akshitbansal.edgepad.widget.OverlayWidgetProvider
import me.akshitbansal.edgepad.widget.OverlayWidgetStore
import me.akshitbansal.edgepad.widget.StatsWidget
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TAG = "Smoke"
private const val WAIT_MS = 20_000L
private const val STEP_MS = 100L
private const val SCREEN_MS = 700L

// Android kills an app that has not put its notice up by now.
private const val SERVICE_MS = 7_000L
private const val SIDE = 64
private const val FRAME_US = 33_333L
private const val BUTTONS = "com.android.packageinstaller:id/permission_"
private const val WIDE_DP = 320f
private const val HIGH_DP = 64f
private val TAPS =
    intArrayOf(R.id.tap_seek_back, R.id.tap_previous, R.id.tap_play, R.id.tap_next, R.id.tap_seek_forward)

/**
 * The Android 9 emulator's check, with nothing but the platform: the storage question refused and then allowed, a
 * picture, a movie and a file saved through the app's own stores, and every screen opened. A crash ends the process,
 * which CI reads as a failure. Android 9 only: the question it answers is not asked later.
 */
class SmokeRunner : Instrumentation() {
    // The latest one: choosing a language builds the activity again.
    @Volatile
    private lateinit var main: MainActivity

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
        socket()
        widgets()
        heat()
        language()
        keyboard()
        services(main)
    }

    // Android 9 hands out a socket's own descriptor, not a copy: tuning the link's socket must leave it open.
    private fun socket() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            Socket(server.inetAddress, server.localPort).use { phone ->
                TcpTransport.shortenKeepAlive(phone)
                // Nothing left over from the tuning may close the socket when it is collected.
                Runtime.getRuntime().gc()
                System.runFinalization()
                SystemClock.sleep(SCREEN_MS)
                phone.soTimeout = WAIT_MS.toInt()
                server.accept().use { laptop ->
                    phone.getOutputStream().write(1)
                    laptop.soTimeout = WAIT_MS.toInt()
                    check(laptop.getInputStream().read() == 1) { "The tuned socket carried nothing" }
                }
            }
        }
        Log.i(TAG, "Socket still open after its timers were set")
    }

    // The home-screen widgets place their taps without Android 12's calls, so all of them are on from Android 9.
    private fun widgets() {
        val context = targetContext
        val manager = AppWidgetManager.getInstance(context)
        val on = manager.getInstalledProvidersForPackage(context.packageName, null).map { it.provider.className }
        val all =
            listOf(
                ClockWidget::class.java,
                StatsWidget::class.java,
                NetworkWidget::class.java,
                AiWidget::class.java,
                MediaButtonsWidget::class.java,
                MediaWidget::class.java,
            )
        val off = all.map { it.name }.filter { it !in on }
        check(off.isEmpty()) { "Widgets turned off: $off" }
        runOnMainSync {
            mediaButtons()
            statsPicture()
        }
        placedClock(manager)
        Log.i(TAG, "Widgets: all ${all.size} on, media taps in place, a picture and a placed clock drawn")
    }

    private fun mediaButtons() {
        val context = targetContext
        val density = context.resources.displayMetrics.density
        val look = OverlayWidgetStore(context).look(0, Overlay.TRANSPORT)
        val root = applied(OverlayWidgetProvider.views(context, look, null, WIDE_DP, HIGH_DP, false))
        val width = root.width
        val height = root.height
        val rects = FloatArray(TAPS.size * 4)
        OverlayBitmapRenderer.tapRects(look, WIDE_DP, HIGH_DP, rects)
        val hit = mutableListOf<Int>()
        var shown = 0
        for ((i, id) in TAPS.withIndex()) {
            val at = i * 4
            val tap = root.findViewById<View>(id)
            tap.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) hit += i
                false
            }
            val box = tap.parent as View
            if (rects[at + 2] <= rects[at]) {
                check(box.visibility == View.GONE) { "Tap $i has no rectangle and is shown" }
                continue
            }
            shown++
            val bounds = Rect(0, 0, tap.width, tap.height)
            (root as ViewGroup).offsetDescendantRectToMyCoords(tap, bounds)
            val got = listOf(bounds.left, bounds.top, bounds.right, bounds.bottom)
            val wanted = List(4) { rects[at + it] * if (it % 2 == 0) width else height }
            check(got.indices.all { abs(got[it] - wanted[it]) <= 1f }) { "Tap $i is at $got, wanted $wanted" }
            Log.i(TAG, "Tap $i at $got of ${width}x$height, wanted $wanted")
        }
        check(shown > 0) { "Media buttons show no tap" }
        // A corner belongs to no button; each button's middle to that button alone.
        touch(root, 1f, 1f)
        check(hit.isEmpty()) { "A touch outside every button reached $hit" }
        for (i in TAPS.indices) {
            val at = i * 4
            if (rects[at + 2] <= rects[at]) continue
            hit.clear()
            touch(root, (rects[at] + rects[at + 2]) / 2 * width, (rects[at + 1] + rects[at + 3]) / 2 * height)
            check(hit == listOf(i)) { "A touch on button $i reached $hit" }
        }
    }

    private fun statsPicture() {
        val context = targetContext
        val look = OverlayWidgetStore(context).look(0, Overlay.STATS)
        val picture = OverlayBitmapRenderer(context, look).render(WIDE_DP, HIGH_DP, null)
        val root = applied(OverlayWidgetProvider.views(context, look, picture, WIDE_DP, HIGH_DP, false))
        check(root.findViewById<ImageView>(R.id.overlay_picture).drawable != null) { "No picture in the widget" }
    }

    private fun applied(views: RemoteViews): View {
        val context = targetContext
        val density = context.resources.displayMetrics.density
        val root = views.apply(context, FrameLayout(context))
        val width = (WIDE_DP * density).roundToInt()
        val height = (HIGH_DP * density).roundToInt()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, width, height)
        return root
    }

    private fun touch(
        root: View,
        x: Float,
        y: Float,
    ) {
        val now = SystemClock.uptimeMillis()
        for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL)) {
            val event = MotionEvent.obtain(now, now, action, x, y, 0)
            root.dispatchTouchEvent(event)
            event.recycle()
        }
    }

    // A widget really placed: the system asks the provider, and its answer reaches a host.
    private fun placedClock(manager: AppWidgetManager) {
        val context = targetContext
        val grant = "appwidget grantbind --package ${context.packageName} --user 0"
        shell(grant)
        val host = AppWidgetHost(context, 1)
        val id = host.allocateAppWidgetId()
        try {
            val provider = ComponentName(context, ClockWidget::class.java)
            check(manager.bindAppWidgetIdIfAllowed(id, provider)) { "The clock widget could not be placed" }
            val view =
                onMain {
                    host.startListening()
                    host.createView(context, id, manager.getAppWidgetInfo(id))
                }
            // The layout's own clock has two patterns; the provider sets one for both.
            await("the clock widget's update") {
                onMain {
                    val clock = view.findViewById<TextClock>(R.id.clock_time)
                    clock != null && clock.format12Hour?.toString() == clock.format24Hour?.toString()
                }
            }
        } finally {
            host.deleteHost()
        }
    }

    // Android 9 has no thermal status: the battery's temperature stands in for it. An emulator may report none, so one
    // is set first where its battery service takes it, and the level is held to what was then reported.
    private fun heat() {
        Log.i(TAG, "Setting a temperature: ${shell("dumpsys battery set temp 250")}")
        Log.i(TAG, shell("dumpsys battery"))
        SystemClock.sleep(SCREEN_MS)
        val battery =
            checkNotNull(targetContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))) {
                "No battery state"
            }
        val tenths = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
        val level =
            onMain {
                val stats = PhoneStats(targetContext) {}
                stats.observe()
                stats.stop()
                stats.snapshot.thermal
            }
        check(level == PhoneStatsFormat.thermalOf(battery)) { "Thermal state $level at $tenths tenths of a degree" }
        check(tenths <= 0 || level != ThermalLevel.UNKNOWN) { "No thermal state at $tenths tenths of a degree" }
        Log.i(TAG, "Thermal state $level at $tenths tenths of a degree")
        shell("dumpsys battery reset")
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(command)).use {
            it.readBytes().decodeToString().trim()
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
            // The list opens scrolled to the language in use: System default, at the top, may be out of it.
            roots().flatMap { it.findAccessibilityNodeInfosByText(choice) }.any(::click).also { if (!it) scrollBack() }
        }
        await("the rebuilt activity") { main !== old }
        waitForIdleSync()
        runOnMainSync { main.goTo(MainActivity.Screen.SETTINGS_APPEARANCE) }
        await("$then on screen") { onMain { labelled(main.window.decorView, then) != null } }
    }

    // Edgepad's own keyboard is offered on Android 9, and chosen with nothing shared it hands over to another.
    private fun keyboard() {
        val context = targetContext
        val keyboards = context.getSystemService(InputMethodManager::class.java)
        val id = EdgepadKeyboard.id(context)
        check(keyboards.inputMethodList.any { it.id == id }) { "Edgepad's keyboard is not listed" }

        fun chosen() = Secure.getString(context.contentResolver, Secure.DEFAULT_INPUT_METHOD)
        shell("ime enable $id")
        shell("ime set $id")
        runOnMainSync {
            val field = EditText(main)
            main.addContentView(field, ViewGroup.LayoutParams(SIDE * 4, SIDE * 2))
            field.requestFocus()
            field.post { keyboards.showSoftInput(field, 0) }
        }
        await("Edgepad's keyboard to leave", { "${chosen()}" }) { chosen() != id }
        Log.i(TAG, "Keyboard listed, and left for ${chosen()}")
    }

    private fun scrollBack() {
        roots()
            .flatMap { it.findAccessibilityNodeInfosByViewId("android:id/select_dialog_listview") }
            .forEach { it.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) }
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
