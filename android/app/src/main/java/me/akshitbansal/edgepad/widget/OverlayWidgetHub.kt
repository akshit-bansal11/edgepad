package me.akshitbansal.edgepad.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
import android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
import android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
import android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.widget.RemoteViews
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.link.LinkHooks
import me.akshitbansal.edgepad.link.MediaWidget
import me.akshitbansal.edgepad.surface.Overlay
import java.lang.ref.WeakReference

/**
 * When the overlay home-screen widgets redraw. Main thread only. Nothing runs by itself: the activity calls [refresh]
 * when the selected laptop said something and [onSelectionOrLinkChanged] when the selection or the link changed, and a
 * widget is drawn only when the screen is on and its picture would differ from the last one. Stats, Network and AI draw
 * at most once every 5 s: a call sooner posts one delayed message for that widget, never more. While a widget is
 * placed, one receiver hears the screen turn on (draw what was skipped) and off (drop what is waiting). No thread, no
 * timer, no polling; with no widget placed nothing is registered.
 *
 * The clock widget is the launcher's own clock text and is never drawn here. A provider calls [invalidate] when a
 * widget is added, removed or resized, and [views] for its full update.
 */
object OverlayWidgetHub {
    private const val MIN_GAP_MS = 5_000L
    private val THROTTLED = setOf(Overlay.STATS, Overlay.NETWORK, Overlay.AI)

    /** One placed widget: what it shows, its size in dp, and when it was last drawn. */
    private class Placed(
        val id: Int,
        val overlay: Overlay,
        val renderer: OverlayBitmapRenderer,
        val app: WeakReference<Context>,
    ) {
        var widthDp = 0f
        var heightDp = 0f
        var lastDrawnAt = NEVER
        var pending = false

        // A queued draw was dropped (screen off, a full redraw): it is drawn at the next chance, changed or not.
        var stale = false
        val later = Runnable { drawLater(this) }
    }

    private val placed = LinkedHashMap<Int, Placed>()
    private var known = false
    private var wasWide = false
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private var listening = false
    private val screenFilter =
        IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
    private val screen =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) {
                    for (p in placed.values) cancel(p)
                } else {
                    onSelectionOrLinkChanged(context)
                }
            }
        }

    /** The placed widgets changed (added, removed, resized or given a new look): read them again at the next call. */
    fun invalidate() {
        known = false
    }

    /**
     * The laptop said something: redraws each widget (only those of [only] when given) whose picture changed, Stats,
     * Network and AI no sooner than 5 s after their last draw.
     */
    fun refresh(
        context: Context,
        only: Overlay? = null,
    ) {
        val all = placed(context)
        if (all.isEmpty() || !interactive(context)) return
        val state = LinkHooks.selectedState?.invoke()
        val now = SystemClock.elapsedRealtime()
        for (p in all) {
            if ((only != null && p.overlay != only) || p.pending || !(p.renderer.changed(state) || p.stale)) continue
            val wait = if (p.overlay in THROTTLED) drawDelay(p.lastDrawnAt, now, MIN_GAP_MS) else 0L
            if (wait > 0L) {
                p.pending = true
                handler.postDelayed(p.later, wait)
            } else {
                draw(context, p, state)
            }
        }
    }

    /** The selected laptop or its link changed: every widget whose picture changed is drawn now, throttle or not. */
    fun onSelectionOrLinkChanged(context: Context) {
        val all = placed(context)
        if (all.isEmpty() || !interactive(context)) return
        val state = LinkHooks.selectedState?.invoke()
        for (p in all) {
            cancel(p)
            if (p.renderer.changed(state) || p.stale) draw(context, p, state)
        }
    }

    /** Widget [id]'s views now, picture and taps, for its full update; null for a clock or a widget not placed. */
    fun views(
        context: Context,
        id: Int,
    ): RemoteViews? {
        invalidate()
        val p = placed(context).firstOrNull { it.id == id } ?: return null
        cancel(p)
        val full = views(context, p, LinkHooks.selectedState?.invoke())
        p.lastDrawnAt = SystemClock.elapsedRealtime()
        p.stale = false
        return full
    }

    private fun drawLater(p: Placed) {
        p.pending = false
        val context = p.app.get() ?: return
        if (placed[p.id] !== p || !interactive(context)) return
        draw(context, p, LinkHooks.selectedState?.invoke())
    }

    private fun draw(
        context: Context,
        p: Placed,
        state: LaptopState?,
    ) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        manager.partiallyUpdateAppWidget(p.id, views(context, p, state))
        p.lastDrawnAt = SystemClock.elapsedRealtime()
        p.stale = false
    }

    /** [p]'s picture for [state], with Media buttons' taps sending only while a laptop is linked. */
    private fun views(
        context: Context,
        p: Placed,
        state: LaptopState?,
    ): RemoteViews {
        val picture = p.renderer.render(p.widthDp, p.heightDp, state)
        return OverlayWidgetProvider.views(context, p.renderer.look, picture, p.widthDp, p.heightDp, state != null)
    }

    private fun cancel(p: Placed) {
        if (!p.pending) return
        p.pending = false
        p.stale = true
        handler.removeCallbacks(p.later)
    }

    /** Every placed widget this hub draws, read from the launcher once and again only after [invalidate]. */
    private fun placed(context: Context): Collection<Placed> {
        val wide = landscape(context)
        if (known && wide == wasWide) return placed.values
        // ponytail: a turn is noticed at the next laptop message or screen-on, not at once; a size map in RemoteViews
        // would follow it at once but holds two pictures per widget.
        if (known) for (p in placed.values) p.stale = true
        known = true
        wasWide = wide
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val store = OverlayWidgetStore(appContext)
        val density = appContext.resources.displayMetrics.density
        val seen = HashSet<Int>()
        for (info in manager?.getInstalledProvidersForPackage(appContext.packageName, null).orEmpty()) {
            val legacy = info.provider.className == MediaWidget::class.java.name
            for (id in manager?.getAppWidgetIds(info.provider) ?: IntArray(0)) {
                // A Media widget placed before overlay widgets has nothing stored: it is Now playing.
                val overlay = store.overlayOf(id) ?: if (legacy) Overlay.NOW_PLAYING else null
                if (overlay == null || overlay == Overlay.CLOCK) continue
                seen += id
                val look = store.look(id, overlay)
                val kept = placed[id]?.takeIf { it.overlay == overlay }
                val p = kept ?: Placed(id, overlay, OverlayBitmapRenderer(appContext, look), WeakReference(appContext))
                placed[id] = p
                p.renderer.look = look
                // Upright, a widget is its smallest width by its largest height; on its side, its largest width by its
                // smallest height. Before the launcher says, its least. Media buttons place their taps on this size.
                val options = manager?.getAppWidgetOptions(id)
                val wKey = if (wide) OPTION_APPWIDGET_MAX_WIDTH else OPTION_APPWIDGET_MIN_WIDTH
                val hKey = if (wide) OPTION_APPWIDGET_MIN_HEIGHT else OPTION_APPWIDGET_MAX_HEIGHT
                val w = options?.getInt(wKey) ?: 0
                val h = options?.getInt(hKey) ?: 0
                p.widthDp = if (w > 0) w.toFloat() else info.minWidth / density
                p.heightDp = if (h > 0) h.toFloat() else info.minHeight / density
            }
        }
        val gone = placed.values.filter { it.id !in seen }
        for (p in gone) {
            cancel(p)
            placed.remove(p.id)
        }
        listen(appContext, placed.isNotEmpty())
        return placed.values
    }

    /** Hears the screen turn on and off while [on]: only while a widget is placed. */
    private fun listen(
        context: Context,
        on: Boolean,
    ) {
        if (on == listening) return
        listening = on
        if (on) context.registerReceiver(screen, screenFilter) else context.unregisterReceiver(screen)
    }

    private fun landscape(context: Context): Boolean =
        context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun interactive(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isInteractive ?: true
}

private const val NEVER = Long.MIN_VALUE

/** How long to wait before drawing, [minGap] ms after [last] (or never drawn), at [now]. 0 draws at once. */
internal fun drawDelay(
    last: Long,
    now: Long,
    minGap: Long,
): Long = if (last == NEVER) 0L else (minGap - (now - last)).coerceAtLeast(0L)
