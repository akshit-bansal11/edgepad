import XCTest

@testable import EdgepadCore

final class TextBoxWatchTests: XCTestCase {
    private var clicks: [() -> Void] = []
    private var said = 0

    private func watch(answering answer: Bool?) -> TextBoxWatch {
        TextBoxWatch(
            probe: { answer },
            found: { self.said += 1 },
            after: { _, work in self.clicks.append(work) },
            main: { $0() },
            background: { $0() })
    }

    func testOnlyAnEditableTextRoleCounts() {
        XCTAssertTrue(TextBoxRules.editable(role: "AXTextField", settable: true))
        XCTAssertTrue(TextBoxRules.editable(role: "AXTextArea", settable: true))
        XCTAssertFalse(TextBoxRules.editable(role: "AXTextArea", settable: false))
        XCTAssertFalse(TextBoxRules.editable(role: "AXButton", settable: true))
        XCTAssertFalse(TextBoxRules.editable(role: nil, settable: true))
    }

    func testOnlyTheLastClickAsksAndOnlyYesIsSaid() {
        let yes = watch(answering: true)
        yes.clicked()
        yes.clicked()
        for click in clicks { click() }
        XCTAssertEqual(said, 1)
    }

    func testNoAndNoAnswerSayNothing() {
        let no = watch(answering: false)
        no.clicked()
        clicks.removeLast()()
        XCTAssertEqual(no.failures, 0)

        let silent = watch(answering: nil)
        silent.clicked()
        clicks.removeLast()()
        XCTAssertEqual(silent.failures, 1)
        XCTAssertEqual(said, 0)
    }
}
