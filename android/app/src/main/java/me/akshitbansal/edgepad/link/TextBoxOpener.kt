package me.akshitbansal.edgepad.link

/**
 * When a text box on the laptop opens the keyboard, and when it closes again. A click arms one answer; the laptop says
 * only "yes", so no answer in time means the click was not in a text box.
 */
internal class TextBoxOpener {
    private var waiting = false

    /** The keyboard screen in front is one this opened, so this may close it. */
    var opened = false

    fun clicked() {
        waiting = true
    }

    /** The laptop said yes. True when the keyboard should open: a click waits, and the trackpad surface is in front. */
    fun yes(
        surfaceInFront: Boolean,
        unlocked: Boolean,
        on: Boolean,
    ): Boolean {
        val asked = waiting
        waiting = false
        return asked && surfaceInFront && unlocked && on
    }

    /** No yes in time. True when the keyboard this opened should close. */
    fun silent(): Boolean {
        val close = waiting && opened
        waiting = false
        if (close) opened = false
        return close
    }

    /** The person left the keyboard: it stays closed until the next click on a text box. */
    fun left() {
        waiting = false
        opened = false
    }
}
