package me.akshitbansal.edgepad.surface

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.RenderNode
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.View
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.link.LimitEntry
import me.akshitbansal.edgepad.link.StatsFormat
import me.akshitbansal.edgepad.link.StatsRing
import me.akshitbansal.edgepad.link.StatsSample
import me.akshitbansal.edgepad.protocol.AgentToken
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.screens.LimitWindowLabel
import me.akshitbansal.edgepad.screens.words
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.sin

/**
 * Draws the widgets that are switched on, behind the trackpad and at about half strength, in the surface's own ink and
 * accent. They take no touches: the surface's touch code never asks about them, so a finger over one moves the pointer
 * as it would anywhere else.
 *
 * Nothing is made while drawing. [update] and [tickClock] build every string, and [layout] fits it to the box, so
 * [draw] only places text, arcs and reused paths. Each widget draws through its style's one entry ([ClockStyles],
 * [StatsStyles], [NetworkStyles], [AiStyles]) with the paints of one [WidgetKit]. The surface calls [update] when the
 * laptop sent something, and the clock follows the system's minute tick for as long as the surface is attached
 * ([attach]); no widget keeps a timer of its own, and a widget that is off costs nothing. The picture is kept in a
 * [RenderNode] and recorded again only when it changed, so the surface redrawing for a touch costs the widgets one
 * replay. A widget with nothing to show draws nothing.
 */
class WidgetPainter(
    private val context: Context,
    settings: Settings,
    ink: Int,
    accent: Int,
    enabled: Boolean,
) {
    private val kit = WidgetKit(context, ink, accent)
    private val clockStyles = ClockStyles(kit)
    private val statsStyles = StatsStyles(kit)
    private val networkStyles = NetworkStyles(kit)
    private val aiStyles = AiStyles(kit)
    private val slots =
        if (enabled) {
            SurfaceWidget.entries
                .filter(settings::widgetOn)
                .map { WidgetSlot(it, settings.widget(it), settings.overlayLook(Overlay.of(it))) }
        } else {
            emptyList()
        }
    private val centre = FloatArray(2)

    // The widgets' picture, recorded only when it changed ([dirty]), so a touch that redraws the surface replays one
    // node instead of laying out every line of text again.
    private val node = RenderNode("widgets")
    private var dirty = true

    // What [update] last read, so a call with nothing new returns before building any string.
    private var seenFeatures: Set<Feature>? = null
    private var seenLimits: List<LimitEntry>? = null
    private var seenStats = -1
    private var seenMinute = -1L

    private val fmt = StatsFormat(context.getString(R.string.sys_none))

    private var host: View? = null
    private val tickFilter =
        IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
    private val tick =
        object : BroadcastReceiver() {
            override fun onReceive(
                receiverContext: Context,
                intent: Intent,
            ) {
                if (tickClock()) host?.invalidate()
            }
        }

    init {
        tickClock()
    }

    /** Whether any widget is on, so the surface can skip all of this when none is. */
    val active: Boolean get() = slots.isNotEmpty()

    /** Starts following the minute while the clock is on. [view] is redrawn on each tick. */
    fun attach(view: View) {
        if (slots.none { it.widget == SurfaceWidget.CLOCK } || host != null) return
        host = view
        context.registerReceiver(tick, tickFilter)
        // The minute may have turned while the surface was away.
        if (tickClock()) view.invalidate()
    }

    fun detach() {
        if (host == null) return
        host = null
        context.unregisterReceiver(tick)
    }

    /** Rebuilds the clock, its facts and the day and date its look shows. True when the picture changed. */
    fun tickClock(): Boolean {
        val slot = slots.firstOrNull { it.widget == SurfaceWidget.CLOCK } ?: return false
        val now = Date()
        val locale = Locale.getDefault()
        val time = DateFormat.getTimeFormat(context).format(now)
        slot.time = time
        slot.time12 = SimpleDateFormat(TIME12_PATTERN, locale).format(now)
        slot.ampm = SimpleDateFormat(AMPM_PATTERN, locale).format(now)
        slot.dayShort = SimpleDateFormat(DAY_SHORT_PATTERN, locale).format(now)
        slot.dayLong = SimpleDateFormat(DAY_LONG_PATTERN, locale).format(now)
        slot.dateShort = best(DATE_SHORT_SKELETON, locale, now)
        slot.dateLong = best(DATE_LONG_SKELETON, locale, now)
        val calendar = Calendar.getInstance()
        calendar.time = now
        slot.hour = calendar.get(Calendar.HOUR_OF_DAY)
        slot.minute = calendar.get(Calendar.MINUTE)
        val day = slot.look.shows(OverlayPart.DAY)
        val date = slot.look.shows(OverlayPart.DATE)
        val secondary =
            when {
                day && date -> best(DATE_SKELETON, locale, now)
                day -> slot.dayShort
                date -> slot.dateShort
                else -> ""
            }
        val changed = set(slot, time, secondary, time)
        if (changed) dirty = true
        return changed
    }

    private fun best(
        skeleton: String,
        locale: Locale,
        now: Date,
    ): String = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(now)

    /**
     * Takes what the laptop last said. True when something a visible widget shows changed. Returns false before
     * reading further when nothing it reads has moved since the last call: the laptop's lists are replaced, not
     * edited, when they change, so comparing them by identity is enough.
     */
    fun update(state: LaptopState): Boolean {
        val minute = System.currentTimeMillis() / MS_PER_MIN
        if (slots.isEmpty() || unchanged(state, minute)) return false
        seenFeatures = state.features
        seenLimits = state.limits
        seenStats = state.stats.version
        seenMinute = minute
        kit.stats = state.stats
        var changed = false
        for (slot in slots) {
            changed = changed or
                when (slot.widget) {
                    SurfaceWidget.CLOCK -> false
                    SurfaceWidget.SYSTEM -> system(slot, state)
                    SurfaceWidget.NETWORK -> network(slot, state)
                    SurfaceWidget.AI -> ai(slot, state, minute)
                }
        }
        if (changed) dirty = true
        return changed
    }

    private fun unchanged(
        state: LaptopState,
        minute: Long,
    ): Boolean =
        state.features === seenFeatures &&
            state.limits === seenLimits &&
            state.stats.version == seenStats &&
            minute == seenMinute

    private fun system(
        slot: WidgetSlot,
        state: LaptopState,
    ): Boolean {
        if (Feature.STATS !in state.features) return hide(slot)
        return cardsOf(slot, state.stats)
    }

    /** Takes the percents of [s] for the cards. True when anything they draw changed, the graph included. */
    private fun cardsOf(
        slot: WidgetSlot,
        s: StatsRing,
    ): Boolean {
        var changed = set(slot, "", "", "") or (slot.version != s.version)
        slot.version = s.version
        var ready = true
        for (metric in StatMetric.entries) {
            val at = metric.ordinal
            val reported = metric.reported(s)
            if (slot.reported[at] != reported) changed = true
            slot.reported[at] = reported
            if (reported && s.size == 0) ready = false
            val percent = fmt.percent(s.latest(metric.series))
            if (slot.percents[at] != percent) changed = true
            slot.percents[at] = percent
        }
        if (slot.ready != ready) changed = true
        slot.ready = ready
        return changed
    }

    private fun network(
        slot: WidgetSlot,
        state: LaptopState,
    ): Boolean {
        if (Feature.STATS !in state.features) return hide(slot)
        val s = state.stats
        val down = fmt.rate(s.latest(StatsRing.DOWN))
        val up = fmt.rate(s.latest(StatsRing.UP))
        return set(slot, down, up, "$down $up")
    }

    private fun ai(
        slot: WidgetSlot,
        state: LaptopState,
        minute: Long,
    ): Boolean {
        val found =
            AGENTS
                .filter { it.second in state.features }
                .mapNotNull { (agent, _) ->
                    state.limits.filter { it.agent == agent }.minWithOrNull(LimitWindowLabel.shortestFirst)
                }
        val entry = found.firstOrNull() ?: return hide(slot)
        val name = agentName(entry.agent)
        val label = LimitWindowLabel.of(entry.window).words(context)
        // A window that has reset since it was measured shows a dash, not the old use.
        val pct = entry.pctAt(minute)
        val second = found.getOrNull(1)
        val pct2 = second?.pctAt(minute) ?: -1
        val name2 = second?.let { agentName(it.agent) } ?: ""
        val label2 = second?.let { LimitWindowLabel.of(it.window).words(context) } ?: ""
        val moved = slot.pct != pct || slot.pct2 != pct2 || slot.name2 != name2 || slot.label2 != label2
        slot.pct = pct
        slot.pct2 = pct2
        slot.name2 = name2
        slot.label2 = label2
        val shown = fmt.percent(pct)
        return set(slot, shown, "$name · $label", "$name $label $shown") or moved
    }

    private fun agentName(agent: AgentToken): String =
        context.getString(if (agent == AgentToken.CLAUDE) R.string.agent_claude else R.string.agent_codex)

    /** Draws [slot] as nothing. True when it was showing something. */
    private fun hide(slot: WidgetSlot): Boolean {
        val changed = !slot.empty
        slot.empty = true
        slot.version = -1
        slot.pct = -1
        slot.pct2 = -1
        return changed
    }

    private fun set(
        slot: WidgetSlot,
        primary: String,
        secondary: String,
        compact: String,
    ): Boolean {
        val changed = slot.empty || slot.primary != primary || slot.secondary != secondary || slot.compact != compact
        slot.empty = false
        slot.primary = primary
        slot.secondary = secondary
        slot.compact = compact
        if (changed) fit(slot)
        return changed
    }

    /** Sizes and places every box for a surface [w] by [h] px, kept [bottomInset] px off the bottom edge. */
    fun layout(
        w: Float,
        h: Float,
        bottomInset: Float = 0f,
    ) {
        node.setPosition(0, 0, w.toInt(), h.toInt())
        dirty = true
        for (slot in slots) {
            val look = slot.look
            val (bw, bh) =
                boxSize(
                    slot.widget,
                    w,
                    h,
                    kit.density,
                    fontScale = kit.fontScale,
                    style = look.style,
                    hidden = look.hidden,
                )
            val s = fitScale(look.scale, bw, bh, w, h)
            val (fx, fy) = slot.at
            // Kept on the screen whatever the fraction says, at the size it is drawn.
            OverlayPlacement.clampCentre(fx, fy, bw * s / 2, bh * s / 2, w, h, bottomInset, centre)
            val cx = centre[0]
            val cy = centre[1]
            slot.box.set(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2)
            slot.drawScale = s
            fit(slot)
        }
    }

    /** Gives [widget] a new look, for the layout editor's live preview. */
    fun setLook(
        widget: SurfaceWidget,
        look: OverlayLook,
    ) {
        val slot = slots.firstOrNull { it.widget == widget } ?: return
        slot.look = look
        if (widget == SurfaceWidget.CLOCK) tickClock()
        fit(slot)
        dirty = true
    }

    private fun fit(slot: WidgetSlot) {
        val room = slot.box.width() - 2 * kit.dp(Space.S)
        if (room <= 0f) return
        val beside = if (slot.widget == SurfaceWidget.AI) room - kit.dp(AiTiles.RING_DP + Space.M) else room
        slot.shownPrimary = ellipsize(slot.primary, primaryPaint(slot.widget), room)
        slot.shownSecondary = ellipsize(slot.secondary, kit.smallPaint, beside)
        val compactPaint = if (slot.widget == SurfaceWidget.CLOCK) kit.bigPaint else kit.valuePaint
        slot.shownCompact = ellipsize(slot.compact, compactPaint, room)
    }

    private fun ellipsize(
        text: String,
        paint: TextPaint,
        room: Float,
    ): String = TextUtils.ellipsize(text, paint, room, TextUtils.TruncateAt.END).toString()

    private fun primaryPaint(widget: SurfaceWidget): TextPaint =
        when (widget) {
            SurfaceWidget.CLOCK -> kit.bigPaint
            SurfaceWidget.AI -> kit.titlePaint
            SurfaceWidget.SYSTEM, SurfaceWidget.NETWORK -> kit.valuePaint
        }

    /**
     * Replays the recorded picture, recording it again first only when something changed. A canvas that is not
     * hardware accelerated (a software snapshot) cannot replay a node and is painted directly.
     */
    fun draw(canvas: Canvas) {
        if (!canvas.isHardwareAccelerated) {
            paint(canvas)
            return
        }
        if (dirty || !node.hasDisplayList()) {
            val recording = node.beginRecording()
            try {
                paint(recording)
            } finally {
                node.endRecording()
            }
            dirty = false
        }
        canvas.drawRenderNode(node)
    }

    private fun paint(canvas: Canvas) {
        for (slot in slots) paintSlot(canvas, slot)
    }

    private fun paintSlot(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        val box = slot.box
        if (box.isEmpty || slot.empty) return
        val s = slot.drawScale
        if (s != 1f) {
            canvas.save()
            canvas.scale(s, s, box.centerX(), box.centerY())
        }
        val look = slot.look
        when (slot.widget) {
            SurfaceWidget.CLOCK -> clockStyles.draw(canvas, box, slot, look.style, look)
            SurfaceWidget.SYSTEM -> statsStyles.draw(canvas, box, slot, look.style, look)
            SurfaceWidget.NETWORK -> networkStyles.draw(canvas, box, slot, look.style, look)
            SurfaceWidget.AI -> aiStyles.draw(canvas, box, slot, look.style, look)
        }
        if (s != 1f) canvas.restore()
    }

    /**
     * The layout editor's picture of [widget] centred on [cx], [cy] (already placed) on a surface [w] by [h] px at
     * [scale], in its current look, over the values [sample] made. It is drawn through the same code as the surface,
     * so its footprint is the real one.
     */
    fun drawAt(
        canvas: Canvas,
        widget: SurfaceWidget,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        scale: Float,
    ) {
        val slot = slots.firstOrNull { it.widget == widget } ?: return
        val (bw, bh) = baseSize(widget, w, h, kit.density, kit.fontScale, slot.look.style, slot.look.hidden)
        val widthChanged = slot.box.width() != bw
        slot.box.set(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2)
        slot.drawScale = fitScale(scale, bw, bh, w, h)
        if (widthChanged) fit(slot)
        paintSlot(canvas, slot)
    }

    /** Fills every widget with made-up values, for the layout editor. */
    fun sample() {
        tickClock()
        val ring = StatsRing()
        for (i in 0 until StatsRing.CAPACITY) {
            val wave = SAMPLE_BASE + (SAMPLE_SWING * sin(i * SAMPLE_STEP)).toInt()
            ring.push(StatsSample(wave, wave + 8, wave - 6, wave + 3, 1200, 300, 20, 0, 55, 50, 90))
        }
        kit.stats = ring
        for (slot in slots) {
            when (slot.widget) {
                SurfaceWidget.CLOCK -> {}

                SurfaceWidget.SYSTEM -> {
                    cardsOf(slot, ring)
                }

                SurfaceWidget.NETWORK -> {
                    val down = fmt.rate(ring.latest(StatsRing.DOWN))
                    val up = fmt.rate(ring.latest(StatsRing.UP))
                    set(slot, down, up, "$down $up")
                }

                SurfaceWidget.AI -> {
                    slot.pct = SAMPLE_PCT
                    slot.pct2 = SAMPLE_PCT2
                    slot.name2 = agentName(AgentToken.CODEX)
                    slot.label2 = LimitWindowLabel.duration(SAMPLE_WINDOW_MIN).words(context)
                    val name = agentName(AgentToken.CLAUDE)
                    set(slot, fmt.percent(SAMPLE_PCT), name, "$name ${fmt.percent(SAMPLE_PCT)}")
                }
            }
        }
    }

    companion object {
        private const val MS_PER_MIN = 60_000L
        private const val DATE_SKELETON = "EEEMMMd"
        private const val DATE_SHORT_SKELETON = "MMMd"
        private const val DATE_LONG_SKELETON = "MMMMd"
        private const val TIME12_PATTERN = "h:mm"
        private const val AMPM_PATTERN = "a"
        private const val DAY_SHORT_PATTERN = "EEE"
        private const val DAY_LONG_PATTERN = "EEEE"

        private val AGENTS = listOf(AgentToken.CLAUDE to Feature.CLAUDE, AgentToken.CODEX to Feature.CODEX)

        private const val PORTRAIT_WIDTH_DP = 260f
        private const val PORTRAIT_SHARE = 0.6f
        private const val LANDSCAPE_WIDTH_DP = 220f
        private const val LANDSCAPE_SHARE = 0.3f

        /** The most of the surface's height a box may take, so a short screen gets the one-line form. */
        private const val HEIGHT_SHARE = 0.15f

        /**
         * A widget's box on a surface [w] by [h] px, in px: no wider than 260 dp or 60 percent of the width upright,
         * 220 dp or 30 percent sideways, then times [scale] as far as the screen allows. A [style] with a tile of its
         * own is that tile's size instead. The layout editor draws its boxes from the same numbers.
         */
        fun boxSize(
            widget: SurfaceWidget,
            w: Float,
            h: Float,
            density: Float,
            scale: Float = 1f,
            fontScale: Float = 1f,
            style: Int = 0,
            hidden: Int = 0,
        ): Pair<Float, Float> {
            val (bw, bh) = baseSize(widget, w, h, density, fontScale, style, hidden)
            val s = fitScale(scale, bw, bh, w, h)
            return bw * s to bh * s
        }

        /** [scale], made smaller where a [bw] by [bh] box would not fit on a [w] by [h] screen. */
        private fun fitScale(
            scale: Float,
            bw: Float,
            bh: Float,
            w: Float,
            h: Float,
        ): Float = if (bw <= 0f || bh <= 0f) scale else minOf(scale, w / bw, h / bh)

        private fun baseSize(
            widget: SurfaceWidget,
            w: Float,
            h: Float,
            density: Float,
            fontScale: Float,
            style: Int,
            hidden: Int,
        ): Pair<Float, Float> {
            // A larger system font grows the boxes with it, so their captions keep their room (UX-69).
            val grow = fontScale.coerceIn(1f, MAX_FONT_GROW)
            val tile = tileBounds(widget, style, hidden)
            if (tile != null) {
                val unit = tileUnitDp(widget) * density * grow
                return tile.width * unit to tile.height * unit
            }
            val width =
                grow *
                    if (w > h) {
                        minOf(LANDSCAPE_WIDTH_DP * density, LANDSCAPE_SHARE * w)
                    } else {
                        minOf(PORTRAIT_WIDTH_DP * density, PORTRAIT_SHARE * w)
                    }
            val natural =
                when (widget) {
                    SurfaceWidget.CLOCK -> CLOCK_HEIGHT_DP * grow

                    SurfaceWidget.NETWORK -> NETWORK_HEIGHT_DP * grow

                    // Four square cards across the width, so the box is as tall as one card.
                    SurfaceWidget.SYSTEM -> (width / density - (CARDS - 1) * CARD_GAP_DP) / CARDS

                    else -> DEFAULT_HEIGHT_DP * grow
                }
            // Hidden stat cards close up: the box is as wide as the cards left, each the size four would have.
            val cards =
                if (widget == SurfaceWidget.SYSTEM) {
                    STAT_PARTS.count { OverlayRules.shows(Overlay.STATS, hidden, it) }
                } else {
                    CARDS
                }
            val boxWidth =
                if (cards in 1 until CARDS) {
                    (cards * natural + (cards - 1) * CARD_GAP_DP) * density
                } else {
                    width
                }
            return boxWidth to minOf(natural * density, HEIGHT_SHARE * h)
        }

        private fun tileBounds(
            widget: SurfaceWidget,
            style: Int,
            hidden: Int,
        ): TileBounds? =
            when (widget) {
                SurfaceWidget.CLOCK -> ClockTiles.bounds(style, hidden)
                SurfaceWidget.SYSTEM -> StatsTiles.bounds(style, hidden)
                SurfaceWidget.NETWORK -> NetworkTiles.bounds(style, hidden)
                SurfaceWidget.AI -> AiTiles.bounds(style, hidden)
            }

        private fun tileUnitDp(widget: SurfaceWidget): Float =
            when (widget) {
                SurfaceWidget.CLOCK -> ClockTiles.UNIT_DP
                SurfaceWidget.SYSTEM -> StatsTiles.UNIT_DP
                SurfaceWidget.NETWORK -> NetworkTiles.UNIT_DP
                SurfaceWidget.AI -> AiTiles.UNIT_DP
            }

        /** The gap between two stat cards, in dp. */
        internal const val CARD_GAP_DP = 6f

        private const val MAX_FONT_GROW = 1.5f
        private const val CLOCK_HEIGHT_DP = 72f
        private const val DEFAULT_HEIGHT_DP = 64f
        private const val NETWORK_HEIGHT_DP = 36f
        private const val CARDS = 4
        private val STAT_PARTS = arrayOf(OverlayPart.CPU, OverlayPart.GPU, OverlayPart.RAM, OverlayPart.VRAM)
        private const val SAMPLE_BASE = 50
        private const val SAMPLE_SWING = 30
        private const val SAMPLE_STEP = 0.5
        private const val SAMPLE_PCT = 42
        private const val SAMPLE_PCT2 = 17
        private const val SAMPLE_WINDOW_MIN = 300
    }
}
