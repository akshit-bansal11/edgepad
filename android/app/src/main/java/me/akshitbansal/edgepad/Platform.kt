package me.akshitbansal.edgepad

import android.content.Context
import android.content.res.Configuration
import android.graphics.Insets
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import java.util.WeakHashMap

// The few places where Android 10 (minSdk 29) has no API that Android 11, 12 or 13 added. Each one keeps the
// newer call behind its version check and does the older equivalent below it; nothing here suppresses a NewApi.

/**
 * [View.setStateDescription] is Android 11. Android 10 has no state description, so the words are kept here
 * and appended to the node's description by [StateDescriptionDelegate], which leaves the view's own
 * content description (its label) alone.
 */
var View.stateDescriptionCompat: CharSequence?
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) stateDescription else stateDescriptions[this]
    set(value) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            stateDescription = value
        } else {
            stateDescriptions[this] = value
            if (accessibilityDelegate !is StateDescriptionDelegate) {
                accessibilityDelegate = StateDescriptionDelegate(accessibilityDelegate)
            }
        }
    }

private val stateDescriptions = WeakHashMap<View, CharSequence?>()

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

/** As [accessibilityNodeInfo], for a virtual child of [host]. */
@Suppress("DEPRECATION")
fun accessibilityNodeInfo(
    host: View,
    virtualViewId: Int,
): AccessibilityNodeInfo =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        AccessibilityNodeInfo(host, virtualViewId)
    } else {
        AccessibilityNodeInfo.obtain(host, virtualViewId)
    }

/** [HapticFeedbackConstants.CONFIRM] is Android 11; a long press is the closest buzz older Androids have. */
val hapticConfirm: Int
    get() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }

/** As [hapticConfirm], for [HapticFeedbackConstants.REJECT]. */
val hapticReject: Int
    get() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }

/**
 * The system bars and the display cutout together: by type from Android 11, and on Android 10 from the whole
 * window's insets, which is all the platform reports. [WindowInsets.Type] does not exist on 10.
 */
fun WindowInsets.barsAndCutout(): Insets =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
    } else {
        legacyBarsAndCutout(this)
    }

@Suppress("DEPRECATION")
private fun legacyBarsAndCutout(insets: WindowInsets): Insets =
    Insets.of(
        maxOf(insets.systemWindowInsetLeft, insets.displayCutout?.safeInsetLeft ?: 0),
        maxOf(insets.systemWindowInsetTop, insets.displayCutout?.safeInsetTop ?: 0),
        maxOf(insets.systemWindowInsetRight, insets.displayCutout?.safeInsetRight ?: 0),
        maxOf(insets.systemWindowInsetBottom, insets.displayCutout?.safeInsetBottom ?: 0),
    )

/** The keyboard's height; on Android 10 the window's bottom inset already includes it. */
fun WindowInsets.imeBottom(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) getInsets(WindowInsets.Type.ime()).bottom else 0

/** The status bar's height, hidden or not; Android 10 keeps the layout stable, so its inset stays. */
fun WindowInsets.statusBarTop(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
    } else {
        legacyStatusBarTop(this)
    }

@Suppress("DEPRECATION")
private fun legacyStatusBarTop(insets: WindowInsets): Int =
    maxOf(insets.systemWindowInsetTop, insets.displayCutout?.safeInsetTop ?: 0)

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

/** Light or dark system bar icons on Android 10, where [WindowInsetsController] does not exist yet. */
@Suppress("DEPRECATION")
fun Window.setLegacyBarAppearance(dark: Boolean) {
    val light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    decorView.systemUiVisibility =
        if (dark) decorView.systemUiVisibility and light.inv() else decorView.systemUiVisibility or light
}

/**
 * Before Android 12 there is no per-app night mode ([android.app.UiModeManager.setApplicationNightMode] is
 * 31), so the stored Theme choice is applied to the activity's own resources as a configuration override
 * instead. The system applies it itself from 12, where this hands the context back untouched.
 */
fun Context.withAppTheme(): Context {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return this
    val night =
        when (Settings(this).theme) {
            Settings.Theme.DARK -> Configuration.UI_MODE_NIGHT_YES
            Settings.Theme.LIGHT -> Configuration.UI_MODE_NIGHT_NO
            else -> return this
        }
    val config = Configuration(resources.configuration)
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
    return createConfigurationContext(config)
}
