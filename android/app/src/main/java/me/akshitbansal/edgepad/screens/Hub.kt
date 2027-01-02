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
import java.text.NumberFormat

private const val CHIP_RADIUS_DP = 14f
private const val CHIP_PAD_DP = 10f
private const val CHIP_ICON_DP = 20f
private const val CHIP_NAME_MAX_DP = 120f
private const val CHEVRON_TURN = 90f
private const val KV_ROW_DP = 36f
private const val METER_DP = 6f
private const val WHOLE = 100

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
    private val phoneIcon = Glyph(ui.context, ui.context.thisDeviceShape(), ui.palette.dim)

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

/**
 * A 6 dp bar filled to [pct] percent in [color], named [name] for a screen reader. Returns what fills it again in
 * place with a new percent and colour.
 */
internal fun Column.meter(
    name: String,
    pct: Int,
    color: Int = ui.palette.accent,
): (Int, Int) -> Unit {
    val fill = View(ui.context)
    val rest = View(ui.context)
    val track =
        LinearLayout(ui.context).apply {
            weightSum = WHOLE.toFloat()
            background = ui.rounded(ui.palette.track, Space.CARD_RADIUS)
            addView(fill, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0f))
            addView(rest, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0f))
        }
    val set = { to: Int, tint: Int ->
        val share = to.coerceIn(0, WHOLE)
        fill.background = ui.rounded(tint, Space.CARD_RADIUS)
        (fill.layoutParams as LinearLayout.LayoutParams).weight = share.toFloat()
        (rest.layoutParams as LinearLayout.LayoutParams).weight = (WHOLE - share).toFloat()
        track.contentDescription = "$name, ${ui.string(R.string.percent_value, share)}"
        track.requestLayout()
    }
    set(pct, color)
    add(track, height = ui.dp(METER_DP))
    return set
}

/** Joined values, milliseconds and one-decimal numbers as the stats pages write them; unknown reads as a dash. */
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
}
