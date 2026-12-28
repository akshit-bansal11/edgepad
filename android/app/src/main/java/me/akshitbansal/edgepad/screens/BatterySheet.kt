package me.akshitbansal.edgepad.screens

import android.animation.ValueAnimator
import android.app.Dialog
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.text.Layout
import android.text.Spannable
import android.text.SpannableString
import android.text.TextUtils
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import me.akshitbansal.edgepad.Motion
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.Space
import me.akshitbansal.edgepad.Type
import me.akshitbansal.edgepad.barsAndCutout
import me.akshitbansal.edgepad.link.Laptop
import me.akshitbansal.edgepad.link.LaptopConnections
import me.akshitbansal.edgepad.link.PhoneBattery
import me.akshitbansal.edgepad.protocol.BatteryKind
import me.akshitbansal.edgepad.surface.BatteryLine
import me.akshitbansal.edgepad.surface.BatteryList
import me.akshitbansal.edgepad.surface.BatteryModel
import me.akshitbansal.edgepad.surface.BatteryRow
import me.akshitbansal.edgepad.surface.BatteryShape
import me.akshitbansal.edgepad.surface.BatterySource
import me.akshitbansal.edgepad.surface.BatteryStrip
import me.akshitbansal.edgepad.surface.ControlSurface
import me.akshitbansal.edgepad.surface.LaptopView
import me.akshitbansal.edgepad.surface.latinString
import kotlin.math.ceil

/** The way back is shorter than the way in, which takes [Motion.REVEAL]. */
private const val CLOSE_MS = 140L

/** How dark the platform's dialog theme makes what is behind it, which every other sheet uses. */
private const val SCRIM_ALPHA = 0.6f
private const val HEAD_DP = 48f
private const val ICON_DP = 24f
private const val SIGN_DP = 16f
private const val GAUGE_WIDTH_DP = 48f
private const val GAUGE_HEIGHT_DP = 8f
private const val NUMBER_SP = 24f
private const val PERCENT_SP = 14f
private const val LOW_TINT_ALPHA = 0x2A
private const val OPAQUE = 255
private const val FULL = 100
private const val NAME_LINES = 2
private const val ELEVATION_DP = 8f

/**
 * The batteries the phone can see now: the laptop in use first, each other connected laptop under its name,
 * then this phone. Read on demand, so a refresh is a fresh call.
 */
class LiveBatteries(
    private val manager: LaptopConnections,
    private val phone: PhoneBattery,
    private val phoneName: String,
) : BatterySource {
    override fun groups() =
        BatteryModel.build(
            manager.selected?.takeIf { it.connected }?.let(::view),
            manager.laptops.filter { it.connected && it !== manager.selected }.map(::view),
            phone.read()?.let { BatteryRow(phoneName, null, true, it.level, it.charging, phoneName) },
        )

    private fun view(l: Laptop) = LaptopView(l.state.laptopId ?: l.id, l.name, l.state.batteries)
}

/**
 * The battery list: the strip at the top of the surface grown downwards into a panel, its chips at the head and the
 * laptop's and the phone's own icon, number and bar travelling from them into their lines. It is a window of its own,
 * so Back and a screen reader's focus come with it, and it closes the way it opened; a tap while it is closing turns
 * it round. Only transforms, alpha and the clip move, and nothing runs while it is closed or open.
 */
class BatterySheet(
    private val ui: Ui,
    private val source: BatterySource,
) {
    private var panel: Panel? = null

    fun show(surface: ControlSurface) {
        dismiss()
        panel = Panel(surface).also { it.show() }
    }

    /** Closes at once. */
    fun dismiss() {
        panel?.dismiss()
        panel = null
    }

    /** A level changed, or a device came or went. */
    fun refresh() {
        panel?.takeIf { it.isShowing }?.refresh()
    }

    /** One line's views, filled again in place when its device changes. */
    private inner class Line(
        numberWidth: Int,
    ) {
        val icon = ImageView(ui.context)
        val name = ui.text("", Type.BODY, ui.palette.ink)
        val sign = ImageView(ui.context)
        val number = ui.text("", NUMBER_SP, ui.palette.ink, face = Type.black)
        val gauge = Gauge()
        val tint = ui.rounded(ui.palette.danger, Space.S).apply { alpha = LOW_TINT_ALPHA }
        lateinit var shown: BatteryLine
            private set
        val view =
            LinearLayout(ui.context).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = ui.dp(Space.TOUCH)
                setPadding(ui.dp(Space.S), ui.dp(Space.XS), ui.dp(Space.S), ui.dp(Space.XS))
                isFocusable = true
                isScreenReaderFocusable = true
                addView(icon, box(ICON_DP, ICON_DP, Space.S))
                addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(sign, box(SIGN_DP, SIGN_DP, Space.S).apply { marginStart = ui.dp(Space.S) })
                addView(
                    number,
                    LinearLayout.LayoutParams(numberWidth, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = ui.dp(Space.S)
                    },
                )
                addView(gauge, box(GAUGE_WIDTH_DP, GAUGE_HEIGHT_DP, 0f))
                for (i in 0 until childCount) {
                    getChildAt(i).importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
            }

        init {
            name.maxLines = NAME_LINES
            name.ellipsize = TextUtils.TruncateAt.END
            name.onLayoutSide()
            number.maxLines = 1
            number.gravity = Gravity.END
            number.fontFeatureSettings = "tnum"
        }

        fun fill(line: BatteryLine) {
            shown = line
            val row = line.row
            val p = ui.palette
            icon.setImageResource(iconOf(row))
            icon.setColorFilter(p.ink)
            name.text = line.name
            when {
                row.charging -> {
                    sign.setImageResource(R.drawable.ic_battery_bolt)
                    sign.setColorFilter(p.accent)
                }

                row.low -> {
                    sign.setImageResource(R.drawable.ic_circle_alert)
                    sign.setColorFilter(p.danger)
                }

                else -> {
                    sign.setImageDrawable(null)
                }
            }
            val percent = ui.context.latinString(R.string.battery_percent, row.level)
            number.text = percentText(percent)
            number.setTextColor(if (row.low) p.danger else p.ink)
            gauge.set(row.level, BatteryShape.fillColor(row.low, row.charging, p.danger, p.accent, p.ink))
            view.background = if (row.low) tint else null
            val spoken =
                when {
                    row.charging -> R.string.battery_spoken_charging
                    row.low -> R.string.battery_spoken_low
                    else -> R.string.battery_spoken
                }
            view.contentDescription = ui.context.getString(spoken, line.name, percent)
        }

        private fun box(
            width: Float,
            height: Float,
            end: Float,
        ) = LinearLayout.LayoutParams(ui.dp(width), ui.dp(height)).apply {
            if (end > 0f) marginEnd = ui.dp(end)
        }
    }

    /** The short rounded bar at the end of a line, filled from the layout's start side. */
    private inner class Gauge : View(ui.context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val track = ui.palette.faint
        private var level = 0
        private var color = 0

        fun set(
            level: Int,
            color: Int,
        ) {
            this.level = level.coerceIn(0, FULL)
            this.color = color
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            paint.color = track
            canvas.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, paint)
            if (level == 0) return
            val lit = w * level / FULL
            val left = if (layoutDirection == LAYOUT_DIRECTION_RTL) w - lit else 0f
            paint.color = color
            canvas.drawRoundRect(left, 0f, left + lit, h, h / 2, h / 2, paint)
        }
    }

    /** A part of a line that starts on the strip: from [from] to [to], where it is laid out, in the card's pixels. */
    private class Traveller(
        val view: View,
        val from: RectF,
        val to: RectF,
        // One scale for both directions, so text and icons keep their shape.
        val even: Boolean,
    ) {
        fun move(at: Float) {
            view.translationX = BatteryList.travel(from.centerX(), to.centerX(), at)
            view.translationY = BatteryList.travel(from.centerY(), to.centerY(), at)
            val y = BatteryList.scale(from.height(), to.height(), at)
            view.scaleX = if (even) y else BatteryList.scale(from.width(), to.width(), at)
            view.scaleY = y
        }
    }

    private inner class Panel(
        private val surface: ControlSurface,
    ) : Dialog(ui.context, R.style.Theme_Edgepad) {
        private val strip = surface.strip
        private val p = ui.palette
        private val headStrip = BatteryStrip(ui.context, p.ink, p.accent, p.dim, p.danger)
        private val head =
            object : View(ui.context) {
                override fun onDraw(canvas: Canvas) = headStrip.draw(canvas)
            }
        private val list =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(ui.dp(Space.S), 0, ui.dp(Space.S), ui.dp(Space.S))
            }
        private val scroll = ScrollView(ui.context)
        private val card =
            LinearLayout(ui.context).apply {
                orientation = LinearLayout.VERTICAL
                background = ui.rounded(p.card, Space.PANEL_RADIUS)
                elevation = ui.dp(ELEVATION_DP).toFloat()
                isClickable = true
            }
        private val scrim = View(ui.context).apply { setBackgroundColor(Color.BLACK) }
        private val root = FrameLayout(ui.context)
        private val lines = ArrayList<Line>()
        private val travellers = ArrayList<Traveller>()

        /** How far open the panel is, 0 to 1. */
        private var at = 0f
        private var closing = false
        private var animator: ValueAnimator? = null

        /** The strip's pressed pill in the card's own pixels, where the growing starts. */
        private val from = RectF()

        private val numberWidth = numberWidth()
        private val detach =
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) = dismiss()
            }

        // A rotation the activity handles itself leaves the strip somewhere else.
        private val resized =
            View.OnLayoutChangeListener { v, l, t, r, b, oldL, oldT, oldR, oldB ->
                if (r - l != oldR - oldL || b - t != oldB - oldT) v.post { dismiss() }
            }

        override fun show() {
            setTitle(ui.string(R.string.battery_title))
            head.contentDescription = ui.string(R.string.battery_title)
            head.setOnClickListener { animateTo(closing) }
            scroll.addView(list)
            card.addView(head, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(HEAD_DP)))
            card.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            card.outlineProvider =
                object : ViewOutlineProvider() {
                    override fun getOutline(
                        view: View,
                        outline: Outline,
                    ) = clip(view, outline)
                }
            card.clipToOutline = true
            scrim.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            scrim.setOnClickListener { animateTo(false) }
            scrim.alpha = 0f
            root.addView(scrim)
            root.addView(card)
            root.layoutDirection = View.LAYOUT_DIRECTION_LTR
            card.layoutDirection = surface.layoutDirection
            fill(readLines())
            place()
            setContentView(root)
            window?.apply {
                setWindowAnimations(0)
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                decorView.setPadding(0, 0, 0, 0)
                fillCutout()
                hideBars()
                setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            }
            card.visibility = View.INVISIBLE
            surface.addOnAttachStateChangeListener(detach)
            surface.addOnLayoutChangeListener(resized)
            setOnDismissListener {
                // Closed by itself, the panel is let go, with the surface it holds.
                if (panel === this) panel = null
                animator?.cancel()
                surface.removeOnAttachStateChangeListener(detach)
                surface.removeOnLayoutChangeListener(resized)
            }
            super.show()
            beforeDraw {
                card.visibility = View.VISIBLE
                measureTravel()
                apply(0f)
                animateTo(true)
            }
        }

        /** Back: the way it came. */
        override fun cancel() = animateTo(false)

        fun refresh() {
            val shown = lines.map { it.shown }
            val now = BatteryList.keep(shown, readLines())
            headStrip.refresh(BatteryModel.chips(source.groups()))
            head.invalidate()
            if (now.map { it.key } == shown.map { it.key }) {
                now.forEachIndexed { i, line -> lines[i].fill(line) }
                return
            }
            fill(now)
            place()
            beforeDraw {
                measureTravel()
                apply(at)
            }
        }

        private fun readLines() = BatteryList.lines(source.groups(), ui.string(R.string.capture_save_laptop))

        private fun beforeDraw(block: () -> Unit) {
            root.viewTreeObserver.addOnPreDrawListener(
                object : ViewTreeObserver.OnPreDrawListener {
                    override fun onPreDraw(): Boolean {
                        root.viewTreeObserver.removeOnPreDrawListener(this)
                        block()
                        return true
                    }
                },
            )
        }

        private fun fill(now: List<BatteryLine>) {
            list.removeAllViews()
            lines.clear()
            for (line in now) {
                val made = Line(numberWidth)
                made.fill(line)
                lines.add(made)
                list.addView(
                    made.view,
                    LinearLayout
                        .LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { bottomMargin = ui.dp(Space.XS) },
                )
            }
        }

        /** Sizes the card to its lines and hangs it from the strip, inside the screen's safe area. */
        private fun place() {
            val density = ui.context.resources.displayMetrics.density
            val origin = IntArray(2)
            surface.getLocationOnScreen(origin)
            val safe = surface.rootWindowInsets?.barsAndCutout()
            val safeLeft = origin[0] + (safe?.left ?: 0)
            val safeRight = origin[0] + surface.width - (safe?.right ?: 0)
            val name =
                lines.maxOfOrNull { ceil(Layout.getDesiredWidth(it.name.text, it.name.paint)) } ?: 0f
            // List and line padding, icon, sign, number, bar and the gaps between them.
            val fixed =
                ui.dp(4 * Space.S + ICON_DP + SIGN_DP + GAUGE_WIDTH_DP + 4 * Space.S) + numberWidth
            val width =
                (
                    BatteryList.width(
                        (fixed + name) / density,
                        strip.pill.width() / density,
                        (safeRight - safeLeft) / density,
                    ) * density
                ).toInt()
            val centre = origin[0] + surface.width / 2f
            val left = BatteryList.left(centre, width.toFloat(), safeLeft.toFloat(), safeRight.toFloat()).toInt()
            val top = origin[1] + strip.shift.toInt()
            headStrip.layout((2 * (centre - left)).toInt(), 0f, strip.roomPx)
            headStrip.refresh(BatteryModel.chips(source.groups()))
            head.invalidate()
            list.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            val room = origin[1] + surface.height - (safe?.bottom ?: 0) - ui.dp(Space.S) - top
            val height = minOf(ui.dp(HEAD_DP) + list.measuredHeight, room)
            // The root is left to right, so START is the left: these are screen pixels. The card keeps the language.
            card.layoutParams =
                FrameLayout.LayoutParams(width, height, Gravity.TOP or Gravity.START).apply {
                    leftMargin = left
                    topMargin = top
                }
            from.set(strip.pill)
            from.offset((origin[0] - left).toFloat(), (origin[1] - top).toFloat())
        }

        /** Where each travelling part starts and ends, both in the card's pixels, ignoring its transform. */
        private fun measureTravel() {
            travellers.forEach { it.move(1f) }
            travellers.clear()
            // The window may not start at the screen's corner.
            val origin = IntArray(2)
            root.getLocationOnScreen(origin)
            root.translationX -= origin[0]
            root.translationY -= origin[1]
            for (line in lines) {
                val spot =
                    when {
                        line.shown.row.isPhone -> {
                            headStrip.spot(true)
                        }

                        line === lines.firstOrNull() && line.shown.row.kind == BatteryKind.LAPTOP -> {
                            headStrip.spot(false)
                        }

                        else -> {
                            null
                        }
                    } ?: continue
                spot.icon?.let { travellers.add(Traveller(line.icon, it, placeOf(line.icon), true)) }
                travellers.add(Traveller(line.number, spot.label, textOf(line.number), true))
                travellers.add(Traveller(line.gauge, spot.body, placeOf(line.gauge), false))
            }
        }

        private fun placeOf(view: View): RectF {
            val rect = Rect(0, 0, view.width, view.height)
            card.offsetDescendantRectToMyCoords(view, rect)
            return RectF(rect)
        }

        /** Where the number's own glyphs are, not its column, and the point it scales about. */
        private fun textOf(number: TextView): RectF {
            val rect = placeOf(number)
            val wide = Layout.getDesiredWidth(number.text, number.paint)
            val rtl = number.layoutDirection == View.LAYOUT_DIRECTION_RTL
            number.pivotX = if (rtl) wide / 2 else number.width - wide / 2
            number.pivotY = number.height / 2f
            val cx = rect.left + number.pivotX
            return RectF(cx - wide / 2, rect.top, cx + wide / 2, rect.bottom).also {
                // The strip's label is measured by its text size, so the number is by its own.
                it.top = rect.centerY() - number.textSize / 2
                it.bottom = rect.centerY() + number.textSize / 2
            }
        }

        /** Opens, or not closes, from wherever the panel is now. */
        private fun animateTo(open: Boolean) {
            animator?.cancel()
            closing = !open
            val end = if (open) 1f else 0f
            if (!Motion.enabled()) {
                if (open) apply(1f) else dismiss()
                return
            }
            // Where a line is may have changed by a scroll since it was last measured.
            if (!open && at == 1f) measureTravel()
            animator =
                ValueAnimator.ofFloat(at, end).apply {
                    duration = Motion.ms(if (open) Motion.REVEAL else CLOSE_MS)
                    interpolator = Carry.smooth
                    addUpdateListener {
                        apply(it.animatedValue as Float)
                        if (closing && at == 0f) dismiss()
                    }
                    start()
                }
        }

        private fun apply(to: Float) {
            at = to
            // While parts travel they cross the list's edge; scrolled, the list has to keep clipping.
            val clips = at == 1f || scroll.scrollY != 0
            card.clipChildren = clips
            scroll.clipChildren = clips
            list.clipChildren = clips
            // A padded view clips to its padding whatever clipChildren says.
            list.clipToPadding = clips
            lines.forEach {
                it.view.clipChildren = clips
                it.view.clipToPadding = clips
            }
            card.invalidateOutline()
            scrim.alpha = SCRIM_ALPHA * at
            for (line in lines) {
                val travels = travellers.any { it.view === line.number }
                line.view.alpha = if (travels) 1f else at
                line.name.alpha = if (travels) at else 1f
                line.sign.alpha = if (travels) at else 1f
                line.tint.alpha = (LOW_TINT_ALPHA * if (travels) at else 1f).toInt().coerceIn(0, OPAQUE)
            }
            travellers.forEach { it.move(at) }
        }

        /** The strip's pill at 0, the whole card at 1. Under no cutout the card's top corners stay square. */
        private fun clip(
            view: View,
            outline: Outline,
        ) {
            val radius = Space.PANEL_RADIUS * view.resources.displayMetrics.density
            val round = from.height() / 2 + (radius - from.height() / 2) * at
            val flush = if (strip.shift == 0f) radius * at else 0f
            outline.setRoundRect(
                (from.left * (1f - at)).toInt(),
                (from.top * (1f - at) - flush).toInt(),
                (from.right + (view.width - from.right) * at).toInt(),
                (from.bottom + (view.height - from.bottom) * at).toInt(),
                round,
            )
        }

        private fun numberWidth(): Int {
            val sample = ui.text("", NUMBER_SP, p.ink, face = Type.black)
            sample.fontFeatureSettings = "tnum"
            val full = percentText(ui.context.latinString(R.string.battery_percent, FULL))
            return ceil(Layout.getDesiredWidth(full, sample.paint)).toInt()
        }
    }
}

/** The number large and its percent sign small, wherever the language puts it. */
private fun percentText(value: String): CharSequence {
    val text = SpannableString(value)
    val sign = value.indexOf('%')
    if (sign >= 0) {
        text.setSpan(RelativeSizeSpan(PERCENT_SP / NUMBER_SP), sign, sign + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    return text
}

private fun iconOf(r: BatteryRow): Int =
    if (r.isPhone) {
        R.drawable.ic_smartphone
    } else {
        when (r.kind) {
            BatteryKind.LAPTOP -> R.drawable.ic_laptop
            BatteryKind.HEADPHONES -> R.drawable.ic_battery_headphones
            BatteryKind.KEYBOARD -> R.drawable.ic_set_keyboard
            BatteryKind.MOUSE -> R.drawable.ic_battery_mouse
            BatteryKind.SPEAKER -> R.drawable.ic_battery_speaker
            else -> R.drawable.ic_battery_other
        }
    }
