package me.akshitbansal.edgepad

import android.view.View
import android.widget.Toast
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.link.Transport
import me.akshitbansal.edgepad.link.xfer.Transfers
import me.akshitbansal.edgepad.protocol.BlobKind
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.screens.BatterySheet
import me.akshitbansal.edgepad.screens.Carry
import me.akshitbansal.edgepad.screens.ClipboardSheet
import me.akshitbansal.edgepad.screens.ControlsPopup
import me.akshitbansal.edgepad.screens.SendSheet
import me.akshitbansal.edgepad.screens.WhatsNewSheet
import kotlin.concurrent.thread

// The popups and sheets over the surface, as extensions on the activity.

internal fun MainActivity.controlsCapture() = Feature.CAPTURE in state.features

internal fun MainActivity.controlsAnnotate() = Feature.ANNOTATE in state.features && state.screenSize != null

/** Opens the Controls popup over the surface. A tile closes it and opens that control. */
internal fun MainActivity.openControls(returned: ControlsPopup.Target? = null) {
    val owner = surface ?: return
    controls?.dismiss()
    controls =
        ControlsPopup(
            ui,
            settings,
            reasons = { state.unavailable },
            features = { state.features },
            developer = this::developerOn,
            laptopConnected = { connected },
            bluetooth = { selected?.kind == Transport.BLUETOOTH },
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
                ControlsPopup.Target.DISPLAY -> openDisplays()
                ControlsPopup.Target.CLIPBOARD -> openClipboardHistory()
                ControlsPopup.Target.PRESENTER -> goTo(Screen.PRESENTER)
                ControlsPopup.Target.SYSTEM -> goTo(Screen.SYSTEM)
                ControlsPopup.Target.DEVELOPER -> goTo(Screen.DEVELOPER)
                ControlsPopup.Target.POWER -> goTo(Screen.POWER)
            }
            // A tile that opened a sheet and no screen.
            tileTap = null
        }.also { it.show(owner, controlsCapture(), controlsAnnotate(), returned) }
    sheets.add("controls") { controls?.dismiss() }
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
    clipboardSheet = ClipboardSheet(ui, clipboard.history, onSend = this::sendAgain).also { it.show(owner) }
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

/** The tap on the Displays tile, which also lets a view the laptop stopped be asked for again. */
private fun MainActivity.openDisplays() {
    state.viewStopped = false
    goTo(Screen.DISPLAY)
}
