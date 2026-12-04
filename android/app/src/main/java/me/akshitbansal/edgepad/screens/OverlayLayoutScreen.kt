package me.akshitbansal.edgepad.screens

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.RoundedCorner
import android.view.View
import android.view.WindowInsets
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.link.blob.MediaIconStore
import me.akshitbansal.edgepad.protocol.BatteryKind
import me.akshitbansal.edgepad.surface.BatteryChips
import me.akshitbansal.edgepad.surface.BatteryRow
import me.akshitbansal.edgepad.surface.BatteryStrip
import me.akshitbansal.edgepad.surface.Clock
import me.akshitbansal.edgepad.surface.ControlSurface
import me.akshitbansal.edgepad.surface.CornerSlots
import me.akshitbansal.edgepad.surface.Dial
import me.akshitbansal.edgepad.surface.DialKind
import me.akshitbansal.edgepad.surface.DialSpan
import me.akshitbansal.edgepad.surface.Overlay
import me.akshitbansal.edgepad.surface.OverlayLook
import me.akshitbansal.edgepad.surface.OverlayPlacement
import me.akshitbansal.edgepad.surface.Perimeter
import me.akshitbansal.edgepad.surface.PieceGeometry
import me.akshitbansal.edgepad.surface.RulerGeometry
import me.akshitbansal.edgepad.surface.RulerPainter
import me.akshitbansal.edgepad.surface.Seek
import me.akshitbansal.edgepad.surface.SurfacePainter
import me.akshitbansal.edgepad.surface.WidgetPainter
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Drag every overlay that is switched on, on a full-size canvas with a snapping grid; where they land is where the
 * surface draws them. One near the middle snaps to it, and the centre line it sits on turns accent to say so. Holding
 * one and letting go opens its side panel: size, style and parts.
 */
object OverlayLayoutScreen {
    private const val DIM_SWITCH = 0.38f

    /** [developer]: whether the AI overlay is offered, as the Overlays page offers it. */
    fun build(
        ui: Ui,
        settings: Settings,
        developer: Boolean,
        /** Whether the laptop can seek, which puts the two skip buttons' seconds in the panel. */
        seek: Boolean = false,
        onBack: () -> Unit,
    ): View {
        val canvas = Editor(ui, settings, developer, seek)
        val root =
            EditorFrame.build(
                ui,
                ui.string(R.string.widgets_layout_title),
                canvas,
                onBack,
                done = onBack,
                wholeScreen = true,
            ) { close ->
                val panel =
                    EditorFrame.sizePanel(
                        ui,
                        null,
                        null,
                        {
                            settings.resetOverlays()
                            canvas.reset()
                            close()
                        },
                        close,
                    )
                (panel as? LinearLayout)?.addView(seekRows(ui, settings, seek, canvas::showSeek), 1)
                panel
            }
        // The frame pads itself clear of the status bar upright and of a cutout. The canvas runs under that padding,
        // so it is the surface's own size and an overlay's floor lands on the same pixel row as on the surface.
        root.addOnLayoutChangeListener { frame, _, _, _, _, _, _, _, _ ->
            val params = canvas.layoutParams as FrameLayout.LayoutParams
            val left = -frame.paddingLeft
            val top = -frame.paddingTop
            val right = -frame.paddingRight
            val bottom = -frame.paddingBottom
            val same = params.leftMargin == left && params.topMargin == top
            if (!same || params.rightMargin != right || params.bottomMargin != bottom) {
                params.setMargins(left, top, right, bottom)
                canvas.layoutParams = params
            }
        }
        TipCard.show(root, settings, "layout_overlays", StencilIcon.Kind.SYSTEM, R.string.widgets_layout_hint)
        return root
    }

    /**
     * The switch that shows the two seek buttons, and while it is on, one slider each for their seconds. [onShown]
     * hears the switch so the preview shows or hides them.
     * A laptop that cannot seek leaves the switch dimmed, off and saying why; the stored choice is kept.
     */
    private fun seekRows(
        ui: Ui,
        settings: Settings,
        laptopSeeks: Boolean,
        onShown: (Boolean) -> Unit,
    ): View =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            val sliders = seekSliders(ui, settings)
            val on = laptopSeeks && settings.seekBySeconds
            sliders.visibility = if (on) View.VISIBLE else View.GONE
            val switch =
                ui.toggle(ui.string(R.string.media_seek_by_seconds), on, Tiles.MEDIA_LAYOUT) { checked ->
                    settings.seekBySeconds = checked
                    onShown(checked)
                    sliders.visibility = if (checked) View.VISIBLE else View.GONE
                }
            switch.isEnabled = laptopSeeks
            switch.alpha = if (laptopSeeks) 1f else DIM_SWITCH
            addView(switch)
            if (!laptopSeeks) addView(ui.text(ui.string(R.string.stats_unavailable), Type.SMALL, ui.palette.dim))
            addView(sliders)
        }

    /** The seek buttons' seconds, one slider each, in steps of [Seek.STEP_SECONDS]; an odd stored value rounds. */
    private fun seekSliders(
        ui: Ui,
        settings: Settings,
    ): LinearLayout =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            val rows =
                listOf(
                    Triple(R.string.media_seek_back, { settings.seekBack }, { v: Int -> settings.seekBack = v }),
                    Triple(
                        R.string.media_seek_forward,
                        { settings.seekForward },
                        { v: Int -> settings.seekForward = v },
                    ),
                )
            for ((label, read, write) in rows) {
                val value = ui.text(ui.string(R.string.seconds_value, read()), Type.SMALL, ui.palette.dim)
                val head = LinearLayout(ui.context)
                head.addView(ui.text(ui.string(label), Type.VALUE, ui.palette.ink, face = Type.bold))
                head.addView(value, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ui.dp(Space.S) })
                addView(head)
                addView(
                    ui.ruler(
                        (Seek.MAX_SECONDS - Seek.MIN_SECONDS) / Seek.STEP_SECONDS,
                        (read() - Seek.MIN_SECONDS + Seek.STEP_SECONDS / 2) / Seek.STEP_SECONDS,
                    ) { step ->
                        val seconds = step * Seek.STEP_SECONDS + Seek.MIN_SECONDS
                        write(seconds)
                        value.text = ui.string(R.string.seconds_value, seconds)
                    },
                )
            }
        }

    /**
     * The surface's own proportions: an overlay is dragged by its centre and stored as fractions of the size, and is
     * drawn where [OverlayPlacement] puts it on the surface.
     */
    private class Editor(
        private val ui: Ui,
        private val settings: Settings,
        developer: Boolean,
        seek: Boolean,
    ) : LayoutCanvas(ui.context) {
        // Whether the preview draws the two seek buttons: the switch is on and the laptop seeks.
        private var seekShown = seek && settings.seekBySeconds

        // Every overlay that is switched on (AI only in developer mode): all are dragged, nudged and held the same way.
        private val items: MutableList<OverlayItem> =
            Overlay
                .shown(developer)
                .filter(settings::overlayOn)
                .map { o ->
                    OverlayItem(o, context.getString(o.nameRes), settings.overlayLook(o), settings.overlayAt(o))
                }.toMutableList()
        private var dragging: OverlayItem? = null
        private var downX = 0f
        private var downY = 0f
        private val holdTick = Runnable { buzz(HapticFeedbackConstants.LONG_PRESS) }
        private val corner = CORNER_DP * density
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val fontScale = context.resources.configuration.fontScale
        private val panel = OverlayPanel()

        // The floor under the navigation bar the surface keeps every overlay above, in px.
        private var placeInset = 0f
        private val half = FloatArray(2)
        private val placed = FloatArray(2)
        private val previewBox = RectF()

        // What can be moved wears a dashed accent outline; made once, so drawing allocates nothing.
        private val outline =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = OUTLINE_DP * density
                color = palette.accent
                pathEffect = DashPathEffect(floatArrayOf(DASH_DP * density, DASH_GAP_DP * density), 0f)
            }

        // The real surface behind the pieces, with made-up content: the same painters the surface draws with.
        private val ruler = RulerPainter(resources.displayMetrics, settings.dialLength, settings.dialHeight)
        private val surfacePainter = newPainter(false)

        // The part that cannot be moved is the same painter with every colour at 38 %: no layer, no bitmap.
        private val dimPainter = newPainter(true)
        private val icons = MediaIconStore(MediaIconStore.Companion::decodeBitmap)
        private var perimeter = Perimeter(1f, 1f, 1f)
        private val dials: List<Dial> =
            run {
                fun build(
                    kind: DialKind,
                    at: Int,
                    slot: Int,
                ) = kind
                    .dial(
                        at,
                        context.getString(kind.shortRes),
                        Dial.BASE_UNITS_PER_DP * settings.sensitivityOf(kind),
                        settings.snap,
                        {},
                        {},
                        slot,
                    ).also { if (it.control != null) it.fromLaptop(SAMPLE_LEVEL, false) }
                if (settings.splitCorners) {
                    (0 until Perimeter.SLOTS).mapNotNull { slot ->
                        settings.slot(slot)?.let { build(it, CornerSlots.corner(slot), slot) }
                    }
                } else {
                    (0 until Perimeter.CORNERS).mapNotNull { at ->
                        settings.corner(at)?.let { build(it, at, Dial.WHOLE) }
                    }
                }
            }
        private val scrubOnADial = dials.any { it.kind == DialKind.MEDIA }
        private val dialTexts =
            dials.map {
                when {
                    it.kind == DialKind.MEDIA -> Clock.format(SAMPLE_POSITION)
                    it.control != null -> it.value.toString()
                    else -> ""
                }
            }
        private val centres = FloatArray(dials.size)
        private val after = FloatArray(dials.size)
        private val before = FloatArray(dials.size)
        private val keepOut = FloatArray(2)
        private val pt = FloatArray(4)
        private val rects = FloatArray(PieceGeometry.TRANSPORT_RECTS)
        private val playHit = RectF()
        private val prevHit = RectF()
        private val nextHit = RectF()
        private val seekBackHit = RectF()
        private val seekForwardHit = RectF()
        private val sampleTitle = context.getString(R.string.piece_now_playing)
        private val sampleSub =
            context.getString(R.string.surface_time, Clock.format(SAMPLE_POSITION), Clock.format(SAMPLE_DURATION))

        /** [color] with its alpha scaled to [DIM]. */
        private fun faded(color: Int): Int =
            (color and RGB_MASK) or ((color ushr ALPHA_SHIFT) * DIM).roundToInt().shl(ALPHA_SHIFT)

        private fun newPainter(dimmed: Boolean): SurfacePainter {
            fun c(color: Int) = if (dimmed) faded(color) else color
            return SurfacePainter(
                context,
                c(palette.ink),
                c(palette.accent),
                c(palette.dim),
                c(palette.faint),
                c(palette.onAccent),
                palette.dark,
                settings.overlayScale(Overlay.NOW_PLAYING),
                settings.overlayScale(Overlay.TRANSPORT),
                ruler,
            ).also {
                it.titlePaint.color = c(palette.ink)
                it.subPaint.color = c(palette.dim)
            }
        }

        // The widgets are drawn by the painter the surface uses, with made-up values, so what is dragged is what the
        // surface shows, at the size and in the style chosen for it.
        private val painter = WidgetPainter(context, settings, palette.ink, palette.accent, true).also { it.sample() }

        // The rest of the surface at 38 %: the four top buttons with their icons, and the battery strip.
        private val topIcons =
            listOf(R.drawable.ic_controls, R.drawable.ic_battery_keyboard, R.drawable.ic_settings, R.drawable.ic_lock)
                .map { id -> checkNotNull(context.getDrawable(id)).mutate().apply { setTint(faded(palette.dim)) } }
        private val strip =
            BatteryStrip(
                context,
                faded(palette.ink),
                faded(palette.accent),
                faded(palette.dim),
                faded(palette.danger),
            )
        private var topShift = 0f
        private val sampleBattery =
            BatteryChips(
                BatteryRow("", BatteryKind.LAPTOP, false, SAMPLE_LAPTOP, false, ""),
                BatteryRow("", null, true, SAMPLE_PHONE, false, ""),
                0,
                false,
            )

        init {
            contentDescription = context.getString(R.string.widgets_layout_title)
        }

        // AND-A-25: what the surface keeps for itself, drawn as faint ghosts and kept clear of by a dragged piece.
        // Rebuilt when the size is known, so drawing and dragging allocate nothing.
        private val ghosts = ArrayList<RectF>()
        private val probe = RectF()
        private val corners = BooleanArray(Perimeter.CORNERS) { hasDial(it) }

        private fun hasDial(corner: Int): Boolean =
            if (settings.splitCorners) {
                (0 until Perimeter.SLOTS).any { CornerSlots.corner(it) == corner && settings.slot(it) != null }
            } else {
                settings.corner(corner) != null
            }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            readInset()
        }

        /** The same floor the surface reads: the navigation bar's height whether or not it shows, and a margin. */
        private fun readInset() {
            val insets = rootWindowInsets
            val navigation = insets?.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars())?.bottom ?: 0
            placeInset = OverlayPlacement.bottomInsetPx(navigation, density)
        }

        override fun onSizeChanged(
            w: Int,
            h: Int,
            oldw: Int,
            oldh: Int,
        ) {
            super.onSizeChanged(w, h, oldw, oldh)
            layoutSurface(w, h)
            ghosts.clear()
            val touch = Space.TOUCH * density
            val sideways = w > h
            val step =
                if (sideways) {
                    ControlSurface.TOP_BUTTON_OFFSET_LANDSCAPE_DP * density
                } else {
                    ControlSurface.TOP_BUTTON_OFFSET_PORTRAIT_DP * density
                }
            val top = ControlSurface.TOP_DP * density + topShift
            for (i in 0 until TOP_BUTTONS) {
                val cx = w / 2f + (i - 1.5f) * step
                ghosts.add(RectF(cx - touch / 2, top - touch / 2, cx + touch / 2, top + touch / 2))
            }
            val along = settings.dialLength * density
            val depth = RULER_DEPTH_DP * density
            for (at in 0 until Perimeter.CORNERS) {
                if (!corners[at]) continue
                val right = at == 1 || at == 2
                val bottom = at >= 2
                val x0 = if (right) w - along else 0f
                val x1 = if (right) w.toFloat() else along
                val y0 = if (bottom) h - along else 0f
                val y1 = if (bottom) h.toFloat() else along
                // The ruler bends round the corner: one strip along each of the two edges.
                ghosts.add(RectF(x0, if (bottom) h - depth else 0f, x1, if (bottom) h.toFloat() else depth))
                ghosts.add(RectF(if (right) w - depth else 0f, y0, if (right) w.toFloat() else depth, y1))
            }
        }

        /** What the surface places when it is sized: the dial spans, the top row and the battery strip. */
        private fun layoutSurface(
            w: Int,
            h: Int,
        ) {
            readInset()
            var round = 0
            val insets = rootWindowInsets
            if (insets != null) {
                for (p in CORNER_POSITIONS) round = maxOf(round, insets.getRoundedCorner(p)?.radius ?: 0)
            }
            perimeter = Perimeter(w.toFloat(), h.toFloat(), RulerGeometry.bend(round.toFloat(), density))
            val along = ruler.halfLengthDp * density
            dials.forEachIndexed { i, dial ->
                centres[i] =
                    if (dial.slot == Dial.WHOLE) {
                        perimeter.lengthAt(dial.corner.toFloat())
                    } else {
                        perimeter.lengthAtSlot(dial.slot, along / 2f)
                    }
            }
            val offsetDp =
                if (w > h) {
                    ControlSurface.TOP_BUTTON_OFFSET_LANDSCAPE_DP
                } else {
                    ControlSurface.TOP_BUTTON_OFFSET_PORTRAIT_DP
                }
            val reachDp = TOP_REACH * offsetDp
            val roomDp = BatteryStrip.roomDp(reachDp)
            // A camera cut-out over the top edge pushes the strip and the buttons down, as the surface does.
            val cutouts = insets?.displayCutout?.boundingRects.orEmpty()
            topShift = strip.cutoutShift(w, cutouts, Space.XS * density, roomDp * density)
            strip.layout(w, topShift, roomDp * density)
            strip.refresh(sampleBattery)
            val zone = (maxOf(reachDp + Space.TOUCH / 2, roomDp / 2) + Space.M) * density
            val topCentre = perimeter.lengthAt(TOP_CENTRE)
            keepOut[0] = topCentre - zone
            keepOut[1] = topCentre + zone
            ruler.clearOf(w / 2f - zone, w / 2f + zone)
            DialSpan.compute(centres, along, perimeter.length, keepOut, DIAL_GAP_DP * density, after, before)
        }

        /** Whether a piece centred at [at] would sit on something the surface keeps for itself. */
        private fun blocked(
            item: OverlayItem,
            at: Pair<Float, Float>,
        ): Boolean {
            bounds(item, probe, at)
            return ghosts.any { RectF.intersects(it, probe) }
        }

        // ANDU-6: each overlay is a node a screen reader can move a cell at a time, and open the side panel of.
        private var nodes = newNodes()

        private fun newNodes(): ControlNodes =
            ControlNodes(
                this,
                items.size,
                label = { i -> items[i].label },
                bounds = { i, out -> bounds(items[i], out) },
                clickable = { false },
                click = {},
                actions = { i -> actions(items[i]) },
            )

        private fun actions(item: OverlayItem): List<NodeAction> {
            val options =
                NodeAction(R.id.action_resize, context.getString(R.string.editor_options)) {
                    openPanel(item)
                    true
                }
            return moveActions(context) { dx, dy -> nudge(item, dx, dy) } + options
        }

        override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = nodes

        /**
         * One grid cell on x ([dx]) or y ([dy]) from where [item] is drawn, kept above the same floor as a drag and
         * stored as a drag's end is; false when the drawn place would not move, or onto a ghost.
         */
        private fun nudge(
            item: OverlayItem,
            dx: Int,
            dy: Int,
        ): Boolean {
            val (fx, fy) = clamped(item, item.at.first, item.at.second)
            val x = if (dx == 0) fx else Nudge.step(fx, width, dx, density)
            val y = if (dy == 0) fy else Nudge.step(fy, height, dy, density)
            val at = clamped(item, x, y)
            val still = abs(at.first - fx) < SAME && abs(at.second - fy) < SAME
            if (still || blocked(item, at)) return false
            item.at = at
            settings.setOverlayAt(item.overlay, at.first, at.second)
            invalidate()
            return true
        }

        fun showSeek(shown: Boolean) {
            seekShown = shown
            invalidate()
        }

        /** Shows what the caller has put back in the settings: every place and size. */
        fun reset() {
            for (item in items) {
                item.at = settings.overlayAt(item.overlay)
                item.look = settings.overlayLook(item.overlay)
                item.overlay.widget?.let { painter.setLook(it, item.look) }
            }
            syncScales()
            invalidate()
        }

        /** The media painter's two sizes, from the settings, after a look changed. */
        private fun syncScales() {
            val now = settings.overlayScale(Overlay.NOW_PLAYING)
            surfacePainter.setScales(now, settings.overlayScale(Overlay.TRANSPORT))
        }

        /** [item]'s look or place changed in its side panel: the canvas behind redraws it at once. */
        private fun changed(item: OverlayItem) {
            item.overlay.widget?.let { painter.setLook(it, item.look) }
            syncScales()
            invalidate()
        }

        /** Turned off in its side panel: it leaves the canvas and the screen reader's list. */
        private fun turnOff(item: OverlayItem) {
            items.remove(item)
            nodes = newNodes()
            sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
            invalidate()
        }

        private fun openPanel(item: OverlayItem) {
            panel.show(
                this,
                ui,
                settings,
                item,
                { changed(item) },
                { turnOff(item) },
            ) { canvas, w, h -> drawPreview(item, canvas, w, h) }
        }

        /**
         * [item]'s drawn half width and height, in px, into [half]. The transport's box has its seek buttons when
         * [seek]: the surface clamps it with them whether or not they show.
         */
        private fun halves(
            item: OverlayItem,
            seek: Boolean,
        ) {
            val w = width.toFloat()
            val h = height.toFloat()
            val look = item.look
            val widget = item.overlay.widget
            if (widget != null) {
                val (bw, bh) =
                    WidgetPainter.boxSize(widget, w, h, density, look.scale, fontScale, look.style, look.hidden)
                half[0] = bw / 2
                half[1] = bh / 2
                return
            }
            if (item.overlay == Overlay.NOW_PLAYING) {
                PieceGeometry.nowPlayingStyled(w, h, 0f, 0f, density, look.scale, look.style, rects, look.hidden)
            } else {
                PieceGeometry.transportBox(
                    w,
                    h,
                    0f,
                    0f,
                    density,
                    look.scale,
                    Space.TOUCH,
                    rects,
                    seek,
                    look.style,
                    look.hidden,
                )
            }
            half[0] = (rects[2] - rects[0]) / 2
            half[1] = (rects[3] - rects[1]) / 2
        }

        /** [x], [y] as the surface would place [item] there, as fractions: what a drag or a nudge stores. */
        private fun clamped(
            item: OverlayItem,
            x: Float,
            y: Float,
        ): Pair<Float, Float> {
            halves(item, true)
            val w = width.toFloat()
            val h = height.toFloat()
            OverlayPlacement.clampFractions(x, y, half[0], half[1], w, h, placeInset, placed)
            return placed[0] to placed[1]
        }

        /**
         * The one funnel for where [item] is: drawing, hit tests, the ghost probe, the screen reader's bounds and the
         * drag all read it. Its drawn box, centred where the surface puts a box wanted at [at].
         */
        private fun bounds(
            item: OverlayItem,
            out: RectF,
            at: Pair<Float, Float> = item.at,
        ) {
            halves(item, true)
            OverlayPlacement.clampCentre(
                at.first,
                at.second,
                half[0],
                half[1],
                width.toFloat(),
                height.toFloat(),
                placeInset,
                placed,
            )
            val cx = placed[0]
            val cy = placed[1]
            halves(item, seekShown)
            out.set(cx - half[0], cy - half[1], cx + half[0], cy + half[1])
        }

        // Under the grid: the surface at 38 % where it cannot be moved, then the overlays at full strength.
        override fun drawBelow(canvas: Canvas) {
            strip.draw(canvas)
            for (i in topIcons.indices) dimPainter.drawTopButton(canvas, ghosts[i], topIcons[i], false, false)
            for (i in dials.indices) {
                dimPainter.drawDial(
                    canvas,
                    perimeter,
                    dials[i],
                    centres[i],
                    after[i],
                    before[i],
                    dialTexts[i],
                    pt,
                    null,
                    null,
                )
            }
            for (item in items) {
                bounds(item, box)
                // The one being dragged lifts off the grid on a shadow and a soft accent plate.
                if (item == dragging) {
                    canvas.drawRoundRect(box, corner, corner, lift)
                    fill.color = palette.accentSoft
                    canvas.drawRoundRect(box, corner, corner, fill)
                }
                val widget = item.overlay.widget
                if (widget != null) {
                    painter.drawAt(
                        canvas,
                        widget,
                        box.centerX(),
                        box.centerY(),
                        width.toFloat(),
                        height.toFloat(),
                        item.look.scale,
                    )
                } else {
                    drawPiece(canvas, item, box.centerX() / width, box.centerY() / height, box)
                }
                canvas.drawRoundRect(box, corner, corner, outline)
            }
        }

        /**
         * The side panel's preview: [item] centred in a [pw] by [ph] px view and scaled to fit, drawn by the same code
         * as on the canvas and the surface. It sits on no surface, so nothing clamps it.
         */
        private fun drawPreview(
            item: OverlayItem,
            canvas: Canvas,
            pw: Int,
            ph: Int,
        ) {
            if (width == 0 || height == 0) return
            halves(item, seekShown)
            val hw = half[0]
            val hh = half[1]
            if (hw <= 0f || hh <= 0f) return
            val s = minOf(PREVIEW_FILL * pw / (2 * hw), PREVIEW_FILL * ph / (2 * hh), PREVIEW_MAX)
            canvas.save()
            canvas.translate(pw / 2f, ph / 2f)
            canvas.scale(s, s)
            val widget = item.overlay.widget
            if (widget != null) {
                painter.drawAt(canvas, widget, 0f, 0f, width.toFloat(), height.toFloat(), item.look.scale)
            } else {
                previewBox.set(-hw, -hh, hw, hh)
                drawPiece(canvas, item, 0f, 0f, previewBox)
            }
            canvas.restore()
        }

        /** A media overlay as the surface draws it, in [into], centred at fractions [tx], [ty], with a sample track. */
        private fun drawPiece(
            canvas: Canvas,
            item: OverlayItem,
            tx: Float,
            ty: Float,
            into: RectF,
        ) {
            val look = item.look
            if (item.overlay == Overlay.NOW_PLAYING) {
                surfacePainter.drawNowPlaying(
                    canvas,
                    into,
                    SAMPLE_APP,
                    sampleTitle,
                    sampleSub,
                    scrubOnADial,
                    false,
                    SAMPLE_PLAYED,
                    icons,
                    look = look,
                )
                return
            }
            PieceGeometry.transport(
                width.toFloat(),
                height.toFloat(),
                tx,
                ty,
                density,
                look.scale,
                Space.TOUCH,
                rects,
                seekShown,
                look.style,
                look.hidden,
            )
            playHit.set(rects[0], rects[1], rects[2], rects[3])
            prevHit.set(rects[4], rects[5], rects[6], rects[7])
            nextHit.set(rects[8], rects[9], rects[10], rects[11])
            if (seekShown) {
                seekBackHit.set(rects[12], rects[13], rects[14], rects[15])
                seekForwardHit.set(rects[16], rects[17], rects[18], rects[19])
                surfacePainter.setSeekSeconds(settings.seekBack, settings.seekForward)
            }
            surfacePainter.drawTransport(
                canvas,
                prevHit,
                playHit,
                nextHit,
                false,
                null,
                if (seekShown) seekBackHit else null,
                if (seekShown) seekForwardHit else null,
                look = look,
            )
        }

        /** Whether a touch at [x], [y] is on [item], whose target is at least 48 dp each way. */
        private fun hit(
            item: OverlayItem,
            x: Float,
            y: Float,
        ): Boolean {
            bounds(item, box)
            val touch = Space.TOUCH * density
            box.inset(-maxOf(0f, (touch - box.width()) / 2), -maxOf(0f, (touch - box.height()) / 2))
            return box.contains(x, y)
        }

        // Lint's ClickableViewAccessibility wants this on the same class that overrides onTouchEvent;
        // inheriting it from LayoutCanvas does not satisfy the rule, so both editors carry their own.
        override fun performClick(): Boolean {
            super.performClick()
            return true
        }

        private fun movedFar(event: MotionEvent): Boolean =
            abs(event.x - downX) > LONG_PRESS_SLOP_DP * density || abs(event.y - downY) > LONG_PRESS_SLOP_DP * density

        override fun onTouchEvent(event: MotionEvent): Boolean {
            // The open side panel is a window of its own and takes the touches; none reach the canvas under it.
            if (panel.showing) return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    val item = items.lastOrNull { hit(it, event.x, event.y) } ?: return false
                    dragging = item
                    postDelayed(holdTick, LONG_PRESS_MS)
                }

                MotionEvent.ACTION_MOVE -> {
                    val item = dragging ?: return false
                    if (movedFar(event)) removeCallbacks(holdTick)
                    // Kept above the same floor the surface keeps it above, so the drag stops where the surface would.
                    val at = clamped(item, snap(event.x, width), snap(event.y, height))
                    // A move onto a ghost is not taken: the piece waits where it was until the finger is clear.
                    if (!blocked(item, at)) {
                        item.at = at
                        setOnCentre(at.first, at.second)
                    }
                }

                MotionEvent.ACTION_UP -> {
                    removeCallbacks(holdTick)
                    val item = dragging ?: return false
                    dragging = null
                    clearOnCentre()
                    val held = !movedFar(event) && event.eventTime - event.downTime >= LONG_PRESS_MS
                    if (held) {
                        // A hold is not a move: the overlay stays where it was stored, and its side panel opens.
                        item.at = settings.overlayAt(item.overlay)
                        openPanel(item)
                    } else {
                        settings.setOverlayAt(item.overlay, item.at.first, item.at.second)
                    }
                    performClick()
                }

                MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(holdTick)
                    dragging?.let { it.at = settings.overlayAt(it.overlay) }
                    dragging = null
                    clearOnCentre()
                }

                else -> {
                    return false
                }
            }
            invalidate()
            return true
        }

        private companion object {
            const val CORNER_DP = 14f
            const val OUTLINE_DP = 2f
            const val DASH_DP = 6f
            const val DASH_GAP_DP = 4f
            const val DIM = 0.38f
            const val ALPHA_SHIFT = 24
            const val DIAL_GAP_DP = 16f
            const val TOP_CENTRE = 0.5f
            const val TOP_REACH = 1.5f
            const val TOP_BUTTONS = 4
            const val SAMPLE_LEVEL = 50
            const val SAMPLE_LAPTOP = 64
            const val SAMPLE_PHONE = 80
            const val SAMPLE_POSITION = 84
            const val SAMPLE_DURATION = 210
            const val SAMPLE_PLAYED = 0.4f

            /** Any name the logo store has no icon for: the surface then draws its generic note. */
            const val SAMPLE_APP = "player"
            val CORNER_POSITIONS =
                intArrayOf(
                    RoundedCorner.POSITION_TOP_LEFT,
                    RoundedCorner.POSITION_TOP_RIGHT,
                    RoundedCorner.POSITION_BOTTOM_RIGHT,
                    RoundedCorner.POSITION_BOTTOM_LEFT,
                )
            const val RULER_DEPTH_DP = 44f
            const val LONG_PRESS_MS = 500L
            const val LONG_PRESS_SLOP_DP = 12f

            /** Below this, in fractions, a nudge has not moved the overlay. */
            const val SAME = 1e-4f

            /** The preview fills at most this share of its box each way, and draws no larger than this. */
            const val PREVIEW_FILL = 0.9f
            const val PREVIEW_MAX = 1.5f
        }
    }
}

/** An overlay the layout editor drags: where it is wanted ([at], fractions of the surface) and how it looks now. */
internal class OverlayItem(
    val overlay: Overlay,
    val label: String,
    var look: OverlayLook,
    var at: Pair<Float, Float>,
)
