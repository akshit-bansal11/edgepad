import Foundation

/// A file whose every byte went out but whose answer the lost link took along (`TransferSender.unanswered`): waits for
/// the next link to the same phone and offers the file again there. A phone that saved it answers as holding it and then
/// SAVED, writing nothing; one that did not takes what it lacks. With no link in `wait` seconds the file ends
/// `.sessionEnded`, as before. The protocol is unchanged. Main thread, like the senders.
public final class SendAgain {
    public static let wait = 60.0
    static let poll = 0.25

    /// The ready sender to the phone at this address that has taken the given one's place.
    private let next: (String, TransferSender) -> TransferSender?
    private let later: (TimeInterval, @escaping () -> Void) -> Void
    private var waiting: [Int: (XferCode) -> Void] = [:]
    private var last = 0

    public init(
        next: @escaping (String, TransferSender) -> TransferSender?,
        later: @escaping (TimeInterval, @escaping () -> Void) -> Void
    ) {
        self.next = next
        self.later = later
    }

    /// The `finished` to give `sender` for this file: it passes the code on, unless only the answer is missing.
    public func finished(
        path: String, name: String?, address: String, sender: TransferSender,
        _ finished: @escaping (XferCode) -> Void
    ) -> (XferCode) -> Void {
        return { [weak self, weak sender] code in
            guard let self, let sender, code == .sessionEnded, sender.unanswered else {
                finished(code)
                return
            }
            self.hold(path: path, name: name, address: address, old: sender, finished)
        }
    }

    /// The owner's Stop: what waits for a link ends as cancelled.
    public func cancel() {
        let stopped = waiting
        waiting.removeAll()
        for finished in stopped.values {
            finished(.cancelled)
        }
    }

    private func hold(
        path: String, name: String?, address: String, old: TransferSender, _ finished: @escaping (XferCode) -> Void
    ) {
        last += 1
        waiting[last] = finished
        look(last, path: path, name: name, address: address, old: old, left: Int(Self.wait / Self.poll))
    }

    private func look(_ id: Int, path: String, name: String?, address: String, old: TransferSender, left: Int) {
        guard let finished = waiting[id] else { return }
        if let to = next(address, old) {
            waiting[id] = nil
            to.send(path: path, name: name) { [weak self, weak to] code in
                // Once unanswered, a link lost again at any point still leaves the truth with the phone.
                guard let self, let to, code == .sessionEnded else {
                    finished(code)
                    return
                }
                self.hold(path: path, name: name, address: address, old: to, finished)
            }
            return
        }
        guard left > 0 else {
            waiting[id] = nil
            finished(.sessionEnded)
            return
        }
        later(Self.poll) { [weak self] in
            guard let self else {
                finished(.sessionEnded)
                return
            }
            self.look(id, path: path, name: name, address: address, old: old, left: left - 1)
        }
    }
}
