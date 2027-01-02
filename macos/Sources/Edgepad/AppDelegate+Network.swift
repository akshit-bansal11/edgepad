import AppKit
import EdgepadCore
import Foundation

extension AppDelegate {
    /// The row says the Mac supports Wi-Fi only; a hint is added only when something needs the owner's eye.
    func wifiTitle() -> String {
        guard networkSettings.load().enabled, let hint = networkHint.problem else {
            return tr("Menu_Wifi", "Wi-Fi connections")
        }
        return tr("Menu_WifiHint", "Wi-Fi connections (%1$@)", hint)
    }

    @objc func showPairQr() {
        guard let network else { return }
        qrPanel.open(network)
    }

    /// The Pair with a QR code switch. Turning it on first shows the risks and asks once; Cancel leaves it off. Off
    /// takes effect at once: an open QR panel closes, killing its code, and the Mac refuses QR pairings. Phones
    /// already paired stay paired either way.
    @objc func toggleQrPairing() {
        let on = !UserDefaults.standard.bool(forKey: Self.qrPairingKey)
        if on {
            let alert = NSAlert()
            alert.alertStyle = .warning
            alert.messageText = QrPairing.settingName
            alert.informativeText = QrPairing.risks
            // Cancel is first, so it is the default: a stray Return turns nothing on.
            alert.addButton(withTitle: tr("Common_Cancel", "Cancel"))
            alert.addButton(withTitle: tr("Alert_TurnOn", "Turn on"))
            NSApp.activate(ignoringOtherApps: true)
            let answer = alert.runModal()
            alert.window.orderOut(nil)
            guard answer == .alertSecondButtonReturn else { return }
        }
        UserDefaults.standard.set(on, forKey: Self.qrPairingKey)
        network?.qr.allowed = on
        if !on {
            qrPanel.close()
        }
    }

    /// The wake switch: it only decides whether phones are told this Mac's hardware address (TEXT 51) and named wake.
    /// Turned on, it points to "Wake for network access" in System Settings, which Edgepad never changes.
    @objc func toggleWake() {
        let on = !WakeSetting.isOn()
        WakeSetting.set(on)
        host?.wakeChanged()
        if on {
            tell(
                tr("Menu_Wake", "Let your phone wake this Mac from sleep"),
                tr(
                    "Wake_Mac",
                    "To let your phone wake this Mac, turn on \"Wake for network access\" in System Settings: "
                        + "Battery > Options on a laptop, Energy on a desktop."),
                style: .informational)
        }
    }

    /// The Wi-Fi switch. Turning it on says first what will happen, since macOS may ask about it; a no there leaves
    /// it off.
    @objc func toggleNetwork() {
        let on = !networkSettings.load().enabled
        if on
            && !confirmNetwork(
                yes: tr("Alert_TurnOn", "Turn on"), no: tr("Common_Cancel", "Cancel"), clipboard: false
            ).allowed
        {
            return
        }
        saveNetwork(on)
    }

    /// Puts the first-run question once input control is settled, a phone has connected or the menu was opened.
    func askFirstRunIfDue() {
        guard firstRunQuestionDue, openQuestions == 0, inputReady || host?.hasPhone == true || menuSeen else {
            return
        }
        firstRunQuestionDue = false
        askAboutNetwork()
    }

    /// The first run's one question, in two separate choices: Wi-Fi, and sharing the clipboard. Nothing listens until
    /// it is answered, and either answer is saved, so it is never asked again; the menu is the way back.
    private func askAboutNetwork() {
        let answer = confirmNetwork(yes: tr("Alert_Allow", "Allow"), no: tr("Alert_NotNow", "Not Now"), clipboard: true)
        if let share = answer.clipboard {
            ClipboardSetting.enabled = share
            // A phone that is already linked was told before this answer.
            host?.dashboardChanged()
        }
        // Off until ticked; a failure is told by setLogin and leaves it off.
        if answer.login == true {
            setLogin(true)
        }
        saveNetwork(answer.allowed)
    }

    /// Says what turning Wi-Fi on will do. `allowed` is true only for `yes`; `clipboard` is the checkbox, asked on
    /// the first run only, off until ticked.
    private func confirmNetwork(
        yes: String, no: String, clipboard: Bool
    ) -> (allowed: Bool, clipboard: Bool?, login: Bool?) {
        let alert = NSAlert()
        alert.messageText = tr("Alert_Network", "Let phones find this laptop?")
        alert.informativeText = tr(
            "Alert_NetworkBody",
            "Wi-Fi only on a Mac: USB tethering needs a driver macOS does not include. Phones on the same Wi-Fi "
                + "will be able to find this Mac and ask to pair. Nothing connects without the pairing code typed "
                + "here. macOS may ask whether Edgepad may find devices on your local network, and the firewall "
                + "whether it may accept incoming connections: allow both.")
        var box: NSButton?
        var loginBox: NSButton?
        if clipboard {
            let share = NSButton(
                checkboxWithTitle: tr("Menu_Clipboard", "Share clipboard"), target: nil, action: nil)
            share.state = .off
            let note = NSTextField(
                wrappingLabelWithString: tr(
                    "Menu_ClipboardTip", "Copy on one, paste on the other: text and images."))
            note.textColor = .secondaryLabelColor
            note.preferredMaxLayoutWidth = 280
            let login = NSButton(
                checkboxWithTitle: tr("Menu_Login", "Start at login"), target: nil, action: nil)
            login.state = .off
            let stack = NSStackView(views: [share, note, login])
            stack.orientation = .vertical
            stack.alignment = .leading
            stack.spacing = 4
            stack.setFrameSize(NSSize(width: 280, height: stack.fittingSize.height))
            alert.accessoryView = stack
            box = share
            loginBox = login
        }
        // The no is first, so it is the default: a stray Return turns nothing on.
        alert.addButton(withTitle: no)
        alert.addButton(withTitle: yes)
        openQuestions += 1
        refreshButton()
        NSApp.activate(ignoringOtherApps: true)
        let answer = alert.runModal()
        alert.window.orderOut(nil)
        openQuestions -= 1
        refreshButton()
        return (answer == .alertSecondButtonReturn, box.map { $0.state == .on }, loginBox.map { $0.state == .on })
    }

    /// Saves the owner's answer and acts on it. A setting that cannot be saved leaves things as they were.
    private func saveNetwork(_ on: Bool) {
        guard networkSettings.setEnabled(on) else {
            tell(
                tr("Alert_SaveFailed", "Could not save the setting"),
                tr("Alert_SaveFailedBody", "Nothing was changed. The log has the reason."), style: .critical)
            return
        }
        applyNetwork()
    }

    /// Listens or stops as network.txt says, and words the row's hint for it.
    func applyNetwork() {
        guard let network else { return }
        host?.endNetwork()
        let config = networkSettings.load()
        guard config.enabled else {
            network.stop()
            networkHint = .off
            return
        }
        networkHint = .starting
        network.start(port: config.port) { [weak self] hint in self?.networkHint = hint }
    }
}
