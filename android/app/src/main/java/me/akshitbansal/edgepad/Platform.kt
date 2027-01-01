package me.akshitbansal.edgepad

import android.app.PendingIntent
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaCodecInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.util.DisplayMetrics
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import me.akshitbansal.edgepad.link.PhoneStatsFormat
import me.akshitbansal.edgepad.link.ThermalLevel
import java.util.WeakHashMap

// The few places where Android 9 (minSdk 28) has no API that a later Android added. Each one keeps the
// newer call behind its version check and does the older equivalent below it; nothing here suppresses a NewApi.

/**
 * [View.setStateDescription] is Android 11. Android 10 has no state description, so the words are kept here
 * and appended to the node's description by [StateDescriptionDelegate], which leaves the view's own
 * content description (its label) alone.
 */
var View.stateDescriptionCompat: CharSequence?
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) stateDescription else stateDescriptions[this]

    @Suppress("DEPRECATION")
    set(value) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            stateDescription = value
        } else {
            // Announced as it changes: from Android 11 the platform sends a content-change event TalkBack
            // reads out, and the move and refusal messages (DeckPage, ShapeDrawScreen) rely on being spoken.
            // Writing only to the map left every change on Android 10 silent.
            val changed = stateDescriptions[this] != value
            stateDescriptions[this] = value
            val current = currentDelegate()
            if (current !is StateDescriptionDelegate) useDelegate(StateDescriptionDelegate(current))
            if (changed && value != null) announceForAccessibility(value)
        }
    }

private val stateDescriptions = WeakHashMap<View, CharSequence?>()

/** Sets [delegate], remembering it on Android 9, which cannot be asked for it ([View.getAccessibilityDelegate]). */
fun View.useDelegate(delegate: View.AccessibilityDelegate) {
    accessibilityDelegate = delegate
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) setTag(R.id.accessibility_delegate, delegate)
}

private fun View.currentDelegate(): View.AccessibilityDelegate? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        accessibilityDelegate
    } else {
        getTag(R.id.accessibility_delegate) as? View.AccessibilityDelegate
    }

private class StateDescriptionDelegate(
    private val wrapped: View.AccessibilityDelegate?,
) : View.AccessibilityDelegate() {
    override fun onInitializeAccessibilityNodeInfo(
        host: View,
        info: AccessibilityNodeInfo,
    ) {
        if (wrapped !=
            null
        ) {
            wrapped.onInitializeAccessibilityNodeInfo(host, info)
        } else {
            super.onInitializeAccessibilityNodeInfo(host, info)
        }
        val state = stateDescriptions[host] ?: return
        info.contentDescription = listOfNotNull(info.contentDescription, state).joinToString(", ")
    }

    // Every other hook forwards to the wrapped delegate as well: wrapping only the node-info hook left
    // TalkBack's actions falling through to this class's base implementation on Android 10, so Move earlier,
    // Move later and Close on a macro tile (Deck) and Expand/Collapse on the Data uses headers did nothing.
    override fun performAccessibilityAction(
        host: View,
        action: Int,
        arguments: Bundle?,
    ): Boolean =
        wrapped?.performAccessibilityAction(host, action, arguments)
            ?: super.performAccessibilityAction(host, action, arguments)

    override fun sendAccessibilityEvent(
        host: View,
        eventType: Int,
    ) {
        if (wrapped != null) {
            wrapped.sendAccessibilityEvent(host, eventType)
        } else {
            super.sendAccessibilityEvent(host, eventType)
        }
    }

    override fun sendAccessibilityEventUnchecked(
        host: View,
        event: AccessibilityEvent,
    ) {
        if (wrapped != null) {
            wrapped.sendAccessibilityEventUnchecked(host, event)
        } else {
            super.sendAccessibilityEventUnchecked(host, event)
        }
    }

    override fun getAccessibilityNodeProvider(host: View): AccessibilityNodeProvider? =
        wrapped?.getAccessibilityNodeProvider(host) ?: super.getAccessibilityNodeProvider(host)

    override fun onInitializeAccessibilityEvent(
        host: View,
        event: AccessibilityEvent,
    ) {
        if (wrapped != null) {
            wrapped.onInitializeAccessibilityEvent(host, event)
        } else {
            super.onInitializeAccessibilityEvent(host, event)
        }
    }

    override fun onPopulateAccessibilityEvent(
        host: View,
        event: AccessibilityEvent,
    ) {
        if (wrapped != null) {
            wrapped.onPopulateAccessibilityEvent(host, event)
        } else {
            super.onPopulateAccessibilityEvent(host, event)
        }
    }

    override fun onRequestSendAccessibilityEvent(
        group: android.view.ViewGroup,
        host: View,
        event: AccessibilityEvent,
    ): Boolean =
        wrapped?.onRequestSendAccessibilityEvent(group, host, event)
            ?: super.onRequestSendAccessibilityEvent(group, host, event)
}

/** [AccessibilityNodeInfo.setStateDescription] is Android 11; on 10 the state joins the node's description. */
fun AccessibilityNodeInfo.setStateDescriptionCompat(text: CharSequence?) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        stateDescription = text
    } else if (text != null) {
        contentDescription = listOfNotNull(contentDescription, text).joinToString(", ")
    }
}

/** The [AccessibilityNodeInfo] constructors are Android 11; [AccessibilityNodeInfo.obtain] is the older way. */
@Suppress("DEPRECATION")
fun accessibilityNodeInfo(host: View): AccessibilityNodeInfo =
    if (Build.VERSION.SDK_INT >=
        Build.VERSION_CODES.R
    ) {
        AccessibilityNodeInfo(host)
    } else {
        AccessibilityNodeInfo.obtain(host)
    }

/**
 * As [accessibilityNodeInfo], for a virtual child of [host]. A new node is not enabled, focusable or named for its
 * package until told, and TalkBack reads a disabled one as "disabled", so every virtual control (keyboard keys,
 * gamepad buttons, layout editor pieces) was out of reach until these were set here. Its bounds, visibility and
 * TalkBack focus come from [NodeFocus.describe].
 */
@Suppress("DEPRECATION")
fun accessibilityNodeInfo(
    host: View,
    virtualViewId: Int,
): AccessibilityNodeInfo {
    val node =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            AccessibilityNodeInfo(host, virtualViewId)
        } else {
            AccessibilityNodeInfo.obtain(host, virtualViewId)
        }
    node.isEnabled = true
    node.isFocusable = true
    node.packageName = host.context.packageName
    return node
}

/**
 * What androidx's ExploreByTouchHelper does for a hand-built provider: remembers which virtual node TalkBack has
 * focused, offers the matching focus or clear action, answers it, and calls a node visible only when its bounds
 * meet the part of [host] on screen. Only the accessibility service's queries reach it, never a draw or touch path.
 */
internal class NodeFocus(
    private val host: View,
) {
    private var focused = View.NO_ID
    private val origin = IntArray(2)
    private val visible = Rect()
    private val box = Rect()

    /** Puts [node] at the given bounds, in the view's own pixels, and sets its visibility and focus state. */
    fun describe(
        node: AccessibilityNodeInfo,
        virtualViewId: Int,
        bounds: RectF,
    ) {
        host.getLocationOnScreen(origin)
        box.set(
            origin[0] + bounds.left.toInt(),
            origin[1] + bounds.top.toInt(),
            origin[0] + bounds.right.toInt(),
            origin[1] + bounds.bottom.toInt(),
        )
        node.setBoundsInScreen(box)
        val onScreen = host.getLocalVisibleRect(visible)
        visible.offset(origin[0], origin[1])
        node.isVisibleToUser = onScreen && visible.intersect(box)
        val has = virtualViewId == focused
        node.isAccessibilityFocused = has
        node.addAction(
            if (has) {
                AccessibilityNodeInfo.AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS
            } else {
                AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS
            },
        )
    }

    /** True when [action] is a focus action for [virtualViewId] and was taken; false for anything else. */
    fun perform(
        virtualViewId: Int,
        action: Int,
    ): Boolean {
        val gain = action == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS
        if (!gain && action != AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS) return false
        if (gain == (focused == virtualViewId)) return false
        focused = if (gain) virtualViewId else View.NO_ID
        host.invalidate()
        @Suppress("DEPRECATION")
        val event =
            AccessibilityEvent.obtain(
                if (gain) {
                    AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED
                } else {
                    AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED
                },
            )
        event.setSource(host, virtualViewId)
        event.packageName = host.context.packageName
        host.parent?.requestSendAccessibilityEvent(host, event)
        return true
    }
}

/** [HapticFeedbackConstants.CONFIRM] is Android 11; a long press is the closest buzz older Androids have. */
val hapticConfirm: Int
    get() = fromAndroid11 { HapticFeedbackConstants.CONFIRM }

/** As [hapticConfirm], for [HapticFeedbackConstants.REJECT]. */
val hapticReject: Int
    get() = fromAndroid11 { HapticFeedbackConstants.REJECT }

private fun fromAndroid11(haptic: () -> Int): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) haptic() else HapticFeedbackConstants.LONG_PRESS

/**
 * The system bars and the display cutout together: by type from Android 11, and on Android 10 from the whole
 * window's insets, which is all the platform reports. [WindowInsets.Type] does not exist on 10. These are the
 * insets as they stand, 0 for a bar immersive mode hides, matching the typed call; the pre-30 windows set no
 * layout-stable flag (see hideBars), without which Android 10 would keep reporting the bars at full size.
 */
fun WindowInsets.barsAndCutout(): Rect =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bars = getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        Rect(bars.left, bars.top, bars.right, bars.bottom)
    } else {
        legacyBarsAndCutout(this)
    }

@Suppress("DEPRECATION")
private fun legacyBarsAndCutout(insets: WindowInsets): Rect =
    Rect(
        maxOf(insets.systemWindowInsetLeft, insets.displayCutout?.safeInsetLeft ?: 0),
        maxOf(insets.systemWindowInsetTop, insets.displayCutout?.safeInsetTop ?: 0),
        maxOf(insets.systemWindowInsetRight, insets.displayCutout?.safeInsetRight ?: 0),
        maxOf(insets.systemWindowInsetBottom, insets.displayCutout?.safeInsetBottom ?: 0),
    )

/** The navigation bar's room alone, as it stands: 0 while it is hidden. */
fun WindowInsets.navigationBar(): Rect =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bar = getInsets(WindowInsets.Type.navigationBars())
        Rect(bar.left, bar.top, bar.right, bar.bottom)
    } else {
        legacyNavigationBar(this)
    }

@Suppress("DEPRECATION")
private fun legacyNavigationBar(insets: WindowInsets): Rect =
    Rect(insets.systemWindowInsetLeft, 0, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)

/** The keyboard's height from Android 11; before that the insets carry no IME type, so this reads 0. */
fun WindowInsets.imeBottom(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) getInsets(WindowInsets.Type.ime()).bottom else 0

/**
 * The keyboard's height on Android 10, where the window does not resize for it: no windowSoftInputMode is
 * declared, and the immersive full-screen flags hold the window at full size, so the bottom inset stays at
 * the navigation bar's and a bottom field stays behind the keys (checked on a Galaxy S9, Android 10: the
 * inset did not grow when the keyboard opened). The height is what the visible display frame has lost from
 * the bottom of this view. When a window does resize, the visible frame ends at this view's bottom and this
 * reads 0, while the bottom inset already includes the keyboard, so callers take the larger of the two.
 */
fun View.legacyImeBottom(): Int {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return 0
    val visible = Rect()
    getWindowVisibleDisplayFrame(visible)
    return maxOf(0, height - visible.bottom)
}

/**
 * The status bar's height, hidden or not: ignoring visibility from Android 11, the stable inset before it.
 * [fallbackTop] is a caller-supplied height for builds where the stable inset never reaches a content view
 * (on a Galaxy S9 it reads 0 at the page root even though the window manager reports the bar's height).
 */
fun WindowInsets.statusBarTop(fallbackTop: Int = 0): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
    } else {
        legacyStatusBarTop(this, fallbackTop)
    }

@Suppress("DEPRECATION")
private fun legacyStatusBarTop(
    insets: WindowInsets,
    fallbackTop: Int,
): Int = maxOf(insets.stableInsetTop, insets.displayCutout?.safeInsetTop ?: 0, fallbackTop)

/**
 * [WindowInsets.getRoundedCorner] is Android 12. Android 10 and 11 have no public corner radius, so the
 * callers get 0 and draw a square-cornered perimeter, which is the honest answer there.
 */
fun WindowInsets.cornerRadius(position: Int): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) getRoundedCorner(position)?.radius ?: 0 else 0

/** [android.view.RoundedCorner.POSITION_*]'s values, constants only from Android 12. */
object CornerPosition {
    const val TOP_LEFT = 0
    const val TOP_RIGHT = 1
    const val BOTTOM_RIGHT = 2
    const val BOTTOM_LEFT = 3
}

/** The window's bounds: Android 11's metrics, or on Android 10 the display's real size. */
fun WindowManager.windowBounds(): Rect =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        currentWindowMetrics.bounds
    } else {
        legacyDisplayBounds(this)
    }

@Suppress("DEPRECATION")
private fun legacyDisplayBounds(manager: WindowManager): Rect {
    val metrics = DisplayMetrics()
    manager.defaultDisplay.getRealMetrics(metrics)
    return Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
}

/** The window's insets, or null on Android 10, where no public call reports them for an overlay window. */
fun WindowManager.windowInsetsOrNull(): WindowInsets? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) currentWindowMetrics.windowInsets else null

/** [WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS] is Android 11; 10 has the short edges. */
val alwaysInCutout: Int
    get() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

/**
 * Hides the bars before Android 11, or only the status bar with [keepNavigation]. The flags are kept alongside the
 * light-bar ones the appearance sets. No layout-stable flag: with it the window insets keep the hidden bars at full
 * size, where Android 11 reports 0 for a hidden bar, and pages padded by the bars kept a blank band where a bar would
 * be. The flags add up on the window, so the one that hides navigation is taken off again where the bar stays.
 */
@Suppress("DEPRECATION")
fun Window.hideLegacyBars(keepNavigation: Boolean) {
    val hidden =
        decorView.systemUiVisibility or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    decorView.systemUiVisibility =
        if (keepNavigation) {
            hidden and View.SYSTEM_UI_FLAG_HIDE_NAVIGATION.inv()
        } else {
            hidden or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        }
}

/** Light or dark system bar icons on Android 10, where [WindowInsetsController] does not exist yet. */
@Suppress("DEPRECATION")
fun Window.setLegacyBarAppearance(dark: Boolean) {
    val light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    decorView.systemUiVisibility =
        if (dark) decorView.systemUiVisibility and light.inv() else decorView.systemUiVisibility or light
}

/**
 * The choices the system cannot keep for the app on this Android, as a configuration override on the activity's own
 * resources: the Theme before 12, which has no per-app night mode ([android.app.UiModeManager.setApplicationNightMode]
 * is 31), and the language before 13 ([AppLanguage]). With neither to apply, this context untouched.
 */
fun Context.withAppLook(): Context {
    val theme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) null else Settings(this).theme
    val themed =
        when (theme) {
            Settings.Theme.DARK -> withNight(true)
            Settings.Theme.LIGHT -> withNight(false)
            else -> null
        }
    if (AppLanguage.tag.isEmpty()) return themed ?: this
    // One override for both: a second one made over the first would not keep its night mode.
    if (themed == null || themed === this) return createConfigurationContext(AppLanguage.override())
    val config = Configuration(themed.resources.configuration)
    AppLanguage.apply(config)
    return createConfigurationContext(config)
}

/**
 * Whether the phone itself is dark, for what sits on its home screen. From 12 the app's Light or Dark choice covers the
 * whole process, so the system is asked; on a schedule it does not say which it is showing, and this context's is used.
 */
fun Context.phoneIsDark(): Boolean {
    val own =
        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return own
    val chosen = Settings(this).theme
    if (chosen != Settings.Theme.DARK && chosen != Settings.Theme.LIGHT) return own
    return when (getSystemService(UiModeManager::class.java)?.nightMode) {
        UiModeManager.MODE_NIGHT_YES -> true
        UiModeManager.MODE_NIGHT_NO -> false
        else -> own
    }
}

/** This context with its night mode set to [dark]; itself when it already is, so the common case costs nothing. */
fun Context.withNight(dark: Boolean): Context {
    val night = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    val config = Configuration(resources.configuration)
    if ((config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == night) return this
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
    return createConfigurationContext(config)
}

/** Keeps Wi-Fi from dozing: low latency from Android 10, and on 9 its closest, the high performance lock. */
@Suppress("DEPRECATION")
val wifiAwakeMode: Int
    get() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }

/** Keeps the system's swipes off [rects]. Android 9 has no gesture navigation, so there is nothing to keep off. */
fun View.excludeSystemGestures(rects: List<Rect>) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) systemGestureExclusionRects = rects
}

/** Whether the phone is warm enough to go easy: its own word, and on Android 9 the battery's temperature. */
val Context.isWarm: Boolean
    get() {
        val level =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                getSystemService(PowerManager::class.java)?.let { PhoneStatsFormat.thermalOf(it.currentThermalStatus) }
            } else {
                // The sticky intent: nothing is registered by asking for it.
                registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(PhoneStatsFormat::thermalOf)
            }
        return level != null && level != ThermalLevel.UNKNOWN && level >= ThermalLevel.MODERATE
    }

/** [MediaCodecInfo.isHardwareAccelerated] is Android 10; before it Android's own software codecs go by these names. */
val MediaCodecInfo.inHardware: Boolean
    get() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            isHardwareAccelerated
        } else {
            !name.startsWith("OMX.google.") && !name.startsWith("c2.android.")
        }

/** A tap that opens the app: the link's notice and the home-screen widgets share it. */
fun openAppIntent(context: Context): PendingIntent =
    PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

/** Set on the intent that opens Edgepad at the "Control from the laptop" switch. */
const val EXTRA_OPEN_CONTROL = "me.akshitbansal.edgepad.OPEN_CONTROL"

/** Set on the intent that opens Android's "Modify system settings" page for Edgepad, through Edgepad. */
const val EXTRA_OPEN_BRIGHTNESS = "me.akshitbansal.edgepad.OPEN_BRIGHTNESS"

// Through Edgepad rather than straight to Android, so the laptop's touches are shut off on that page.
fun openBrightnessIntent(context: Context): PendingIntent =
    PendingIntent.getActivity(
        context,
        2,
        Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_BRIGHTNESS, true),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

// Its own request code: extras alone do not tell two PendingIntents apart.
fun openControlIntent(context: Context): PendingIntent =
    PendingIntent.getActivity(
        context,
        1,
        Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_CONTROL, true),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
