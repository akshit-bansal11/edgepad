package me.akshitbansal.edgepad.surface

import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every widget's default place clears what the surface keeps for itself (the top buttons, the four corner rulers and
 * the two media pieces at their defaults, as the layout editor draws them as ghosts) and every other widget, on a
 * small and a large phone each way up.
 */
class WidgetDefaultsTest {
    private data class Box(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    ) {
        fun overlaps(other: Box): Boolean =
            left < other.right && other.left < right && top < other.bottom && other.top < bottom
    }

    @Test
    fun defaultsClearTheSurfaceAndEachOther() {
        val found = ArrayList<String>()
        for (density in DENSITIES) {
            for ((wDp, hDp) in SCREENS) {
                val w = wDp * density
                val h = hDp * density
                val widgets = SurfaceWidget.entries.map { it to widgetBox(it, w, h, density) }
                found += clashes("$wDp x $hDp dp at $density", ghosts(w, h, density), widgets)
            }
        }
        assertTrue(found.joinToString("\n"), found.isEmpty())
    }

    /**
     * The same on a 20:9 phone held upright with one widget in whichever of its styles is largest: a user who picks a
     * taller style for one widget keeps the default places. Stats' rings and four-line legend at 0.31 ran into Network
     * at 0.425 on a Galaxy M42 (411 x 914 dp) in 5.4.3, while style 0 alone cleared. Not every widget at its largest at
     * once: four of those do not fit above Now playing on a phone of this size.
     */
    @Test
    fun oneLargestStyleClearsTheRestOnATallPortraitPhone() {
        val found = ArrayList<String>()
        for (density in DENSITIES) {
            for ((wDp, hDp) in TALL_PORTRAIT) {
                val w = wDp * density
                val h = hDp * density
                for (large in SurfaceWidget.entries) {
                    val widgets =
                        SurfaceWidget.entries.map {
                            it to if (it == large) largestBox(it, w, h, density) else widgetBox(it, w, h, density)
                        }
                    found += clashes("largest $large on $wDp x $hDp dp at $density", ghosts(w, h, density), widgets)
                }
            }
        }
        assertTrue(found.joinToString("\n"), found.isEmpty())
    }

    /** Every widget that meets a ghost or another widget, with all the boxes, so one run shows the whole picture. */
    private fun clashes(
        where: String,
        ghosts: List<Box>,
        widgets: List<Pair<SurfaceWidget, Box>>,
    ): List<String> {
        val out = ArrayList<String>()
        for ((widget, box) in widgets) {
            if (ghosts.any { box.overlaps(it) }) out += "$where: $widget $box meets a ghost"
            for ((other, otherBox) in widgets) {
                if (other > widget && box.overlaps(otherBox)) out += "$where: $widget meets $other"
            }
        }
        if (out.isNotEmpty()) out += "$where boxes: " + widgets.joinToString { (w, b) -> "$w=${b.top}..${b.bottom}" }
        return out
    }

    /** [widgetBox] grown to the widest and tallest of the widget's styles, each in its own default layout. */
    private fun largestBox(
        widget: SurfaceWidget,
        w: Float,
        h: Float,
        density: Float,
    ): Box {
        val overlay = Overlay.of(widget)
        var bw = 0f
        var bh = 0f
        for (style in 0 until OverlayCatalogue.count(overlay)) {
            val (sw, sh) = WidgetPainter.boxSize(widget, w, h, density, look = OverlayLook(overlay, style, 0, 1f))
            bw = maxOf(bw, sw)
            bh = maxOf(bh, sh)
        }
        val cx = (widget.portraitX * w).coerceIn(bw / 2, maxOf(w - bw / 2, bw / 2))
        val cy = (widget.portraitY * h).coerceIn(bh / 2, maxOf(h - bh / 2, bh / 2))
        return Box(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2)
    }

    @Test
    fun aScaledBoxStaysOnTheScreen() {
        for ((wDp, hDp) in SCREENS) {
            for (widget in SurfaceWidget.entries) {
                val (bw, bh) = WidgetPainter.boxSize(widget, wDp, hDp, 1f, OverlayRules.MAX_SCALE)
                assertTrue(bw <= wDp + EPSILON && bh <= hDp + EPSILON)
                val (base, baseH) = WidgetPainter.boxSize(widget, wDp, hDp, 1f)
                val (small, smallH) = WidgetPainter.boxSize(widget, wDp, hDp, 1f, OverlayRules.MIN_SCALE)
                assertEquals(base * OverlayRules.MIN_SCALE, small, EPSILON)
                assertEquals(baseH * OverlayRules.MIN_SCALE, smallH, EPSILON)
            }
        }
    }

    /** A widget's default box, kept on the screen as [WidgetPainter.layout] keeps it. */
    private fun widgetBox(
        widget: SurfaceWidget,
        w: Float,
        h: Float,
        density: Float,
    ): Box {
        val (bw, bh) = WidgetPainter.boxSize(widget, w, h, density)
        val fx = if (w > h) widget.landscapeX else widget.portraitX
        val fy = if (w > h) widget.landscapeY else widget.portraitY
        val cx = (fx * w).coerceIn(bw / 2, maxOf(w - bw / 2, bw / 2))
        val cy = (fy * h).coerceIn(bh / 2, maxOf(h - bh / 2, bh / 2))
        return Box(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2)
    }

    /** What the layout editor draws as ghosts, with a dial in every corner and the media at its defaults. */
    private fun ghosts(
        w: Float,
        h: Float,
        density: Float,
    ): List<Box> {
        val out = ArrayList<Box>()
        val touch = Space.TOUCH * density
        val step =
            if (w > h) ControlSurface.TOP_BUTTON_OFFSET_LANDSCAPE_DP else ControlSurface.TOP_BUTTON_OFFSET_PORTRAIT_DP
        val top = ControlSurface.TOP_DP * density
        // The four top buttons sit at -1.5, -0.5, 0.5 and 1.5 steps from the middle, as the surface places them.
        for (i in 0 until TOP_BUTTONS) {
            val cx = w / 2f + (i - 1.5f) * step * density
            out.add(Box(cx - touch / 2, top - touch / 2, cx + touch / 2, top + touch / 2))
        }
        // The battery strip's tap rect: as wide as its room, from the top edge down 48 dp.
        val room = BatteryStrip.roomDp(1.5f * step) * density
        out.add(Box(w / 2f - room / 2, 0f, w / 2f + room / 2, BatteryStrip.HIT_BOTTOM_DP * density))
        val along = Settings.DEFAULT_DIAL_LENGTH * density
        val depth = RULER_DEPTH_DP * density
        for (at in 0 until CORNERS) {
            val right = at == 1 || at == 2
            val bottom = at >= 2
            val x0 = if (right) w - along else 0f
            val x1 = if (right) w else along
            val y0 = if (bottom) h - along else 0f
            val y1 = if (bottom) h else along
            out.add(Box(x0, if (bottom) h - depth else 0f, x1, if (bottom) h else depth))
            out.add(Box(if (right) w - depth else 0f, y0, if (right) w else depth, y1))
        }
        val nowPlaying = MediaPiece.NOW_PLAYING
        out.add(
            piece(
                nowPlaying.defaultX * w,
                (if (w > h) nowPlaying.landscapeY else nowPlaying.defaultY) * h,
                (ControlSurface.NOW_PLAYING_WIDTH_DP + 2 * NowPlayingTiles.ARROW_SIDE) * density,
                ControlSurface.NOW_PLAYING_HEIGHT_DP * density,
            ),
        )
        val transport = MediaPiece.TRANSPORT
        out.add(
            piece(
                transport.defaultX * w,
                transport.defaultY * h,
                (ControlSurface.SKIP_GAP_DP * 2 + Space.TOUCH) * density,
                ControlSurface.PLAY_DP * density,
            ),
        )
        return out
    }

    private fun piece(
        cx: Float,
        cy: Float,
        pw: Float,
        ph: Float,
    ): Box = Box(cx - pw / 2, cy - ph / 2, cx + pw / 2, cy + ph / 2)

    private companion object {
        const val RULER_DEPTH_DP = 44f
        const val CORNERS = 4
        const val TOP_BUTTONS = 4
        const val EPSILON = 0.001f
        val DENSITIES = floatArrayOf(1f, 2.75f)
        val SCREENS =
            listOf(
                360f to 640f,
                360f to 780f,
                411f to 890f,
                640f to 360f,
                800f to 360f,
                915f to 412f,
            )
        val TALL_PORTRAIT = listOf(411f to 890f, 411f to 914f)
    }
}
