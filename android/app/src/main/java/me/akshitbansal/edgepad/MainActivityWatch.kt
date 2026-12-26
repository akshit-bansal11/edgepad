package me.akshitbansal.edgepad

import me.akshitbansal.edgepad.MainActivity.Companion.DASH_FEATURES
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.link.DashMask
import me.akshitbansal.edgepad.link.ForegroundWatchPolicy
import me.akshitbansal.edgepad.protocol.ActionId
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.protocol.Frame
import me.akshitbansal.edgepad.protocol.TextKind
import me.akshitbansal.edgepad.surface.AutoProfiles
import me.akshitbansal.edgepad.surface.Profile
import me.akshitbansal.edgepad.surface.Profiles
import me.akshitbansal.edgepad.surface.Strokes
import me.akshitbansal.edgepad.surface.SurfaceWidget

// What the phone asks the laptop to keep watching, and the app list, as extensions on the activity.

internal fun MainActivity.padStrokes() = Strokes(settings.penRgb, settings.penWidth, settings.penOpacity)

// On the pen settings with an Annotate session kept open: a link that ends or changes ends that session too.
internal fun MainActivity.annotateTrip() = annotating && settingsReturn == Screen.ANNOTATE && inSettings(screen)

/** Tells the laptop to take its overlay down, once per session, and not at all when there is no link to tell. */
internal fun MainActivity.endAnnotate() {
    annotateStrokes = null
    if (!annotating) return
    annotating = false
    manager.send(ActionId.ANNOTATE_END.frame())
}

/** The Presenter's laser, on while its screen is open: it needs the laptop's overlay, so that is begun first. */
internal fun MainActivity.presenterLaser(on: Boolean) {
    if (!on) return endAnnotate()
    if (!annotating && connected) {
        annotating = true
        manager.send(ActionId.ANNOTATE_BEGIN.frame())
    }
    // The overlay exists now: the saved size, then the tool (plain or with a trail), in that order.
    presenter?.sendLaser()
}

/** Asks the laptop to say which macro apps are open, if it can tell. One that never said so is never asked. */
internal fun MainActivity.watchMacros() {
    if (watchingMacros || Feature.RUNNING !in state.features || !connected) return
    watchingMacros = true
    manager.send(ActionId.MACROS_WATCH.frame())
}

/**
 * Brings the laptop's watch of the app in front in line with the wish: on only while profiles are on, the laptop
 * offers it and there is a profile to switch to. Sent when that changes, never on a timer.
 */
internal fun MainActivity.syncForegroundWatch() {
    val want =
        ForegroundWatchPolicy.wanted(
            connected = connected,
            offered = Feature.FOREGROUND in state.features,
            profilesOn = settings.profilesOn && !settings.splitCorners,
            hasProfiles = Profiles(settings.profiles).all.isNotEmpty(),
            onProfilesScreen = screen == Screen.PROFILES,
            automatic = automaticProfiles(),
        )
    if (want == watchingForeground) return
    watchingForeground = want
    manager.send(ControlId.FOREGROUND_WATCH.set(if (want) 1 else 0))
}

/**
 * Tells the laptop what the phone draws, as [DashMask] works it out, and only when that changed: the widgets that
 * are on while the surface shows, and the System or AI screen. 0 while the app is away or the link is down.
 */
internal fun MainActivity.syncDashWatch() {
    val dash =
        when (screen) {
            Screen.SYSTEM -> {
                // This phone as the device needs nothing from the laptop.
                if (statsPhone) null else DashMask.Screen.SYSTEM
            }

            Screen.DEVELOPER -> {
                DashMask.Screen.AI
            }

            else -> {
                null
            }
        }
    val mask =
        DashMask.of(
            active = connected && started && state.features.any { it in DASH_FEATURES },
            onSurface = screen == Screen.SURFACE,
            statsWidget = settings.widgetOn(SurfaceWidget.SYSTEM) || settings.widgetOn(SurfaceWidget.NETWORK),
            aiWidget = settings.widgetOn(SurfaceWidget.AI) && developerOn(),
            screen = dash,
        )
    if (mask == dashMask) return
    dashMask = mask
    manager.send(ControlId.DASH_WATCH.set(mask))
}

/** The name the hubs' chip shows: the laptop's own, else the one it was paired under. */
internal fun MainActivity.hubLaptopName(): String =
    state.laptopName?.takeIf { it.isNotEmpty() } ?: selected?.name.orEmpty()

/** Shows the armed countdown over any screen but the Power page, which has its own, and only while connected. */
internal fun MainActivity.refreshPowerBanner() {
    val armed = state.power.takeIf { started && connected && screen != Screen.POWER }
    powerBanner.update(armed, hubLaptopName())
}

/** Stats switched to this phone, or back to a laptop. */
internal fun MainActivity.hubDevice(phone: Boolean) {
    statsPhone = phone
    syncDashWatch()
}

/**
 * Keeps the approval sheet and its notice in line with the selected laptop's open asks. Called when an ask comes
 * or goes, the link or the selection changes and the screen does, so the sheet is over whatever is showing, upright
 * or sideways. While the app is away the sheet has no owner and the notice speaks for it.
 */
internal fun MainActivity.syncPerm() {
    val asks = if (connected) state.permAsks else emptyList()
    permSheet.update(if (started) window.decorView else null, asks)
    permNotifier.sync(permSheet.waiting, started)
}

/** Whether the dials may follow the kind of app in front: profiles on, automatic on, and the laptop names it. */
private fun MainActivity.automaticProfiles(): Boolean =
    settings.profilesOn && !settings.splitCorners && settings.autoProfiles && Feature.APP_KIND in state.features

/** The profile that applies to the app in front, or null for the default dials; always null with eight dials. */
internal fun MainActivity.frontProfile(): Profile? =
    if (settings.splitCorners) {
        null
    } else {
        AutoProfiles.resolve(
            custom = state.foreground?.let { Profiles(settings.profiles).forApp(it.token) },
            profilesOn = settings.profilesOn,
            autoOn = automaticProfiles(),
            kind = state.foregroundKind,
            raw = settings.autoProfilesRaw,
        )
    }

/** The app in front changed: the surface is rebuilt only when that gives another profile than the one drawn. */
internal fun MainActivity.followForeground() {
    // The Profiles screen names the app in front, so it is drawn again when that changes.
    if (screen == Screen.PROFILES && state.foreground?.token != profilesBuiltFor) goTo(Screen.PROFILES)
    // Elsewhere the profile is the default: Corners and Gestures edit it, and Surface resolves its own on the way in.
    if (screen != Screen.SURFACE) return
    val next = frontProfile()
    if (next == settings.activeProfile) return
    settings.activeProfile = next
    goTo(Screen.SURFACE)
}

/** A frame of the selected laptop: the dashboard screens redraw from the kinds they show, and a gone ask leaves. */
internal fun MainActivity.refreshDashboard(frame: Frame) {
    if (frame !is Frame.Text) return
    if (frame.kind == TextKind.PERM_GONE.id) syncPerm()
    val kind = TextKind.of(frame.kind)
    if (kind == TextKind.FEATURES || kind == TextKind.UNAVAILABLE) {
        systemScreen?.refresh()
        aiScreen?.refresh()
        return
    }
    when (kind) {
        TextKind.STATS, TextKind.STATS_INFO, TextKind.DISKS, TextKind.BATTERIES, TextKind.SPEED_RESULT -> {
            systemScreen?.refresh()
        }

        TextKind.SESSIONS, TextKind.LIMITS, TextKind.SPEND -> {
            aiScreen?.refresh()
        }

        else -> {
            Unit
        }
    }
}

/** Takes the watch back from the laptop being left, whatever it was told, before the selection moves on. */
internal fun MainActivity.unwatchDash() {
    if (dashMask == 0) return
    dashMask = 0
    manager.send(ControlId.DASH_WATCH.set(0))
}

internal fun MainActivity.unwatchMacros() {
    if (!watchingMacros) return
    watchingMacros = false
    manager.send(ActionId.MACROS_UNWATCH.frame())
}

/**
 * Asks the laptop for the apps it could add as macros, if it can say. One that never named `apps` is
 * never asked.
 */
internal fun MainActivity.listApps() {
    if (listingApps || Feature.APPS !in state.features || !connected) return
    // The old list's tokens mean nothing to the new epoch, so none is kept to be tapped before the new one lands.
    state.apps.clear()
    listingApps = true
    manager.send(ActionId.APPS_LIST.frame())
}

/** The Profiles screen opened or closed its list of open apps; opening asks the laptop, which answers once. */
internal fun MainActivity.pickProfileApp(open: Boolean) {
    pickingProfileApp = open
    if (!open || !connected || Feature.OPEN_APPS !in state.features) return
    state.forgetOpenApps()
    manager.send(ActionId.OPEN_APPS_LIST.frame())
}

/** Tells the laptop to stop sending, once per list, and not at all when there is no link to tell. */
internal fun MainActivity.cancelApps() {
    if (!listingApps) return
    listingApps = false
    manager.send(ActionId.APPS_CANCEL.frame())
}

/** The refresh button: the list in flight is stopped and another asked for, and the rows show it is awaited. */
internal fun MainActivity.refreshApps() {
    cancelApps()
    listApps()
    appList?.listChanged()
}
