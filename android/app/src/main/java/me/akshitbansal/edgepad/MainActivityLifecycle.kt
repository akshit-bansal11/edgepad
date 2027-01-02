package me.akshitbansal.edgepad

import me.akshitbansal.edgepad.MainActivity.Companion.showsRtt
import me.akshitbansal.edgepad.MainActivity.Screen
import me.akshitbansal.edgepad.link.KeptEvents
import me.akshitbansal.edgepad.link.LinkHooks
import me.akshitbansal.edgepad.link.LinkService
import me.akshitbansal.edgepad.link.LinkSession
import me.akshitbansal.edgepad.link.NoticeKeeper
import me.akshitbansal.edgepad.link.linkNotice
import me.akshitbansal.edgepad.link.xfer.Transfers
import me.akshitbansal.edgepad.link.xfer.XferPhase
import me.akshitbansal.edgepad.protocol.ControlId
import me.akshitbansal.edgepad.protocol.Feature
import me.akshitbansal.edgepad.screens.ThemeReveal
import me.akshitbansal.edgepad.update.UpdateJob
import me.akshitbansal.edgepad.video.RemoteStreams
import me.akshitbansal.edgepad.widget.OverlayWidgetHub

// What the activity does after the platform's own part of onStart, onStop and onDestroy, as extensions on it.

internal fun MainActivity.afterStart() {
    handler.removeCallbacks(linger)
    started = true
    refreshPowerBanner()
    refreshAwayBanner()
    clipboard.bridge.start()
    manager.reconnect = settings.reconnect
    manager.autoLock = settings.autoLock
    // This also starts a lost laptop's retries at once, which is what the reconnect screen wants.
    manager.foreground = true
    syncService()
    // Notification access may have been granted or taken away in the system settings while the app was away.
    syncPhoneNotify()
    if (screen == Screen.SETTINGS_SHARING && settings.phoneNotify) goTo(Screen.SETTINGS_SHARING)
    phoneWatch?.close()
    phoneWatch = phoneBattery.watch(this::refreshBatteries)
    // Rising, so the tick waiting, which may be a slow one from the background, does not hold it up.
    manager.fastPing = screen in showsRtt
    // Back from a detour with the pad still on screen: the laptop has no session, so begin one.
    if (screen == Screen.ANNOTATE && !annotating) goTo(Screen.ANNOTATE)
    // The Presenter's laser ended with it, so it comes back with the switch off.
    if (screen == Screen.PRESENTER) goTo(Screen.PRESENTER)
    // The same for the macro grid: onStop told the laptop to stop looking.
    if (screen == Screen.MACROS) watchMacros()
    systemHub?.setActive(true)
    // Back on screen with the keyboard and mouse page showing: it registers again, and the last host is asked back.
    hidPage?.start()
    displayPage?.let { startDisplayOrWarn(it) }
    RemoteStreams.shown(this, manager)
    syncDashWatch()
    // Its "updated" times and expired windows moved while the app was away, with no frame to redraw them.
    aiScreen?.refresh()
    window.decorView.post { syncPerm() }
    // And the app list: onStop told the laptop to stop sending, so it is asked afresh and the old rows go.
    if (screen == Screen.APPS) {
        listApps()
        appList?.listChanged()
    }
    if (!inIntro() && settings.reconnect) connectSaved()
    if (screen == Screen.RECONNECTING) handler.post(ticker)
    // A download begun by an activity a rotation replaced reports here now.
    UpdateJob.onChange = this::updateChanged
    settleUpdateFailure()
    refreshPicker()
    startScan()
    checkForUpdateIfDue()
    Transfers.progress.addListener(cardListener)
    ShareActivity.onCardChange = { showCard(Transfers.progress.snapshot) }
    val snapshot = Transfers.progress.snapshot
    if (snapshot.phase != XferPhase.IDLE) showCard(snapshot)
}

internal fun MainActivity.afterStop() {
    started = false
    dropControlsAhead()
    Transfers.progress.removeListener(cardListener)
    ShareActivity.onCardChange = null
    xferCard?.hide()
    // Nothing ticks while the app is out of sight; onStart draws it again.
    powerBanner.update(null, "")
    UpdateJob.onChange = null
    clipboard.bridge.stop()
    releaseHeldInput()
    // The laptop drops its overlay when told; a rotation rebuild begins a fresh session in onCreate. A rebuild under
    // Settings, such as a theme change, keeps the session and its drawing for the way back.
    if (!(isChangingConfigurations && annotateTrip())) endAnnotate()
    unwatchMacros()
    cancelApps()
    systemHub?.setActive(false)
    // Out of sight, which includes the screen going off: the host loses its keyboard and mouse until the page is back.
    hidPage?.stop()
    // Lets go of a button held on the picture and closes its socket.
    displayPage?.stop()
    RemoteStreams.hidden(isChangingConfigurations)
    consentDialog?.dismiss()
    screenDialog?.dismiss()
    remoteJoinDialog?.dismiss()
    meteredDialog?.dismiss()
    syncDashWatch()
    permSheet.dismiss()
    permNotifier.sync(permSheet.waiting, started)
    manager.foreground = false
    manager.fastPing = false
    phoneWatch?.close()
    phoneWatch = null
    batterySheet?.dismiss()
    clipboardSheet?.dismiss()
    sendSheet?.dismiss()
    whatsNewSheet?.dismiss()
    handler.removeCallbacks(ticker)
    stopScan()
    // The service keeps the links outright, a detour for a while and a rebuild too; see the class comment.
    if (!serviceUp) lingerLinks()
    syncFloating()
}

internal fun MainActivity.afterDestroy() {
    // A rebuilt activity's waiting ticks go with it; the new one starts its own in onStart.
    handler.removeCallbacksAndMessages(null)
    ThemeReveal.stop(isChangingConfigurations)
    sendSheet?.dismiss()
    apps.events = null
    apps.onMediaIcon = null
    apps.onPermAsk = null
    apps.onScreenPeek = null
    permSheet.dismiss()
    floating?.hide()
    xferCard?.hide()
    xferCard = null
    if (!isChangingConfigurations && !isFinishing && serviceUp) {
        // Android destroyed this activity by itself while Stay connected holds the process: the links stay, for
        // the next activity to adopt, and the hooks stay too, since they hold only the manager.
        // Locals only, so nothing kept holds this activity.
        val app = applicationContext
        val links = manager
        val shared = clipboard
        val appLinks = apps
        val prefs = Settings(app)
        // The notification follows the laptop from here on; the service is up, so this only ever rewrites it.
        val keeper =
            NoticeKeeper(
                shownNotice,
                {
                    linkNotice(
                        links.laptops,
                        links.selected,
                        prefs.clipboardSync,
                        prefs.seekBack,
                        prefs.seekForward,
                        remoteEnabled = app.resources.getBoolean(R.bool.remote_enabled),
                    )
                },
            ) { LinkService.show(app, it, running = true, camera = LinkService.cameraHeld) }
        // The cover and the app's icon arrive apart from the frames.
        appLinks.onMediaIcon = { keeper.refresh() }
        links.events =
            KeptEvents(links, onLinks = { named ->
                // The same as refreshBlobLinks, over pieces that hold no activity.
                if (named != null && Feature.NOTIFY in named.state.features) {
                    named.link?.send(ControlId.NOTIFY.set(if (prefs.notifyForward) 1 else 0))
                }
                shared.links.refresh(links.laptops, links.selected)
                appLinks.refresh(links.laptops)
                Transfers.attach(app, links.laptops)
                syncPhoneNotify(app, prefs, links)
            }, onNotice = keeper::refresh) {
                links.keepAlive = false
                ScreenWatch.stop(app, links)
                LinkSession.kept = null
                LinkService.stop(app)
            }
        LinkSession.kept = LinkSession.Kept(links, clipboard, apps)
    } else if (!isChangingConfigurations) {
        LinkHooks.disconnectAll = null
        LinkHooks.shareTarget = null
        LinkHooks.sendToSelected = null
        LinkHooks.tileStatus = null
        LinkHooks.selectedState = null
        ScreenWatch.stop(applicationContext, manager)
        manager.shutDown(goodbye = isFinishing)
        LinkService.stop(applicationContext)
        OverlayWidgetHub.onSelectionOrLinkChanged(applicationContext)
    }
}
