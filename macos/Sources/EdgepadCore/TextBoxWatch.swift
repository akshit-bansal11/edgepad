import Foundation

/// What counts as an editable text box, from what the Accessibility API says of the focused element.
public enum TextBoxRules {
    private static let roles: Set<String> = ["AXTextField", "AXTextArea", "AXComboBox"]

    public static func editable(role: String?, settable: Bool) -> Bool {
        guard let role else { return false }
        return settable && roles.contains(role)
    }
}

/// After a click of the phone's, asks the system once, a moment later, whether a text box has the focus, and says so
/// only if it does. The asking is off the main queue, so a hung app never holds input.
final class TextBoxWatch {
    static let settle: TimeInterval = 0.2

    /// Checks that gave no answer. The only thing about them that is ever logged.
    private(set) var failures = 0

    private let probe: () -> Bool?
    private let found: () -> Void
    private let after: (TimeInterval, @escaping () -> Void) -> Void
    private let background: (@escaping () -> Void) -> Void
    private let main: (@escaping () -> Void) -> Void
    private var latest = 0
    private var asking = false

    init(
        probe: @escaping () -> Bool?,
        found: @escaping () -> Void,
        after: @escaping (TimeInterval, @escaping () -> Void) -> Void,
        main: @escaping (@escaping () -> Void) -> Void,
        background: @escaping (@escaping () -> Void) -> Void = { DispatchQueue.global().async(execute: $0) }
    ) {
        self.probe = probe
        self.found = found
        self.after = after
        self.main = main
        self.background = background
    }

    func clicked() {
        latest += 1
        let mine = latest
        after(TextBoxWatch.settle) { [weak self] in self?.ask(mine) }
    }

    private func ask(_ mine: Int) {
        // A later click asks for itself.
        guard mine == latest else { return }
        // One stuck in a hung app is not joined by another.
        guard !asking else {
            failures += 1
            return
        }
        asking = true
        let probe = self.probe
        background { [weak self] in
            let answer = probe()
            self?.main { self?.answered(answer, to: mine) }
        }
    }

    private func answered(_ answer: Bool?, to mine: Int) {
        asking = false
        guard let answer else {
            failures += 1
            return
        }
        if answer && mine == latest {
            found()
        }
    }
}
