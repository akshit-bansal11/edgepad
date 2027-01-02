package me.akshitbansal.edgepad.screens

import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupWindow
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.stateDescriptionCompat

private const val ICON_DP = 24f
private const val MIN_WIDTH_DP = 200f
private const val NAME_MAX_DP = 220f
private const val ELEVATION_DP = 8f

/** A connected laptop: the id the phone selects it by and the name it shows. */
data class DeviceRef(
    val id: String,
    val name: String,
)

/** One row of the device dropdown. [phone] rows have no laptop [id]. */
data class DeviceChoice(
    val id: String,
    val name: String,
    val phone: Boolean,
    val current: Boolean,
)

/** What a hub needs to list the laptops and to select one; selecting is the manager's own switch path. */
class DeviceSource(
    val laptops: () -> List<DeviceRef>,
    val selectedId: () -> String?,
    val select: (String) -> Unit,
)

/** Pure: the rows of the device dropdown. */
object DeviceChoices {
    /**
     * [laptops] in their order, then this phone when [phoneName] is not null (the Stats hub; Developer lists laptops
     * only). Exactly one row is current: the phone when [phoneCurrent], else the laptop whose id is [selectedId].
     */
    fun of(
        laptops: List<DeviceRef>,
        selectedId: String?,
        phoneName: String?,
        phoneCurrent: Boolean,
    ): List<DeviceChoice> {
        val rows = laptops.map { DeviceChoice(it.id, it.name, false, !phoneCurrent && it.id == selectedId) }
        return if (phoneName == null) rows else rows + DeviceChoice("", phoneName, true, phoneCurrent)
    }
}

/** A small popup list under [anchor], right edges lined up, closed by a tap outside it or on a row. */
internal fun Ui.showDeviceMenu(
    anchor: View,
    choices: List<DeviceChoice>,
    onPick: (DeviceChoice) -> Unit,
) {
    popup(anchor) { close ->
        for (choice in choices) {
            addView(
                deviceRow(choice) {
                    close()
                    onPick(choice)
                },
            )
        }
    }
}

/** One line of a [showMenu]; a [danger] one is red and set apart from those above it. */
internal class MenuLine(
    val label: CharSequence,
    val danger: Boolean = false,
    val pick: () -> Unit,
)

/** A menu of words under [anchor], in the dropdown's look, its end lined up with that of the card [anchor] sits in. */
internal fun Ui.showMenu(
    anchor: View,
    lines: List<MenuLine>,
) {
    popup(anchor, past = dp(Space.S)) { close ->
        lines.forEachIndexed { i, line ->
            if (line.danger && i > 0) addView(hairline(), ViewGroup.LayoutParams.MATCH_PARENT, dp(Space.HAIR))
            val ink = if (line.danger) palette.danger else palette.ink
            addView(
                text(line.label, Type.BODY, ink).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    minHeight = dp(Space.TOUCH)
                    setPaddingRelative(dp(Space.L), 0, dp(Space.L), 0)
                    tappable(this) {
                        close()
                        line.pick()
                    }
                },
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
    }
}

/**
 * A popup column under [anchor], end edges lined up, closed by a tap outside it or by what [fill] is handed. With
 * [past], the column ends that many pixels beyond the anchor's end, and is given its width before it is placed:
 * a popup that only wraps its content is placed without one, and ends at the screen's edge.
 */
private fun Ui.popup(
    anchor: View,
    past: Int? = null,
    fill: LinearLayout.(close: () -> Unit) -> Unit,
) {
    val window = PopupWindow(context)
    window.contentView =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            minimumWidth = dp(MIN_WIDTH_DP)
            setPadding(0, dp(Space.XS), 0, dp(Space.XS))
            fill { window.dismiss() }
        }
    window.width = ViewGroup.LayoutParams.WRAP_CONTENT
    window.height = ViewGroup.LayoutParams.WRAP_CONTENT
    window.isFocusable = true
    window.isOutsideTouchable = true
    window.setBackgroundDrawable(rounded(palette.card, Space.PANEL_RADIUS))
    window.elevation = dp(ELEVATION_DP).toFloat()
    var shift = 0
    if (past != null) {
        val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        window.contentView.measure(free, free)
        window.width = window.contentView.measuredWidth
        shift = if (anchor.layoutDirection == View.LAYOUT_DIRECTION_RTL) -past else past
    }
    window.showAsDropDown(anchor, shift, dp(Space.XS), Gravity.END)
    // A rotation or a theme change rebuilds the page under the popup, which would be left holding a dead anchor.
    val closer =
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit

            override fun onViewDetachedFromWindow(v: View) = window.dismiss()
        }
    anchor.addOnAttachStateChangeListener(closer)
    window.setOnDismissListener { anchor.removeOnAttachStateChangeListener(closer) }
}

/** 48 dp high: the device's icon, its name, and a check when it is the one being looked at. */
private fun Ui.deviceRow(
    choice: DeviceChoice,
    onTap: () -> Unit,
): View {
    val slot = dp(ICON_DP)
    val shape = if (choice.phone) context.thisDeviceShape() else Glyph.Shape.LAPTOP
    val name =
        text(choice.name, Type.BODY, palette.ink, face = if (choice.current) Type.bold else Type.face).apply {
            onLayoutSide()
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(NAME_MAX_DP)
        }
    val nameParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    nameParams.marginStart = dp(Space.M)
    nameParams.marginEnd = dp(Space.M)
    return LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(Space.TOUCH)
        setPaddingRelative(dp(Space.M), 0, dp(Space.M), 0)
        contentDescription = choice.name
        isSelected = choice.current
        stateDescriptionCompat = if (choice.current) string(R.string.chosen) else null
        addView(Glyph(context, shape, palette.dim), LinearLayout.LayoutParams(slot, slot))
        addView(name, nameParams)
        addView(
            Glyph(context, Glyph.Shape.CHECK, palette.accent).apply {
                visibility = if (choice.current) View.VISIBLE else View.INVISIBLE
            },
            LinearLayout.LayoutParams(slot, slot),
        )
        tappable(this, Space.M, onTap)
    }
}
