package me.akshitbansal.edgepad.surface

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RenderNode
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.View
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.link.LaptopSwitch
import me.akshitbansal.edgepad.link.LimitEntry
import me.akshitbansal.edgepad.link.LimitWindow
import me.akshitbansal.edgepad.link.StatsFormat
import me.akshitbansal.edgepad.link.StatsRing
import me.akshitbansal.edgepad.link.StatsSample
import me.akshitbansal.edgepad.overlayLook
import me.akshitbansal.edgepad.protocol.AgentToken
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.UnavailableReason
import me.akshitbansal.edgepad.screens.LimitWindowLabel
import me.akshitbansal.edgepad.screens.timeLeft
import me.akshitbansal.edgepad.screens.words
import me.akshitbansal.edgepad.widget
import me.akshitbansal.edgepad.widgetOn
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
 * [StatNetStyles], [AiStyles]) with the paints of one [WidgetKit]. The surface calls [update] when the
 * laptop sent something, and the clock follows the system's minute tick for as long as the surface is attached
 * ([attach]); no widget keeps a timer of its own, and a widget that is off costs nothing. The picture is kept in a
 * [RenderNode] and recorded again only when it changed, so the surface redrawing for a touch costs the widgets one
 * replay. A widget with nothing to show draws nothing.
 */
class WidgetPainter private constructor(
    private val context: Context,
    ink: Int,
    accent: Int,
    private val slots: List<WidgetSlot>,
    darkGround: Boolean? = null,
    grounds: IntArray = IntArray(0),
) {
    /** [darkGround] is the surface's own say, for a ground the ink does not tell (see [WidgetKit]). */
    constructor(
        context: Context,
        settings: Settings,
        ink: Int,
        accent: Int,
        enabled: Boolean,
        darkGround: Boolean? = null,
        grounds: IntArray = IntArray(0),
    ) : this(context, ink, accent, slotsOf(settings, enabled), darkGround, grounds)

    private val kit =
        if (darkGround == null) WidgetKit(context, ink, accent) else WidgetKit(context, ink, accent, darkGround)
    private val clockStyles =
        ClockStyles(kit, Array(DAY_LETTERS.size) { context.getString(DAY_LETTERS[(it + 1) % DAY_LETTERS.size]) })
    private val statNetStyles = StatNetStyles(kit)
    private val aiStyles = AiStyles(kit)

    // What the Stats and Network styles draw, refilled in place: the shown metrics, then the shown rates.
    private val statItems = Array(StatMetric.entries.size) { StatItem() }
    private val netItems = Array(NET_PARTS.size) { StatItem() }
    private val netNames = arrayOf(context.getString(R.string.sys_down), context.getString(R.string.sys_up))
    private var statCount = 0
    private var netCount = 0
    private val centre = FloatArray(2)

    // The widgets' picture, recorded only when it changed ([dirty]), so a touch that redraws the surface replays one
    // node instead of laying out every line of text again.
    // Android 9 has no public RenderNode: there every draw paints the widgets afresh.
    private val node = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) RenderNode("widgets") else null
    private var dirty = true

    // What [update] last read, so a call with nothing new returns before building any string.
    private var seenFeatures: Set<Feature>? = null
    private var seenLimits: List<LimitEntry>? = null
    private var seenStats = -1
    private var seenReasons: Map<String, UnavailableReason>? = null
    private val notePaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            alpha = NOTE_ALPHA
            textAlign = Paint.Align.CENTER
        }
    private var seenMinute = -1L

    // The laptop's state [update] last had, so the minute tick can count the AI reset down without a new message.
    private var lastState: LaptopState? = null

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
                if (tickClock() or tickAi()) host?.invalidate()
            }
        }

    init {
        kit.grounds = grounds
        for (slot in slots) kit.resolve(slot.look)
        tickClock()
    }

    /** Whether any widget is on, so the surface can skip all of this when none is. */
    val active: Boolean get() = slots.isNotEmpty()

    /** Whether every widget has nothing to show, so a home-screen widget draws its "Not connected" picture instead. */
    val blank: Boolean get() = slots.all { it.empty }

    /** Follows the minute while the clock or the AI usage (its reset countdown) is on, redrawing [view] each tick. */
    fun attach(view: View) {
        if (slots.none { it.widget == SurfaceWidget.CLOCK || it.widget == SurfaceWidget.AI } || host != null) return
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
        val calendar = Calendar.getInstance()
        calendar.time = now
        slot.time24 = SimpleDateFormat(TIME24_PATTERN, locale).format(now)
        slot.time12 = SimpleDateFormat(TIME12_PATTERN, locale).format(now)
        slot.ampm = SimpleDateFormat(AMPM_PATTERN, locale).format(now)
        // The look's hours, not the phone's: a 12-hour time leaves its AM or PM to [WidgetSlot.ampm].
        val time = if (slot.look.hours == ClockHours.H12) slot.time12 else slot.time24
        slot.time = time
        slot.dayShort = SimpleDateFormat(DAY_SHORT_PATTERN, locale).format(now)
        slot.dayLong = SimpleDateFormat(DAY_LONG_PATTERN, locale).format(now)
        slot.dayTwo = context.getString(DAY_LETTERS[calendar.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY])
        slot.dayUpper = slot.dayShort.uppercase(locale)
        slot.dateShort = best(DATE_SHORT_SKELETON, locale, now)
        slot.dateLong = best(DATE_LONG_SKELETON, locale, now)
        slot.dateDmy = SimpleDateFormat(DATE_DMY_PATTERN, locale).format(now)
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
        lastState = state
        val minute = System.currentTimeMillis() / MS_PER_MIN
        if (slots.isEmpty() || unchanged(state, minute)) return false
        seenFeatures = state.features
        seenLimits = state.limits
        seenStats = state.stats.version
        seenReasons = state.unavailable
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
            state.unavailable === seenReasons &&
            minute == seenMinute

    private fun system(
        slot: WidgetSlot,
        state: LaptopState,
    ): Boolean {
        if (Feature.STATS !in state.features) return without(slot, state)
        return cardsOf(slot, state.stats)
    }

    /** The line that [feature] is off on the laptop, if it said so; else nothing. True when the picture changed. */
    private fun without(
        slot: WidgetSlot,
        state: LaptopState,
        feature: Feature = Feature.STATS,
        words: Int = R.string.stats_off_surface,
    ): Boolean {
        // Connected is what having a reason means: a lost link clears them.
        if (!LaptopSwitch.saysOff(state.unavailable, feature)) return hide(slot)
        val line = context.getString(words)
        val changed = slot.empty || slot.note != line
        slot.empty = false
        slot.note = line
        slot.version = -1
        return changed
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
        fillStats(slot)
        return changed
    }

    private fun network(
        slot: WidgetSlot,
        state: LaptopState,
    ): Boolean {
        if (Feature.STATS !in state.features) return without(slot, state)
        return ratesOf(slot, state.stats)
    }

    /** Takes the down and up rates of [s]. True when either changed. */
    private fun ratesOf(
        slot: WidgetSlot,
        s: StatsRing,
    ): Boolean {
        val down = fmt.rate(s.latest(StatsRing.DOWN))
        val up = fmt.rate(s.latest(StatsRing.UP))
        val changed = set(slot, down, up, "$down $up")
        fillNet(slot)
        return changed
    }

    /** Copies the metrics [slot]'s look shows into [statItems], in card order. */
    private fun fillStats(slot: WidgetSlot) {
        var n = 0
        for (metric in StatMetric.entries) {
            val at = metric.ordinal
            if (!slot.look.shows(STAT_PARTS[at])) continue
            val item = statItems[n++]
            item.lab = kit.metricNames[at]
            item.name = kit.metricNames[at]
            item.valueText = slot.percents[at]
            item.shortText = slot.percents[at]
            item.pct = kit.stats?.latest(metric.series) ?: -1
            item.series = metric.series
            item.colourIndex = at
            item.reported = slot.reported[at]
        }
        statCount = n
    }

    /** Copies the rates [slot]'s look shows, down then up, into [netItems]. */
    private fun fillNet(slot: WidgetSlot) {
        var n = 0
        for (at in NET_PARTS.indices) {
            if (!slot.look.shows(NET_PARTS[at])) continue
            val item = netItems[n++]
            val down = at == 0
            item.lab = if (down) DOWN_ARROW else UP_ARROW
            item.name = netNames[at]
            item.valueText = if (down) slot.primary else slot.secondary
            item.shortText = item.valueText
            item.pct = -1
            item.series = if (down) StatsRing.DOWN else StatsRing.UP
            item.colourIndex = at
            item.reported = true
        }
        netCount = n
    }

    private fun ai(
        slot: WidgetSlot,
        state: LaptopState,
        minute: Long,
    ): Boolean {
        // Each connected agent's shortest window and, when it is not that one, its week.
        val found =
            AGENTS
                .filter { it.second in state.features }
                .mapNotNull { (agent, _) ->
                    AiWindows.pick(state.limits.filter { it.agent == agent }, WEEK)?.let { agent to it }
                }
        val (agent, pick) =
            found.firstOrNull() ?: return without(slot, state, Feature.CLAUDE, R.string.ai_off_surface)
        val other = found.getOrNull(1)?.second
        val short = slot.ai[WidgetSlot.AI_SHORT]
        val week = slot.ai[WidgetSlot.AI_WEEK]
        val shortLabel = LimitWindowLabel.of(pick.short.window).words(context)
        var moved = fill(short, agent, shortLabel, pick.short, other?.short, minute)
        // A laptop that reports only a week has that one row; the week row stays empty so it is not drawn twice.
        val weekLabel = if (pick.weekOnly) "" else context.getString(R.string.ai_win_week)
        moved = fill(week, agent, weekLabel, pick.week, other?.week, minute, absent = pick.weekOnly) or moved
        return showAi(slot, moved)
    }

    /** Builds [slot]'s own strings from its two rows and fits them all. True when anything drawn changed. */
    private fun showAi(
        slot: WidgetSlot,
        moved: Boolean,
    ): Boolean {
        val short = slot.ai[WidgetSlot.AI_SHORT]
        val week = slot.ai[WidgetSlot.AI_WEEK]
        val single = AiTiles.rows(slot) == 1
        val both = "${short.secondary} ${short.primary} · ${week.secondary} ${week.primary}"
        val compact = if (single) "${short.secondary} ${short.primary}" else both
        val primary = if (single) short.primary else "${short.primary} · ${week.primary}"
        val changed = set(slot, primary, short.secondary, compact)
        if (moved && !changed) fit(slot)
        return changed or moved
    }

    /**
     * Puts [entry] (null: not reported, a dash) and [other], the second agent's, into [row]. With [absent] the row
     * is left empty, for a window the laptop does not have. True if it moved.
     */
    private fun fill(
        row: AiRow,
        agent: AgentToken,
        label: String,
        entry: LimitEntry?,
        other: LimitEntry?,
        minute: Long,
        absent: Boolean = false,
    ): Boolean {
        // A window that has reset since it was measured shows a dash, not the old use.
        val pct = entry?.pctAt(minute) ?: -1
        val primary = if (absent) "" else fmt.percent(pct)
        val secondary = if (absent) "" else "${agentName(agent)} · $label"
        val left = entry?.let { resetWords(it, minute) }.orEmpty()
        val reset = if (left.isEmpty()) "" else context.getString(R.string.ai_resets, left)
        val theirs = other.takeUnless { absent }
        val pct2 = theirs?.pctAt(minute) ?: -1
        val name2 = theirs?.let { agentName(it.agent) }.orEmpty()
        val label2 = theirs?.let { LimitWindowLabel.of(it.window).words(context) }.orEmpty()
        val moved =
            row.pct != pct ||
                row.primary != primary ||
                row.secondary != secondary ||
                row.reset != reset ||
                row.pct2 != pct2 ||
                row.name2 != name2 ||
                row.label2 != label2
        row.pct = pct
        row.primary = primary
        row.secondary = secondary
        row.reset = reset
        row.left = left
        row.pct2 = pct2
        row.name2 = name2
        row.label2 = label2
        return moved
    }

    /** "2 h 5 min" while [entry]'s reset is that far ahead of [minute]; empty when it is unknown or past. */
    private fun resetWords(
        entry: LimitEntry,
        minute: Long,
    ): String {
        val left = entry.resetAtMin - minute
        if (entry.resetAtMin < 0 || left <= 0) return ""
        return timeLeft(context, left)
    }

    /** A made-up [agent] limit of [window] minutes at [pct], measured at [minute] and halfway to its reset. */
    private fun sampleLimit(
        agent: AgentToken,
        window: Int,
        pct: Int,
        minute: Long,
    ): LimitEntry = LimitEntry(agent, LimitWindow.Minutes(window), pct, minute + window / 2, minute)

    /** Counts the AI reset down on the minute tick, from the state [update] last had. True when the picture changed. */
    private fun tickAi(): Boolean = lastState?.let(::update) ?: false

    private fun agentName(agent: AgentToken): String =
        context.getString(if (agent == AgentToken.CLAUDE) R.string.agent_claude else R.string.agent_codex)

    /** Draws [slot] as nothing. True when it was showing something. */
    private fun hide(slot: WidgetSlot): Boolean {
        val changed = !slot.empty
        slot.empty = true
        slot.note = ""
        slot.version = -1
        for (row in slot.ai) {
            row.pct = -1
            row.pct2 = -1
        }
        return changed
    }

    private fun set(
        slot: WidgetSlot,
        primary: String,
        secondary: String,
        compact: String,
    ): Boolean {
        val changed =
            slot.empty || slot.note.isNotEmpty() || slot.primary != primary || slot.secondary != secondary ||
                slot.compact != compact
        slot.note = ""
        slot.empty = false
        slot.primary = primary
        slot.secondary = secondary
        slot.compact = compact
        if (changed) fit(slot)
        return changed
    }

    /** Each widget's box as last laid out, for what has to stay clear of them. */
    fun forEachBox(action: (RectF) -> Unit) {
        for (slot in slots) if (!slot.box.isEmpty) action(slot.box)
    }

    /** Sizes and places every box for a surface [w] by [h] px. */
    fun layout(
        w: Float,
        h: Float,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) node?.setPosition(0, 0, w.toInt(), h.toInt())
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
                    look = look,
                )
            val s = fitScale(look.scale, bw, bh, w, h)
            val (fx, fy) = slot.at
            // Kept on the screen whatever the fraction says, at the size it is drawn.
            OverlayPlacement.clampCentre(fx, fy, bw * s / 2, bh * s / 2, w, h, centre)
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
        kit.resolve(look)
        // The clock's hours and the shown stats follow the look.
        when (widget) {
            SurfaceWidget.CLOCK -> tickClock()
            SurfaceWidget.SYSTEM -> fillStats(slot)
            SurfaceWidget.NETWORK -> fillNet(slot)
            SurfaceWidget.AI -> Unit
        }
        fit(slot)
        dirty = true
    }

    private fun fit(slot: WidgetSlot) {
        val room = slot.box.width() - 2 * kit.dp(Space.S)
        if (room <= 0f) return
        val beside = if (slot.widget == SurfaceWidget.AI) room - kit.dp(AiTiles.RING_DP + Space.M) else room
        slot.shownPrimary = ellipsize(slot.primary, primaryPaint(slot.widget), room)
        slot.shownSecondary = ellipsize(slot.secondary, kit.smallPaint, beside)
        if (slot.widget == SurfaceWidget.AI) {
            for (row in slot.ai) {
                row.shownPrimary = ellipsize(row.primary, kit.titlePaint, room)
                row.shownSecondary = ellipsize(row.secondary, kit.smallPaint, beside)
                row.shownReset = ellipsize(row.reset, kit.smallPaint, beside)
            }
        }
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
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || node == null || !canvas.isHardwareAccelerated) {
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

    private fun paintNote(
        canvas: Canvas,
        box: RectF,
        line: String,
    ) {
        notePaint.textSize = NOTE_SP * kit.density * kit.fontScale
        val wide = notePaint.measureText(line)
        if (wide > box.width()) notePaint.textSize *= box.width() / wide
        canvas.drawText(line, box.centerX(), box.centerY(), notePaint)
    }

    private fun paintSlot(
        canvas: Canvas,
        slot: WidgetSlot,
    ) {
        val box = slot.box
        if (box.isEmpty || slot.empty) return
        if (slot.note.isNotEmpty()) {
            paintNote(canvas, box, slot.note)
            return
        }
        val s = slot.drawScale
        if (s != 1f) {
            canvas.save()
            canvas.scale(s, s, box.centerX(), box.centerY())
        }
        val look = slot.look
        when (slot.widget) {
            SurfaceWidget.CLOCK -> clockStyles.draw(canvas, box, slot, look)
            SurfaceWidget.SYSTEM -> statNetStyles.draw(canvas, box, slot, look, statItems, statCount)
            SurfaceWidget.NETWORK -> statNetStyles.draw(canvas, box, slot, look, netItems, netCount)
            SurfaceWidget.AI -> aiStyles.draw(canvas, box, slot, look)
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
        val (bw, bh) = baseSize(widget, kit.density, kit.fontScale, slot.look)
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
                    ratesOf(slot, ring)
                }

                SurfaceWidget.AI -> {
                    val minute = System.currentTimeMillis() / MS_PER_MIN
                    val claude = AgentToken.CLAUDE
                    val codex = AgentToken.CODEX
                    val label = LimitWindowLabel.duration(SAMPLE_WINDOW_MIN).words(context)
                    val short = slot.ai[WidgetSlot.AI_SHORT]
                    val mine = sampleLimit(claude, SAMPLE_WINDOW_MIN, SAMPLE_PCT, minute)
                    val theirs = sampleLimit(codex, SAMPLE_WINDOW_MIN, SAMPLE_PCT2, minute)
                    fill(short, claude, label, mine, theirs, minute)
                    val week = slot.ai[WidgetSlot.AI_WEEK]
                    val weekLabel = context.getString(R.string.ai_win_week)
                    val mineWeek = sampleLimit(claude, WEEK.minutes, SAMPLE_WEEK_PCT, minute)
                    val theirsWeek = sampleLimit(codex, WEEK.minutes, SAMPLE_WEEK_PCT2, minute)
                    fill(week, claude, weekLabel, mineWeek, theirsWeek, minute)
                    showAi(slot, moved = true)
                }
            }
        }
    }

    companion object {
        /**
         * [look]'s widget alone, centred in the box [layout] gives, for a home-screen widget's bitmap. Its overlay is
         * Stats, Network or AI; the clock widget is the launcher's own clock text and is not drawn here.
         */
        fun single(
            context: Context,
            look: OverlayLook,
            ink: Int,
            accent: Int,
            ground: Int,
        ): WidgetPainter =
            WidgetPainter(
                context,
                ink,
                accent,
                listOf(WidgetSlot(checkNotNull(look.overlay.widget), CENTRE, look)),
                grounds = intArrayOf(ground),
            )

        private val CENTRE = 0.5f to 0.5f

        private fun slotsOf(
            settings: Settings,
            enabled: Boolean,
        ): List<WidgetSlot> =
            if (enabled) {
                SurfaceWidget.entries
                    .filter(settings::widgetOn)
                    .map { WidgetSlot(it, settings.widget(it), settings.overlayLook(Overlay.of(it))) }
            } else {
                emptyList()
            }

        private const val MS_PER_MIN = 60_000L
        private const val NOTE_SP = 12f
        private const val NOTE_ALPHA = 140
        private const val DATE_SKELETON = "EEEMMMd"
        private const val DATE_SHORT_SKELETON = "MMMd"
        private const val DATE_LONG_SKELETON = "MMMMd"
        private const val TIME24_PATTERN = "HH:mm"
        private const val TIME12_PATTERN = "h:mm"
        private const val DATE_DMY_PATTERN = "dd/MM/yy"
        private const val AMPM_PATTERN = "a"
        private const val DAY_SHORT_PATTERN = "EEE"
        private const val DAY_LONG_PATTERN = "EEEE"

        /** The day letters by [Calendar.DAY_OF_WEEK], Sunday first. */
        private val DAY_LETTERS =
            intArrayOf(
                R.string.day_letter_sun,
                R.string.day_letter_mon,
                R.string.day_letter_tue,
                R.string.day_letter_wed,
                R.string.day_letter_thu,
                R.string.day_letter_fri,
                R.string.day_letter_sat,
            )

        private val AGENTS = listOf(AgentToken.CLAUDE to Feature.CLAUDE, AgentToken.CODEX to Feature.CODEX)

        /** The week window, the one the AI overlay shows beside the shortest. */
        private val WEEK = LimitWindow.Minutes(10_080)

        /**
         * A widget's box on a surface [w] by [h] px, in px: its [look]'s tile, times [scale] as far as the screen
         * allows. The layout editor draws its boxes from the same numbers.
         */
        fun boxSize(
            widget: SurfaceWidget,
            w: Float,
            h: Float,
            density: Float,
            scale: Float = 1f,
            fontScale: Float = 1f,
            look: OverlayLook = OverlayLook(Overlay.of(widget), 0, 0, 1f),
        ): Pair<Float, Float> {
            val (bw, bh) = baseSize(widget, density, fontScale, look)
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
            density: Float,
            fontScale: Float,
            look: OverlayLook,
        ): Pair<Float, Float> {
            // A larger system font grows the boxes with it, so their captions keep their room (UX-69).
            val unit = tileUnitDp(widget) * density * fontScale.coerceIn(1f, MAX_FONT_GROW)
            val tile = tileBounds(widget, look)
            return tile.width * unit to tile.height * unit
        }

        /** [look]'s tile, in its design units. */
        private fun tileBounds(
            widget: SurfaceWidget,
            look: OverlayLook,
        ): TileBounds =
            when (widget) {
                SurfaceWidget.CLOCK -> ClockTiles.bounds(look)
                SurfaceWidget.SYSTEM, SurfaceWidget.NETWORK -> StatNetTiles.bounds(look)
                SurfaceWidget.AI -> AiTiles.bounds(look)
            }

        private fun tileUnitDp(widget: SurfaceWidget): Float =
            when (widget) {
                SurfaceWidget.CLOCK -> ClockTiles.UNIT_DP
                SurfaceWidget.SYSTEM, SurfaceWidget.NETWORK -> StatNetTiles.UNIT_DP
                SurfaceWidget.AI -> AiTiles.UNIT_DP
            }

        /** The gap between two stat cards, in dp. */
        internal const val CARD_GAP_DP = 6f

        private const val MAX_FONT_GROW = 1.5f
        private val STAT_PARTS = arrayOf(OverlayPart.CPU, OverlayPart.GPU, OverlayPart.RAM, OverlayPart.VRAM)
        private val NET_PARTS = arrayOf(OverlayPart.DOWNLOAD, OverlayPart.UPLOAD)
        private const val DOWN_ARROW = "↓"
        private const val UP_ARROW = "↑"
        private const val SAMPLE_BASE = 50
        private const val SAMPLE_SWING = 30
        private const val SAMPLE_STEP = 0.5
        private const val SAMPLE_PCT = 42
        private const val SAMPLE_PCT2 = 17
        private const val SAMPLE_WINDOW_MIN = 300
        private const val SAMPLE_WEEK_PCT = 63
        private const val SAMPLE_WEEK_PCT2 = 28
    }
}
