package me.akshitbansal.edgepad

import android.os.Looper
import android.view.View
import android.widget.Toast
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.xfer.Transfers
import me.akshitbansal.edgepad.protocol.BlobKind
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.screens.BatterySheet
import me.akshitbansal.edgepad.screens.Carry
import me.akshitbansal.edgepad.screens.CarryMath
import me.akshitbansal.edgepad.screens.ClipboardSheet
import me.akshitbansal.edgepad.screens.ControlsPopup
import me.akshitbansal.edgepad.screens.PopupKey
import me.akshitbansal.edgepad.screens.SendSheet
import me.akshitbansal.edgepad.screens.WhatsNewSheet
import me.akshitbansal.edgepad.screens.mayReuse
import kotlin.concurrent.thread

// The popups and sheets over the surface, as extensions on the activity.

internal fun MainActivity.controlsCapture() = Feature.CAPTURE in state.features

internal fun MainActivity.controlsAnnotate() = Feature.ANNOTATE in state.features && state.screenSize != null

/**
 * Opens the Controls popup over the surface. A tile closes it and opens that control. [returned] is the control Back
 * came from, and [arriving] says its screen is shrinking into that tile now.
 */
internal fun MainActivity.openControls(
    returned: ControlsPopup.Target? = null,
    arriving: Boolean = false,
) {
    val owner = surface ?: return
    controls?.dismiss()
    // The surface Back has just put up is not laid out yet; the stage it fills is.
    val frame: View = if (arriving) stage else owner
    val ahead =
        controlsAhead
            ?.takeIf { returned != null && mayReuse(it.first, popupKey(frame, returned)) }
            ?.second
    dropControlsAhead()
    val popup = ahead ?: newControls()
    controls = popup
    popup.show(owner, controlsCapture(), controlsAnnotate(), returned, frame, arriving)
    sheets.add("controls") { controls?.dismiss() }
}

private fun MainActivity.popupKey(
    frame: View,
    returned: ControlsPopup.Target,
): PopupKey {
    val config = resources.configuration
    return PopupKey(
        width = frame.width,
        height = frame.height,
        orientation = config.orientation,
        uiMode = config.uiMode,
        fontScale = config.fontScale,
        language = config.locales.toLanguageTags(),
        capture = controlsCapture(),
        annotate = controlsAnnotate(),
        features = state.features.toSet(),
        reasons = state.unavailable.toMap(),
        developer = developerOn(),
        connected = connected,
        bluetooth = selected?.kind == Transport.BLUETOOTH,
        away = selected?.link?.relayDial != null,
        returned = returned,
    )
}

/**
 * While a screen opened from a Controls tile is up, builds the popup Back will show, once the grow is over and the
 * main thread is idle, so that Back does not build it in the middle of the shrink.
 */
internal fun MainActivity.buildControlsAhead() {
    val from = grownFrom?.takeIf { it.screen == screen } ?: return
    val due =
        object : Runnable {
            override fun run() {
                val wait = this
                Looper.myQueue().addIdleHandler {
                    // Dropped, or replaced, since it was asked for.
                    if (controlsAheadDue === wait) {
                        controlsAheadDue = null
                        // A screen that turned the phone, or player 2's gamepad, has no tile to go back to.
                        val fits = CarryMath.fits(from.tile, from.width, from.height, stage.width, stage.height)
                        if (fits && connected && !state.guest) {
                            val popup = newControls()
                            popup.prepare(stage, controlsCapture(), controlsAnnotate(), from.target)
                            controlsAhead = popupKey(stage, from.target) to popup
                        }
                    }
                    false
                }
            }
        }
    controlsAheadDue = due
    handler.postDelayed(due, Motion.ms(Motion.SCENE))
}

/** Lets go of the popup built ahead, or still to be built. */
internal fun MainActivity.dropControlsAhead() {
    controlsAheadDue?.let(handler::removeCallbacks)
    controlsAheadDue = null
    controlsAhead = null
}

private fun MainActivity.newControls(): ControlsPopup =
    ControlsPopup(
        ui,
        settings,
        reasons = { state.unavailable },
        features = { state.features },
        developer = this::developerOn,
        laptopConnected = { connected },
        bluetooth = { selected?.kind == Transport.BLUETOOTH },
        away = { selected?.link?.relayDial != null },
        onSend = this::openSend,
        onSettings = { openSettings(fromControls = true) },
    ) { target ->
        // Read by the showScreen that the line below leads to; the mark is the tapped tile's rectangle.
        tileTap = Carry.origin()?.let { it to target }
        when (target) {
            ControlsPopup.Target.KEYBOARD -> goTo(Screen.KEYBOARD)
            ControlsPopup.Target.GAMEPAD -> goTo(Screen.GAMEPAD)
            ControlsPopup.Target.MACROS -> openMacros()
            ControlsPopup.Target.CAPTURE -> goTo(Screen.CAPTURE)
            ControlsPopup.Target.ANNOTATE -> goTo(Screen.ANNOTATE)
            ControlsPopup.Target.MIRROR -> openDisplays(camera = false)
            ControlsPopup.Target.CAMERA -> openDisplays(camera = true)
            ControlsPopup.Target.SECOND_SCREEN -> openSecondScreen()
            ControlsPopup.Target.CLIPBOARD -> openClipboardHistory()
            ControlsPopup.Target.PRESENTER -> goTo(Screen.PRESENTER)
            ControlsPopup.Target.SYSTEM -> goTo(Screen.SYSTEM)
            ControlsPopup.Target.DEVELOPER -> goTo(Screen.DEVELOPER)
            ControlsPopup.Target.POWER -> goTo(Screen.POWER)
        }
        // A tile that opened a sheet and no screen.
        tileTap = null
    }

/** Send: files or a folder, each with its own system picker. */
private fun MainActivity.openSend() {
    val owner = surface ?: return
    sendSheet?.dismiss()
    val folders = selected?.takeIf { it.connected }?.let(Transfers::link)?.foldersOn == true
    sendSheet = SendSheet(ui, folders, onFiles = this::pickFile, onFolder = this::pickFolder).also { it.show(owner) }
    sheets.add("send") { sendSheet?.dismiss() }
}

/** The laptop's recent copies over the surface; a tap on one sends it to the laptop again. */
private fun MainActivity.openClipboardHistory() {
    val owner = surface ?: return
    clipboardSheet?.dismiss()
    clipboardSheet = ClipboardSheet(ui, clipboard.history, onSend = this::sendAgain)
    // Only Controls opens this sheet, so Back lands there again, as from the screens its other tiles open.
    clipboardSheet?.show(owner) { if (connected) openControls(ControlsPopup.Target.CLIPBOARD) }
    sheets.add("clipboard") { clipboardSheet?.dismiss() }
}

/** Writes [text] to the selected laptop's clipboard. The transfer blocks, so it runs off the main thread. */
private fun MainActivity.sendAgain(text: String) {
    val laptop = selected?.takeIf { it.connected }
    val sync = laptop?.let { clipboard.links.activeSync(it) }
    val name = laptop?.name.orEmpty()
    thread(name = "edgepad-clip-resend") {
        val sent = sync?.sendNow(BlobKind.CLIP_TEXT, text.toByteArray()) == true
        handler.post {
            val line =
                if (sent) getString(R.string.clip_history_sent, name) else getString(R.string.clip_history_failed)
            Toast.makeText(this, line, Toast.LENGTH_SHORT).show()
        }
    }
}

/** After an update, the first time the surface is up, says what is new once and notes the version as seen. */
internal fun MainActivity.showWhatsNew() {
    val owner = surface?.takeIf { screen == Screen.SURFACE && it.isAttachedToWindow } ?: return
    val version = getString(R.string.app_version)
    if (settings.whatsNewVersion == version || !settings.onboarded) return
    // The lines name one release's features; a later version that has not replaced them says nothing.
    if (version.substringBefore('-') != WhatsNewSheet.FOR_VERSION) return
    // Noted as seen when it opens, so Back or a tap outside does not bring it up again at the next start.
    settings.whatsNewVersion = version
    whatsNewSheet?.dismiss()
    whatsNewSheet = WhatsNewSheet(ui, WhatsNewSheet.CURRENT).also { it.show(owner) }
}

/** What's new, opened again from About: the same sheet the update shows, over the row that was tapped. */
internal fun MainActivity.showWhatsNewFrom(owner: View) {
    whatsNewSheet?.dismiss()
    whatsNewSheet = WhatsNewSheet(ui, WhatsNewSheet.CURRENT).also { it.show(owner) }
}

internal fun MainActivity.openBatteries() {
    val owner = surface ?: return
    batterySheet?.dismiss()
    batterySheet = BatterySheet(ui, liveBatteries).also { it.show(owner) }
    sheets.add("battery") { batterySheet?.dismiss() }
}

/** A battery, the laptop in use or the set of connected laptops changed: the strip and an open sheet remake. */
internal fun MainActivity.refreshBatteries() {
    surface?.refreshBatteries()
    batterySheet?.refresh()
}

/** The tap on Act as display, which also lets a monitor the laptop stopped be asked for again. */
private fun MainActivity.openSecondScreen() {
    secondStopped = false
    goTo(Screen.SECOND_SCREEN)
}

/** The tap on Mirror or Camera, which also lets a view the laptop stopped be asked for again. */
internal fun MainActivity.openDisplays(camera: Boolean) {
    state.viewStopped = false
    displayAtCamera = camera
    goTo(Screen.DISPLAY)
}
