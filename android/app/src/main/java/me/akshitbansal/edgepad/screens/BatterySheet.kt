package me.akshitbansal.edgepad.screens

import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.text.Layout
import android.text.Spannable
import android.text.SpannableString
import android.text.TextUtils
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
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
private const val ICON_DP = 24f
private const val SIGN_DP = 16f
private const val GAUGE_WIDTH_DP = 48f
private const val GAUGE_HEIGHT_DP = 8f
private const val NUMBER_SP = 24f
private const val PERCENT_SP = 14f
private const val LOW_TINT_ALPHA = 0x2A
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
 * The battery list: the strip at the top of the surface grown downwards into a panel, as one piece. The lines stand
 * in their places from the first frame, the growing edge uncovers them and the strip fades out. It is its own window,
 * so Back and a screen reader's focus come with it, and it closes the way it opened; a tap while it is closing turns
 * it round. Only the clip and three alphas move, and nothing runs while it is closed or open.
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
            icon.setImageResource(iconOf(ui.context, row))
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
        private val edge = ui.palette.track
        private val hair = ui.dp(Space.HAIR).toFloat()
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
            paint.style = Paint.Style.FILL
            paint.color = track
            canvas.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, paint)
            // The faint empty part barely shows on the card: an outline gives the bar's whole length.
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = hair
            paint.color = edge
            canvas.drawRoundRect(hair / 2, hair / 2, w - hair / 2, h - hair / 2, h / 2, h / 2, paint)
            paint.style = Paint.Style.FILL
            if (level == 0) return
            val lit = w * level / FULL
            val left = if (layoutDirection == LAYOUT_DIRECTION_RTL) w - lit else 0f
            paint.color = color
            canvas.drawRoundRect(left, 0f, left + lit, h, h / 2, h / 2, paint)
        }
    }

    private inner class Panel(
        private val surface: ControlSurface,
    ) : Dialog(ui.context, R.style.Theme_Edgepad) {
        private val strip = surface.strip
        private val p = ui.palette
        private val headStrip = BatteryStrip(ui.context.scaledBy(surface.rowScale), p.ink, p.accent, p.dim, p.danger)

        /** The strip's content, which fades out as the lines fade in. */
        private val head =
            object : View(ui.context) {
                override fun onDraw(canvas: Canvas) = headStrip.draw(canvas)

                override fun hasOverlappingRendering() = false
            }
        private val list =
            LinearLayout(ui.context).apply { orientation = LinearLayout.VERTICAL }
        private val scroll =
            object : ScrollView(ui.context) {
                // The block of lines fades as one; no layer is needed for it.
                override fun hasOverlappingRendering() = false
            }
        private val card =
            FrameLayout(ui.context).apply {
                // Joined to the top edge: only the bottom corners are round.
                background =
                    ui.rounded(p.card, Space.PANEL_RADIUS).apply {
                        val r = cornerRadius
                        cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
                    }
                elevation = ui.dp(ELEVATION_DP).toFloat()
                isClickable = true
            }
        private val scrim = View(ui.context).apply { setBackgroundColor(Color.BLACK) }
        private val root = FrameLayout(ui.context)
        private val lines = ArrayList<Line>()

        /** How far open the panel is, 0 to 1. */
        private var at = 0f
        private var closing = false
        private var animator: ValueAnimator? = null

        /** The strip's pressed pill in the card's own pixels, which the growing starts from, and the box at [at]. */
        private val from = FloatArray(BatteryList.SIDES)
        private val box = FloatArray(BatteryList.BOX)

        /** Where a tap on the strip lands, in screen pixels. */
        private val bar = RectF()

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
            // The window's title is the panel's name to a screen reader.
            setTitle(ui.string(R.string.battery_title))
            head.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            scroll.addView(list)
            card.addView(scroll)
            card.addView(head, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0))
            card.outlineProvider =
                object : ViewOutlineProvider() {
                    override fun getOutline(
                        view: View,
                        outline: Outline,
                    ) = clip(outline)
                }
            card.clipToOutline = true
            scrim.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            scrim.setOnClickListener { animateTo(false) }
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
            surface.addOnAttachStateChangeListener(detach)
            surface.addOnLayoutChangeListener(resized)
            setOnDismissListener {
                // Closed by itself, the panel is let go, with the surface it holds.
                if (panel === this) panel = null
                animator?.cancel()
                surface.stripHidden = false
                surface.removeOnAttachStateChangeListener(detach)
                surface.removeOnLayoutChangeListener(resized)
            }
            // The first frame is the strip's own box, and the clock starts with it: nothing is waited for.
            apply(0f)
            super.show()
            animateTo(true)
            beforeDraw {
                // The strip goes as the panel's first frame covers it.
                surface.stripHidden = true
                // The window may not start at the screen's corner.
                val origin = IntArray(2)
                root.getLocationOnScreen(origin)
                root.translationX -= origin[0]
                root.translationY -= origin[1]
            }
        }

        /** Back: the way it came. */
        override fun cancel() = animateTo(false)

        /** While the panel moves, a tap where the strip was turns it round. */
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked != MotionEvent.ACTION_DOWN || animator?.isRunning != true ||
                !bar.contains(ev.rawX, ev.rawY)
            ) {
                return super.dispatchTouchEvent(ev)
            }
            animateTo(closing)
            return true
        }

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
            apply(at)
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
                val params =
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                if (lines.isNotEmpty()) params.topMargin = ui.dp(Space.XS)
                lines.add(made)
                list.addView(made.view, params)
            }
        }

        /** Sizes the card to its lines and hangs it from the screen's top edge, its lines inside the safe area. */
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
            // The card reaches the top edge; its first line keeps clear of a cutout or a bar there.
            val pad = ui.dp(Space.S)
            list.setPadding(pad, pad + maxOf(safe?.top ?: 0, strip.shift.toInt()), pad, pad)
            headStrip.layout((2 * (centre - left)).toInt(), strip.shift, strip.roomPx)
            headStrip.refresh(BatteryModel.chips(source.groups()))
            head.layoutParams.height = strip.pill.bottom.toInt()
            head.invalidate()
            list.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            val room = surface.height - (safe?.bottom ?: 0) - pad
            // The root is left to right, so START is the left: these are screen pixels. The card keeps the language.
            card.layoutParams =
                FrameLayout.LayoutParams(width, minOf(list.measuredHeight, room), Gravity.TOP or Gravity.START).apply {
                    leftMargin = left
                    topMargin = origin[1]
                }
            from[0] = strip.pill.left + origin[0] - left
            from[1] = strip.pill.top
            from[2] = strip.pill.right + origin[0] - left
            from[3] = strip.pill.bottom
            bar.set(strip.hit)
            bar.offset(origin[0].toFloat(), origin[1].toFloat())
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
            val start = at
            animator =
                ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = Motion.ms(if (open) Motion.REVEAL else CLOSE_MS)
                    interpolator = Carry.smooth
                    addUpdateListener {
                        apply(BatteryList.between(start, end, it.animatedValue as Float))
                        if (closing && at == 0f) dismiss()
                    }
                    start()
                }
        }

        private fun apply(to: Float) {
            at = to
            card.invalidateOutline()
            head.alpha = BatteryList.stripAlpha(at)
            scroll.alpha = BatteryList.linesAlpha(at)
            scrim.alpha = SCRIM_ALPHA * at
        }

        /** The strip's pill joined to the top edge at 0, the whole card at 1. */
        private fun clip(outline: Outline) {
            val size = card.layoutParams
            val radius = Space.PANEL_RADIUS * card.resources.displayMetrics.density
            BatteryList.box(from, size.width.toFloat(), size.height.toFloat(), radius, at, box)
            outline.setRoundRect(box[0].toInt(), box[1].toInt(), box[2].toInt(), box[3].toInt(), box[4])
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

private fun iconOf(
    context: Context,
    r: BatteryRow,
): Int =
    if (r.isPhone) {
        context.thisDeviceIcon()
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
