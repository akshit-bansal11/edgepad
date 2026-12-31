import AppKit
import EdgepadCore

/// The owner's way into `PinStore`: choose the security level, set the PIN, or give up on a forgotten PIN. Only ever
/// opened by the menu, under `RfcommServer.holdOff()`, because a connected phone is a keyboard and could otherwise
/// answer it, the twin of the Windows `SecurityWindow`.
///
/// Level and PIN are a working copy until Save, so closing the panel any other way changes nothing. Reset is the
/// exception on purpose: it is its own confirmed action, not a setting waiting for Save. No digit is ever logged.
final class SecurityPanel: NSObject, NSTextFieldDelegate {
    private static let width: CGFloat = 380
    static var levelNames: [String] {
        [
            tr("Sec_LevelTrust", "Trust only"), tr("Sec_LevelPinOnce", "PIN once per phone"),
            tr("Sec_LevelPinEvery", "PIN on every connection"),
        ]
    }

    private let pin: PinStore
    private let trust: TrustStore
    private let hangUp: () -> Void
    private let forgetPairings: () -> Void
    private let forgetAll: () -> Bool
    private let phones: () -> [(address: String, name: String, shown: String)]
    private let forgetOne: (String, String) -> Bool
    /// The phones the list shows, so a Forget button's tag says which one.
    private var listed: [(address: String, name: String, shown: String)] = []
    private let listStack = NSStackView()
    private let listScroll = NSScrollView()
    private lazy var listHeight = listScroll.heightAnchor.constraint(equalToConstant: 0)
    /// The list scrolls past this height, so many phones cannot push the buttons off the screen.
    private static let maxListHeight: CGFloat = 160
    private var body: NSStackView?
    private var alert: NSAlert?

    /// The level the radios show.
    private var level: Int
    /// A PIN chosen here and not yet saved. It lives only as long as this panel.
    private var staged: Pin?
    private var radios: [NSButton] = []
    private let pinState = NSTextField(labelWithString: "")
    private let setPinButton = NSButton(title: "", target: nil, action: nil)

    /// `forgetPairings` forgets the Wi-Fi and USB pairings and tells the owner if it could not, as Forget does.
    /// `forgetAll` asks and forgets every trusted phone, true when it did; the panel then closes.
    init(
        pin: PinStore, trust: TrustStore, forgetPairings: @escaping () -> Void, forgetAll: @escaping () -> Bool,
        phones: @escaping () -> [(address: String, name: String, shown: String)],
        forgetOne: @escaping (String, String) -> Bool,
        hangUp: @escaping () -> Void
    ) {
        self.phones = phones
        self.forgetOne = forgetOne
        self.pin = pin
        self.forgetAll = forgetAll
        self.trust = trust
        self.hangUp = hangUp
        self.forgetPairings = forgetPairings
        level = pin.level
        super.init()
    }

    private var havePin: Bool { staged != nil || pin.hasPin }

    func run() {
        let alert = NSAlert()
        self.alert = alert
        alert.messageText = tr("Sec_Title", "Security")
        alert.informativeText = tr(
            "Sec_Intro", "Every phone is asked for your yes first. The two PIN levels also ask for a six-digit PIN.")
        alert.accessoryView = makeBody()
        // Cancel is first, so it is the default: a stray Return changes nothing.
        alert.addButton(withTitle: tr("Common_Cancel", "Cancel"))
        alert.addButton(withTitle: tr("Common_Save", "Save"))
        NSApp.activate(ignoringOtherApps: true)
        // A failed save runs the same alert again, so what was chosen is not lost; Reset ends it with `.abort`.
        while true {
            let answer = alert.runModal()
            alert.window.orderOut(nil)
            if answer != .alertSecondButtonReturn || save() {
                return
            }
        }
    }

    private func makeBody() -> NSView {
        radios = Self.levelNames.enumerated().map { index, name in
            let radio = NSButton(
                radioButtonWithTitle: name, target: self, action: #selector(choose(_:)))
            radio.tag = index + 1
            return radio
        }
        setPinButton.target = self
        setPinButton.action = #selector(setPinPressed)
        let reset = NSButton(
            title: tr("Sec_ResetButton", "Reset PIN and forget phones…"), target: self,
            action: #selector(confirmReset))
        let forgetEvery = NSButton(
            title: tr("Sec_ForgetAllButton", "Forget all trusted phones…"), target: self,
            action: #selector(forgetEveryPhone))
        let warning = NSTextField(
            wrappingLabelWithString: tr(
                "Sec_Warning", "Saving a new PIN or level makes phones that entered the PIN once enter it again."))
        warning.preferredMaxLayoutWidth = Self.width
        let pinRow = NSStackView(views: [setPinButton, pinState])
        pinRow.spacing = 12
        listStack.orientation = .vertical
        listStack.alignment = .leading
        listStack.spacing = 6
        listStack.translatesAutoresizingMaskIntoConstraints = false
        let clip = TopClipView()
        clip.drawsBackground = false
        listScroll.contentView = clip
        listScroll.documentView = listStack
        listScroll.drawsBackground = false
        listScroll.hasVerticalScroller = true
        listScroll.autohidesScrollers = true
        NSLayoutConstraint.activate([
            listStack.topAnchor.constraint(equalTo: clip.topAnchor),
            listStack.leadingAnchor.constraint(equalTo: clip.leadingAnchor),
            listStack.trailingAnchor.constraint(equalTo: clip.trailingAnchor),
            listScroll.widthAnchor.constraint(equalToConstant: Self.width),
            listHeight,
        ])
        fillList()
        let stack = NSStackView(views: radios + [pinRow, warning, listScroll, forgetEvery, reset])
        body = stack
        stack.orientation = .vertical
        stack.alignment = .leading
        stack.spacing = 10
        refresh()
        stack.setFrameSize(NSSize(width: Self.width, height: stack.fittingSize.height))
        return stack
    }

    private func refresh() {
        setPinButton.title = havePin ? tr("Sec_ChangePin", "Change PIN…") : tr("Sec_SetPin", "Set PIN…")
        pinState.stringValue =
            staged != nil
            ? tr("Sec_PinNew", "A new PIN will be saved.")
            : pin.hasPin ? tr("Sec_PinSet", "A PIN is set.") : tr("Sec_PinNone", "No PIN is set.")
        for radio in radios {
            radio.state = radio.tag == level ? .on : .off
        }
    }

    /// A radio was ticked. Levels 2 and 3 with no PIN anywhere would lock every phone out, so the PIN is asked for
    /// right now, and the choice goes back to what it was if the owner does not give one.
    @objc private func choose(_ sender: NSButton) {
        if sender.tag > 1, !havePin, !setPinFlow() {
            refresh()
            return
        }
        level = sender.tag
        refresh()
    }

    @objc private func setPinPressed() {
        _ = setPinFlow()
    }

    /// Asks for a new PIN twice. True when one is staged; nothing is saved until Save.
    private func setPinFlow() -> Bool {
        guard let chosen = askNewPin() else { return false }
        staged = chosen
        refresh()
        return true
    }

    private func askNewPin() -> Pin? {
        let first = secureField(tr("Sec_SixDigits", "Six digits"), label: tr("Sec_NewPin", "New PIN"))
        let again = secureField(tr("Sec_Again", "Again"), label: tr("Sec_NewPinAgain", "New PIN again"))
        let problem = NSTextField(labelWithString: "")
        problem.textColor = .systemRed
        let stack = NSStackView(views: [first, again, problem])
        stack.orientation = .vertical
        stack.alignment = .leading
        stack.spacing = 8
        stack.setFrameSize(NSSize(width: 220, height: stack.fittingSize.height))

        let alert = NSAlert()
        alert.messageText = tr("Sec_NewPin", "New PIN")
        alert.informativeText = tr("Sec_NewPinBody", "Six digits, typed twice.")
        alert.accessoryView = stack
        alert.addButton(withTitle: tr("Common_Cancel", "Cancel"))
        alert.addButton(withTitle: tr("Sec_UsePin", "Use this PIN"))
        alert.window.initialFirstResponder = first
        NSApp.activate(ignoringOtherApps: true)
        while true {
            let answer = alert.runModal()
            alert.window.orderOut(nil)
            guard answer == .alertSecondButtonReturn else { return nil }
            let typed = first.stringValue
            if typed != again.stringValue {
                problem.stringValue = tr("Sec_Mismatch", "The two PINs do not match.")
                Announce.say(problem.stringValue)
            } else if let chosen = Self.pin(from: typed) {
                return chosen
            } else {
                problem.stringValue = tr("Sec_Exactly", "Use exactly six digits.")
                Announce.say(problem.stringValue)
            }
            first.stringValue = ""
            again.stringValue = ""
        }
    }

    private func secureField(_ placeholder: String, label: String) -> NSSecureTextField {
        let field = NSSecureTextField(frame: NSRect(x: 0, y: 0, width: 220, height: 24))
        field.placeholderString = placeholder
        field.setAccessibilityLabel(label)
        field.delegate = self
        return field
    }

    /// Keeps a field to digits and at most six of them as they are typed.
    func controlTextDidChange(_ notification: Notification) {
        guard let field = notification.object as? NSTextField else { return }
        let digits = String(field.stringValue.filter { $0 >= "0" && $0 <= "9" }.prefix(Pin.length))
        if digits != field.stringValue {
            field.stringValue = digits
        }
    }

    /// Nil unless `text` is exactly six ASCII digits.
    private static func pin(from text: String) -> Pin? {
        let bytes = Array(text.utf8)
        guard bytes.allSatisfy({ (48...57).contains($0) }) else { return nil }
        return Pin(digits: bytes.map { $0 - 48 })
    }

    /// True when everything chosen is stored, or nothing was changed.
    private func save() -> Bool {
        if staged == nil && level == pin.level {
            return true
        }
        // The PIN first: setLevel refuses level 2 or 3 without one. setPin also empties the verified list, so the
        // level needs its own write only when it changed.
        if let staged {
            guard pin.setPin(staged) else {
                fail(
                    tr(
                        "Sec_PinNotSaved",
                        "The PIN could not be saved, so nothing was changed. The log has the reason."))
                return false
            }
            self.staged = nil
        }
        if level != pin.level && !pin.setLevel(level) {
            refresh()
            fail(
                tr(
                    "Sec_LevelNotSaved",
                    "The level could not be saved, so the previous level still applies. The log has the reason."))
            return false
        }
        return true
    }

    @objc private func confirmReset() {
        let alert = NSAlert()
        alert.alertStyle = .warning
        alert.messageText = tr("Sec_ResetTitle", "Reset the PIN and forget all phones?")
        alert.informativeText = tr(
            "Sec_ResetBody",
            "The PIN is deleted, the level goes back to Trust only, and every trusted phone is forgotten. Each phone "
                + "will have to be trusted here again. A forgotten PIN cannot be recovered, only reset.")
        // Cancel is first, so it is the default: a stray Return resets nothing.
        alert.addButton(withTitle: tr("Common_Cancel", "Cancel"))
        alert.addButton(withTitle: tr("Common_Reset", "Reset")).hasDestructiveAction = true
        let answer = alert.runModal()
        alert.window.orderOut(nil)
        guard answer == .alertSecondButtonReturn else { return }
        // Trust first, and the PIN only once the phones are gone: a PIN deleted while they stay trusted would start
        // the next run at level 1, where a stolen trusted phone gets in with nothing to answer. The phone is hung up
        // on either way, so a half-done reset leaves none connected.
        let forgotten = trust.forget()
        // Every way of forgetting phones forgets the network pairings too, whatever became of the trust file: a paired
        // phone would otherwise resume its link and meet only the trust question.
        forgetPairings()
        let pinGone = forgotten && pin.reset()
        hangUp()
        if !forgotten {
            fail(
                tr(
                    "Sec_ResetFailedTrust",
                    "Nothing was reset: the trusted phones could not be forgotten, so the PIN and the level were "
                        + "left as they were. No phone can connect while Edgepad stays running, but those phones "
                        + "will be trusted again, behind the same PIN, the next time it starts. Close whatever is "
                        + "holding the file and choose Reset again, or delete it yourself:\n\n%1$@",
                    trust.filePath))
        } else if !pinGone {
            fail(
                tr(
                    "Sec_ResetFailedPin",
                    "The trusted phones were forgotten, but the PIN could not be reset: a settings file could not "
                        + "be removed, so the old PIN and level may still apply. Each phone has to be trusted here "
                        + "again. Close whatever is holding the file and choose Reset again, or delete security.txt "
                        + "and pin-verified.txt yourself from:\n\n%1$@",
                    pin.folder))
        }
        NSApp.stopModal(withCode: .abort)
    }

    /// Writes the trusted phones into the list, none at all when there are none.
    private func fillList() {
        for view in listStack.arrangedSubviews {
            listStack.removeArrangedSubview(view)
            view.removeFromSuperview()
        }
        listed = phones()
        defer { listHeight.constant = min(listStack.fittingSize.height, Self.maxListHeight) }
        guard !listed.isEmpty else { return }
        let heading = NSTextField(labelWithString: tr("Sec_TrustedPhones", "Trusted phones"))
        heading.font = .boldSystemFont(ofSize: NSFont.systemFontSize)
        listStack.addArrangedSubview(heading)
        for (index, phone) in listed.enumerated() {
            let name = NSTextField(labelWithString: phone.shown)
            name.lineBreakMode = .byTruncatingMiddle
            name.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
            let forget = NSButton(
                title: tr("Common_Forget", "Forget"), target: self, action: #selector(forgetOnePhone(_:)))
            forget.tag = index
            forget.setAccessibilityLabel(tr("Sec_ForgetLabel", "Forget %1$@", phone.name))
            let row = NSStackView(views: [name, forget])
            row.spacing = 12
            listStack.addArrangedSubview(row)
        }
    }

    @objc private func forgetOnePhone(_ sender: NSButton) {
        guard listed.indices.contains(sender.tag) else { return }
        let phone = listed[sender.tag]
        if forgetOne(phone.address, phone.name) {
            fillList()
            if let body {
                body.setFrameSize(NSSize(width: Self.width, height: body.fittingSize.height))
            }
            alert?.layout()
        }
    }

    @objc private func forgetEveryPhone() {
        if forgetAll() {
            NSApp.stopModal(withCode: .abort)
        }
    }

    private func fail(_ message: String) {
        let alert = NSAlert()
        alert.alertStyle = .critical
        alert.messageText = tr("Sec_FailTitle", "Could not save the security settings")
        alert.informativeText = message
        alert.addButton(withTitle: tr("Common_Close", "Close"))
        _ = alert.runModal()
        alert.window.orderOut(nil)
    }
}

/// A clip view counted from the top, so a long list opens at its first row.
private final class TopClipView: NSClipView {
    override var isFlipped: Bool { true }
}
