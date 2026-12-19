/// Whether the drop circle shows, from one left-button gesture and the drag pasteboard. That pasteboard keeps the last
/// drag's contents, so only a change since the button went down counts: a text drag right after a file drag must not
/// show the circle. The pasteboard is read once it has changed, and once per gesture. Pure; the app feeds it events.
public struct DropGesture {
    public enum Action: Equatable {
        case none
        case show
        case hide
    }

    /// The drag pasteboard's change count when the button went down; nil outside a gesture and once it is decided.
    private var baseline: Int?
    public private(set) var shown = false

    public init() {}

    /// The left button went down: a gesture starts. A circle still up from a missed release goes.
    public mutating func pressed(changeCount: Int) -> Action {
        baseline = changeCount
        return hideIfShown()
    }

    /// The mouse moved with the button down. Outside a gesture, or once decided, neither closure is called.
    public mutating func dragged(changeCount: () -> Int, hasFiles: () -> Bool) -> Action {
        guard let start = baseline, changeCount() != start else { return .none }
        baseline = nil
        guard hasFiles() else { return .none }
        shown = true
        return .show
    }

    /// The button came up, files were dropped, or the watch stopped: the gesture is over.
    public mutating func ended() -> Action {
        baseline = nil
        return hideIfShown()
    }

    private mutating func hideIfShown() -> Action {
        guard shown else { return .none }
        shown = false
        return .hide
    }
}
