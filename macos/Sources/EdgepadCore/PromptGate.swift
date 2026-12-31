import Foundation

/// Held while a question that lets a phone in (trust, pairing, QR) is on screen: a connected phone's pointer and keys
/// reach nothing then, so that it cannot answer for the person at the Mac. Any thread.
public final class PromptGate: @unchecked Sendable {
    public static let shared = PromptGate()

    private let lock = NSLock()
    private var open = 0
    private var next = 0
    private var watchers: [Int: () -> Void] = [:]

    public init() {}

    public var held: Bool {
        lock.lock()
        defer { lock.unlock() }
        return open > 0
    }

    /// Held until the result is closed. `onOpen` watchers run first, to let go of what a phone holds down.
    public func hold() -> Hold {
        lock.lock()
        open += 1
        let run = Array(watchers.values)
        lock.unlock()
        for body in run {
            body()
        }
        return Hold(self)
    }

    /// Runs `body` as each question opens, until the result goes.
    public func onOpen(_ body: @escaping () -> Void) -> Watch {
        lock.lock()
        defer { lock.unlock() }
        next += 1
        watchers[next] = body
        return Watch(self, next)
    }

    /// One question. Closing it twice uncounts it once.
    public final class Hold {
        private var gate: PromptGate?

        fileprivate init(_ gate: PromptGate) {
            self.gate = gate
        }

        public func close() {
            guard let gate else { return }
            self.gate = nil
            gate.lock.lock()
            gate.open -= 1
            gate.lock.unlock()
        }
    }

    public final class Watch {
        private let gate: PromptGate
        private let id: Int

        fileprivate init(_ gate: PromptGate, _ id: Int) {
            self.gate = gate
            self.id = id
        }

        deinit {
            gate.lock.lock()
            gate.watchers[id] = nil
            gate.lock.unlock()
        }
    }
}
