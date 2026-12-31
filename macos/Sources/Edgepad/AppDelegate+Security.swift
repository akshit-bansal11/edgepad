import AppKit
import EdgepadCore
import Foundation

extension AppDelegate {
    /// Asked first because it cannot be undone: every phone after it has to be trusted again. The connected phone,
    /// and any still being asked about, is hung up on, and connections are refused, while the question is open. If
    /// the trust file cannot be removed the owner is told, and the store refuses every phone until a later Forget
    /// succeeds. Reached from the Security window; true when the phones were forgotten (or the attempt was made).
    private func confirmForget() -> Bool {
        guard !forgetting else { return false }
        forgetting = true
        // A connected phone is a keyboard and could press Return or Escape on this dialog, so the owner could
        // never forget it. Hanging up is not enough, since the phone is still trusted and reconnects within
        // seconds, so nothing may connect until the question is answered.
        host?.holdOff()
        defer {
            host?.resume()
            forgetting = false
        }
        let alert = NSAlert()
        alert.alertStyle = .warning
        alert.messageText = tr("Alert_ForgetAll", "Forget all trusted phones?")
        let phones = trust.trustedPhones
        let which =
            phones.isEmpty
            ? tr("Alert_TheTrustedPhones", "the trusted phones")
            : tr("Alert_EveryTrustedPhone", "every trusted phone (%1$@)", phones.joined(separator: ", "))
        alert.informativeText = tr(
            "Alert_ForgetAllBody",
            "Forget %1$@? Each phone, this one included, will have to be trusted here again before it can use "
                + "this Mac.", which)
        // Cancel is first, so it is the default: a stray Return forgets nothing.
        alert.addButton(withTitle: tr("Common_Cancel", "Cancel"))
        alert.addButton(withTitle: tr("Common_Forget", "Forget")).hasDestructiveAction = true
        NSApp.activate(ignoringOtherApps: true)
        let answer = alert.runModal()
        alert.window.orderOut(nil)
        guard answer == .alertSecondButtonReturn else { return false }
        let forgotten = trust.forget()
        // A forgotten phone that had entered the PIN would otherwise skip it at level 2 after one mistaken yes.
        let verifiedForgotten = pin.forgetVerified()
        // Started before the hold ends (the defer above), so there is no instant in which a connection would
        // be taken.
        host?.stayQuiet()
        if !forgotten {
            tell(
                tr("Alert_ForgetFailed", "Could not forget the trusted phones"),
                tr(
                    "Alert_ForgetFailedBody",
                    "Their file could not be removed or emptied. No phone can connect while Edgepad stays running, "
                        + "but those phones will be trusted again when Edgepad starts. Choose Forget all trusted "
                        + "phones again, or delete the file yourself:\n\n%1$@", trust.filePath),
                style: .critical)
        }
        // The Wi-Fi pairings too, or a forgotten phone would resume its link and only meet the trust question, not
        // a new pairing. Still under the hold and the quiet period, so none can pair meanwhile.
        forgetPairedLinks()
        if !verifiedForgotten {
            tell(
                tr("Alert_ForgetPinFailed", "Could not forget the phones that entered the PIN"),
                tr(
                    "Alert_ForgetPinFailedBody",
                    "Their list could not be removed. While Edgepad stays running every phone is asked for the PIN "
                        + "on every connection, but those phones will skip it at “PIN once per phone” again when "
                        + "Edgepad starts. Choose Forget all trusted phones again, or delete pin-verified.txt "
                        + "yourself from:\n\n%1$@", pin.folder),
                style: .critical)
        }
        return true
    }

    /// Every trusted phone with the name the owner knows it by: a Wi-Fi phone's pairing name, else its address.
    private func trustedList() -> [(address: String, name: String, shown: String)] {
        let names = Dictionary(
            paired.list().map { ("link:" + $0.id.lowercased(), $0.name) }, uniquingKeysWith: { first, _ in first })
        let last = lastConnected.snapshot()
        return trust.trustedPhones.map { address in
            let name = names[address.lowercased()] ?? address
            return (
                address: address, name: name,
                shown: LastConnected.rowText(name: name, last: last(address))
            )
        }
    }

    /// Forgets one phone after asking. The Security window already holds phones off, so nothing can answer. The
    /// forgotten phone, and only it, is then refused for the quiet period of Forget all.
    private func confirmForgetOne(_ address: String, _ name: String) -> Bool {
        guard !forgetting else { return false }
        forgetting = true
        defer { forgetting = false }
        let alert = NSAlert()
        alert.alertStyle = .warning
        alert.messageText = tr("Alert_ForgetOne", "Forget %1$@?", name)
        alert.informativeText = tr(
            "Alert_ForgetOneBody", "It will have to be trusted here again before it can use this Mac.")
        alert.addButton(withTitle: tr("Common_Cancel", "Cancel"))
        alert.addButton(withTitle: tr("Common_Forget", "Forget")).hasDestructiveAction = true
        NSApp.activate(ignoringOtherApps: true)
        let answer = alert.runModal()
        alert.window.orderOut(nil)
        guard answer == .alertSecondButtonReturn else { return false }
        var failed = !trust.forgetOne(address)
        failed = !pin.forgetVerified(address) || failed
        if address.lowercased().hasPrefix("link:") {
            failed = !paired.forgetOne(String(address.dropFirst(5))) || failed
        }
        host?.stayQuiet(for: address)
        if failed {
            tell(
                tr("Alert_ForgetOneFailed", "Could not forget %1$@", name),
                tr(
                    "Alert_ForgetOneFailedBody",
                    "A file could not be rewritten, so it may still be trusted. The log has the reason."),
                style: .critical)
        }
        return true
    }

    /// Held like Forget, for the same reason: a connected phone is a keyboard and could answer the panel.
    @objc func showSecurity() {
        guard !securing else { return }
        securing = true
        host?.holdOff()
        defer {
            host?.resume()
            securing = false
        }
        SecurityPanel(
            pin: pin, trust: trust, forgetPairings: { [weak self] in self?.forgetPairedLinks() },
            forgetAll: { [weak self] in self?.confirmForget() ?? false },
            phones: { [weak self] in self?.trustedList() ?? [] },
            forgetOne: { [weak self] in self?.confirmForgetOne($0, $1) ?? false },
            hangUp: { [weak self] in self?.host?.stayQuiet() }
        ).run()
    }

    /// Forgets the Wi-Fi pairings, and tells the owner when they could not be. Every way of forgetting phones
    /// (Forget all trusted phones, Reset PIN in the Security panel) goes through here.
    private func forgetPairedLinks() {
        guard !paired.forget() else { return }
        tell(
            tr("Alert_PairingsFailed", "Could not forget the Wi-Fi pairings"),
            tr(
                "Alert_PairingsFailedBody",
                "Their file could not be removed or emptied. Paired phones cannot reconnect over Wi-Fi while "
                    + "Edgepad stays running, but they will be able to again the next time it starts. Choose Forget "
                    + "all trusted phones again, or delete paired-links.txt and pairings.txt yourself "
                    + "from:\n\n%1$@", paired.folder),
            style: .critical)
    }

    /// Asks whether to trust `phone`, and waits. Called by the session while it holds the phone's HELLO_ACK. A
    /// session that ends meanwhile (`ended`: a hold, a hang-up) is a no too, and takes the question down.
    func askTrust(_ phone: String, _ ended: Cancellation) -> Bool {
        guard !ended.isCancelled else { return false }
        setStatus(StatusText.asking(phone))
        // The alert may stay behind another app, so it is also said in a notification and by the "!" in the bar.
        notifier?.post(
            id: "trust", title: tr("Note_TrustTitle", "Trust %1$@?", phone),
            body: tr("Note_TrustBody", "%1$@ wants to connect. Choose Trust or Don’t Trust.", phone))
        openQuestions += 1
        refreshButton()
        defer {
            openQuestions -= 1
            refreshButton()
            notifier?.withdraw(id: "trust")
        }
        // A connected phone may not press Trust itself: its input is held while the question is up.
        let hold = PromptGate.shared.hold()
        defer { hold.close() }
        let alert = NSAlert()
        alert.alertStyle = .warning
        alert.messageText = tr("Alert_Trust", "Trust %1$@?", phone)
        let whatIsTrusted =
            phone.contains("\"")
            ? tr(
                "Alert_TrustQuoted",
                "The name in quotes is only what the phone calls itself; the address is what will be trusted.")
            : tr("Alert_TrustAddress", "The address is what will be trusted.")
        alert.informativeText = tr(
            "Alert_TrustBody",
            "%1$@ is asking to control this Mac’s pointer and keyboard. %2$@ Trust it only if it is yours. "
                + "With no answer in %3$@ seconds, it is not trusted.",
            phone, whatIsTrusted, "\(Int(Self.trustPromptSeconds))")
        // Don't Trust is first, so it is the default: a stray Return trusts nothing.
        alert.addButton(withTitle: tr("Common_DontTrust", "Don’t Trust"))
        let trustButton = alert.addButton(withTitle: tr("Common_Trust", "Trust"))
        trustButton.isEnabled = false
        // .common modes so the timers fire inside the modal loop. The time limit is checked by the poll below rather
        // than aborted by a one-shot timer, which would end a Security panel opened over the question instead.
        let deadline = Date().addingTimeInterval(Self.trustPromptSeconds)
        let enable = Timer(timeInterval: Self.trustButtonDelaySeconds, repeats: false) { _ in
            trustButton.isEnabled = true
        }
        // Polled on the main run loop rather than called back from end(), which can run inside another dialog's
        // action (Security holds phones off before its panel opens) where an abort would end the wrong loop. The
        // window goes at once; the loop is aborted only while it is this alert's, so a panel opened over the
        // question keeps its own, and the alert's loop ends at the next tick after that panel closes.
        let withdraw = Timer(timeInterval: Self.trustWithdrawPollSeconds, repeats: true) { _ in
            guard ended.isCancelled || Date() >= deadline else { return }
            alert.window.orderOut(nil)
            if NSApp.modalWindow === alert.window {
                NSApp.abortModal()
            }
        }
        RunLoop.main.add(enable, forMode: .common)
        RunLoop.main.add(withdraw, forMode: .common)
        // Raised by a Bluetooth event while another app is in front, which macOS may not let take the foreground.
        alert.window.level = .floating
        NSApp.activate(ignoringOtherApps: true)
        let answer = alert.runModal()
        // abortModal() ends the loop but leaves the window up, still looking like a question nobody will hear.
        alert.window.orderOut(nil)
        enable.invalidate()
        withdraw.invalidate()
        if ended.isCancelled {
            // A Trust click that raced the hold counts for nothing: the session is gone and reads no answer.
            Log.write("Withdrew the trust question about \(phone): its session ended")
            return false
        }
        let trusted = answer == .alertSecondButtonReturn
        Log.write(trusted ? "The owner trusted \(phone)" : "The owner did not trust \(phone)")
        return trusted
    }
}
