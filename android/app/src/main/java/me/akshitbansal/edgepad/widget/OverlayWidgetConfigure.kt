package me.akshitbansal.edgepad.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.Switch
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.LinkHooks
import me.akshitbansal.edgepad.screens.LookEditor
import me.akshitbansal.edgepad.screens.OverlayControls
import me.akshitbansal.edgepad.screens.OverlayPreview
import me.akshitbansal.edgepad.screens.Ui
import me.akshitbansal.edgepad.screens.segmentedFull
import me.akshitbansal.edgepad.screens.toggle
import me.akshitbansal.edgepad.surface.ClockHours
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.OverlayLook
import me.akshitbansal.edgepad.surface.OverlayPart
import me.akshitbansal.edgepad.surface.OverlayRules
import me.akshitbansal.edgepad.withAppLook

/**
 * Adding or reconfiguring an overlay widget: the overlay's look controls with a live preview and Done, writing only the
 * widget's own store. The clock offers 12 or 24 h, Day and Date alone. Back leaves the widget as it was, or not added.
 */
class OverlayWidgetConfigure : Activity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withAppLook())
    }

    private val shown = Rect()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val answer = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, answer)
        val manager = AppWidgetManager.getInstance(this)
        val provider = manager?.getAppWidgetInfo(id)?.provider
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || provider == null) {
            finish()
            return
        }
        val store = OverlayWidgetStore(this)
        val overlay = store.overlayOf(id) ?: overlayOf(provider.className)
        Type.load(this)
        val ui = Ui(this)
        var look = store.look(id, overlay)
        val renderer = OverlayBitmapRenderer(this, look)
        val preview = OverlayPreview(this)
        preview.apply {
            background = ui.rounded(ui.palette.background, Space.TILE_RADIUS)
            paint = { canvas, w, h ->
                val density = resources.displayMetrics.density
                val picture = renderer.render(w / density, h / density, LinkHooks.selectedState?.invoke())
                canvas.drawBitmap(picture, null, shown.apply { set(0, 0, w, h) }, null)
            }
        }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // The editor keeps the parts the Show switches hide, which the controls' own copies of the look do not know.
        val editor =
            LookEditor { next ->
                look = withHidden(next, look.hidden)
                look
            }
        if (overlay == Overlay.CLOCK) {
            val options = listOf(ui.string(R.string.overlay_hours_12), ui.string(R.string.overlay_hours_24))
            column.addView(
                ui.segmentedFull(options, if (look.hours == ClockHours.H12) 0 else 1) { i ->
                    val hours = if (i == 0) ClockHours.H12 else ClockHours.H24
                    look = withHours(look, hours)
                },
            )
        } else {
            OverlayControls.fill(column, ui, look, editor, preview, intArrayOf(ui.palette.card)) { next ->
                renderer.look = next
                preview.invalidate()
            }
        }
        val toggles = ArrayList<Pair<OverlayPart, Switch>>()

        // The one shown part that may not be hidden is dimmed and cannot be switched.
        fun refresh() {
            for ((part, row) in toggles) {
                val allowed = !row.isChecked || OverlayRules.canHide(overlay, look.hidden, part)
                row.isEnabled = allowed
                row.alpha = if (allowed) 1f else DIMMED
            }
        }
        for (part in overlay.hideable) {
            val toggle =
                ui.toggle(ui.string(part.nameRes), look.shows(part), null) { on ->
                    look = withHidden(look, OverlayRules.setShown(overlay, look.hidden, part, on))
                    renderer.look = look
                    preview.invalidate()
                    refresh()
                }
            toggles.add(part to toggle)
            column.addView(toggle)
        }
        refresh()
        setContentView(
            ui.page(
                footer = {
                    add(
                        ui.button(ui.string(R.string.editor_done), Ui.Style.FILLED) {
                            store.save(id, look)
                            setResult(RESULT_OK, answer)
                            val views = OverlayWidgetHub.views(this@OverlayWidgetConfigure, id)
                            if (views != null) {
                                manager.updateAppWidget(id, views)
                            } else {
                                // The clock's views are the provider's: ask it to draw this widget.
                                sendBroadcast(
                                    Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                                        .setComponent(provider)
                                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id)),
                                )
                            }
                            finish()
                        },
                    )
                },
            ) {
                add(column)
            },
        )
    }

    private fun withHidden(
        look: OverlayLook,
        hidden: Int,
    ): OverlayLook =
        OverlayLook(
            look.overlay,
            look.style,
            hidden,
            look.scale,
            look.font,
            look.fontSize,
            look.layout,
            look.hours,
            look.colours,
        )

    private fun withHours(
        look: OverlayLook,
        hours: ClockHours,
    ): OverlayLook =
        OverlayLook(
            look.overlay,
            look.style,
            look.hidden,
            look.scale,
            look.font,
            look.fontSize,
            look.layout,
            hours,
            look.colours,
        )

    /** The overlay a provider draws; a Media widget of an earlier release, never reconfigured, is Now playing. */
    private fun overlayOf(providerClass: String): Overlay =
        when (providerClass) {
            ClockWidget::class.java.name -> Overlay.CLOCK
            StatsWidget::class.java.name -> Overlay.STATS
            NetworkWidget::class.java.name -> Overlay.NETWORK
            AiWidget::class.java.name -> Overlay.AI
            MediaButtonsWidget::class.java.name -> Overlay.TRANSPORT
            else -> Overlay.NOW_PLAYING
        }

    private companion object {
        const val DIMMED = 0.38f
    }
}
