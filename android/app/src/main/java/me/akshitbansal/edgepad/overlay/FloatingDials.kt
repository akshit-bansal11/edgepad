package me.akshitbansal.edgepad.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import me.akshitbansal.edgepad.ALPHA_SHIFT
import me.akshitbansal.edgepad.CornerPosition
import me.akshitbansal.edgepad.DIM_ALPHA
import me.akshitbansal.edgepad.Palette
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.RGB_MASK
import me.akshitbansal.edgepad.Settings
import me.akshitbansal.edgepad.Sounds
import me.akshitbansal.edgepad.alwaysInCutout
import me.akshitbansal.edgepad.buzz
import me.akshitbansal.edgepad.cornerRadius
import me.akshitbansal.edgepad.link.LaptopState
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.readsOn
import me.akshitbansal.edgepad.surface.DeviceSwitch
import me.akshitbansal.edgepad.surface.Dial
import me.akshitbansal.edgepad.surface.DialHit
import me.akshitbansal.edgepad.surface.DialKind
import me.akshitbansal.edgepad.surface.DialSpan
import me.akshitbansal.edgepad.surface.Perimeter
import me.akshitbansal.edgepad.surface.PlacedDial
import me.akshitbansal.edgepad.surface.RulerGeometry
import me.akshitbansal.edgepad.surface.RulerPainter
import me.akshitbansal.edgepad.surface.dialSign
import me.akshitbansal.edgepad.windowBounds
import me.akshitbansal.edgepad.windowInsetsOrNull
import me.akshitbansal.edgepad.withAppLook
import kotlin.math.roundToInt
import android.provider.Settings as SystemSettings

/**
 * The corner dials drawn over other apps, one small window each (see [DialWindow]). Nothing exists until
 * [show] runs and nothing is left after [hide]: no window, no listener, no timer. [show] does nothing without
 * the permission to draw over other apps, which is asked for elsewhere, from a tap.
 */
class FloatingDials(
    context: Context,
    private val settings: Settings,
    private val state: LaptopState,
    private val send: (Frame) -> Unit,
) {
    private val app = context.applicationContext
    private val windowManager = checkNotNull(app.getSystemService(WindowManager::class.java))
    private val density = app.resources.displayMetrics.density
    private val windows = ArrayList<DialWindow>()
    private val dials = ArrayList<Dial>()
    private var shownSpecs: List<PlacedDial> = emptyList()
    private var shownWidth = 0
    private var shownHeight = 0
    private var shownScale = 1f
    private var shownColors = IntArray(0)
    private val rebuild = Runnable { show() }
    private val muteText = app.getString(R.string.surface_mute)
    private val unknownText = app.getString(R.string.surface_unknown)

    val isShown: Boolean get() = windows.isNotEmpty()

    /** Puts the windows up, or lays them out again when the dials or the screen changed since. */
    fun show() {
        if (!SystemSettings.canDrawOverlays(app)) return
        val bounds = windowManager.windowBounds()
        val width = bounds.width()
        val height = bounds.height()
        val specs = settings.placedDials()
        val fontScale = app.resources.configuration.fontScale
        val colors = colors()
        // The colours are part of "the same": a theme change must rebuild the windows, not keep the old ink.
        val same =
            specs == shownSpecs && width == shownWidth && height == shownHeight && fontScale == shownScale &&
                colors.contentEquals(shownColors)
        if (isShown && same) return
        hide()
        if (specs.isEmpty() || width <= 0 || height <= 0) return
        shownSpecs = specs
        shownWidth = width
        shownHeight = height
        shownScale = fontScale
        shownColors = colors
        val insets = windowManager.windowInsetsOrNull()
        var corner = 0
        if (insets != null) for (position in CORNER_POSITIONS) corner = maxOf(corner, insets.cornerRadius(position))
        val perimeter = Perimeter(width.toFloat(), height.toFloat(), RulerGeometry.bend(corner.toFloat(), density))
        val painter = RulerPainter(app.resources.displayMetrics, settings.dialLength, settings.dialHeight)
        for (spec in specs) dials.add(build(spec))
        val half = painter.halfLengthDp * density
        val centres = FloatArray(dials.size)
        for (i in dials.indices) {
            val dial = dials[i]
            centres[i] =
                if (dial.slot == Dial.WHOLE) {
                    perimeter.lengthAt(dial.corner.toFloat())
                } else {
                    perimeter.lengthAtSlot(dial.slot, half / 2f)
                }
        }
        val after = FloatArray(dials.size)
        val before = FloatArray(dials.size)
        DialSpan.compute(centres, half, perimeter.length, FloatArray(0), DIAL_GAP_DP * density, after, before)
        applyState()
        val heights = dials.map { settings.dialHeightOf(it.corner, it.slot) }
        // The window is the whole band, so only along the edge does the margin make it grow. It draws as before.
        val areas =
            heights.map {
                val thickness = RulerGeometry.indicatorEnd(it, armed = false) * density
                DialHit.Area(Float.MAX_VALUE, DialHit.wide(thickness, density).slack)
            }
        val pick = picker(perimeter, centres, areas)
        for (i in dials.indices) {
            val depth = (RulerGeometry.reach(heights[i]) + labelRoomDp(fontScale)) * density
            val slack = areas[i].slack
            val bounds = DialBounds.of(perimeter, centres[i], before[i] + slack, after[i] + slack, depth)
            dials[i].sign = dialSign(settings, perimeter, dials[i].kind, centres[i])
            val window = DialWindow(app)
            window.onTurned = rebuild
            window.pick = pick
            window.bind(dials[i], perimeter, painter, centres[i], before[i], after[i], bounds, colors, ::valueText)
            window.markHeight = heights[i]
            if (!add(window, bounds)) {
                hide()
                return
            }
        }
    }

    private fun picker(
        perimeter: Perimeter,
        centres: FloatArray,
        areas: List<DialHit.Area>,
    ): (Float, Float) -> DialWindow? {
        val hit = FloatArray(2)
        return { x, y ->
            perimeter.project(x, y, hit)
            val found =
                DialHit.pick(perimeter, hit[0], hit[1], centres, areas) { i, clockwise ->
                    windows[i].reach(clockwise)
                }
            windows.getOrNull(found)
        }
    }

    /** Takes every window down and lets go of the dials. */
    fun hide() {
        // First, so that a slide going on lets go of the Ctrl or Alt it holds on the laptop.
        for (dial in dials) dial.cancel()
        for (window in windows) {
            window.onTurned = null
            window.pick = null
            try {
                windowManager.removeView(window)
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "dial window was already gone", e)
            }
        }
        windows.clear()
        dials.clear()
        shownSpecs = emptyList()
    }

    /** The laptop reported something new; [state] already holds it. Draws only while shown. */
    fun stateChanged() {
        if (!isShown) return
        applyState()
        for (window in windows) window.sync(true)
    }

    private fun add(
        window: DialWindow,
        bounds: DialBounds,
    ): Boolean {
        val params =
            WindowManager
                .LayoutParams(
                    bounds.width,
                    bounds.height,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = bounds.left
                    y = bounds.top
                    layoutInDisplayCutoutMode = alwaysInCutout
                }
        return try {
            windowManager.addView(window, params)
            windows.add(window)
            true
        } catch (e: RuntimeException) {
            // The permission was withdrawn between the check and the add, or the system refused the window.
            Log.w(TAG, "dial window refused", e)
            false
        }
    }

    private fun build(spec: PlacedDial): Dial =
        spec.kind.dial(
            spec.corner,
            app.getString(spec.kind.shortRes),
            Dial.BASE_UNITS_PER_DP * settings.sensitivityOf(spec.kind),
            settings.snap,
            send,
            ::dialStep,
            spec.slot,
            DeviceSwitch.None,
        )

    private fun haptic() {
        if (settings.haptics) windows.firstOrNull()?.buzz(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** A dial step: the haptic tick, and the sound tick when sounds are on. */
    private fun dialStep() {
        haptic()
        Sounds.tick(app)
    }

    private fun applyState() {
        for (dial in dials) {
            if (dial.kind == DialKind.REFRESH) {
                dial.maxLevel = (state.refreshRates.size - 1).coerceAtLeast(0).toFloat()
            }
            val control = dial.control ?: continue
            state.level(control)?.let { dial.fromLaptop(it, state.flag(control)) }
        }
    }

    private fun colors(): IntArray {
        // Through withAppLook: the application context carries the system's night mode, while the app's
        // Light/Dark choice lives on the activity as a configuration override (see Platform.kt). From
        // Android 12 setApplicationNightMode covers the process and withAppLook hands the context back.
        val palette = Palette.of(app.withAppLook())
        // The chosen colour only where it reads on the card behind the rulers.
        val chosen = settings.controlColor?.takeIf { readsOn(it, intArrayOf(palette.card)) }
        val ink = chosen ?: palette.ink
        val accent = chosen ?: palette.accent
        return intArrayOf(ink, accent, ink and RGB_MASK or DIM_ALPHA, palette.card and RGB_MASK or BAND_ALPHA)
    }

    private fun valueText(dial: Dial): String =
        when (dial.kind) {
            DialKind.VOLUME -> {
                when {
                    !dial.known -> unknownText
                    dial.flag -> muteText
                    else -> dial.value.toString()
                }
            }

            DialKind.BRIGHTNESS -> {
                if (dial.known) dial.value.toString() else unknownText
            }

            DialKind.REFRESH -> {
                val rate = if (dial.known) state.refreshRates.getOrNull(dial.value) else null
                if (rate != null) app.getString(R.string.dial_refresh_value, rate) else unknownText
            }

            DialKind.MEDIA -> {
                if (dial.known) "${(dial.level / Dial.MAX_LEVEL * PERCENT).roundToInt()}%" else unknownText
            }

            DialKind.ZOOM -> {
                if (dial.steps > 0) "+${dial.steps}" else dial.steps.toString()
            }

            else -> {
                ""
            }
        }

    private companion object {
        const val TAG = "FloatingDials"
        const val DIAL_GAP_DP = 16f
        const val PERCENT = 100

        /** The band behind a ruler is the card colour at E6, so what is under the window barely shows through. */
        const val BAND_ALPHA = 0xE6 shl ALPHA_SHIFT

        val CORNER_POSITIONS =
            intArrayOf(
                CornerPosition.TOP_LEFT,
                CornerPosition.TOP_RIGHT,
                CornerPosition.BOTTOM_RIGHT,
                CornerPosition.BOTTOM_LEFT,
            )
    }
}

/** Below the longest mark, the room the label and number need inside the corner, at the default font size. */
private const val LABEL_ROOM_DP = 96f

/** The largest font scale the label room follows; past it the label is cut rather than the window grown. */
private const val MAX_FONT_SCALE = 2f

/** The room under the longest mark for the label and number, grown with the font scale up to [MAX_FONT_SCALE]. */
internal fun labelRoomDp(fontScale: Float): Float = LABEL_ROOM_DP * fontScale.coerceIn(1f, MAX_FONT_SCALE)
