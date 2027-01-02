package me.akshitbansal.edgepad.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.link.LinkHooks
import me.akshitbansal.edgepad.openAppIntent
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.surface.ClockHours
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.OverlayLook
import me.akshitbansal.edgepad.surface.OverlayPart
import me.akshitbansal.edgepad.surface.Seek
import kotlin.math.roundToInt

/**
 * The padding in px (left, top, right, bottom) that leaves a box over the rectangle at [at] of [rects], each a fraction
 * of a [widthDp] by [heightDp] widget; null for an empty rectangle. Padding is how a tap target is placed: a
 * RemoteViews can set it on every Android the app runs on, which it cannot do with a view's size and margins.
 */
internal fun tapPadding(
    rects: FloatArray,
    at: Int,
    widthDp: Float,
    heightDp: Float,
    density: Float,
): IntArray? {
    val (left, top, right, bottom) = rects.copyOfRange(at, at + 4)
    if ((right - left) * widthDp <= 0f || (bottom - top) * heightDp <= 0f) return null

    fun px(dp: Float) = (dp * density).roundToInt().coerceAtLeast(0)
    return intArrayOf(px(left * widthDp), px(top * heightDp), px((1f - right) * widthDp), px((1f - bottom) * heightDp))
}

/**
 * A home-screen widget of one [overlay]. The clock is the launcher's own clock text; every other overlay is one picture
 * drawn by [OverlayWidgetHub], and a tap on it opens the app. Media buttons also lay their five buttons over the picture,
 * each sending the frame the trackpad's button sends to the selected laptop. A widget with no look stored starts as a
 * copy of the trackpad overlay's look.
 */
abstract class OverlayWidgetProvider(
    val overlay: Overlay,
) : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views(context, id))
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        OverlayWidgetHub.invalidate()
        appWidgetManager.updateAppWidget(appWidgetId, views(context, appWidgetId))
    }

    override fun onDeleted(
        context: Context,
        appWidgetIds: IntArray,
    ) {
        val store = OverlayWidgetStore(context)
        for (id in appWidgetIds) store.delete(id)
        // The hub forgets the removed widgets, and stops hearing the screen when none is left.
        OverlayWidgetHub.invalidate()
        OverlayWidgetHub.refresh(context)
    }

    /** A Media buttons tap; any other action, an old release's included, goes to the widget framework as before. */
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val tap = Tap.entries.firstOrNull { it.action == intent.action }
        if (tap == null) {
            super.onReceive(context, intent)
            return
        }
        // A process that lost its links without saying so leaves a widget that still reads connected: the tap redraws
        // it, so the next one opens the app.
        if (LinkHooks.sendToSelected?.invoke(tap.frame(Settings(context))) != true) {
            OverlayWidgetHub.onSelectionOrLinkChanged(context)
        }
    }

    private fun views(
        context: Context,
        id: Int,
    ): RemoteViews {
        val store = OverlayWidgetStore(context)
        if (store.overlayOf(id) == null) store.save(id, store.look(id, overlay))
        if (overlay == Overlay.CLOCK) return clock(context, store.look(id, overlay))
        return OverlayWidgetHub.views(context, id) ?: views(context, store.look(id, overlay), null, 0f, 0f, false)
    }

    /** Media buttons' five tap targets, in [OverlayBitmapRenderer.tapRects]' order, and what each sends. */
    private enum class Tap(
        val box: Int,
        val view: Int,
    ) {
        SEEK_BACK(R.id.tap_seek_back_box, R.id.tap_seek_back),
        PREVIOUS(R.id.tap_previous_box, R.id.tap_previous),
        PLAY(R.id.tap_play_box, R.id.tap_play),
        NEXT(R.id.tap_next_box, R.id.tap_next),
        SEEK_FORWARD(R.id.tap_seek_forward_box, R.id.tap_seek_forward),
        ;

        val action = "me.akshitbansal.edgepad.widget.TAP_$name"

        fun frame(settings: Settings): Frame =
            when (this) {
                SEEK_BACK -> Seek.frame(-settings.seekBack)
                PREVIOUS -> ActionId.PREVIOUS_TRACK.frame()
                PLAY -> ActionId.PLAY_PAUSE.frame()
                NEXT -> ActionId.NEXT_TRACK.frame()
                SEEK_FORWARD -> Seek.frame(settings.seekForward)
            }
    }

    companion object {
        private const val RECT = 4
        private const val HOURS_12 = "hm"
        private const val HOURS_24 = "Hm"
        private const val DAY = "EEEE"
        private const val DATE = "MMMd"

        /**
         * A picture widget's views: [picture], a tap anywhere opening the app, and for Media buttons the five buttons
         * over [look]'s drawing in a [widthDp] by [heightDp] widget, sending to the laptop when one is [linked].
         */
        internal fun views(
            context: Context,
            look: OverlayLook,
            picture: Bitmap?,
            widthDp: Float,
            heightDp: Float,
            linked: Boolean,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_overlay)
            val open = openAppIntent(context)
            views.setOnClickPendingIntent(R.id.overlay_root, open)
            if (picture != null) views.setImageViewBitmap(R.id.overlay_picture, picture)
            if (look.overlay != Overlay.TRANSPORT) return views
            val rects = FloatArray(Tap.entries.size * RECT)
            OverlayBitmapRenderer.tapRects(look, widthDp, heightDp, rects)
            // ponytail: placed for the size the hub drew at; a launcher that stretches the widget otherwise shifts the
            // picture (fitCenter) and not the targets. Place by the real size if launchers prove it matters.
            val density = context.resources.displayMetrics.density
            for (tap in Tap.entries) {
                val padding = tapPadding(rects, tap.ordinal * RECT, widthDp, heightDp, density)
                if (padding == null) {
                    views.setViewVisibility(tap.box, View.GONE)
                    continue
                }
                views.setViewVisibility(tap.box, View.VISIBLE)
                val (left, top, right, bottom) = padding
                views.setViewPadding(tap.box, left, top, right, bottom)
                views.setOnClickPendingIntent(tap.view, if (linked) send(context, tap) else open)
            }
            return views
        }

        /** The clock widget: [look]'s 12 or 24 h, and its day and date line when either is shown. */
        private fun clock(
            context: Context,
            look: OverlayLook,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_clock)
            views.setOnClickPendingIntent(R.id.overlay_root, openAppIntent(context))
            // The application's, which carry the language chosen in Edgepad; a receiver's context does not.
            val locale =
                context.applicationContext.resources.configuration.locales[0]
            val skeleton = if (look.hours == ClockHours.H12) HOURS_12 else HOURS_24
            format(views, R.id.clock_time, DateFormat.getBestDateTimePattern(locale, skeleton))
            val line =
                (if (look.shows(OverlayPart.DAY)) DAY else "") + (if (look.shows(OverlayPart.DATE)) DATE else "")
            if (line.isEmpty()) {
                views.setViewVisibility(R.id.clock_line, View.GONE)
            } else {
                views.setViewVisibility(R.id.clock_line, View.VISIBLE)
                format(views, R.id.clock_line, DateFormat.getBestDateTimePattern(locale, line))
            }
            return views
        }

        /** The same [pattern] for both of the phone's settings, so the widget's own 12 or 24 h holds. */
        private fun format(
            views: RemoteViews,
            id: Int,
            pattern: String,
        ) {
            views.setCharSequence(id, "setFormat12Hour", pattern)
            views.setCharSequence(id, "setFormat24Hour", pattern)
        }

        private fun send(
            context: Context,
            tap: Tap,
        ): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                tap.ordinal,
                Intent(context, MediaButtonsWidget::class.java).setAction(tap.action),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
    }
}

class ClockWidget : OverlayWidgetProvider(Overlay.CLOCK)

class StatsWidget : OverlayWidgetProvider(Overlay.STATS)

class NetworkWidget : OverlayWidgetProvider(Overlay.NETWORK)

class AiWidget : OverlayWidgetProvider(Overlay.AI)

class MediaButtonsWidget : OverlayWidgetProvider(Overlay.TRANSPORT)
