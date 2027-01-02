package me.akshitbansal.edgepad

import android.app.KeyguardManager
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.screens.askText
import me.akshitbansal.edgepad.surface.TrackpadRecognizer

/** How long a yes may take: the laptop's short wait, its check and the way there and back. */
private const val ANSWER_MS = 1500L

/** This send, noting each left click that goes through it. */
internal fun MainActivity.watchingClicks(send: (Frame) -> Unit): (Frame) -> Unit =
    { frame ->
        send(frame)
        if (frame is Frame.PointerButton && frame.id == TrackpadRecognizer.LEFT && !frame.down) textBoxClicked()
    }

private fun MainActivity.textBoxClicked() {
    if (screen != Screen.SURFACE && screen != Screen.KEYBOARD) return
    if (!settings.openOnTextBox || Feature.TEXT_BOX !in state.features) return
    textBox.clicked()
    handler.removeCallbacks(textBoxSilent)
    handler.postDelayed(textBoxSilent, ANSWER_MS)
}

/** The selected laptop said a text box has the focus. */
internal fun MainActivity.textBoxFocused() {
    val unlocked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false
    val front = screen == Screen.SURFACE && started && window.decorView.hasWindowFocus()
    if (!textBox.yes(front, unlocked, settings.openOnTextBox)) return
    if (settings.typesOnPhoneKeyboard) {
        askText(this, window.decorView, boundSend())
    } else {
        goTo(Screen.KEYBOARD)
        textBox.opened = true
    }
}

internal fun MainActivity.textBoxUnanswered() {
    if (textBox.silent() && screen == Screen.KEYBOARD) goTo(Screen.SURFACE)
}
