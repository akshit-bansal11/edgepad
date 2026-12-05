package me.akshitbansal.edgepad.link

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import me.akshitbansal.edgepad.MainActivity
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.Frame

/**
 * What the widget shows for [status]: what plays on the selected laptop and where, or that nothing is connected.
 * [title] is null for nothing playing; [laptop] and [app] are empty when not known.
 */
internal data class WidgetModel(
    val connected: Boolean,
    val title: String?,
    val laptop: String,
    val app: String,
    val playing: Boolean,
) {
    companion object {
        fun of(status: TileStatus?): WidgetModel =
            if (status == null) {
                WidgetModel(false, null, "", "", false)
            } else {
                val title = status.title.takeIf { it.isNotEmpty() }
                WidgetModel(true, title, status.laptopName, status.app, status.playing)
            }
    }
}

/** The widget's buttons, left to right, and the frame each sends: the same frames as the notification's. */
internal enum class WidgetButton(
    val view: Int,
    val intentAction: String,
    val frame: Frame,
) {
    VOLUME_DOWN(R.id.widget_volume_down, "me.akshitbansal.edgepad.widget.VOLUME_DOWN", ActionId.VOLUME_DOWN.frame()),
    PREVIOUS(R.id.widget_previous, "me.akshitbansal.edgepad.widget.PREVIOUS", ActionId.PREVIOUS_TRACK.frame()),
    PLAY_PAUSE(R.id.widget_play_pause, "me.akshitbansal.edgepad.widget.PLAY_PAUSE", ActionId.PLAY_PAUSE.frame()),
    NEXT(R.id.widget_next, "me.akshitbansal.edgepad.widget.NEXT", ActionId.NEXT_TRACK.frame()),
    VOLUME_UP(R.id.widget_volume_up, "me.akshitbansal.edgepad.widget.VOLUME_UP", ActionId.VOLUME_UP.frame()),
}

/**
 * The 4 x 1 home-screen widget: what plays on the selected laptop, and Volume down, Previous, Play or pause, Next and
 * Volume up for it, sent as the Quick Settings tile sends ([LinkHooks.sendToSelected]). With nothing connected, a tap
 * anywhere opens the app. There is no timer: [refresh] redraws it when the activity sees the title, the play state or
 * the connection change, and only when what it would draw differs from what it drew.
 */
class MediaWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val status = LinkHooks.tileStatus?.invoke()
        val views = views(context, WidgetModel.of(status), status?.cover)
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
    }

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val button = WidgetButton.entries.firstOrNull { it.intentAction == intent.action }
        if (button == null) {
            super.onReceive(context, intent)
            return
        }
        // A process that lost its links without saying so leaves a widget that still reads connected: the tap redraws
        // it, so the next one opens the app.
        if (LinkHooks.sendToSelected?.invoke(button.frame) != true) refresh(context)
    }

    companion object {
        // What was last drawn, so a frame that changes nothing the widget shows costs nothing.
        private var drawn: Pair<WidgetModel, Bitmap?>? = null

        /** Redraws every placed widget from the selected laptop, if what it shows has changed. On the main thread. */
        fun refresh(context: Context) {
            val status = LinkHooks.tileStatus?.invoke()
            val shown = WidgetModel.of(status) to status?.cover
            if (shown == drawn) return
            drawn = shown
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, MediaWidget::class.java))
            if (ids.isEmpty()) return
            manager.updateAppWidget(ids, views(context, shown.first, shown.second))
        }

        private fun views(
            context: Context,
            model: WidgetModel,
            cover: Bitmap?,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_media)
            val untitled = if (model.connected) R.string.surface_nothing_playing else R.string.tile_label
            views.setTextViewText(R.id.widget_title, model.title ?: context.getString(untitled))
            views.setTextViewText(R.id.widget_line, line(context, model))
            if (model.connected && cover != null) {
                views.setImageViewBitmap(R.id.widget_cover, cover)
                views.setViewVisibility(R.id.widget_cover, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_cover, View.GONE)
            }
            val play = if (model.playing) R.drawable.ic_pause else R.drawable.ic_play
            views.setImageViewResource(R.id.widget_play_pause, play)
            val open =
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            for (button in WidgetButton.entries) {
                val tap =
                    if (model.connected) {
                        PendingIntent.getBroadcast(
                            context,
                            button.ordinal,
                            Intent(context, MediaWidget::class.java).setAction(button.intentAction),
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        )
                    } else {
                        open
                    }
                views.setOnClickPendingIntent(button.view, tap)
            }
            return views
        }

        /** "LOQ · Spotify", the laptop alone when no app is named, or "Not connected". */
        private fun line(
            context: Context,
            model: WidgetModel,
        ): String =
            when {
                !model.connected -> context.getString(R.string.tile_subtitle_off)
                model.app.isEmpty() -> model.laptop
                else -> context.getString(R.string.clip_history_meta, model.laptop, model.app)
            }
    }
}
