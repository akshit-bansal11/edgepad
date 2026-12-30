package me.akshitbansal.edgepad.screens

import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.ThemeColours
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.protocol.MediaWire

/** How long the laptop waits for Keep before it goes back. */
private const val KEEP_MS = 10_000L
private const val SECOND_MS = 1_000L
private const val TILE_DP = 72f
private const val MATCH = FrameLayout.LayoutParams.MATCH_PARENT
private const val WRAP = FrameLayout.LayoutParams.WRAP_CONTENT

/** The seconds left to tap Keep, rounded up, from [since] to [now]. */
internal fun keepLeft(
    since: Long,
    now: Long,
): Int = ((KEEP_MS - (now - since) + SECOND_MS - 1) / SECOND_MS).toInt().coerceIn(0, (KEEP_MS / SECOND_MS).toInt())

/** Without the driver only Duplicate works. */
internal fun modeAllowed(
    mode: Int,
    flags: Int,
): Boolean = mode == MediaWire.MODE_DUPLICATE || flags and MediaWire.MODE_NO_DRIVER == 0

/** The tiles, in the order they stand in. */
internal val MODE_TILES =
    listOf(MediaWire.MODE_LAPTOP_ONLY, MediaWire.MODE_PHONE_ONLY, MediaWire.MODE_EXTEND, MediaWire.MODE_DUPLICATE)

/**
 * The mode button of Act as display, the four modes it opens and the Keep question. [button] stands among the
 * controls that hide; [view] lies over the picture. [choose] sends a mode, [changed] says [open] may have moved.
 */
internal class SecondScreenPanel(
    private val ui: Ui,
    private val backing: Int,
    private val choose: (Int) -> Unit,
    private val changed: () -> Unit,
) {
    private var mode = -1
    private var flags = 0
    private var askedAt = 0L

    val button: View =
        ui.icon(Glyph.Shape.OPTIONS, ui.string(R.string.second_mode), ThemeColours.DARK_ACCENT) {
            tiles.visibility = if (tiles.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            changed()
        }
            .apply { background = ui.rounded(backing, Space.CARD_RADIUS) }

    private val names =
        mapOf(
            MediaWire.MODE_LAPTOP_ONLY to (R.string.second_laptop_only to R.drawable.ic_laptop),
            MediaWire.MODE_PHONE_ONLY to (R.string.second_phone_only to R.drawable.ic_smartphone),
            MediaWire.MODE_EXTEND to (R.string.second_extend to R.drawable.ic_second_screen),
            MediaWire.MODE_DUPLICATE to (R.string.second_duplicate to R.drawable.ic_displays),
        )

    private val icons = HashMap<Int, ImageView>()
    private val labels = HashMap<Int, TextView>()

    private val tiles =
        LinearLayout(ui.context).apply {
            background = ui.rounded(backing, Space.CARD_RADIUS)
            val pad = ui.dp(Space.XS)
            setPadding(pad, pad, pad, pad)
            visibility = View.GONE
        }

    private val question =
        ui.text(
            ui.context.getString(R.string.second_keep_question, ui.string(R.string.second_phone_only)),
            Type.VALUE,
            ThemeColours.DARK_INK,
        )
            .apply { gravity = Gravity.CENTER }

    private val keep =
        ui.button("", Ui.Style.FILLED) {
            choose(MediaWire.MODE_PHONE_ONLY)
            dismissQuestion()
        }

    private val ask =
        LinearLayout(ui.context).apply {
            orientation = LinearLayout.VERTICAL
            background = ui.rounded(backing, Space.CARD_RADIUS)
            val pad = ui.dp(Space.L)
            setPadding(pad, pad, pad, pad)
            visibility = View.GONE
            addView(question, LinearLayout.LayoutParams(MATCH, WRAP))
            addView(keep, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = ui.dp(Space.M) })
        }

    private val tick =
        object : Runnable {
            override fun run() {
                val left = keepLeft(askedAt, SystemClock.elapsedRealtime())
                // The laptop goes back by itself, and then says so.
                if (left == 0) return dismissQuestion()
                keep.text = ui.context.getString(R.string.second_keep, left)
                keep.postDelayed(this, SECOND_MS)
            }
        }

    val view: View =
        FrameLayout(ui.context).apply {
            val corner = ui.dp(Space.S)
            MODE_TILES.forEach { each -> tiles.addView(tile(each), LinearLayout.LayoutParams(0, ui.dp(TILE_DP), 1f)) }
            addView(
                tiles,
                FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply {
                    setMargins(corner, corner, corner, ui.dp(Space.TOUCH) + corner * 2)
                },
            )
            val wide = ui.dp(Space.TOUCH) * ASK_WIDTHS
            addView(ask, FrameLayout.LayoutParams(wide, WRAP, Gravity.CENTER))
        }

    init {
        MODE_TILES.forEach(::draw)
    }

    /** Something is waiting for an answer: the controls stay. */
    val open: Boolean get() = tiles.visibility == View.VISIBLE || ask.visibility == View.VISIBLE

    /** The laptop's word: the mode that is true now, and whether it waits for Keep or lacks its driver. */
    fun mode(
        now: Int,
        said: Int,
    ) {
        mode = now
        flags = said
        MODE_TILES.forEach(::draw)
        if (said and MediaWire.MODE_AWAITING_KEEP == 0) return dismissQuestion()
        if (ask.visibility == View.VISIBLE) return
        askedAt = SystemClock.elapsedRealtime()
        tiles.visibility = View.GONE
        ask.visibility = View.VISIBLE
        tick.run()
        changed()
    }

    /** The view ended: nothing the laptop said holds any more. */
    fun reset() {
        tiles.visibility = View.GONE
        mode = -1
        flags = 0
        MODE_TILES.forEach(::draw)
        dismissQuestion()
    }

    private fun dismissQuestion() {
        keep.removeCallbacks(tick)
        ask.visibility = View.GONE
        changed()
    }

    private fun tile(each: Int): View {
        val (name, picture) = names.getValue(each)
        val icon = ImageView(ui.context).apply { setImageResource(picture) }
        val label = ui.text(ui.string(name), Type.SMALL, ThemeColours.DARK_INK).apply { gravity = Gravity.CENTER }
        icons[each] = icon
        labels[each] = label
        val tile =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                val size = ui.dp(ICON_DP)
                addView(icon, LinearLayout.LayoutParams(size, size))
                addView(label, LinearLayout.LayoutParams(MATCH, WRAP))
            }
        ui.tappable(tile, Space.CARD_RADIUS) {
            if (!modeAllowed(each, flags)) {
                Toast.makeText(ui.context, R.string.second_setup, Toast.LENGTH_SHORT).show()
            } else {
                choose(each)
                tiles.visibility = View.GONE
                changed()
            }
        }
        return tile
    }

    private fun draw(each: Int) {
        val chosen = each == mode
        val allowed = modeAllowed(each, flags)
        val ink = if (chosen) ThemeColours.DARK_ON_ACCENT else ThemeColours.DARK_INK
        val icon = icons.getValue(each)
        val label = labels.getValue(each)
        val tile = icon.parent as View
        icon.setColorFilter(ink)
        label.setTextColor(ink)
        label.text = ui.string(if (allowed) names.getValue(each).first else R.string.second_setup)
        tile.background = if (chosen) ui.rounded(ThemeColours.DARK_ACCENT, Space.CARD_RADIUS) else null
        tile.isSelected = chosen
        tile.alpha = if (allowed) 1f else DIMMED
    }

    private companion object {
        const val ICON_DP = 24f
        const val DIMMED = 0.5f

        /** The question is this many touch targets wide. */
        const val ASK_WIDTHS = 6
    }
}
