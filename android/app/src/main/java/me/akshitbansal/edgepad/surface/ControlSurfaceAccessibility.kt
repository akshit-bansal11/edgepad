package me.akshitbansal.edgepad.surface

import android.view.accessibility.AccessibilityNodeInfo
import me.akshitbansal.edgepad.R
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.TextKind

private val DIAL_ACTIONS =
    intArrayOf(
        R.id.action_dial_0,
        R.id.action_dial_1,
        R.id.action_dial_2,
        R.id.action_dial_3,
        R.id.action_dial_4,
        R.id.action_dial_5,
        R.id.action_dial_6,
        R.id.action_dial_7,
    )

internal fun ControlSurface.describeSurface(info: AccessibilityNodeInfo) {
    if (airMode) {
        // The buttons are drawn, not views, so what they do is read with the surface, and the pill is an action.
        info.contentDescription = "${info.contentDescription}. $leftDescription. $rightDescription"
        info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_air_off, pillLine))
    }
    for (action in accessibilityActions.keys) info.addAction(action)
    // Holding a dial, for a finger that cannot: one action a dial, named for it.
    if (canChangeDials() && !dialsHidden) {
        dials.take(DIAL_ACTIONS.size).forEachIndexed { i, dial ->
            val name = context.getString(R.string.dial_popup_action, context.getString(dial.kind.nameRes))
            info.addAction(AccessibilityNodeInfo.AccessibilityAction(DIAL_ACTIONS[i], name))
        }
    }
    if (seeking()) {
        // The seek buttons say their seconds, as set in Media layout.
        val back = seekName(R.plurals.surface_seek_back, settings.seekBack)
        val forward = seekName(R.plurals.surface_seek_forward, settings.seekForward)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_seek_back, back))
        info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_seek_forward, forward))
    }
    // The swipe on the card, for a finger that cannot slide one.
    if (switching()) {
        if (state.mediaIndex < state.mediaCount - 1) {
            info.addAction(action(R.id.action_next_player, R.string.surface_next_player))
        }
        if (state.mediaIndex > 0) {
            info.addAction(action(R.id.action_previous_player, R.string.surface_previous_player))
        }
    }
    // Labelled with what the strip shows, so the levels are read when the user looks, never announced.
    if (!trackpadOnly && !stripHidden) {
        val label = strip.summary.ifEmpty { context.getString(R.string.battery_title) }
        info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.action_batteries, label))
    }
}

internal fun ControlSurface.surfaceAction(action: Int): Boolean? {
    val dial = DIAL_ACTIONS.indexOf(action)
    if (dial >= 0) {
        if (dial >= dials.size || !canChangeDials() || dialsHidden) return false
        onDialHold(dial)
        return true
    }
    if (action == R.id.action_batteries && !trackpadOnly) {
        onOpenBatteries()
        return true
    }
    if (action == R.id.action_air_off && airMode) {
        airOff()
        return true
    }
    if (action == R.id.action_seek_back || action == R.id.action_seek_forward) {
        if (!seeking()) return false
        val back = action == R.id.action_seek_back
        send(Seek.frame(if (back) -settings.seekBack else settings.seekForward))
        return true
    }
    if (action == R.id.action_next_player || action == R.id.action_previous_player) {
        val next = action == R.id.action_next_player
        val there = if (next) state.mediaIndex < state.mediaCount - 1 else state.mediaIndex > 0
        if (!switching() || !there) return false
        send(TextKind.MEDIA_SWITCH.frame(if (next) NEXT_PLAYER else PREVIOUS_PLAYER))
        return true
    }
    val run = accessibilityActions.entries.firstOrNull { it.key.id == action }?.value
    if (run == null) return null
    run()
    return true
}

/** Moves [control] by [step] percent from what the laptop last said, and does nothing while it has said nothing. */
internal fun ControlSurface.nudge(
    control: ControlId,
    step: Int,
) {
    val level = state.level(control) ?: return
    send(control.set((level + step).coerceIn(0, Dial.MAX_LEVEL.toInt())))
}

internal fun ControlSurface.action(
    id: Int,
    labelRes: Int,
) = AccessibilityNodeInfo.AccessibilityAction(id, context.getString(labelRes))
