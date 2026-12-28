package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.UnavailableReason
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PopupReuseTest {
    private val built =
        PopupKey(
            width = 1080,
            height = 2400,
            orientation = 1,
            uiMode = 0x11,
            fontScale = 1f,
            language = "en-GB",
            capture = true,
            annotate = false,
            features = setOf(Feature.CAPTURE),
            reasons = emptyMap(),
            developer = false,
            connected = true,
            bluetooth = false,
            returned = ControlsPopup.Target.MACROS,
        )

    @Test
    fun aPopupIsShownWhenNothingChanged() {
        assertTrue(mayReuse(built, built.copy()))
    }

    @Test
    fun anyChangeToWhatItWasDrawnFromBuildsItAgain() {
        listOf(
            built.copy(width = 2400),
            built.copy(height = 1080),
            built.copy(orientation = 2),
            built.copy(uiMode = 0x21),
            built.copy(fontScale = 1.3f),
            built.copy(language = "ar"),
            built.copy(capture = false),
            built.copy(annotate = true),
            built.copy(features = emptySet()),
            built.copy(reasons = mapOf(Feature.ANNOTATE.token to UnavailableReason.OFF)),
            built.copy(developer = true),
            built.copy(connected = false),
            built.copy(bluetooth = true),
            built.copy(returned = ControlsPopup.Target.POWER),
        ).forEach { assertFalse(it.toString(), mayReuse(built, it)) }
    }
}
