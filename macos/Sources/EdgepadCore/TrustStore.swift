import Foundation

/// Trust with the owner's say-so, one phone at a time. Pairing already limits connections to bonded devices; this
/// narrows it to the phones the owner has accepted, so some other paired device cannot drive the Mac. A phone that
/// completes the handshake is not taken on its word: unless it is already trusted the owner is asked, on the Mac,
/// and only a yes writes its address down, one per line. A trusted phone is let in without asking. Forget clears
/// every one of them, and each phone after it is asked about again.
///
/// Reading is the guard that matters: a file that is there and cannot be read is not the same as no file, and
/// treating it as one would hand this Mac to whichever phone connected while the file was unreadable, and let the
/// next yes overwrite the phones it still names. So a failed read refuses every phone, and only a genuinely absent
/// file starts the list empty.
public final class TrustStore {
    /// Why `admission` let a phone in or not, so the owner reads the real reason.
    public enum Admission: Equatable {
        case admitted
        /// The owner said no, just declined it, or forgot the phones while being asked.
        case declined
        /// The owner is being asked about another phone.
        case otherQuestionOpen
        /// The trust file cannot be read, or a Forget of every phone failed.
        case unreadable
        /// The owner forgot this phone, but it could not be taken out of the file.
        case notForgotten
    }

    private let path: String
    private let gate = NSLock()
    /// The last-connected times, forgotten with the phones they belong to on every forget path. The C#
    /// `TrustStore.Connections`.
    private let connections: LastConnected?

    /// Phones whose `forgetOne` failed, lowercased: still named on disk, so refused for this run until a later forget
    /// succeeds or the phone pairs again. The C# `TrustStore.denied`.
    private var denied: Set<String> = []

    /// The phones admitted when their addresses could not be written down. Kept for this run so a disk that will
    /// not take an address costs the owner one question per run, not one at every reconnect.
    private var unsaved: [String] = []

    /// Set while the owner is being asked about one phone. A second phone arriving then is refused unasked
    /// rather than stacking a second question on the first, which the owner could answer for the wrong phone.
    private var asking = false

    /// Set when `forget()` could not delete the file. Until it really is gone every phone is refused, exactly as
    /// for a file that cannot be read: the phones are still trusted on disk, and the owner believes they are not.
    private var forgetFailed = false

    /// Moved on by every `forget()`. A Forget chosen while the owner is being asked is the later word: a yes that
    /// arrives after it saves nothing.
    private var generation = 0

    /// How long a phone the owner said no to is turned away unasked. Long enough that a phone's automatic
    /// retries cannot put the question straight back under the owner's cursor.
    public static let quietAfterDeclineSeconds: TimeInterval = 30

    /// The phone the owner last declined, and the time the quiet period ends. A paired device could otherwise
    /// raise the modal question again the instant it is answered, for ever.
    private var declined: (address: String, until: TimeInterval)?

    /// Uptime, not the wall clock, so a clock stepped backwards cannot stretch the quiet period.
    private let now: () -> TimeInterval

    public init(
        path: String, connections: LastConnected? = nil,
        now: @escaping () -> TimeInterval = { ProcessInfo.processInfo.systemUptime }
    ) {
        self.path = path
        self.connections = connections
        self.now = now
    }

    public static func forCurrentUser(connections: LastConnected? = nil) -> TrustStore {
        let support =
            FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first?.path
            ?? NSHomeDirectory() + "/Library/Application Support"
        return TrustStore(path: support + "/Edgepad/trusted-phone.txt", connections: connections)
    }

    /// Where the trusted phones are kept, for a message that has to send the owner there.
    public var filePath: String { path }

    /// The trusted addresses, oldest first; empty when there are none or they cannot be read.
    public var trustedPhones: [String] {
        locked {
            let read = tryRead()
            return read.readable ? withUnsaved(read.addresses) : []
        }
    }

    /// True when there is something for Forget to clear: a trusted phone, or a trust file that cannot be read,
    /// which refuses every phone until it is removed.
    public var canForget: Bool {
        locked {
            let read = tryRead()
            return !read.readable || !withUnsaved(read.addresses).isEmpty
        }
    }

    /// True when `address` may connect. A phone not trusted yet is put to the owner through `ask`, and a yes adds
    /// it to the list; for a trusted one `ask` is never called. It blocks for as long as the owner takes, so it runs
    /// outside the lock: the menu reads `trustedPhones` on the very thread that is showing the question, and would
    /// otherwise wait on its own answer. An `ask` that throws (the session ended under the question) rethrows here
    /// with nothing recorded: the owner never answered, so the phone is not taken as declined.
    public func admit(_ address: String, ask: () throws -> Bool) rethrows -> Bool {
        try admission(address, ask: ask) == .admitted
    }

    /// `admit`, with the reason for a refusal.
    public func admission(_ address: String, ask: () throws -> Bool) rethrows -> Admission {
        var askedIn = 0
        let early: Admission? = locked {
            if let known = decided(address) {
                return known
            }
            if isDeclined(address) {
                return .declined
            }
            if asking {
                return .otherQuestionOpen
            }
            asking = true
            askedIn = generation
            return nil
        }
        if let early {
            return early
        }

        let yes: Bool
        do {
            yes = try ask()
        } catch {
            // Cleared, or every phone after this one would be refused as if the question were still open.
            locked { asking = false }
            throw error
        }
        locked {
            asking = false
            if !yes {
                declined = (address, now() + TrustStore.quietAfterDeclineSeconds)
            }
        }
        if !yes {
            return .declined
        }

        return locked {
            if generation != askedIn {
                Log.write("Did not trust \(address): the trusted phones were forgotten while the owner was asked")
                return .declined
            }
            // Settled again after the wait: a file edited by hand in that minute is still the one that counts, and
            // a phone it already names is not written twice.
            if let settled = decided(address) {
                return settled
            }
            do {
                try save(tryRead().addresses + [address])
            } catch {
                // Admitted anyway, and remembered until the app quits. Refusing the owner's own phone because
                // the disk is full would be a worse answer than forgetting it at the next start.
                unsaved.append(address)
                Log.write("The trusted phone could not be saved to \(path): \(error.localizedDescription)")
            }
            return .admitted
        }
    }

    /// Moved on by every `forget()`. A pairing reads it when it starts and hands it to `grant`, so that a Forget chosen
    /// while the phone was pairing is the later word.
    public var forgetGeneration: Int {
        locked { generation }
    }

    /// Trusts `address` without asking: the owner already said yes another way, by typing a network phone's pairing
    /// code on this Mac. False, with nothing written, when the trusted phones were forgotten since `generation` was
    /// read: the pairing then must not trust the phone again. False too, with the file left as it is, when the trust
    /// file cannot be read (CORE-10, as C#); one that cannot be written keeps the phone for this run, as `admit`.
    @discardableResult
    public func grant(_ address: String, since generation: Int) -> Bool {
        locked {
            guard self.generation == generation else {
                Log.write("Did not trust \(address): the trusted phones were forgotten while it was pairing")
                return false
            }
            // A new pairing is the owner's new yes, typed on this Mac: a forget of it that failed earlier is overruled.
            denied.remove(address.lowercased())
            let read = tryRead()
            // An unreadable file never grants: the phone is refused, as at `admit`, until the owner forgets them.
            guard read.readable else {
                Log.write("Did not trust \(address): the trusted phones cannot be read")
                return false
            }
            guard !TrustStore.names(withUnsaved(read.addresses), address) else { return true }
            do {
                try save(read.addresses + [address])
            } catch {
                unsaved.append(address)
                Log.write("The trusted phone could not be saved to \(path): \(error.localizedDescription)")
            }
            return true
        }
    }

    /// True when `address` is certain to be refused: the owner is being asked about a phone right now, or just
    /// declined this one, or the trust file cannot be read. A connection that arrives during the question is turned
    /// away without disturbing the phone being asked about, and may try again once the question is answered. A
    /// phone that is merely not trusted yet is not refused here: it is asked about. Checked before a new connection
    /// starts its handshake; unlike `admit` it never grants trust.
    public func refuses(_ address: String) -> Bool {
        locked { asking || isDeclined(address) || !tryRead().readable }
    }

    /// True when every phone is forgotten: the trust file is gone (deleted or never there) or, when it could not be
    /// deleted, emptied, which reads the same. False when neither worked: the phones are then still named on disk,
    /// so every phone is refused for this run, as for an unreadable file, until a later forget succeeds, and those
    /// phones would be trusted again after a restart.
    @discardableResult
    public func forget() -> Bool {
        locked {
            generation += 1
            connections?.forgetAll()
            unsaved = []
            declined = nil
            denied = []
            do {
                try FileManager.default.removeItem(atPath: path)
            } catch let deleteError {
                if !isAbsent(deleteError, at: path) {
                    // A blank file already means nothing is trusted, and emptying needs different rights from
                    // deleting. It is done in place: an atomic write would need the directory permission the
                    // delete just lacked.
                    do {
                        guard let handle = FileHandle(forWritingAtPath: path) else {
                            throw CocoaError(.fileWriteUnknown)
                        }
                        try handle.truncate(atOffset: 0)
                        try handle.close()
                        Log.write(
                            "The trusted phones' file could not be deleted at \(path) and was emptied instead: "
                                + deleteError.localizedDescription)
                    } catch {
                        Log.write(
                            "The trusted phones could not be forgotten at \(path), as it could not be emptied either: "
                                + deleteError.localizedDescription)
                        forgetFailed = true
                        return false
                    }
                }
            }
            forgetFailed = false
            return true
        }
    }

    /// Every last-connected time, read once; nil when the file is there and cannot be read, so a caller never takes
    /// that for "never connected".
    public func lastConnectedTimes() -> ((String) -> Date?)? {
        guard let connections else { return { _ in nil } }
        return connections.trySnapshot()
    }

    /// Forgets one phone and keeps the others, for a Forget chosen from the list. True when `address` is no longer
    /// trusted: removed, or never there. False when the file could not be read or rewritten; the phone is then still
    /// trusted on disk, and refused for this run until a later forget of it succeeds. Like `forget()` it moves the
    /// generation on, so a question open across it saves nothing; with `closeQuestions` false (a pairing removed on its
    /// own: the sweep, a newer pairing of the same phone) every open question stays to be answered.
    public func forgetOne(_ address: String, closeQuestions: Bool = true) -> Bool {
        locked {
            if closeQuestions { generation += 1 }
            connections?.forget(address)
            unsaved.removeAll { $0.caseInsensitiveCompare(address) == .orderedSame }
            if let declined, declined.address.caseInsensitiveCompare(address) == .orderedSame {
                self.declined = nil
            }
            let gone = removeOne(address)
            if gone {
                denied.remove(address.lowercased())
            } else {
                denied.insert(address.lowercased())
            }
            return gone
        }
    }

    /// Takes `address` out of the file. Called under the lock.
    private func removeOne(_ address: String) -> Bool {
        let read = tryRead()
        guard read.readable else { return false }
        let rest = read.addresses.filter { $0.caseInsensitiveCompare(address) != .orderedSame }
        if rest.count == read.addresses.count {
            return true
        }
        do {
            if rest.isEmpty {
                try FileManager.default.removeItem(atPath: path)
            } else {
                try save(rest)
            }
            return true
        } catch {
            Log.write("A trusted phone could not be forgotten at \(path): \(error.localizedDescription)")
            return false
        }
    }

    private func locked<T>(_ body: () -> T) -> T {
        gate.lock()
        defer { gate.unlock() }
        return body()
    }

    /// Whether `address` is the phone declined within the quiet period. Called under the lock.
    private func isDeclined(_ address: String) -> Bool {
        guard let declined, now() < declined.until else { return false }
        return declined.address.caseInsensitiveCompare(address) == .orderedSame
    }

    /// Whether `address` is admitted without asking: admitted for a trusted phone, refused for a phone whose forget
    /// failed and for every phone while the trust file cannot be read, nil for a phone the owner has not said yes to.
    /// Called under the lock.
    private func decided(_ address: String) -> Admission? {
        if denied.contains(address.lowercased()) {
            return .notForgotten
        }
        let read = tryRead()
        if !read.readable {
            // Fail closed. The phone sees a refusal, the log says why, and Forget is the way out; the
            // alternative is a Mac that quietly re-pairs itself whenever its own trust file is unreadable,
            // which is the single thing this class exists to prevent.
            return .unreadable
        }
        return TrustStore.names(withUnsaved(read.addresses), address) ? .admitted : nil
    }

    /// The addresses in the file, then those admitted this run that could not be saved. Called under the lock.
    private func withUnsaved(_ addresses: [String]) -> [String] {
        addresses + unsaved.filter { !TrustStore.names(addresses, $0) }
    }

    /// Addresses are compared without regard to case, as the phone and macOS may write them differently.
    private static func names(_ addresses: [String], _ address: String) -> Bool {
        addresses.contains { $0.caseInsensitiveCompare(address) == .orderedSame }
    }

    /// Readable is false when the file is there and could not be read: the caller must then refuse rather than
    /// guess. No addresses with readable true means nothing is trusted yet, which an absent file and a blank one
    /// both mean: Forget deletes the file, and a blank one is the same intent written by hand. A file from before
    /// there could be several phones holds one address, and is read as a list of one. A forget that could not
    /// delete the file is unreadable too, whatever the file now says.
    private func tryRead() -> (readable: Bool, addresses: [String]) {
        if forgetFailed { return (false, []) }
        do {
            let text = try String(contentsOfFile: path, encoding: .utf8)
            let lines = text.components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespaces) }
            return (true, lines.filter { !$0.isEmpty })
        } catch {
            if isAbsent(error, at: path) {
                return (true, [])
            }
            Log.write("The trusted phones could not be read from \(path): \(error.localizedDescription)")
            return (false, [])
        }
    }

    /// Rewrites the whole list. The directory is private to the user and so is the file: the addresses say which
    /// devices may drive this Mac.
    private func save(_ addresses: [String]) throws {
        let manager = FileManager.default
        let directory = (path as NSString).deletingLastPathComponent
        try manager.createDirectory(
            atPath: directory.isEmpty ? "." : directory,
            withIntermediateDirectories: true,
            attributes: [.posixPermissions: 0o700]
        )
        let data = Data((addresses.joined(separator: "\n") + "\n").utf8)
        guard manager.createFile(atPath: path, contents: data, attributes: [.posixPermissions: 0o600]) else {
            throw CocoaError(.fileWriteUnknown)
        }
    }
}
