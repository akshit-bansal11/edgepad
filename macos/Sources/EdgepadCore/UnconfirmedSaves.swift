import Foundation

/// The last few files saved whose SAVED may never have reached its sender, in memory only, so that the same file sent
/// again on a later link is not saved a second time. A save stays unconfirmed until its own link hears from the phone
/// `grace` or more after SAVED was said, or takes another BEGIN: the phone went on. What a dead link was still carrying
/// arrives at once or never, so it confirms nothing. One for the app, as a link has a receiver of its own. The Swift
/// mirror of the shared core's `UnconfirmedSaves`.
public final class UnconfirmedSaves: @unchecked Sendable {
    public static let kept = 8
    public static let grace: TimeInterval = 2
    public static let expiry: TimeInterval = 10 * 60
    public static let shared = UnconfirmedSaves()

    /// One file saved: who sent it and as what, where it is and how it was left there, when, and who said SAVED.
    struct Save: Equatable {
        let peer: String
        let key: String
        let size: UInt64
        let path: String
        let modified: Date
        let at: TimeInterval
        let link: UUID

        /// Whether the file is still there as it was saved.
        var unchanged: Bool {
            let found = try? FileManager.default.attributesOfItem(atPath: path)
            return (found?[.size] as? NSNumber)?.uint64Value == size && found?[.modificationDate] as? Date == modified
        }
    }

    private let lock = NSLock()
    private var saves: [Save] = []

    public init() {}

    func add(_ save: Save) {
        lock.withLock {
            saves.removeAll { $0.peer == save.peer && $0.key == save.key && $0.size == save.size }
            saves.append(save)
            if saves.count > Self.kept {
                saves.removeFirst()
            }
        }
    }

    /// Something came from the phone on `link` at `now`.
    func heard(_ link: UUID, at now: TimeInterval) {
        lock.withLock { saves.removeAll { $0.link == link && now - $0.at >= Self.grace } }
    }

    /// The phone began another file on `link`: it has had every answer said there.
    func wentOn(_ link: UUID) {
        lock.withLock { saves.removeAll { $0.link == link } }
    }

    /// The unconfirmed save this file, begun on `link`, may be again; nil when there is none.
    func find(peer: String, key: String, size: UInt64, link: UUID, at now: TimeInterval) -> Save? {
        lock.withLock {
            saves.removeAll { now - $0.at > Self.expiry }
            return saves.first { $0.peer == peer && $0.key == key && $0.size == size && $0.link != link }
        }
    }

    func forget(_ save: Save) {
        lock.withLock { saves.removeAll { $0 == save } }
    }
}
