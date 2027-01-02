package me.akshitbansal.edgepad.screens

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.DiskEntry
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.link.SpeedResult
import me.akshitbansal.edgepad.link.SpeedStrip
import me.akshitbansal.edgepad.link.StatsFormat
import me.akshitbansal.edgepad.link.StatsRing
import me.akshitbansal.edgepad.link.StripKind
import me.akshitbansal.edgepad.protocol.BatteryKind
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.UnavailableReason
import me.akshitbansal.edgepad.surface.StatCards
import me.akshitbansal.edgepad.surface.StatMetric
import kotlin.math.ceil

/**
 * The System page of Stats, under the [bar] the hub draws; [showPhone] swaps it to this phone's own [phone] numbers.
 * Its processor, graphics and memory as rounded cards with a graph of the last
 * minute (the same cards the widgets draw), their details, the disks with what is used and free, and the batteries
 * of the laptop and what is paired to it. Upright it is one column of two cards a row; sideways the cards (four a
 * row) and their details are on the left and the disks and batteries on the right. A graphics card the laptop does
 * not report has no card.
 *
 * Nothing here polls: the laptop sends a sample a second only while the phone says this screen is open, and the
 * activity calls [refresh] when one arrived. It sets the texts and the graphs in place, and rebuilds the cards only
 * when the shape changed: the laptop gained or lost the feature, or its list of disks did.
 *
 * @param state The laptop this screen shows, read afresh on each [refresh].
 */
class SystemScreen(
    private val ui: Ui,
    private val state: () -> LaptopState,
    bar: View,
    private val phone: PhoneScreen = PhoneScreen(ui),
    private val onSpeed: (Boolean) -> Unit = {},
) {
    private val none = ui.string(R.string.sys_none)
    private val fmt = StatsFormat(none)
    private val net = NetText(ui)
    private val holder = LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
    private val updaters = ArrayList<(LaptopState) -> Unit>()
    private var shape: List<Any?>? = null

    private var onPhone = false

    val view: View =
        ui.page(bar, title = ui.string(R.string.sys_title)) {
            add(holder)
            add(phone.body)
        }

    init {
        phone.body.visibility = View.GONE
        refresh()
    }

    /** Shows this phone's numbers ([PhoneScreen.show] feeds them) in place of the laptop's, or the laptop's again. */
    fun showPhone(on: Boolean) {
        onPhone = on
        holder.visibility = if (on) View.GONE else View.VISIBLE
        phone.body.visibility = if (on) View.VISIBLE else View.GONE
        if (!on) refresh()
    }

    /** Shows the newest sample. */
    fun refresh() {
        if (onPhone) return
        val s = state()
        val reported = StatMetric.entries.map { it.reported(s.stats) }
        val now =
            listOf(
                Feature.STATS in s.features,
                Feature.NETINFO in s.features,
                s.unavailable[Feature.STATS.token],
                s.disks.map { it.label },
                reported,
                s.batteries,
            )
        if (now != shape) {
            shape = now
            holder.removeAllViews()
            updaters.clear()
            Column(ui, holder).render(s)
        }
        for (update in updaters) update(s)
    }

    private fun Column.render(s: LaptopState) {
        if (Feature.STATS !in s.features) {
            val cannot = s.unavailable[Feature.STATS.token] == UnavailableReason.UNSUPPORTED
            val why = if (cannot) R.string.unavailable_unsupported else R.string.sys_off
            card { body(ui.string(why)).setPadding(0, ui.dp(Space.M), 0, ui.dp(Space.M)) }
            batteryCard(s)
            return
        }
        columns(
            first = {
                // Sideways the other column starts with a header: an unseen one here levels the tops.
                val head =
                    when {
                        s.disks.isNotEmpty() -> R.string.sys_disks
                        s.batteries.isNotEmpty() -> R.string.battery_title
                        else -> null
                    }
                if (ui.landscape && head != null) {
                    add(ui.section(ui.string(head))).apply {
                        visibility = View.INVISIBLE
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }
                }
                grid(s)
                detailsCard(s)
            },
            second = {
                disksCard(s.disks.size)
                batteryCard(s)
            },
        )
    }

    /** The laptop's own battery and its peripherals' (mice, headsets): a name, the charge and a bar for each. */
    private fun Column.batteryCard(s: LaptopState) {
        if (s.batteries.isEmpty()) return
        section(ui.string(R.string.battery_title))
        card {
            s.batteries.forEachIndexed { index, battery ->
                if (index > 0) hairline()
                val percent = ui.string(R.string.battery_percent, battery.level)
                val charge =
                    if (battery.charging) {
                        ui.string(R.string.net_join, percent, ui.string(R.string.battery_charging))
                    } else {
                        percent
                    }
                val low = battery.level <= LOW && !battery.charging
                // The laptop's own goes by the word the battery list uses.
                val name =
                    if (battery.kind == BatteryKind.LAPTOP) ui.string(R.string.capture_save_laptop) else battery.name
                val label = ui.text(name, Type.BODY, ui.palette.ink).onLayoutSide()
                add(ui.row(label, ui.secondary(charge, Type.VALUE)))
                meter(name, battery.level, if (low) ui.palette.danger else ui.palette.accent)
                if (battery.kind == BatteryKind.LAPTOP) {
                    kv(ui.string(R.string.phone_health), battery.health.orDash(R.string.battery_percent))
                    // A battery that arrived with no temperature is one the laptop cannot read: no row.
                    if (battery.temperature != null) {
                        kv(ui.string(R.string.phone_temperature), battery.temperature.orDash(R.string.phone_celsius))
                    }
                }
                add(View(ui.context), height = ui.dp(Space.M))
            }
        }
    }

    /** [this] through the format string [format], or a dash when it is unknown. */
    private fun Int?.orDash(format: Int): String = if (this == null) none else ui.string(format, this)

    /**
     * The metrics as cards, 2 to a row upright and 4 sideways, and the network speeds under them. A laptop that runs
     * speed tests gets a Test speed chip at the end of the speeds row, and the result on a line under it.
     */
    private fun Column.grid(s: LaptopState) {
        val grid = StatGridView(ui, if (ui.landscape) LANDSCAPE_COLUMNS else PORTRAIT_COLUMNS, fmt)
        updaters.add { grid.set(it.stats) }
        if (Feature.NETINFO !in s.features) {
            add(grid)
            return
        }
        val test = ui.chip(ui.string(R.string.net_speed_start)) { onSpeed(!SpeedStrip.running(state().speed)) }
        val spinner = SpeedSpinner(test, ui.palette.ink, ui.dp(SPINNER_DP).toFloat())
        val busy = ui.withIcon(spinner, ui.string(R.string.net_speed_stop), SPINNER_DP, Space.S)
        // As wide as its wider face from the start, so it does not jump when a test begins or ends.
        val widest =
            maxOf(
                test.paint.measureText(ui.string(R.string.net_speed_start)),
                test.paint.measureText(ui.string(R.string.net_speed_stop)) + ui.dp(SPINNER_DP + Space.S),
            )
        test.minWidth = ceil(widest).toInt() + test.paddingStart + test.paddingEnd
        // The chip's touch target is taller than the speeds row; its pill stays centred on the row.
        test.translationY = ui.dp((Space.TOUCH - StatGridView.NET_ROW_DP) / 2).toFloat()
        val frame =
            FrameLayout(ui.context).apply {
                // Room for the chip's own shift down: a touch outside the frame never reaches it.
                setPadding(0, 0, 0, ui.dp((Space.TOUCH - StatGridView.NET_ROW_DP) / 2))
                addView(grid)
                addView(
                    test,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.END or Gravity.BOTTOM,
                    ),
                )
            }
        add(frame)
        val result = secondary("", topDp = Space.S)
        updaters.add {
            val speed = it.speed
            val running = SpeedStrip.running(speed)
            test.text = if (running) busy else ui.string(R.string.net_speed_start)
            // A tap while it runs still stops it, which a screen reader is told.
            test.contentDescription = if (running) ui.string(R.string.net_speed_running) else null
            spinner.run(running)
            val line = speedLine(speed)
            result.text = line
            result.visibility = if (line.isEmpty()) View.GONE else View.VISIBLE
        }
    }

    /** "85.2 Mbps down · 40.1 Mbps up · 12 ms" after a test, a word while one runs or failed, empty before any. */
    private fun speedLine(speed: SpeedResult?): String =
        when (SpeedStrip.kind(speed)) {
            // The button says it, with the spinner.
            StripKind.IDLE, StripKind.RUNNING -> {
                ""
            }

            StripKind.FAILED -> {
                ui.string(R.string.net_speed_failed)
            }

            StripKind.STOPPED -> {
                ui.string(R.string.net_speed_stopped)
            }

            StripKind.DONE -> {
                speed?.let(::doneLine).orEmpty()
            }
        }

    private fun doneLine(speed: SpeedResult): String {
        val down = "${mbps(speed.downKbps)} ${ui.string(R.string.net_unit_down)}"
        val up = "${mbps(speed.upKbps)} ${ui.string(R.string.net_unit_up)}"
        return net.joined(net.joined(down, up), net.millis(speed.latencyMs))
    }

    private fun mbps(kbps: Long): String = if (kbps < 0) none else net.decimal(kbps / KBPS_PER_MBPS)

    /** What the cards leave out: the names of the processor and graphics card, the temperatures and the memory used. */
    private fun Column.detailsCard(s: LaptopState) {
        card(Space.XL) {
            StatMetric.entries.filter { it.reported(s.stats) }.forEachIndexed { index, metric ->
                if (index > 0) hairline()
                detailRow(metric)
            }
        }
    }

    private fun Column.detailRow(metric: StatMetric) {
        val title = if (metric == StatMetric.RAM) R.string.sys_ram else metric.label
        val heading = ui.text(ui.string(title), Type.BODY, ui.palette.ink)
        val subLine = ui.secondary("")
        val valueText = ui.secondary("", Type.VALUE)
        val lines =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, ui.dp(Space.M), 0, ui.dp(Space.M))
                addView(heading)
                addView(subLine)
            }
        add(ui.row(lines, valueText))
        updaters.add { s ->
            val info = s.statsInfo
            val sub =
                when (metric) {
                    StatMetric.CPU -> info?.cpuName
                    StatMetric.GPU -> info?.gpuName
                    else -> null
                }
            subLine.text = sub.orEmpty()
            subLine.visibility = if (sub.isNullOrEmpty()) View.GONE else View.VISIBLE
            valueText.text = detail(metric, s)
        }
    }

    private fun detail(
        metric: StatMetric,
        s: LaptopState,
    ): String =
        when (metric) {
            StatMetric.CPU -> {
                // Memory is read by every laptop, so its number says a reading has arrived.
                val arrived = s.stats.latest(StatsRing.RAM) >= 0
                cpuTemperature(s.stats.latest(StatsRing.CPU_TEMP), arrived, none)
            }

            StatMetric.GPU -> {
                val power = s.stats.latest(StatsRing.GPU_POWER)
                "${degrees(s.stats.latest(StatsRing.GPU_TEMP))} · ${if (power < 0) none else "$power W"}"
            }

            StatMetric.RAM -> {
                used(s.stats.latest(StatsRing.RAM), s.statsInfo?.ramMiB ?: -1)
            }

            StatMetric.VRAM -> {
                used(s.stats.latest(StatsRing.VRAM), s.statsInfo?.vramMiB ?: -1)
            }
        }

    /** "used / total" from a percent and the total in MiB, which is -1 until known. */
    private fun used(
        pct: Int,
        totalMiB: Int,
    ): String = if (totalMiB < 0 || pct < 0) none else "${fmt.gib(totalMiB * pct / FULL)} / ${fmt.gib(totalMiB)}"

    private fun Column.disksCard(count: Int) {
        if (count == 0) return
        section(ui.string(R.string.sys_disks))
        card {
            for (index in 0 until count) {
                if (index > 0) hairline()
                disk(index)
            }
        }
    }

    /** One disk: its name and what is free, with a thin bar for how full it is under them. */
    private fun Column.disk(index: Int) {
        val name = ui.text("", Type.BODY, ui.palette.ink).onLayoutSide()
        val free = ui.secondary("", Type.VALUE)
        val warning = ui.text("", Type.SMALL, ui.palette.danger).apply { visibility = View.GONE }
        ui.context.getDrawable(R.drawable.ic_circle_alert)?.mutate()?.let {
            it.setTint(ui.palette.danger)
            warning.text = ui.withIcon(it, ui.string(R.string.sys_nearly_full), WARNING_DP, Space.XS)
        }
        val start =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(name)
                addView(
                    warning,
                    LinearLayout
                        .LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { marginStart = ui.dp(Space.M) },
                )
            }
        val used = View(ui.context)
        val rest = View(ui.context)
        val track =
            LinearLayout(ui.context).apply {
                weightSum = FULL.toFloat()
                background = ui.rounded(ui.palette.track, Space.CARD_RADIUS)
                addView(used, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0f))
                addView(rest, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, FULL.toFloat()))
            }
        add(ui.row(start, free))
        add(track, height = ui.dp(BAR_DP))
        add(View(ui.context), height = ui.dp(Space.M))
        var shown = -1
        updaters.add { s ->
            val disk: DiskEntry = s.disks.getOrNull(index) ?: return@add
            name.text = disk.label
            free.text = diskText(disk)
            val pct = disk.usedPct.coerceIn(0, FULL)
            track.contentDescription = "${disk.label}, ${ui.string(R.string.percent_value, pct)}"
            // The bar is laid out again only when its share moved, not on every DISKS frame.
            if (pct == shown) return@add
            shown = pct
            warning.visibility = if (pct >= DANGER_FROM) View.VISIBLE else View.GONE
            used.background =
                ui.rounded(if (pct >= DANGER_FROM) ui.palette.danger else ui.palette.accent, Space.CARD_RADIUS)
            (used.layoutParams as LinearLayout.LayoutParams).weight = pct.toFloat()
            (rest.layoutParams as LinearLayout.LayoutParams).weight = (FULL - pct).toFloat()
            track.requestLayout()
        }
    }

    /** "120 GB of 953 GB · 361 GB free"; only the free space when the size is not known, a dash when neither is. */
    private fun diskText(disk: DiskEntry): String {
        if (disk.freeGiB < 0) return none
        val free = ui.string(R.string.sys_free, "${disk.freeGiB} GB")
        if (disk.totalGiB < 0) return free
        val used = ui.string(R.string.phone_used_of, "${disk.totalGiB - disk.freeGiB} GB", "${disk.totalGiB} GB")
        return ui.string(R.string.net_join, used, free)
    }

    private fun degrees(v: Int): String = if (v < 0) none else "$v°C"

    private companion object {
        const val FULL = 100
        const val DANGER_FROM = 90
        const val LOW = 20
        const val BAR_DP = 6f
        const val WARNING_DP = 14f
        const val SPINNER_DP = 16f
        const val PORTRAIT_COLUMNS = 2
        const val LANDSCAPE_COLUMNS = 4
        const val KBPS_PER_MBPS = 1000.0
    }
}

/**
 * The processor's temperature: the number, [dash] while no reading has arrived, and nothing once one has arrived without
 * it, as that laptop cannot read it.
 */
internal fun cpuTemperature(
    celsius: Int,
    arrived: Boolean,
    dash: String,
): String =
    when {
        celsius >= 0 -> "$celsius°C"
        arrived -> ""
        else -> dash
    }

/**
 * The stat cards in a grid of [columns] and the two network speeds under them, drawn on one canvas through
 * [StatCards]. [set] reads the ring; it draws again only to show it, and lays out again only when a card appeared or
 * went (the graphics card is reported from the first sample that has one).
 */
private class StatGridView(
    private val ui: Ui,
    private val columns: Int,
    private val fmt: StatsFormat,
) : View(ui.context) {
    /** For layout tools only (lint ViewConstructor); the app always passes its columns and format. */
    constructor(context: Context) : this(Ui(context), 2, StatsFormat(""))

    private val cards = StatCards(ui.context, ui.palette.card)
    private val names = Array(StatMetric.entries.size) { ui.string(StatMetric.entries[it].label) }
    private val percents = Array(StatMetric.entries.size) { "" }
    private val reported = BooleanArray(StatMetric.entries.size)
    private val cell = RectF()
    private val gap = ui.dp(Space.M).toFloat()
    private var ring: StatsRing? = null
    private var shown = 0
    private var down = ""
    private var up = ""

    fun set(stats: StatsRing) {
        ring = stats
        var count = 0
        for (metric in StatMetric.entries) {
            reported[metric.ordinal] = metric.reported(stats)
            percents[metric.ordinal] = fmt.percent(stats.latest(metric.series))
            if (reported[metric.ordinal]) count++
        }
        down = fmt.rate(stats.latest(StatsRing.DOWN))
        up = fmt.rate(stats.latest(StatsRing.UP))
        contentDescription = description()
        if (count != shown) {
            shown = count
            requestLayout()
        }
        invalidate()
    }

    private fun description(): String {
        val parts = ArrayList<String>()
        for (metric in StatMetric.entries) {
            if (reported[metric.ordinal]) parts.add("${names[metric.ordinal]} ${percents[metric.ordinal]}")
        }
        parts.add("${ui.string(R.string.sys_down)} $down")
        parts.add("${ui.string(R.string.sys_up)} $up")
        return parts.joinToString(", ")
    }

    private fun cardSize(width: Int): Float = (width - (columns - 1) * gap) / columns

    private fun cardHeight(width: Int): Float = cardSize(width) * CARD_ASPECT

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val rows = (shown + columns - 1) / columns
        val grid = if (rows == 0) 0f else rows * cardHeight(width) + (rows - 1) * gap
        val height = grid + gap + ui.dp(NET_ROW_DP)
        setMeasuredDimension(width, height.toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = cardSize(width)
        val high = cardHeight(width)
        var at = 0
        for (metric in StatMetric.entries) {
            if (!reported[metric.ordinal]) continue
            val x = (at % columns) * (size + gap)
            val y = (at / columns) * (high + gap)
            cell.set(x, y, x + size, y + high)
            cards.card(canvas, cell, metric, names[metric.ordinal], percents[metric.ordinal], ring)
            at++
        }
        val rows = (shown + columns - 1) / columns
        val top = if (rows == 0) 0f else rows * (high + gap)
        val centre = top + ui.dp(NET_ROW_DP) / 2f
        val left = ui.dp(Space.S).toFloat()
        val first = cards.rateWidth(down)
        cards.rate(canvas, left, centre, false, down)
        cards.rate(canvas, left + first + ui.dp(Space.XL), centre, true, up)
    }

    companion object {
        /** A card's height as a share of its width. */
        const val CARD_ASPECT = 0.8f

        /** The height of the speeds row under the cards; the Test speed chip centres on it. */
        const val NET_ROW_DP = 40f
    }
}
