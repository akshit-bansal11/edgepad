package me.akshitbansal.edgepad.video

import android.app.Dialog
import android.graphics.Rect
import android.os.Build
import android.view.View
import java.util.WeakHashMap

/** Everything Edgepad shows that gives a laptop or another device more rights: the laptop may not answer these. */
enum class Consent {
    CAMERA,
    SHOW_SCREEN,
    AGENT_PERMISSION,
    DEVICES,
    PIN,
    PAIR_CODE,
    QR,
    BLUETOOTH_PAIRING,
    SHARING_QUESTIONS,
    CONTROL_SHEET,
    SHARE_SEND,

    /** A setting that [me.akshitbansal.edgepad.screens.givesMore]. */
    SETTING,
}

/**
 * The one way every consent surface is made known: while one is on screen the laptop has only Back, Home and Recents.
 * A [Consent.SETTING] is a control on a page, and keeps from the laptop only what could reach it ([ControlGate]).
 * Android's own dialogs cannot be told apart this way. Main thread only.
 */
object Consents {
    // Weak: a view that has gone takes its entry with it.
    private val views = WeakHashMap<View, Consent>()

    fun guard(
        view: View,
        consent: Consent,
    ) {
        views[view] = consent
        // An addition only: it hides the view from services that are not accessibility tools, this app's among them.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            view.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_YES)
        }
        // A setting is asked about before every piece of a stroke instead.
        if (consent != Consent.SETTING) LaptopControlService.live?.release()
    }

    fun guard(
        dialog: Dialog,
        consent: Consent,
    ) {
        dialog.window?.let { guard(it.decorView, consent) }
    }

    /** Edgepad is back in front: what waited behind a question that is still up is dropped. */
    fun returned() {
        // Not the window's visibility, which may not be back yet.
        val asking = views.entries.any { it.value != Consent.SETTING && it.key.isAttachedToWindow && it.key.isShown }
        if (asking) LaptopControlService.live?.release()
    }

    /** A consent surface that takes the whole screen is up. */
    fun showing(): Boolean = onScreen(setting = false).isNotEmpty()

    fun settingShown(): Boolean = onScreen(setting = true).isNotEmpty()

    /** Where the shown settings are, in the display's pixels, as gestures count them. */
    fun settingBoxes(): List<Box> =
        onScreen(setting = true).mapNotNull { view ->
            val seen = Rect()
            if (!view.getGlobalVisibleRect(seen)) return@mapNotNull null
            // That is measured in the window, which need not start where the display does.
            val onDisplay = IntArray(2).also(view::getLocationOnScreen)
            val inWindow = IntArray(2).also(view::getLocationInWindow)
            seen.offset(onDisplay[0] - inWindow[0], onDisplay[1] - inWindow[1])
            Box(seen.left.toFloat(), seen.top.toFloat(), seen.right.toFloat(), seen.bottom.toFloat())
        }

    private fun onScreen(setting: Boolean): List<View> =
        views.entries
            .filter { (it.value == Consent.SETTING) == setting }
            .map { it.key }
            .filter { it.isAttachedToWindow && it.windowVisibility == View.VISIBLE && it.isShown }
}
