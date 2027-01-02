import AppKit
import ApplicationServices
import CoreBluetooth
import EdgepadCore
import Foundation
import IOBluetooth
import ServiceManagement

/// The whole UI: a menu-bar item whose menu is rebuilt each time it opens, so it never shows a stale state.
final class AppDelegate: NSObject, NSApplicationDelegate, NSMenuDelegate {
    private static let documentationUrl = "https://getedgepad.com/docs"
    private static let supportLink = "mailto:support@getedgepad.com"
    private static let accessibilityPaneUrl =
        // Still resolves on macOS 27, where the pane is Device Control and Data Access.
        "x-apple.systempreferences:com.apple.preference.security?Privacy_Accessibility"
    private static var permissionSteps: String {
        tr(
            "App_PermissionSteps",
            "System Settings › Privacy & Security › Device Control and Data Access › + › Edgepad")
    }
    /// No answer to the trust question within this is a no: a Mac left alone must not end up trusting whichever
    /// paired phone happened to try it.
    static let trustPromptSeconds: TimeInterval = 60
    /// A click already in flight when the question appears must not land on "Trust".
    static let trustButtonDelaySeconds: TimeInterval = 2
    /// How often an open trust question checks whether its session ended under it, as Windows polls its dialog.
    static let trustWithdrawPollSeconds: TimeInterval = 0.25
    /// How long before Bluetooth is tried again after it failed to start.
    private static let bluetoothRetrySeconds: TimeInterval = 30
    /// How long a newer copy waits for the one it replaces to exit before it starts listening anyway.
    private static let takeOverWaitSeconds: TimeInterval = 5
    /// How often the missing input permission is looked at again, so a grant shows without a relaunch.
    private static let permissionPollSeconds: TimeInterval = 1
    private static let welcomedKey = "welcomed"
    private static let lastVersionKey = "lastRunVersion"
    static let dailyUpdatesKey = "checkUpdatesDaily"
    /// "Pair with a QR code", off when unset (5.4.2), so a Mac upgraded from 5.4.0 starts with it off.
    static let qrPairingKey = "qrPairing"

    let runningVersion = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0.0.0"
    /// Given the last-connected times, so every way of forgetting phones (Reset PIN included) forgets those too.
    lazy var trust = TrustStore.forCurrentUser(connections: lastConnected)
    /// One store for the server and the Security panel, so a level or PIN change is the one the server reads.
    let pin = PinStore.forCurrentUser()
    /// The Wi-Fi pairings, forgotten with the trusted phones.
    let paired = PairedLinks.forCurrentUser()
    let lastConnected = LastConnected.forCurrentUser()
    let networkSettings = NetworkSettings.forCurrentUser()
    private var statusItem: NSStatusItem?
    var host: SessionHost?
    /// The Integrations window's switches and what they run; nothing runs while every one is off.
    private var dashboard: MacDashboard?
    /// Holds the Mac off while another user is switched in or the screen is locked; started once at launch.
    private var sessionWatch: SessionWatch?
    private var server: RfcommServer?
    var network: NetworkServer?
    var notifier: Notifier?
    /// The Wi-Fi row's hint: off, listening, or why not.
    var networkHint = NetworkHint.off
    private var status = StatusText.starting
    /// The card for the file moving to or from the phone; the menu's Transfers row brings it back after Close.
    private lazy var transfers = TransferPanel()
    /// The drop circle: files dragged onto it go to the phone in use. Armed only while a phone is connected.
    private lazy var dragWatch = DragWatch { [weak self] paths in self?.send(paths) }
    /// The menu's "Pair a phone" QR code.
    let qrPanel = QrPanel()
    /// The "allow Edgepad again" line while it is still the status, so a grant clears it whatever language it is in.
    private var updatedNotice: String?
    var newerVersion: Version?
    let updater = MacUpdater()
    weak var updateParent: NSMenuItem?
    /// Percent of the update downloaded so far, for a menu that opens mid-download. Main thread only.
    var updatePercent = 0
    let updateChoice = UpdateChoice(
        path: AppSupport.path + "/Edgepad/update-choice.txt")
    /// The menu-bar item may stay clickable under the app-modal alert, and a second Forget would lift the hold while
    /// the first was still open.
    var forgetting = false
    /// The same guard for the Security panel.
    var securing = false
    /// And for the macro editor, which is also held like Forget.
    private var editingMacros = false
    /// The first-run question (Wi-Fi and clipboard) is put once input control is settled, a phone has connected or
    /// the owner has opened the menu, so it does not land on top of the system prompts.
    var firstRunQuestionDue = false
    private var bluetoothRetryPending = false
    private var permissionTimer: Timer?
    private var bluetoothPower: BluetoothPower?
    var updateTimer: Timer?
    private var badged = false
    /// The last inputReady the poll saw, so the phone is told (TEXT 18) only on a change.
    private var lastReady = AXIsProcessTrusted() && CGPreflightPostEventAccess()
    /// A count, not a flag: the Wi-Fi question and the trust question can be open one over the other, and the first to
    /// close must not clear the "!" while the other still waits.
    var openQuestions = 0
    /// Set once the owner has opened the menu, which the first-run question waits for at the latest.
    var menuSeen = false

    var inputReady: Bool { AXIsProcessTrusted() && CGPreflightPostEventAccess() }

    /// The menu bar item's rectangle on screen, which the pairing panel grows from; nil when it cannot be found.
    private func statusItemRect() -> NSRect? {
        guard let button = statusItem?.button, let window = button.window else { return nil }
        return window.convertToScreen(button.convert(button.bounds, to: nil))
    }

    func applicationDidFinishLaunching(_ notification: Notification) {
        if exitIfAlreadyRunning() { return }
        CrashRecord.copyNewAsync()

        let item = NSStatusBar.system.statusItem(withLength: NSStatusItem.variableLength)
        item.button?.image = MenuBarMark.image()
        let menu = NSMenu()
        menu.delegate = self
        item.menu = menu
        statusItem = item
        refreshButton()

        notifier = Notifier(onClick: { [weak self] id in
            if id == "update" { self?.openRelease() }
        })
        // A pairing key the Keychain cannot give back: that phone pairs again, and the owner is told once.
        paired.keyUnreadable = { [weak self] name in
            DispatchQueue.main.async {
                self?.notifier?.post(
                    id: "pair-again", title: "Edgepad",
                    body: tr(
                        "Note_PairAgain", "%1$@ has to pair again. Pair it from the phone.",
                        name.isEmpty ? tr("Net_Phone", "A phone") : name))
            }
        }
        let firstRun = !networkSettings.hasChoice && !UserDefaults.standard.bool(forKey: Self.welcomedKey)
        if firstRun {
            welcome()
        } else if networkSettings.hasChoice {
            ClipboardSetting.adoptEarlierDefault()
        }
        notifier?.requestPermission()

        // Without them macOS silently discards every event this app posts.
        Log.write(
            "Input access: accessibility=\(AXIsProcessTrusted()), eventPosting=\(CGPreflightPostEventAccess())"
        )
        _ = requestAccessibility()

        let identity = LinkIdentity.forCurrentUser(name: Host.current().localizedName ?? "Mac")
        let host = SessionHost(
            trust: trust,
            pin: pin,
            askTrust: { [weak self] in self?.askTrust($0, $1) ?? false },
            identity: identity,
            onStatus: { [weak self] in self?.setStatus($0) })
        // inputReady, not Accessibility alone: with event posting denied every tap is dropped, so the phone must hear it.
        host.inputBlocked = { [weak self] in !(self?.inputReady ?? true) }
        host.onFileArrived = { [weak self] path in
            self?.transfers.received = OpenTarget.received(destination: MacTransfers.destination, saved: path)
            self?.transfers.finished(
                tr("Xfer_Received", "Received"),
                name: StatusText.middleTruncated((path as NSString).lastPathComponent),
                failed: false, sending: false, cancelled: false)
        }
        host.onTransfer = { [weak self] sending, phone, name, done, size, active in
            self?.transfers.progress(
                sending: sending, phone: phone, name: name, done: done, size: size, active: active)
        }
        host.onReceiveEnded = { [weak self] name, code in
            guard let failure = TransferFailure.receive(code) else { return }
            self?.transfers.finished(
                Self.notReceivedLine(failure), name: StatusText.middleTruncated(name), failed: true, sending: false,
                cancelled: failure == .cancelled, stopped: failure == .stopped)
        }
        host.onFolderAnnounced = { [weak self] folder in
            self?.transfers.announced(files: folder.files, bytes: folder.bytes, folder: folder.name)
        }
        host.onLinkEnded = { [weak self] in self?.transfers.linkEnded() }
        host.onTransferHeld = { [weak self] held in self?.transfers.held(held) }
        host.onPhoneNotification = { [weak self] notification, card in
            self?.notifier?.showPhone(notification, card: card)
        }
        host.onPhoneCardsGone = { [weak self] cards in self?.notifier?.withdrawPhone(cards: cards) }
        notifier?.onReply = { [weak host] card, text in
            guard !text.isEmpty else { return }
            host?.replyToPhone(card: card, text: text)
        }
        transfers.onPause = { [weak host] sending in host?.pauseTransfer(sending: sending) ?? false }
        transfers.onResume = { [weak host] sending in host?.resumeTransfer(sending: sending) ?? false }
        transfers.onStop = { [weak host] sending in host?.stopTransfer(sending: sending) }
        // Off the main queue: a file read and rewrite has no place on the path that admits a phone.
        // The generation is read here, at admit, so a Forget that lands before the write leaves the phone forgotten.
        host.onVerified = { [lastConnected] address in
            let since = lastConnected.generation
            DispatchQueue.global(qos: .utility).async { lastConnected.record(address, since: since) }
        }
        // Before either server starts, so every phone that goes live gets its side of the integrations.
        let dashboard = MacDashboard(version: runningVersion)
        dashboard.changed = { [weak host] in host?.dashboardChanged() }
        dashboard.codexRetrust = { [weak self] in
            self?.notifier?.post(
                id: "codex-trust", title: tr("Note_CodexTrustTitle", "Codex needs your OK again"),
                body: tr(
                    "Note_CodexTrustBody",
                    "Edgepad was updated. In Codex, type /hooks and trust Edgepad, or phone approvals stay in the "
                        + "terminal."))
        }
        host.dashboard = dashboard
        dashboard.start()
        self.dashboard = dashboard
        self.host = host
        let watch = SessionWatch(
            hold: { [weak self] in self?.host?.holdOff() }, resume: { [weak self] in self?.host?.resume() })
        watch.start()
        sessionWatch = watch

        // Off until the owner says yes (network.txt); only a phone that proves itself is handed to the host.
        network = NetworkServer(
            identity: identity,
            paired: paired,
            trust: trust,
            prompt: PairingPanel(
                origin: { [weak self] in self?.statusItemRect() },
                announce: { [weak self] in
                    self?.setStatus(StatusText.pairing($0))
                    self?.notifier?.post(
                        id: "pair", title: tr("Note_PairTitle", "Pair %1$@?", $0),
                        body: tr("Note_PairBody", "Type the pairing code shown on the phone."))
                }),
            host: host,
            onPaired: { [weak self] in self?.setStatus(StatusText.paired($0)) })
        network?.qr.allowed = UserDefaults.standard.bool(forKey: Self.qrPairingKey)
        if networkSettings.hasChoice {
            applyNetwork()
        } else {
            firstRunQuestionDue = true
        }
        // Bluetooth after Wi-Fi: publishing the RFCOMM record waits on the main thread while macOS asks for the
        // Bluetooth permission, and a Wi-Fi phone must not wait on that answer too. applyNetwork() sets only the
        // Wi-Fi hint, so the status line still ends with Bluetooth's own and the update notice.
        server = RfcommServer(host: host, onStatus: { [weak self] in self?.setStatus($0) })
        startServer()
        // After the start, whose failure would otherwise overwrite the hint at once.
        noteUpdatedVersion()
        watchInputPermission()

        // A sleeping Mac may come back without its Bluetooth record or its listener.
        NSWorkspace.shared.notificationCenter.addObserver(
            forName: NSWorkspace.didWakeNotification, object: nil, queue: .main
        ) { [weak self] _ in self?.listenAgain() }
        // And Bluetooth switched off and on: the record does not necessarily survive it.
        bluetoothPower = BluetoothPower { [weak self] on in
            guard let self else { return }
            if on {
                // Bluetooth only: listenAgain() would also restart Wi-Fi, closing every live Wi-Fi link.
                self.server?.stop()
                self.startServer()
            } else {
                self.server?.stop()
                if self.host?.hasPhone != true {
                    self.setStatus(StatusText.bluetoothProblem(denied: false, off: true))
                }
            }
        }

        scheduleUpdateChecks()
    }

    /// Opening Edgepad again while it runs shows where it is instead of replacing it.
    func applicationShouldHandleReopen(_ sender: NSApplication, hasVisibleWindows flag: Bool) -> Bool {
        statusItem?.button?.performClick(nil)
        return false
    }

    /// A second copy of the same version says so and exits; a different version takes over from the running one, as
    /// a newer exe does on Windows. True when this copy is leaving.
    private func exitIfAlreadyRunning() -> Bool {
        guard let bundleId = Bundle.main.bundleIdentifier else { return false }
        let others = NSRunningApplication.runningApplications(withBundleIdentifier: bundleId)
            .filter { $0 != NSRunningApplication.current }
        let versions = others.map { other in
            other.bundleURL.flatMap { Bundle(url: $0)?.infoDictionary?["CFBundleShortVersionString"] as? String }
        }
        switch SingleInstance.decide(mine: runningVersion, others: versions) {
        case .takeOver:
            for other in others {
                _ = other.terminate()
            }
            // terminate() only asks. Until the old copy is gone it holds the Wi-Fi port, and a listener started now
            // would fall back to a random port for the whole run.
            let deadline = Date().addingTimeInterval(Self.takeOverWaitSeconds)
            while others.contains(where: { !$0.isTerminated }) && Date() < deadline {
                RunLoop.current.run(until: Date().addingTimeInterval(0.1))
            }
            if others.contains(where: { !$0.isTerminated }) {
                // Two copies would fight over Bluetooth and the Wi-Fi port, so this one leaves, as on Linux.
                let alert = NSAlert()
                alert.messageText = tr(
                    "App_StillRunning", "Edgepad is still running. Quit it from the menu bar, then start this one.")
                NSApp.activate(ignoringOtherApps: true)
                alert.addButton(withTitle: tr("Common_Close", "Close"))
                alert.runModal()
                NSApp.terminate(nil)
                return true
            }
            return false
        case .exitWithNotice:
            let alert = NSAlert()
            alert.messageText = tr("App_AlreadyRunning", "Edgepad is already running.")
            alert.informativeText = tr(
                "App_AlreadyRunningBody",
                "Find it in the menu bar, at the right. Hold Command and drag to reorder icons.")
            NSApp.activate(ignoringOtherApps: true)
            alert.addButton(withTitle: tr("Common_Close", "Close"))
            alert.runModal()
            NSApp.terminate(nil)
            return true
        }
    }

    /// What macOS is about to ask, said before it asks.
    private func welcome() {
        let alert = NSAlert()
        alert.messageText = tr("App_Welcome", "Edgepad lives in the menu bar")
        alert.informativeText = tr(
            "App_WelcomeBody",
            "macOS will now ask for what Edgepad needs. Bluetooth, to hear your phone. Device Control, to move the "
                + "pointer and press keys. Notifications, to tell you when a phone asks to connect. Your Desktop, "
                + "Documents or Downloads folder, only when the phone asks for a screenshot or recording.")
        alert.addButton(withTitle: tr("Welcome_SetUp", "Set up"))
        NSApp.activate(ignoringOtherApps: true)
        alert.runModal()
        alert.window.orderOut(nil)
        UserDefaults.standard.set(true, forKey: Self.welcomedKey)
    }

    /// The first run of a new version with the permission gone: the ad hoc signature changes with every build.
    private func noteUpdatedVersion() {
        let defaults = UserDefaults.standard
        let last = defaults.string(forKey: Self.lastVersionKey)
        defaults.set(runningVersion, forKey: Self.lastVersionKey)
        if let last, last != runningVersion, !inputReady {
            let notice = tr("App_UpdatedAllow", "Updated: allow Edgepad again in Device Control")
            updatedNotice = notice
            setStatus(notice)
        }
    }

    /// Looks at the input permission once a second for the life of the app, so the badge and the phone follow a grant
    /// and a later revoke alike, and the first-run question comes the moment the owner has granted it.
    private func watchInputPermission() {
        guard permissionTimer == nil else { return }
        permissionTimer = Timer.scheduledTimer(withTimeInterval: Self.permissionPollSeconds, repeats: true) {
            [weak self] _ in
            guard let self else { return }
            self.refreshButton()
            // The phone hears a grant (or a revoke) here too, from the poll that already runs.
            let ready = self.inputReady
            if ready != self.lastReady {
                self.lastReady = ready
                self.host?.inputStateChanged()
            }
            if self.inputReady {
                if self.status == self.updatedNotice {
                    self.updatedNotice = nil
                    self.setStatus(StatusText.waiting)
                }
                self.askFirstRunIfDue()
            }
        }
    }

    /// The badge, the tooltip and the "!" that says a question waits.
    func refreshButton() {
        guard let button = statusItem?.button else { return }
        let missing = !inputReady
        if missing != badged {
            badged = missing
            button.image = MenuBarMark.image(badged: missing)
        }
        button.title = openQuestions > 0 ? "!" : ""
        button.setAccessibilityLabel(
            openQuestions > 0 ? tr("App_QuestionWaiting", "Edgepad, a question is waiting") : nil)
        button.toolTip =
            missing
            ? tr("App_TipBlocked", "Edgepad cannot control this Mac yet") : tr("App_TipStatus", "Edgepad: %1$@", status)
    }

    /// With Start at login the app can launch before Bluetooth is ready or its permission prompt is answered, so a
    /// failed start is tried again rather than left for good.
    private func startServer() {
        guard server?.start() == false else { return }
        let authorization = CBManager.authorization
        // The retry re-enters here every 30 s; a Wi-Fi phone in use keeps its line.
        if host?.hasPhone != true {
            setStatus(
                StatusText.bluetoothProblem(
                    denied: authorization == .denied || authorization == .restricted, off: bluetoothOff))
        }
        guard !bluetoothRetryPending else { return }
        bluetoothRetryPending = true
        Timer.scheduledTimer(withTimeInterval: Self.bluetoothRetrySeconds, repeats: false) { [weak self] _ in
            self?.bluetoothRetryPending = false
            self?.startServer()
        }
    }

    private var bluetoothOff: Bool {
        IOBluetoothHostController.default()?.powerState == kBluetoothHCIPowerStateOFF
    }

    /// After sleep: withdraw and publish the Bluetooth record again, and listen again on Wi-Fi.
    private func listenAgain() {
        server?.stop()
        startServer()
        if networkSettings.load().enabled {
            applyNetwork()
        }
    }

    /// Releases everything the phone was holding down before the app goes.
    func applicationWillTerminate(_ notification: Notification) {
        // Before the host stops: stopping the watch ends any hold it started.
        sessionWatch?.stop()
        dragWatch.disarm()
        network?.stop()
        server?.stop()
        host?.stop()
        // After the phones: hook.json and the socket go, so a hook finds nothing and the agent asks as usual.
        dashboard?.stop()
    }

    func menuNeedsUpdate(_ menu: NSMenu) {
        menu.removeAllItems()
        menuSeen = true
        menu.addItem(statusRow())
        if let phone = host?.viewingPhone {
            menu.addItem(disabled(tr("Viewing_Now", "%1$@ is viewing this screen", phone)))
            menu.addItem(item(tr("Xfer_Stop", "Stop"), #selector(stopViewing)))
        }
        if let version = newerVersion, updateChoice.shouldShow(version, now: Date()) {
            menu.addItem(updateRow(version))
        }
        // Newer macOS tracks event posting separately from the Accessibility trust, under the
        // same pane. Either one missing means input goes nowhere.
        if !inputReady {
            menu.addItem(
                item(tr("Menu_AllowControl", "Allow Edgepad to control this Mac…"), #selector(allowAccessibility)))
            let steps = disabled(Self.permissionSteps)
            steps.indentationLevel = 1
            menu.addItem(steps)
        }
        menu.addItem(.separator())
        menu.addItem(
            host?.hasPhone == true
                ? item(tr("Menu_SendFile", "Send a file…"), #selector(sendFile))
                : disabled(tr("Menu_SendFileNoPhone", "Send a file… (no phone connected)")))
        if transfers.running {
            menu.addItem(item(tr("Menu_Transfers", "Transfers"), #selector(showTransfers)))
        }
        menu.addItem(item(tr("Menu_Macros", "Macros…"), #selector(showMacros)))
        let clipboardMenu = NSMenu()
        let clipboard = item(tr("Menu_Clipboard", "Share clipboard"), #selector(toggleClipboard))
        clipboard.state = ClipboardSetting.enabled ? .on : .off
        clipboard.toolTip = tr("Menu_ClipboardTip", "Copy on one, paste on the other: text and images.")
        clipboardMenu.addItem(clipboard)
        menu.addItem(group(tr("Menu_Group_Clipboard", "Clipboard"), clipboardMenu))
        menu.addItem(.separator())
        let connectionsMenu = NSMenu()
        let wifi = item(wifiTitle(), #selector(toggleNetwork))
        wifi.state = networkSettings.load().enabled ? .on : .off
        wifi.toolTip = tr(
            "Menu_WifiTip", "Wi-Fi only on a Mac: USB tethering needs a driver macOS does not include.")
        connectionsMenu.addItem(wifi)
        // Only while listening and Pair with a QR code is on: a QR code names the port and addresses a phone
        // reaches this Mac on.
        let qrOn = UserDefaults.standard.bool(forKey: Self.qrPairingKey)
        if qrOn, networkSettings.load().enabled, network?.port != nil {
            connectionsMenu.addItem(item(tr("Pair_Window", "Pair a phone"), #selector(showPairQr)))
        }
        let names = SecurityPanel.levelNames
        let level = names.indices.contains(pin.level - 1) ? names[pin.level - 1] : ""
        connectionsMenu.addItem(item(tr("Menu_Security", "Security… (%1$@)", level), #selector(showSecurity)))
        let qrSwitch = item(QrPairing.settingName, #selector(toggleQrPairing))
        qrSwitch.state = qrOn ? .on : .off
        connectionsMenu.addItem(qrSwitch)
        let wake = item(tr("Menu_Wake", "Let your phone wake this Mac from sleep"), #selector(toggleWake))
        wake.state = WakeSetting.isOn() ? .on : .off
        connectionsMenu.addItem(wake)
        menu.addItem(group(tr("Menu_Group_Connections", "Connections"), connectionsMenu))
        let integrationsMenu = NSMenu()
        integrationsMenu.addItem(item(tr("Menu_Stats", "Stats…"), #selector(showIntegrations)))
        let developer = item(tr("Menu_DeveloperMode", "Developer mode"), #selector(toggleDeveloper))
        let developerOn = dashboard?.settings.flag(IntegrationSettings.developer) == true
        developer.state = developerOn ? .on : .off
        integrationsMenu.addItem(developer)
        integrationsMenu.addItem(
            item(tr("Menu_ForDevelopers", "For developers…"), #selector(showDeveloperIntegrations)))
        menu.addItem(group(tr("Menu_Group_Integrations", "Integrations"), integrationsMenu))
        let settingsMenu = NSMenu()
        let login = item(tr("Menu_Login", "Start at login"), #selector(toggleLogin))
        login.state = SMAppService.mainApp.status == .enabled ? .on : .off
        settingsMenu.addItem(login)
        let updates = item(tr("Menu_DailyUpdates", "Check for updates daily"), #selector(toggleDailyUpdates))
        updates.state = checksDaily ? .on : .off
        settingsMenu.addItem(updates)
        let phoneNotify = item(
            tr("Menu_PhoneNotifications", "Show phone notifications"), #selector(togglePhoneNotifications))
        phoneNotify.state = PhoneNotifySetting.isOn() ? .on : .off
        settingsMenu.addItem(phoneNotify)
        // Under its row while the phone's own switch is off; the row above is never shut for it.
        if host?.phoneNotifyOffOnPhone == true {
            settingsMenu.addItem(
                disabled(
                    tr(
                        "Hint_PhoneNotify",
                        "Also turn on in Edgepad on your phone: "
                            + "Settings > Sharing > Send phone notifications to laptop")))
        }
        let transferNotify = item(
            tr("Menu_TransferNotifications", "Show file transfer notifications"),
            #selector(toggleTransferNotifications))
        transferNotify.state = TransferNotifySetting.isOn() ? .on : .off
        settingsMenu.addItem(transferNotify)
        let dropCircle = item(tr("Menu_DropCircle", "Drop circle"), #selector(toggleDropCircle))
        dropCircle.state = DragWatch.enabled ? .on : .off
        settingsMenu.addItem(dropCircle)
        settingsMenu.addItem(item(tr("Menu_Documentation", "Documentation"), #selector(openDocumentation)))
        settingsMenu.addItem(item(tr("Menu_Support", "Email support"), #selector(openSupport)))
        settingsMenu.addItem(item(tr("Menu_OpenLog", "Open log"), #selector(openLog)))
        settingsMenu.addItem(item(tr("Menu_About", "About Edgepad"), #selector(showAbout)))
        menu.addItem(group(tr("Menu_Group_Settings", "Settings"), settingsMenu))
        menu.addItem(.separator())
        let quit = item(tr("Menu_Quit", "Quit Edgepad"), #selector(quit))
        quit.keyEquivalent = "q"
        menu.addItem(quit)
        // On the next turn: the menu is open now, and the question is a modal alert.
        DispatchQueue.main.async { [weak self] in self?.askFirstRunIfDue() }
    }

    /// The status in full-strength text: a disabled row is dimmed, and this is the line the owner came to read.
    private func statusRow() -> NSMenuItem {
        let row = disabled(status)
        row.attributedTitle = NSAttributedString(
            string: status, attributes: [.foregroundColor: NSColor.labelColor, .font: NSFont.menuFont(ofSize: 0)])
        return row
    }

    func setStatus(_ text: String) {
        // A session that ends resets the line to Waiting; with Bluetooth off, that would hide why nothing connects.
        status =
            text == StatusText.waiting && bluetoothOff ? StatusText.bluetoothProblem(denied: false, off: true) : text
        refreshButton()
        // Every connect and disconnect sets the status, so the drop circle's watch follows the phone from here.
        dragWatch.arm(phone: host?.phoneShown)
        if host?.hasPhone == true {
            DispatchQueue.main.async { [weak self] in self?.askFirstRunIfDue() }
        }
    }

    func item(_ title: String, _ action: Selector) -> NSMenuItem {
        let row = NSMenuItem(title: title, action: action, keyEquivalent: "")
        row.target = self
        return row
    }

    func group(_ title: String, _ submenu: NSMenu) -> NSMenuItem {
        let row = NSMenuItem(title: title, action: nil, keyEquivalent: "")
        row.submenu = submenu
        return row
    }

    func disabled(_ title: String) -> NSMenuItem {
        let row = NSMenuItem(title: title, action: nil, keyEquivalent: "")
        row.isEnabled = false
        return row
    }

    private func requestAccessibility() -> Bool {
        let key = kAXTrustedCheckOptionPrompt.takeUnretainedValue() as String
        return AXIsProcessTrustedWithOptions([key: true] as CFDictionary)
    }

    func open(_ text: String) {
        if let url = URL(string: text), NSWorkspace.shared.open(url) { return }
        tell(tr("Alert_OpenFailed", "Could not open the link"), text)
    }

    @objc private func showAbout() {
        NSApp.activate(ignoringOtherApps: true)
        NSApp.orderFrontStandardAboutPanel(options: [
            .credits: NSAttributedString(
                string: "https://getedgepad.com\n" + tr("Alert_Credits", "Fonts and icons: Lato, Lucide."))
        ])
    }

    @objc private func allowAccessibility() {
        // Newer macOS tracks event posting separately from the Accessibility trust. Asking for
        // both at once can stack two identical dialogs, so the second is only requested once the
        // first is granted; the menu item stays until both are. On macOS 27 neither call prompts
        // and the app is never listed on its own, so the pane is opened for a manual add: the +
        // button, Edgepad switched on including its Events switch, if shown.
        if !AXIsProcessTrusted() {
            _ = requestAccessibility()
        } else {
            _ = CGRequestPostEventAccess()
        }
        open(Self.accessibilityPaneUrl)
        watchInputPermission()
    }

    @objc private func toggleLogin() {
        setLogin(SMAppService.mainApp.status != .enabled)
    }

    /// Registers or unregisters the login item, and says so when macOS wants the owner's approval or refuses.
    func setLogin(_ on: Bool) {
        do {
            if on {
                try SMAppService.mainApp.register()
            } else {
                try SMAppService.mainApp.unregister()
            }
        } catch {
            Log.write("Could not change start at login: \(error.localizedDescription)")
            tell(tr("Alert_LoginFailed", "Could not change Start at login"), error.localizedDescription)
            return
        }
        if on && SMAppService.mainApp.status == .requiresApproval {
            tell(
                tr("Alert_LoginApproval", "Allow Edgepad to start at login"),
                tr("Alert_LoginApprovalBody", "Allow Edgepad in System Settings › General › Login Items."))
            SMAppService.openSystemSettingsLoginItems()
        }
    }

    /// A one-button alert titled with what happened.
    func tell(_ title: String, _ text: String, style: NSAlert.Style = .warning) {
        let alert = NSAlert()
        alert.alertStyle = style
        alert.messageText = title
        alert.informativeText = text
        alert.addButton(withTitle: tr("Common_Close", "Close"))
        NSApp.activate(ignoringOtherApps: true)
        _ = alert.runModal()
        alert.window.orderOut(nil)
    }

    @objc private func toggleClipboard() {
        ClipboardSetting.enabled.toggle()
        host?.dashboardChanged()
    }

    @objc private func togglePhoneNotifications() {
        PhoneNotifySetting.set(!PhoneNotifySetting.isOn())
        host?.phoneNotifyChanged()
        host?.dashboardChanged()
    }

    @objc private func toggleTransferNotifications() {
        TransferNotifySetting.set(!TransferNotifySetting.isOn())
    }

    @objc private func toggleDropCircle() {
        DragWatch.enabled.toggle()
        dragWatch.arm(phone: host?.phoneShown)
    }

    @objc private func openLog() {
        Log.write("Log opened")
        NSWorkspace.shared.open(URL(fileURLWithPath: Log.filePath))
    }

    @objc private func openDocumentation() {
        open(Self.documentationUrl)
    }

    @objc private func openSupport() {
        open(Self.supportLink)
    }

    /// Held like the Security panel, for the same reason, and guarded against a second click under the modal alert.
    /// Finder's Open With, and a file dropped on the icon: sent to the phone in use, as the menu's Send a file does.
    func application(_ sender: NSApplication, openFiles filenames: [String]) {
        guard host?.hasPhone == true else {
            tell(
                tr("Alert_NoPhone", "No phone is connected"),
                tr("Alert_NoPhoneBody", "Connect a phone to Edgepad, then send the file again."))
            sender.reply(toOpenOrPrint: .failure)
            return
        }
        send(filenames)
        sender.reply(toOpenOrPrint: .success)
    }

    @objc private func sendFile() {
        let panel = NSOpenPanel()
        panel.canChooseFiles = true
        panel.canChooseDirectories = true
        panel.allowsMultipleSelection = true
        panel.message = tr("Alert_ChooseFiles", "Choose files to send to the phone")
        panel.prompt = tr("Common_Send", "Send")
        NSApp.activate(ignoringOtherApps: true)
        guard panel.runModal() == .OK else { return }
        send(panel.urls.map(\.path))
    }

    @objc private func showTransfers() {
        transfers.showAgain()
    }

    @objc private func stopViewing() {
        host?.stopViewing()
    }

    /// Queues each file, and each file of a folder, for the phone in use; the sender takes them one at a time.
    private func send(_ paths: [String]) {
        for path in paths {
            var isFolder: ObjCBool = false
            guard FileManager.default.fileExists(atPath: path, isDirectory: &isFolder) else { continue }
            if isFolder.boolValue {
                sendFolder(path)
                continue
            }
            let name = StatusText.middleTruncated((path as NSString).lastPathComponent)
            let size = (try? FileManager.default.attributesOfItem(atPath: path))?[.size] as? UInt64
            transfers.expect(files: 1, bytes: size ?? 0)
            transfers.queued(1)
            host?.sendFile(path) { [weak self] code in
                self?.transfers.answered()
                self?.transfers.finished(
                    Self.sentLine(code, path: path), name: name, failed: code != .saved, sending: true,
                    cancelled: code == .cancelled, stopped: code == .stopped)
            }
        }
    }

    /// A folder that is not sent says why in the menu and on the transfer card.
    private func refuseFolder(_ name: String, _ why: String) {
        setStatus(why)
        transfers.finished(why, name: name, failed: true, sending: true, cancelled: false)
    }

    /// A folder goes file by file, named `Top/sub/file`, once the phone names FEATURE folders too. The card counts its
    /// files, says how it ended at the last one, and reports a file that failed at once.
    private func sendFolder(_ path: String) {
        let folderName = StatusText.middleTruncated((path as NSString).lastPathComponent)
        guard host?.foldersOn == true else {
            refuseFolder(folderName, tr("Status_FoldersNeedBoth", "Sub-folders need Edgepad 5.5 on both devices."))
            return
        }
        let plan = FolderWalker.walk(path)
        guard !plan.tooMany else {
            refuseFolder(folderName, tr("Status_FolderTooMany", "That folder holds more than 20,000 files"))
            return
        }
        guard let top = plan.top, !plan.items.isEmpty else {
            refuseFolder(folderName, tr("Status_FolderEmpty", "That folder has no files to send"))
            return
        }
        let name = StatusText.middleTruncated(top)
        transfers.expect(files: plan.items.count, bytes: plan.bytes, folder: top)
        if plan.skipped > 0 {
            setStatus(tr("Status_FolderSkipped", "Not sent from this folder: %1$@", "\(plan.skipped)"))
        }
        // The last file's line is the one that stays, so it says how the folder went and not only that file.
        var failure: XferCode?
        transfers.queued(plan.items.count)
        host?.sendFolder(plan) { [weak self] index, code in
            self?.transfers.answered()
            // A Stop after a real failure does not take its place.
            if code != .saved && (failure == nil || code != .stopped) { failure = code }
            guard code != .saved || index == plan.items.count - 1 else { return }
            let outcome = failure ?? code
            // A success that left files out says so, switch or no switch: they would go missing unnoticed.
            var line = Self.sentLine(outcome, path: plan.items[index].path)
            if outcome == .saved, plan.skipped > 0 {
                line += ". " + tr("Status_FolderSkipped", "Not sent from this folder: %1$@", "\(plan.skipped)")
            }
            self?.transfers.finished(
                line, name: name, failed: outcome != .saved, sending: true, cancelled: outcome == .cancelled,
                stopped: outcome == .stopped, leftOut: plan.skipped > 0)
        }
    }

    private static func notReceivedLine(_ failure: TransferFailure) -> String {
        let reason: String
        switch failure {
        case .damaged: reason = tr("Xfer_ReasonDamaged", "it arrived damaged")
        case .writeFailed: reason = tr("Xfer_ReasonWrite", "it could not be saved")
        case .rejected: reason = tr("Xfer_ReasonRejected", "this Mac could not take it")
        case .cancelled, .stopped: reason = tr("Xfer_ReasonCancelled", "it was cancelled")
        case .timedOut: reason = tr("Xfer_ReasonTimedOut", "the phone stopped answering")
        case .linkLost: reason = tr("Xfer_ReasonLost", "the phone disconnected")
        }
        return tr("Xfer_NotReceived", "Not received: %1$@", reason)
    }

    /// What became of a send, without the name: the card's first line has it.
    private static func sentLine(_ code: XferCode, path: String) -> String {
        let reason: String
        switch code {
        case .saved: return tr("Xfer_SentWord", "Sent")
        case .badHash: reason = tr("Xfer_ReasonDamaged", "it arrived damaged")
        case .rejected: reason = tr("Xfer_ReasonRejectedPhone", "the phone could not take it")
        case .writeFailed:
            // The sender ends a file it cannot read with the same code as a phone that cannot save it.
            reason =
                FileManager.default.isReadableFile(atPath: path)
                ? tr("Xfer_ReasonWrite", "it could not be saved")
                : tr("Xfer_ReasonUnreadable", "this laptop could not read it")
        case .cancelled, .stopped: reason = tr("Xfer_ReasonCancelled", "it was cancelled")
        case .busy: reason = tr("Xfer_ReasonBusy", "the phone was busy with another file")
        case .timedOut: reason = tr("Xfer_ReasonTimedOut", "the phone stopped answering")
        case .sessionEnded: reason = tr("Xfer_ReasonLost", "the phone disconnected")
        case .ready, .progress, .paused, .resume: reason = tr("Xfer_ReasonNotSent", "it was not sent")
        }
        return tr("Xfer_NotSent", "Not sent: %1$@", reason)
    }

    @objc private func toggleDeveloper() {
        dashboard?.setDeveloper(dashboard?.settings.flag(IntegrationSettings.developer) != true)
    }

    @objc private func showDeveloperIntegrations() {
        dashboard?.showDevelopers()
    }

    @objc private func showIntegrations() {
        dashboard?.showWindow()
    }

    @objc private func showMacros() {
        guard !editingMacros, let host else { return }
        editingMacros = true
        host.holdOff()
        defer {
            host.resume()
            editingMacros = false
        }
        MacroEditorWindow(store: host.macros).run()
    }

    /// While an install runs, asks first. Quit anyway stops the install, whose cleanup removes the partial download,
    /// and the app ends once that is done.
    @objc private func quit() {
        guard updater.installing else {
            NSApp.terminate(nil)
            return
        }
        let alert = NSAlert()
        alert.messageText = tr("Update_QuitWhileDownloading", "An update is downloading. Quit anyway?")
        alert.addButton(withTitle: tr("Update_QuitAnyway", "Quit"))
        alert.addButton(withTitle: tr("Update_KeepDownloading", "Keep downloading"))
        NSApp.activate(ignoringOtherApps: true)
        guard alert.runModal() == .alertFirstButtonReturn else { return }
        updater.cancelForQuit { NSApp.terminate(nil) }
    }
}
