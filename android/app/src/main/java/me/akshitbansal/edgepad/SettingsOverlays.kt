package me.akshitbansal.edgepad

import android.content.SharedPreferences
import me.akshitbansal.edgepad.surface.ClockHours
import me.akshitbansal.edgepad.surface.LookCodec
import me.akshitbansal.edgepad.surface.MediaPiece
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.OverlayCatalogue
import me.akshitbansal.edgepad.surface.OverlayFont
import me.akshitbansal.edgepad.surface.OverlayKeys
import me.akshitbansal.edgepad.surface.OverlayLayout
import me.akshitbansal.edgepad.surface.OverlayLook
import me.akshitbansal.edgepad.surface.OverlayRules
import me.akshitbansal.edgepad.surface.SurfaceWidget

/**
 * Where a media piece sits, as fractions of the surface's width and height. Portrait and landscape each
 * keep their own layout, chosen by [landscape], because a spot that suits one rarely suits the other.
 */
internal fun Settings.piece(piece: MediaPiece): Pair<Float, Float> {
    val defaultY = if (landscape) piece.landscapeY else piece.defaultY
    return prefs.getFloat(layoutKey(pieceKey(piece, "x")), piece.defaultX).coerceIn(0f, 1f) to
        prefs.getFloat(layoutKey(pieceKey(piece, "y")), defaultY).coerceIn(0f, 1f)
}

/** Moves [piece] in the current orientation's layout only. */
internal fun Settings.setPiece(
    piece: MediaPiece,
    x: Float,
    y: Float,
) {
    prefs
        .edit()
        .putFloat(layoutKey(pieceKey(piece, "x")), x.coerceIn(0f, 1f))
        .putFloat(layoutKey(pieceKey(piece, "y")), y.coerceIn(0f, 1f))
        .apply()
}

/** Whether [piece] is drawn on the surface. On until switched off; shared by both orientations. */
internal fun Settings.pieceOn(piece: MediaPiece): Boolean = prefs.getBoolean("piece.${piece.name}.on", true)

internal fun Settings.setPieceOn(
    piece: MediaPiece,
    on: Boolean,
) {
    prefs.edit().putBoolean("piece.${piece.name}.on", on).apply()
}

/** Whether [o] is drawn on the surface, through its widget or piece switch. */
internal fun Settings.overlayOn(o: Overlay): Boolean =
    o.widget?.let(this::widgetOn) ?: pieceOn(checkNotNull(o.piece))

internal fun Settings.setOverlayOn(
    o: Overlay,
    on: Boolean,
) {
    o.widget?.let { setWidgetOn(it, on) } ?: setPieceOn(checkNotNull(o.piece), on)
}

/** Whether [widget] is drawn behind the trackpad. Off until switched on. */
internal fun Settings.widgetOn(widget: SurfaceWidget): Boolean = prefs.getBoolean(widgetKey(widget, "on"), false)

internal fun Settings.setWidgetOn(
    widget: SurfaceWidget,
    on: Boolean,
) {
    prefs.edit().putBoolean(widgetKey(widget, "on"), on).apply()
}

/**
 * Where a widget sits, as fractions of the surface's width and height, in the current orientation's layout. An
 * orientation that was never edited starts from that orientation's own default.
 */
internal fun Settings.widget(widget: SurfaceWidget): Pair<Float, Float> {
    val x = if (landscape) widget.landscapeX else widget.portraitX
    val y = if (landscape) widget.landscapeY else widget.portraitY
    return prefs.getFloat(layoutKey(widgetKey(widget, "x")), x).coerceIn(0f, 1f) to
        prefs.getFloat(layoutKey(widgetKey(widget, "y")), y).coerceIn(0f, 1f)
}

/** Moves [widget] in the current orientation's layout only. */
internal fun Settings.setWidget(
    widget: SurfaceWidget,
    x: Float,
    y: Float,
) {
    prefs
        .edit()
        .putFloat(layoutKey(widgetKey(widget, "x")), x.coerceIn(0f, 1f))
        .putFloat(layoutKey(widgetKey(widget, "y")), y.coerceIn(0f, 1f))
        .apply()
}

/** How large [o] is drawn, as a multiple of its base box, in the current orientation's layout. */
internal fun Settings.overlayScale(o: Overlay): Float =
    OverlayRules.scale(prefs.getFloat(layoutKey(OverlayKeys.scale(o)), OverlayRules.DEFAULT_SCALE))

/** Sizes [o] in the current orientation's layout only. */
internal fun Settings.setOverlayScale(
    o: Overlay,
    scale: Float,
) {
    prefs.edit().putFloat(layoutKey(OverlayKeys.scale(o)), OverlayRules.scale(scale)).apply()
}

/** Which of [o]'s looks is drawn; shared by both orientations. */
internal fun Settings.overlayStyle(o: Overlay): Int =
    OverlayRules.style(o, prefs.getInt(OverlayKeys.style(o), OverlayCatalogue.defaultStyle(o)))

/** Chooses [style] of [o], and with it the layout that style starts in. */
internal fun Settings.setOverlayStyle(
    o: Overlay,
    style: Int,
) {
    val clean = OverlayRules.style(o, style)
    prefs
        .edit()
        .putInt(OverlayKeys.style(o), clean)
        .putInt(OverlayKeys.layout(o), OverlayCatalogue.defaultLayout(o, clean).ordinal)
        .apply()
}

internal fun Settings.setOverlayFont(
    o: Overlay,
    font: OverlayFont,
) {
    prefs.edit().putInt(OverlayKeys.font(o), font.id).apply()
}

internal fun Settings.setOverlayFontSize(
    o: Overlay,
    size: Float,
) {
    prefs.edit().putFloat(OverlayKeys.fontSize(o), OverlayRules.fontSize(size)).apply()
}

internal fun Settings.setOverlayLayout(
    o: Overlay,
    layout: OverlayLayout,
) {
    prefs.edit().putInt(OverlayKeys.layout(o), layout.ordinal).apply()
}

internal fun Settings.setOverlayHours(
    o: Overlay,
    hours: ClockHours,
) {
    prefs.edit().putInt(OverlayKeys.hours(o), hours.stored).apply()
}

/** Stores colour [value] for the [index]th colour of [o]; 0 puts the part's own colour back. */
internal fun Settings.setOverlayColour(
    o: Overlay,
    index: Int,
    value: Int,
) {
    val key = OverlayKeys.colour(o, OverlayCatalogue.colours(o)[index].key)
    val edit = prefs.edit()
    if (value == 0) edit.remove(key) else edit.putInt(key, value)
    edit.apply()
}

internal fun Settings.resetOverlayColours(o: Overlay) {
    val edit = prefs.edit()
    removeColours(edit, o)
    edit.apply()
}

private fun Settings.removeColours(
    edit: SharedPreferences.Editor,
    o: Overlay,
) {
    for (colour in OverlayCatalogue.colours(o)) edit.remove(OverlayKeys.colour(o, colour.key))
}

/** The parts of [o] that are hidden, as a bit set in [Overlay.hideable] order; shared by both orientations. */
internal fun Settings.overlayHidden(o: Overlay): Int = OverlayRules.clean(o, prefs.getInt(OverlayKeys.hidden(o), 0))

internal fun Settings.setOverlayHidden(
    o: Overlay,
    hidden: Int,
) {
    val clean = OverlayRules.clean(o, hidden)
    val edit = prefs.edit()
    if (clean == 0) edit.remove(OverlayKeys.hidden(o)) else edit.putInt(OverlayKeys.hidden(o), clean)
    edit.apply()
}

internal fun Settings.overlayLook(o: Overlay): OverlayLook =
    LookCodec.read(o, OverlayKeys.prefix(o), overlayScale(o), prefValues)

/** Where [o] sits, as fractions of the surface, in the current orientation's layout. */
internal fun Settings.overlayAt(o: Overlay): Pair<Float, Float> =
    o.widget?.let(this::widget) ?: piece(checkNotNull(o.piece))

internal fun Settings.setOverlayAt(
    o: Overlay,
    x: Float,
    y: Float,
) {
    o.widget?.let { setWidget(it, x, y) } ?: setPiece(checkNotNull(o.piece), x, y)
}

/** Puts [o]'s place and size back in this orientation, and its style and hidden parts in both. */
internal fun Settings.resetOverlay(o: Overlay) {
    val edit = prefs.edit()
    removePlace(edit, o)
    edit.remove(OverlayKeys.style(o))
    edit.remove(OverlayKeys.hidden(o))
    edit.remove(OverlayKeys.font(o))
    edit.remove(OverlayKeys.fontSize(o))
    edit.remove(OverlayKeys.layout(o))
    edit.remove(OverlayKeys.hours(o))
    removeColours(edit, o)
    edit.apply()
}

/** Puts every overlay's place and size back, in the current orientation's layout only. */
internal fun Settings.resetOverlays() {
    val edit = prefs.edit()
    for (o in Overlay.entries) removePlace(edit, o)
    edit.apply()
}

private fun Settings.removePlace(
    edit: SharedPreferences.Editor,
    o: Overlay,
) {
    val widget = o.widget
    val piece = o.piece
    if (widget != null) {
        edit.remove(layoutKey(widgetKey(widget, "x")))
        edit.remove(layoutKey(widgetKey(widget, "y")))
    }
    if (piece != null) {
        edit.remove(layoutKey(pieceKey(piece, "x")))
        edit.remove(layoutKey(pieceKey(piece, "y")))
    }
    edit.remove(layoutKey(OverlayKeys.scale(o)))
}

/** A widget's portrait key; the landscape layout adds its prefix through [layoutKey]. */
private fun Settings.widgetKey(
    widget: SurfaceWidget,
    part: String,
): String = "widget.${widget.name}.$part"

/** A media piece's portrait key; portrait keeps the keys from before the orientations were split. */
internal fun Settings.pieceKey(
    piece: MediaPiece,
    axis: String,
): String = "piece.${piece.name}.$axis"

/** [key] as the current orientation stores it. */
private fun Settings.layoutKey(key: String): String = if (landscape) Settings.LANDSCAPE + key else key
