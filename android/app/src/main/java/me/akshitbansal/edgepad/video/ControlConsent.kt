package me.akshitbansal.edgepad.video

import android.app.Dialog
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
        LaptopControlService.live?.release()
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
        if (views.keys.any { it.isAttachedToWindow && it.isShown }) LaptopControlService.live?.release()
    }

    fun showing(): Boolean =
        views.keys.any { it.isAttachedToWindow && it.windowVisibility == View.VISIBLE && it.isShown }
}
