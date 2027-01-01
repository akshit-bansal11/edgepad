package me.akshitbansal.edgepad.screens

import android.app.AlertDialog
import android.content.res.Configuration
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import me.akshitbansal.edgepad.alwaysInCutout
import me.akshitbansal.edgepad.barsAndCutout
import me.akshitbansal.edgepad.navigationBar
import me.akshitbansal.edgepad.statusBarTop

/**
 * The top clearance [view] needs for the bars and the cutout. Every screen hides the bars, so upright the status bar
 * reports 0 and a waterdrop notch is not always reported as a cutout either: the bar's own height, hidden or not, is
 * kept. Sideways the cutout is a side inset and the bars are not under the content, so it is left as reported.
 */
internal fun barsTop(
    view: View,
    insets: WindowInsets,
): Int {
    val reported = insets.barsAndCutout().top
    if (view.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return reported
    // Before Android 11 the stable inset is the hidden-or-not height, but it reads 0 at a content view on
    // One UI (checked on a Galaxy S9), so the framework's own status bar height stands in there.
    val fallback = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) legacyStatusBarHeight(view) else 0
    return maxOf(reported, insets.statusBarTop(fallback))
}

private var legacyStatusBarHeightPx = -1
private var legacyStatusBarDensity = 0

/** The framework's status bar height in pixels, looked up once per density. */
@Suppress("DiscouragedApi", "InternalInsetResource")
private fun legacyStatusBarHeight(view: View): Int {
    val resources = view.resources
    if (legacyStatusBarHeightPx < 0 || legacyStatusBarDensity != resources.displayMetrics.densityDpi) {
        legacyStatusBarDensity = resources.displayMetrics.densityDpi
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        legacyStatusBarHeightPx = if (id > 0) resources.getDimensionPixelSize(id) else 0
    }
    return legacyStatusBarHeightPx
}

/**
 * The trackpad surface keeps the navigation bar (Settings > Trackpad). Set by the activity with the screen, so the
 * dialogs over it and a return of focus keep the bar too.
 */
internal var keepNavigationBar = false

/**
 * Hides the status and navigation bars on this window; an edge swipe shows them for a moment. A dialog is a window
 * of its own and brings the bars back unless it hides them too, so every dialog goes through [openOver]. With
 * [keepNavigationBar] only the status bar goes.
 */
fun Window.hideBars() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        // Through decorView, which builds the decor first: a dialog before show() has none yet, and
        // Window.insetsController then throws instead of returning null. The decor's controller holds
        // the request until the window is attached.
        decorView.windowInsetsController?.let {
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (keepNavigationBar) {
                it.hide(WindowInsets.Type.statusBars())
                it.show(WindowInsets.Type.navigationBars())
            } else {
                it.hide(WindowInsets.Type.systemBars())
            }
        }
    } else {
        // Android 10's way: the same three flags, kept alongside the light-bar ones the appearance sets. No
        // layout-stable flag: with it the window insets keep the hidden bars at full size, where Android 11
        // reports 0 for a hidden bar, and pages padded by the bars kept a blank band where a bar would be.
        @Suppress("DEPRECATION")
        val hidden =
            decorView.systemUiVisibility or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        // The flags add up on the window, so the one that hides navigation is taken off again where the bar stays.
        @Suppress("DEPRECATION")
        decorView.systemUiVisibility =
            if (keepNavigationBar) {
                hidden and View.SYSTEM_UI_FLAG_HIDE_NAVIGATION.inv()
            } else {
                hidden or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            }
    }
}

/**
 * Keeps all of [view] clear of the navigation bar while [on], and gives it the whole window back when not. Upright the
 * bar is at the bottom; sideways it is at a side, or at the bottom with gesture navigation.
 */
internal fun padForNavigationBar(
    view: View,
    on: Boolean,
) {
    if (on) {
        view.setOnApplyWindowInsetsListener { v, insets ->
            val bar = insets.navigationBar()
            v.setPadding(bar.left, 0, bar.right, bar.bottom)
            insets
        }
    } else {
        view.setOnApplyWindowInsetsListener(null)
        view.setPadding(0, 0, 0, 0)
    }
    view.requestApplyInsets()
}

/**
 * Lets this window draw under the camera cutout on every edge: with the bars hidden, the default letterboxes a
 * landscape cutout side with a black strip. Pages and editors pad themselves clear of it ([Ui.page], [Ui.padToBars]);
 * the control surface draws under it. Activities only; a dialog stays inside the safe area.
 */
fun Window.fillCutout() {
    // Edge-to-edge is only automatic on Android 15 and newer. Before that the decor fits the window to the bars
    // itself and hands the views insets with the cutout consumed, so pages read 0 and their titles sat under a
    // Galaxy M42's notch on Android 13.
    // NOTE: deprecated only because Android 15 ignores it; there is no platform replacement for 12 to 14.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM
    ) {
        @Suppress("DEPRECATION")
        setDecorFitsSystemWindows(false)
    } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        // Android 10: the pre-30 way to draw under the bars, kept alongside the light-bar flags. No
        // layout-stable flag, for the reason hideBars gives.
        @Suppress("DEPRECATION")
        decorView.systemUiVisibility =
            decorView.systemUiVisibility or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }
    attributes =
        attributes.apply {
            layoutInDisplayCutoutMode = alwaysInCutout
        }
}

/** The share of the screen's height left clear above and below a dialog sideways. */
private const val DIALOG_MARGIN = 0.06f

/**
 * Shows the dialog, and closes it if [owner] leaves the window first. Left to itself a dialog outlives the
 * page that opened it: a rotation or a theme change rebuilds the activity underneath, and the window the
 * dialog still holds leaks. Nothing it asked about is on screen any more by then, so closing it loses nothing.
 */
fun AlertDialog.Builder.showOver(owner: View) {
    openOver(owner)
}

/** As [showOver], for a caller that shapes the dialog's window once it is up. Not [grow] fades it in where it is. */
@Suppress("DEPRECATION")
fun AlertDialog.Builder.openOver(
    owner: View,
    grow: Boolean = true,
    reveal: Boolean = true,
): AlertDialog {
    val dialog = create()
    // The platform's own entrance is swapped for the carry from the tapped control (UX-32).
    dialog.window?.setWindowAnimations(0)
    dialog.window?.hideBars()
    dialog.show()
    dialog.window?.let { window ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            // On Android 10 the dialog window does not resize or pan for the keyboard (checked on a Galaxy S9:
            // a bottom field and its buttons stayed behind the keys), so resize it instead; the keyboard then
            // sits below the box rather than over it. From Android 11 the default handling already clears it
            // (checked on a Redmi Note 8 Pro). Set after show(): the mode set before it is overwritten by
            // the dialog's own window attributes.
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            // One UI goes further and anchors the box to the bottom of the screen, where the keyboard then
            // covers it (checked on a Galaxy S9: the mode above is in the window's attributes, the frame
            // unmoved, and no IME inset ever reaches the dialog). Centring it, as stock Android 10 and
            // Android 11 do, leaves a typing box clear of the keys.
            window.setGravity(android.view.Gravity.CENTER)
        }
        // Sideways a tall dialog (the language list) ran edge to edge, its title and Cancel against the screen's edges:
        // an inset in its background leaves a margin above and below that the content is padded by.
        val metrics = owner.resources.displayMetrics
        val frame = window.decorView.background
        if (frame != null && metrics.widthPixels > metrics.heightPixels) {
            val margin = (metrics.heightPixels * DIALOG_MARGIN).toInt()
            window.setBackgroundDrawable(InsetDrawable(frame, 0, margin, 0, margin))
        }
        // Not [reveal]: the caller brings the window in itself.
        if (reveal) Carry.reveal(window, owner, grow)
    }
    val closer =
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit

            override fun onViewDetachedFromWindow(v: View) = dialog.dismiss()
        }
    owner.addOnAttachStateChangeListener(closer)
    dialog.setOnDismissListener { owner.removeOnAttachStateChangeListener(closer) }
    return dialog
}
