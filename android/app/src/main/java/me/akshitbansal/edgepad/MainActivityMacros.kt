package me.akshitbansal.edgepad

import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.link.snapUp
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind

// What the screens send to the selected laptop, the macros among it, as extensions on the activity.

/**
 * What a screen built now sends through: to [selected], and only while that is still the laptop it was built for.
 * The screen goes when the selection does, but a tick of a dial or a pad already posted would otherwise land on the
 * new laptop; it is dropped instead.
 */
internal fun MainActivity.boundSend(): (Frame) -> Unit {
    val laptop = selected
    return { frame -> if (selected === laptop) manager.send(frame) }
}

/**
 * Runs the laptop's macro in slot [index]. The frame carries that index and nothing else — never a path,
 * a command line or a URL. The laptop alone decides what a slot launches, so a phone that is lost,
 * borrowed or tampered with can only ask for something its owner already set up there. Sending the target
 * would look like a simplification and would hand any phone on the link arbitrary execution.
 */
internal fun MainActivity.runMacro(index: Int) {
    manager.send(Frame.RunAction(ActionId.MACRO_BASE.id + index))
}

/**
 * The macro grid draws icons [px] across. Asks the laptop for that size, snapped up, only when it is more than
 * this link already asked for: a larger picture draws sharp when shrunk, and a resend costs the link. A new
 * link starts at 128, so the grid asks again after a reconnect, and a call that changes nothing sends nothing.
 */
internal fun MainActivity.requestIcons(px: Int) {
    val current = selected?.link ?: return
    val size = snapUp(px)
    if (!current.connected || size <= current.iconPx) return
    current.iconPx = size
    current.send(TextKind.WANT_ICONS.frame(size.toString()))
}

/** The way into the app list, or null when the selected laptop never said it can list its apps. */
internal fun MainActivity.addFromLaptop(): (() -> Unit)? = if (Feature.APPS in state.features) this::openApps else null

internal fun MainActivity.openApps() = goTo(Screen.APPS)

/** Asks the laptop to close the app of macro slot [index]. As in [runMacro], only the index crosses the link. */
internal fun MainActivity.closeMacro(index: Int) {
    manager.send(Frame.RunAction(ActionId.MACRO_CLOSE_BASE.id + index))
}

/** Whether the selected laptop keeps macro kinds, folders and scenes (FEATURE macrofolders). */
internal fun MainActivity.macroFolders() = Feature.MACRO_FOLDERS in state.features

/** Launches every macro of scene [folder], 1 up. As in [runMacro], only the number crosses the link. */
internal fun MainActivity.runScene(folder: Int) {
    if (macroFolders()) manager.send(TextKind.SCENE_RUN.frame(folder.toString()))
}

/** Opens the macro grid. Its pictures are already cached: the link asks for them as each macro list arrives. */
internal fun MainActivity.openMacros() {
    goTo(Screen.MACROS)
}
