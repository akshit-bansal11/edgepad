package me.akshitbansal.edgepad.screens

import android.app.AlertDialog
import android.content.res.Configuration
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import me.akshitbansal.edgepad.alwaysInCutout
import me.akshitbansal.edgepad.barsAndCutout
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
    return maxOf(reported, insets.statusBarTop())
}

/**
 * Hides the status and navigation bars on this window; an edge swipe shows them for a moment. A dialog is a window
 * of its own and brings the bars back unless it hides them too, so every dialog goes through [openOver].
 */
fun Window.hideBars() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        // Through decorView, which builds the decor first: a dialog before show() has none yet, and
        // Window.insetsController then throws instead of returning null. The decor's controller holds
        // the request until the window is attached.
        decorView.windowInsetsController?.let {
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(WindowInsets.Type.systemBars())
        }
    } else {
        // Android 10's way: the same three flags, kept alongside the light-bar ones the appearance sets.
        @Suppress("DEPRECATION")
        decorView.systemUiVisibility =
            decorView.systemUiVisibility or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }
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
        // Android 10: the pre-30 way to draw under the bars, kept alongside the light-bar flags.
        @Suppress("DEPRECATION")
        decorView.systemUiVisibility =
            decorView.systemUiVisibility or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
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

/** As [showOver], for a caller that shapes the dialog's window once it is up. */
fun AlertDialog.Builder.openOver(owner: View): AlertDialog {
    val dialog = create()
    // The platform's own entrance is swapped for the carry from the tapped control (UX-32).
    dialog.window?.setWindowAnimations(0)
    dialog.window?.hideBars()
    dialog.show()
    dialog.window?.let { window ->
        // Sideways a tall dialog (the language list) ran edge to edge, its title and Cancel against the screen's edges:
        // an inset in its background leaves a margin above and below that the content is padded by.
        val metrics = owner.resources.displayMetrics
        val frame = window.decorView.background
        if (frame != null && metrics.widthPixels > metrics.heightPixels) {
            val margin = (metrics.heightPixels * DIALOG_MARGIN).toInt()
            window.setBackgroundDrawable(InsetDrawable(frame, 0, margin, 0, margin))
        }
        Carry.reveal(window, owner)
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
