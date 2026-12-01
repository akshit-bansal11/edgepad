package me.akshitbansal.edgepad.screens

import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.link.NetBand
import me.akshitbansal.edgepad.link.NetFormat
import me.akshitbansal.edgepad.link.NetKind
import me.akshitbansal.edgepad.link.SignalLevel
import java.text.NumberFormat

private const val CHIP_RADIUS_DP = 14f
private const val CHIP_PAD_DP = 10f
private const val CHIP_ICON_DP = 20f
private const val CHIP_NAME_MAX_DP = 120f
private const val CHEVRON_TURN = 90f
private const val KV_ROW_DP = 36f
private const val METER_DP = 6f
private const val WHOLE = 100
private const val GBPS_DIV = 1000.0

/**
 * The device being looked at with a chevron, at the end of a hub's nav bar: a laptop's name with a laptop icon, or
 * this phone with a phone icon. A tap hands [onTap] the chip, so the dropdown can open anchored to it.
 */
internal class DeviceChip(
    ui: Ui,
    name: String,
    phone: Boolean,
    onTap: (View) -> Unit,
) {
    private val label =
        ui.text(name, Type.SMALL, ui.palette.ink, face = Type.bold).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = ui.dp(CHIP_NAME_MAX_DP)
        }
    private val laptopIcon = Glyph(ui.context, Glyph.Shape.LAPTOP, ui.palette.dim)
    private val phoneIcon = Glyph(ui.context, Glyph.Shape.PHONE, ui.palette.dim)

    val view: View

    init {
        val slot = ui.dp(CHIP_ICON_DP)
        val nameParams =
            LinearLayout
                .LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .also { it.marginStart = ui.dp(Space.XS) }
        val pill =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = ui.rounded(ui.palette.faint, CHIP_RADIUS_DP)
                setPadding(ui.dp(CHIP_PAD_DP), ui.dp(Space.XS), ui.dp(CHIP_PAD_DP), ui.dp(Space.XS))
                addView(laptopIcon, LinearLayout.LayoutParams(slot, slot))
                addView(phoneIcon, LinearLayout.LayoutParams(slot, slot))
                addView(label, nameParams)
                addView(
                    Glyph(ui.context, Glyph.Shape.CHEVRON_RIGHT, ui.palette.dim).apply { rotation = CHEVRON_TURN },
                    LinearLayout.LayoutParams(slot, slot),
                )
            }
        view =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = ui.dp(Space.TOUCH)
                setPaddingRelative(ui.dp(Space.S), 0, ui.dp(Space.S), 0)
                addView(pill)
                ui.tappable(this, Space.M) { onTap(pill) }
            }
        set(name, phone)
    }

    /** Names the device [name] and shows the icon of its kind. The name is the chip's accessible name too. */
    fun set(
        name: String,
        phone: Boolean,
    ) {
        label.text = name
        laptopIcon.visibility = if (phone) View.GONE else View.VISIBLE
        phoneIcon.visibility = if (phone) View.VISIBLE else View.GONE
        view.contentDescription = label.context.getString(R.string.hub_switch_laptop, name)
    }
}

/** A hub page's nav bar: Back to Controls, the hub's [title] and the device [chip]. */
internal fun Ui.hubBar(
    title: String,
    chip: DeviceChip,
    onBack: () -> Unit,
): View = bar(title, onBack, chip.view, backLabel = string(R.string.back_to_surface))

/** [pages] side by side in a [Pager] with its [PageDots] under it; [onPage] is told the page that shows. */
internal fun Ui.hubView(
    pages: List<View>,
    onPage: (Int) -> Unit,
): View {
    val dots = PageDots(this, pages.size)
    val pager =
        Pager(context) { at ->
            dots.select(at)
            onPage(at)
        }
    pages.forEach { pager.row.addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT)) }
    // Each page is as wide as the pager, which is not known until it is laid out.
    pager.addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
        val wide = right - left
        for (i in 0 until pager.row.childCount) {
            val page = pager.row.getChildAt(i)
            if (page.layoutParams.width != wide) {
                page.layoutParams = page.layoutParams.apply { width = wide }
            }
        }
    }
    return LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(pager, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(dots, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(Space.XL)))
    }
}

/**
 * A dim label and its value in bold at the far side, 36 dp high.
 * Returns the value, for a row that updates in place.
 */
internal fun Column.kv(
    label: String,
    value: String,
): TextView {
    val text = ui.text(value, Type.VALUE, ui.palette.ink, face = Type.bold)
    val row = ui.row(ui.secondary(label, Type.VALUE), text)
    row.minimumHeight = ui.dp(KV_ROW_DP)
    add(row)
    return text
}

/** A 6 dp bar filled to [pct] percent in [color], named [name] for a screen reader. */
internal fun Column.meter(
    name: String,
    pct: Int,
    color: Int = ui.palette.accent,
) {
    val share = pct.coerceIn(0, WHOLE)
    val fill = View(ui.context).apply { background = ui.rounded(color, Space.CARD_RADIUS) }
    val track =
        LinearLayout(ui.context).apply {
            weightSum = WHOLE.toFloat()
            background = ui.rounded(ui.palette.track, Space.CARD_RADIUS)
            contentDescription = "$name, ${ui.string(R.string.percent_value, share)}"
            addView(fill, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, share.toFloat()))
            addView(
                View(ui.context),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, (WHOLE - share).toFloat()),
            )
        }
    add(track, height = ui.dp(METER_DP))
}

/** The words for a connection: its kind and band, link speed and signal. A value not known reads as a dash. */
internal class NetText(
    private val ui: Ui,
) {
    private val none = ui.string(R.string.sys_none)
    private val oneDecimal = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }

    fun joined(
        first: String,
        second: String,
    ): String = ui.string(R.string.net_join, first, second)

    fun millis(ms: Int): String = if (ms < 0) none else ui.string(R.string.net_ms, ms)

    fun decimal(value: Double): String = oneDecimal.format(value)

    /** "Wi-Fi · 5 GHz", or just the kind when there is no band. */
    fun connection(
        kind: NetKind,
        band: NetBand,
    ): String {
        val name =
            ui.string(
                when (kind) {
                    NetKind.WIFI -> R.string.net_wifi
                    NetKind.ETHERNET -> R.string.net_ethernet
                    NetKind.CELLULAR -> R.string.net_cellular
                    NetKind.OTHER -> R.string.net_other
                    NetKind.NONE -> R.string.net_none
                },
            )
        return if (kind == NetKind.WIFI && band != NetBand.UNKNOWN) {
            joined(name, ui.string(R.string.net_ghz, band.token))
        } else {
            name
        }
    }

    fun linkSpeed(mbps: Int): String =
        when {
            mbps < 0 -> none
            NetFormat.inGbps(mbps) -> ui.string(R.string.net_gbps, decimal(mbps / GBPS_DIV))
            else -> ui.string(R.string.net_mbps, decimal(mbps.toDouble()))
        }

    fun signal(level: SignalLevel): String =
        when (level) {
            SignalLevel.EXCELLENT -> ui.string(R.string.net_signal_strong)
            SignalLevel.GOOD -> ui.string(R.string.net_signal_good)
            SignalLevel.FAIR -> ui.string(R.string.net_signal_fair)
            SignalLevel.WEAK -> ui.string(R.string.net_signal_weak)
            SignalLevel.UNKNOWN -> none
        }

    /** The laptop's signal as a percent, -1 when it does not say (Windows never does). */
    fun signal(pct: Int): String = signal(NetFormat.signal(pct))

    fun address(ip: String): String = ip.ifEmpty { none }
}
