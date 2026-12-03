import Foundation

/// The phones paired over the network link, each with the 32-byte key its pairing left both ends, the twin of the C#
/// `PairedLinks`. A phone that resumes proves it holds its key; one not listed has to pair again, which needs the owner
/// at the Mac.
///
/// They are kept in `pairings.txt`, one per line: `idHex<TAB>scheme<TAB>base64<TAB>deviceId<TAB>added<TAB>name`. The
/// scheme says where the key is: `keychain` keeps it in the user's Keychain (all keys in one item, read once per run,
/// so an update that changes the app's signature asks at most once), `plain` keeps it in the base64 column. The device
/// id is the phone's own (TEXT 43) or empty, and added is the Unix time in seconds the pairing was made or moved here.
/// Up to 5.2.9 the pairings were in `paired-links.txt` as `idHex<TAB>base64(key)<TAB>name`; that file is moved over
/// once without losing a pairing (`migrate`), and a 5.2.9 started afterwards finds no pairings, so its phones pair
/// again.
///
/// The file is read the way `TrustStore` reads its own, for the same reason: a file that is there and cannot be read,
/// or holds a line this class would not have written, refuses every phone rather than being taken for an empty list.
/// Forget trusted phones clears it with the trusted phones. Main thread only.
public final class PairedLinks {
    public static let fileName = "pairings.txt"
    /// How long a pairing with no device id may go unused before `sweepIfDue` removes it.
    public static let maxIdle: TimeInterval = 30 * 24 * 3600

    private static let keyLength = 32
    private static let plain = "plain"
    private static let keychain = "keychain"
    /// The one Keychain item every key is in.
    private static let keychainItem = "pairing-keys"

    /// The 5.2.9 file, moved into `path` on the first read.
    private let legacyPath: String
    private let path: String
    /// Where keys are kept at rest; nil keeps them in the file (tests, and a Mac whose Keychain refuses).
    private let store: SecretStore?
    private let now: () -> Date

    /// Set when `forget()` could not delete or empty the file: every phone is refused until it can, as `TrustStore`
    /// does.
    private var forgetFailed = false

    /// Ids whose `forgetOne` failed, lowercased: still on disk, so refused for this run until a later forget of them
    /// succeeds, `forget()` clears the file, or the phone pairs again. The C# `PairedLinks.denied`.
    private var denied: Set<String> = []

    /// The 5.2.9 file has been looked at this run. When moving it failed, `legacy` keeps this run on it, in its own
    /// form; device ids and pairing times are then not kept, and the next start tries the move again.
    private var migrated = false
    private var legacy = false

    /// The Keychain item, read once: id (lowercased) to key.
    private var keys: [String: [UInt8]]?
    private var keychainFailedLogged = false
    /// Phones already reported through `keyUnreadable`.
    private var unreadableTold: Set<String> = []
    private var lastSweep: Date?

    /// Moved on by every `forget()`. A pairing reads it when it starts and hands it to `add`, so a Forget chosen while
    /// the phone was pairing is the later word.
    public private(set) var generation = 0

    /// Told the name of a paired phone whose key cannot be read any more (the Keychain item gone or refused), once per
    /// phone per run, when it tries to resume. That phone has to pair again; the menu says so.
    public var keyUnreadable: ((String) -> Void)?

    /// - Parameter path: where 5.2.9 kept the pairings (`paired-links.txt`); `pairings.txt` goes in the same folder.
    public init(path: String, store: SecretStore? = nil, now: @escaping () -> Date = Date.init) {
        legacyPath = path
        self.path = ((path as NSString).deletingLastPathComponent as NSString).appendingPathComponent(Self.fileName)
        self.store = store
        self.now = now
    }

    public static func forCurrentUser() -> PairedLinks {
        let support =
            FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first?.path
            ?? NSHomeDirectory() + "/Library/Application Support"
        return PairedLinks(path: support + "/Edgepad/paired-links.txt", store: KeychainSecretStore())
    }

    /// The folder the file is in, for a message that sends the owner there.
    public var folder: String { (path as NSString).deletingLastPathComponent }

    /// The pairing id inside a trust-file address (`link:<hex>`), or nil for a Bluetooth address.
    public static func idOf(_ address: String) -> String? {
        address.lowercased().hasPrefix("link:") ? String(address.dropFirst(5)) : nil
    }

    /// The trust-file address of the pairing `idHex`.
    public static func addressOf(_ idHex: String) -> String { "link:" + idHex.lowercased() }

    /// True for a device id as TEXT 43 carries it: exactly 32 lowercase hex characters.
    public static func isDeviceId(_ text: String) -> Bool {
        text.utf8.count == 32 && text.utf8.allSatisfy { ($0 >= 0x30 && $0 <= 0x39) || ($0 >= 0x61 && $0 <= 0x66) }
    }

    /// The key and name a phone was paired with; nil for a phone not paired, and for every phone while the file
    /// cannot be read.
    func find(_ idHex: String) -> (key: [UInt8], name: String)? {
        guard !denied.contains(idHex.lowercased()), let links = tryRead(), let found = Self.find(links, idHex) else {
            return nil
        }
        guard let key = open(found) else {
            // Kept on disk, never guessed at: the phone is told it is not paired, pairs again, and that replaces it.
            if unreadableTold.insert(found.id.lowercased()).inserted {
                Log.write("The pairing key of \(found.name) cannot be read from the Keychain, so it has to pair again")
                keyUnreadable?(found.name)
            }
            return nil
        }
        return (key: key, name: found.name)
    }

    /// Records a phone's pairing, replacing an older one for the same id. False when it could not be written, the file
    /// could not be read (written over, it would lose the phones the read could not see), or the pairings were
    /// forgotten since `generation` was read; the caller tells the last from the others by `generation`.
    func add(_ idHex: String, key: [UInt8], name: String, since generation: Int) -> Bool {
        precondition(key.count == Self.keyLength, "A pairing key is \(Self.keyLength) bytes")
        guard self.generation == generation, var links = tryRead() else { return false }
        // The same id is the same install of the app, so its device id still holds.
        let deviceId = Self.find(links, idHex)?.deviceId ?? ""
        links.removeAll { $0.id.caseInsensitiveCompare(idHex) == .orderedSame }
        // The name is the phone's own say, shown only; a tab or line break in it would end its line early.
        let clean = String(name.map { $0.isNewline || $0 == "\t" ? " " : $0 })
        links.append(
            Link(
                id: idHex, scheme: Self.plain, data: key, deviceId: deviceId,
                added: Int64(now().timeIntervalSince1970), name: clean))
        if let failure = write(links) {
            Log.write("A paired phone could not be saved to \(currentPath): \(failure)")
            return false
        }
        // A new pairing is the owner's new yes, typed on this Mac.
        denied.remove(idHex.lowercased())
        unreadableTold.remove(idHex.lowercased())
        return true
    }

    /// The id and name of every paired phone, for a list the owner can forget from; empty while the file cannot be
    /// read.
    public func list() -> [(id: String, name: String)] {
        (tryRead() ?? []).map { (id: $0.id, name: $0.name) }
    }

    /// Keeps `deviceId` (TEXT 43, sent over the link `idHex` just proved) beside that pairing and removes every other
    /// pairing with the same device id: the same phone paired again, and the newest wins. Returns the ids removed, for
    /// the caller to take out of the trust file too. Never moves `generation`.
    public func setDeviceId(_ idHex: String, _ deviceId: String) -> [String] {
        guard Self.isDeviceId(deviceId), let links = tryRead(), !legacy, let own = Self.find(links, idHex) else {
            return []
        }
        let older = links.filter { $0.id != own.id && $0.deviceId == deviceId }
        if own.deviceId == deviceId && older.isEmpty { return [] }
        let rest = links.filter { link in !older.contains { $0.id == link.id } }.map { link in
            link.id == own.id ? link.with(deviceId: deviceId) : link
        }
        if let failure = write(rest) {
            Log.write("A phone's device id could not be saved to \(path): \(failure)")
            return []
        }
        for gone in older {
            Log.write("Removed an older pairing of \(gone.name): the same phone paired again")
        }
        return older.map(\.id)
    }

    /// Removes every pairing with no device id that has not connected for `maxIdle`: by `lastConnected` (the trust
    /// file's time for its `link:` address) or when it was paired or moved here, whichever is later. A phone that sent
    /// its device id is never removed this way: the id outlives a reinstall, so pairing again replaces it. At most once a
    /// day; returns the ids removed, for the caller to take out of the trust file too. Each removal is logged by name
    /// only. Never moves `generation`.
    public var sweepDue: Bool {
        guard let last = lastSweep else { return true }
        // A last sweep ahead of the clock (the clock was set back) counts as due, or the sweep would wait for it.
        let gap = now().timeIntervalSince(last)
        return gap >= 24 * 3600 || gap < 0
    }

    /// Records a sweep that could not run (the last-connected times were unreadable), so `sweepDue` is false for a day.
    public func sweepSkipped() {
        lastSweep = now()
    }

    public func sweepIfDue(lastConnected: (String) -> Date?) -> [String] {
        let at = now()
        if let last = lastSweep, (0..<24 * 3600).contains(at.timeIntervalSince(last)) { return [] }
        lastSweep = at
        guard let links = tryRead(), !legacy else { return [] }
        let stale = links.filter { link in
            guard link.deviceId.isEmpty, link.added > 0 else { return false }
            var used = Date(timeIntervalSince1970: TimeInterval(link.added))
            if let seen = lastConnected(Self.addressOf(link.id)), seen > used { used = seen }
            return at.timeIntervalSince(used) > Self.maxIdle
        }
        if stale.isEmpty { return [] }
        let rest = links.filter { link in !stale.contains { $0.id == link.id } }
        if let failure = rest.isEmpty ? removeFile(path) : write(rest) {
            Log.write("Unused paired phones could not be removed from \(path): \(failure)")
            return []
        }
        if rest.isEmpty {
            // As in removeOne: the file is gone, so the Keychain item goes too.
            store?.delete(Self.keychainItem)
            keys = [:]
        }
        for gone in stale {
            Log.write("Removed the pairing of \(gone.name): not connected for 30 days")
        }
        return stale.map(\.id)
    }

    /// Forgets one phone's pairing and keeps the others. True when it is gone or was never there; false when the file
    /// could not be read or rewritten. Moves `generation` on, as `forget()` does.
    public func forgetOne(_ idHex: String) -> Bool {
        generation += 1
        let gone = removeOne(idHex)
        if gone {
            denied.remove(idHex.lowercased())
        } else {
            denied.insert(idHex.lowercased())
        }
        return gone
    }

    private func removeOne(_ idHex: String) -> Bool {
        guard let links = tryRead() else { return false }
        let rest = links.filter { $0.id.caseInsensitiveCompare(idHex) != .orderedSame }
        // This run is on the 5.2.9 file, but the new file may still name the phone, and the next start's move would
        // keep it from there. A phone only the new file names is not in this file at all, so this comes before the
        // check below. It goes first, so a failure leaves both files as they were.
        if legacy && !removeFromNewFile(idHex) {
            return false
        }
        if rest.count == links.count {
            return true
        }
        if let failure = rest.isEmpty ? removeFile(currentPath) : write(rest) {
            Log.write("A paired phone could not be forgotten at \(currentPath): \(failure)")
            return false
        }
        if rest.isEmpty && !legacy {
            // Nothing is left to hold a key, so the Keychain item goes too: it keeps exactly the keys of the file.
            store?.delete(Self.keychainItem)
            keys = [:]
        }
        return true
    }

    /// Takes `idHex` out of `pairings.txt` while this run is on the old file. True when it is gone from there or the
    /// file is absent; false when the file could not be read or rewritten.
    private func removeFromNewFile(_ idHex: String) -> Bool {
        guard FileManager.default.fileExists(atPath: path) else { return true }
        guard let text = try? String(contentsOfFile: path, encoding: .utf8),
            let links = Self.parseAll(text, Link.init(line:))
        else {
            Log.write("The paired phones at \(path) could not be read to forget one")
            return false
        }
        let rest = links.filter { $0.id.caseInsensitiveCompare(idHex) != .orderedSame }
        if rest.count == links.count { return true }
        if let failure = rest.isEmpty ? removeFile(path) : writePrivately(seal(rest).map(\.line).joined(), to: path) {
            Log.write("A paired phone could not be forgotten at \(path): \(failure)")
            return false
        }
        if rest.isEmpty {
            // As everywhere else a file empties: its last key goes from the Keychain too, once the file is gone.
            store?.delete(Self.keychainItem)
            keys = [:]
        }
        return true
    }

    /// True when there is something for Forget to clear: a paired phone, or a file that cannot be read.
    public var canForget: Bool {
        tryRead().map { !$0.isEmpty } ?? true
    }

    /// True when every pairing is gone: both files (this one and 5.2.9's) deleted or, failing that, emptied, and the
    /// Keychain item removed. False when a file could not be; every phone is then refused for this run, as for an
    /// unreadable file.
    @discardableResult
    public func forget() -> Bool {
        generation += 1
        denied = []
        unreadableTold = []
        store?.delete(Self.keychainItem)
        keys = [:]
        // The old file too, or the next start would move its phones back in.
        let oldCleared = clear(legacyPath)
        let cleared = clear(path)
        guard oldCleared && cleared else {
            forgetFailed = true
            return false
        }
        forgetFailed = false
        migrated = true
        legacy = false
        return true
    }

    /// The file this run reads and writes.
    private var currentPath: String { legacy ? legacyPath : path }

    private static func find(_ links: [Link], _ idHex: String) -> Link? {
        links.first { $0.id.caseInsensitiveCompare(idHex) == .orderedSame }
    }

    /// The key itself, or nil when it is in the Keychain and cannot be read there, or stored in a way this build does
    /// not know.
    private func open(_ link: Link) -> [UInt8]? {
        switch link.scheme {
        case Self.plain: return link.data
        case Self.keychain: return keychainKeys()?[link.id.lowercased()]
        default: return nil
        }
    }

    /// The Keychain item's keys, read once per run; empty when there is no store or no item. Nil when the Keychain
    /// would not give the item back (the owner denied it after an update, say): never cached, so the next use asks
    /// again, and never taken for "no keys", which would let `seal` write over every other phone's key.
    private func keychainKeys() -> [String: [UInt8]]? {
        if let keys { return keys }
        guard let store else { return [:] }
        guard case .success(let text) = store.lookup(Self.keychainItem) else { return nil }
        var read: [String: [UInt8]] = [:]
        for line in (text ?? "").split(separator: "\n") {
            let parts = line.split(separator: "\t")
            if parts.count == 2, let key = Data(base64Encoded: String(parts[1])), key.count == Self.keyLength {
                read[String(parts[0]).lowercased()] = Array(key)
            }
        }
        keys = read
        return read
    }

    /// `links` with every plain key moved into the Keychain item, when there is a store and it takes them; the item
    /// keeps exactly the keys of `links`. When the Keychain refuses, or its item cannot be read (writing it then would
    /// lose the keys already in it), the keys stay plain in the file, as before this build, and that is logged once.
    private func seal(_ links: [Link]) -> [Link] {
        guard let store else { return links }
        guard let held = keychainKeys() else {
            logKeychainFailed()
            return links
        }
        var wanted: [String: [UInt8]] = [:]
        for link in links {
            if link.scheme == Self.plain {
                wanted[link.id.lowercased()] = link.data
            } else if link.scheme == Self.keychain, let key = held[link.id.lowercased()] {
                wanted[link.id.lowercased()] = key
            }
        }
        let text = wanted.sorted { $0.key < $1.key }.map { "\($0.key)\t\(Data($0.value).base64EncodedString())\n" }
            .joined()
        if wanted != held {
            if !(wanted.isEmpty ? deleteItem(store) : store.set(Self.keychainItem, text)) {
                logKeychainFailed()
                return links
            }
            keys = wanted
        }
        return links.map { $0.scheme == Self.plain ? $0.with(scheme: Self.keychain, data: []) : $0 }
    }

    private func logKeychainFailed() {
        guard !keychainFailedLogged else { return }
        keychainFailedLogged = true
        Log.write("The pairing keys could not be saved in the Keychain, so they stay in \(path) for now")
    }

    private func deleteItem(_ store: SecretStore) -> Bool {
        store.delete(Self.keychainItem)
        return true
    }

    /// Writes `links` over the file this run uses, whole. Nil on success, otherwise why it failed.
    private func write(_ links: [Link]) -> String? {
        if legacy {
            let text = links.map { "\($0.id)\t\(Data($0.data).base64EncodedString())\t\($0.name)\n" }.joined()
            return writePrivately(text, to: legacyPath)
        }
        return writePrivately(seal(links).map(\.line).joined(), to: path)
    }

    private func removeFile(_ file: String) -> String? {
        do {
            try FileManager.default.removeItem(atPath: file)
            return nil
        } catch {
            return isAbsent(error, at: file) ? nil : error.localizedDescription
        }
    }

    /// Deletes `file` or, failing that, empties it; false, logged, when neither worked.
    private func clear(_ file: String) -> Bool {
        do {
            try FileManager.default.removeItem(atPath: file)
        } catch let deleteError {
            if !isAbsent(deleteError, at: file) {
                do {
                    guard let handle = FileHandle(forWritingAtPath: file) else {
                        throw CocoaError(.fileWriteUnknown)
                    }
                    try handle.truncate(atOffset: 0)
                    try handle.close()
                    Log.write(
                        "The paired phones' file could not be deleted at \(file) and was emptied instead: "
                            + deleteError.localizedDescription)
                } catch {
                    Log.write(
                        "The paired phones could not be forgotten at \(file): " + deleteError.localizedDescription)
                    return false
                }
            }
        }
        return true
    }

    /// Moves 5.2.9's `paired-links.txt` into `pairings.txt`, once per run, losing nothing: the old file is read, the
    /// keys put in the Keychain and the new file written, both read back, and only when every pairing reads back the
    /// same is the old file removed. Any failure leaves this run on the old file (`legacy`), logged, and the next
    /// start tries again. An old file that cannot be read, or holds a line 5.2.9 would not have written, is left for
    /// `legacy` to refuse every phone as 5.2.9 did.
    private func migrate() {
        migrated = true
        let text: String
        do {
            text = try String(contentsOfFile: legacyPath, encoding: .utf8)
        } catch {
            if !isAbsent(error, at: legacyPath) {
                Log.write(
                    "The paired phones at \(legacyPath) could not be read to move them: " + error.localizedDescription)
                legacy = true
            }
            return
        }
        guard let old = Self.parseAll(text, Link.init(legacyLine:)) else {
            legacy = true
            return
        }
        // A new file already there means 5.2.9 ran after this build (a downgrade and back): the pairings made here are
        // kept, and for a phone in both the old file's line wins, as it is the newer. Sealed together, as the Keychain
        // item keeps exactly the keys of what is sealed.
        var kept: [Link] = []
        if FileManager.default.fileExists(atPath: path) {
            guard let current = try? String(contentsOfFile: path, encoding: .utf8),
                let parsed = Self.parseAll(current, Link.init(line:))
            else {
                Log.write("The paired phones at \(path) could not be read to add \(legacyPath) to them")
                legacy = true
                return
            }
            kept = parsed.filter { Self.find(old, $0.id) == nil }
        }
        let stamp = Int64(now().timeIntervalSince1970)
        let moved = old.map { $0.with(added: stamp) }
        let sealed = seal(kept + moved)
        if store != nil && sealed.contains(where: { $0.scheme == Self.plain }) {
            legacy = true
            return
        }
        if let failure = writePrivately(sealed.map(\.line).joined(), to: path) {
            Log.write("The paired phones could not be moved from \(legacyPath), so they stay there for now: \(failure)")
            legacy = true
            return
        }
        // Read back from disk and from the Keychain itself, not from what this run holds.
        keys = nil
        let written = try? String(contentsOfFile: path, encoding: .utf8)
        guard let back = written.flatMap({ Self.parseAll($0, Link.init(line:)) }),
            back.count == kept.count + old.count,
            old.allSatisfy({ before in
                Self.find(back, before.id).map { $0.name == before.name && open($0) == before.data } ?? false
            })
        else {
            Log.write(
                "The paired phones did not read back the same from \(path), so they stay in \(legacyPath) for now")
            legacy = true
            return
        }
        if let failure = removeFile(legacyPath) {
            // Not deleted means it is still the truth: Forget must reach it, or the next start would move a forgotten
            // phone back in.
            Log.write("The old paired phones' file \(legacyPath) could not be removed, so it stays in use: \(failure)")
            legacy = true
            return
        }
        Log.write("Moved \(old.count) paired phone(s) from \(legacyPath) to \(path)")
    }

    /// Nil when the file is there and cannot be read, holds a line this class would not have written, or a Forget
    /// failed; the caller refuses. An absent or blank file is no phone paired.
    private func tryRead() -> [Link]? {
        if forgetFailed { return nil }
        if !migrated { migrate() }
        let file = currentPath
        let text: String
        do {
            text = try String(contentsOfFile: file, encoding: .utf8)
        } catch {
            if isAbsent(error, at: file) {
                return []
            }
            Log.write(
                "The paired phones could not be read from \(file), so every network phone is refused: "
                    + error.localizedDescription)
            return nil
        }
        guard let links = Self.parseAll(text, legacy ? Link.init(legacyLine:) : Link.init(line:)) else {
            // The line itself is never logged: it can hold a key.
            Log.write(
                "The paired phones in \(file) are not in a form Edgepad writes, so every network phone is refused "
                    + "until they are forgotten")
            return nil
        }
        return links
    }

    private static func parseAll(_ text: String, _ parse: (String) -> Link?) -> [Link]? {
        var links: [Link] = []
        for line in text.split(whereSeparator: \.isNewline) {
            guard let link = parse(String(line)) else { return nil }
            links.append(link)
        }
        return links
    }

    private struct Link {
        let id: String
        let scheme: String
        let data: [UInt8]
        let deviceId: String
        let added: Int64
        let name: String

        init(id: String, scheme: String, data: [UInt8], deviceId: String, added: Int64, name: String) {
            self.id = id
            self.scheme = scheme
            self.data = data
            self.deviceId = deviceId
            self.added = added
            self.name = name
        }

        /// `idHex TAB scheme TAB base64 TAB deviceId TAB added TAB name`. A scheme this build does not know is kept.
        init?(line: String) {
            let parts = line.split(separator: "\t", maxSplits: 5, omittingEmptySubsequences: false).map(String.init)
            guard parts.count == 6, Link.isId(parts[0]), !parts[1].isEmpty,
                parts[1].unicodeScalars.allSatisfy({ CharacterSet.alphanumerics.contains($0) && $0.isASCII }),
                let data = Data(base64Encoded: parts[2]),
                parts[3].isEmpty || PairedLinks.isDeviceId(parts[3]),
                let added = Int64(parts[4]), added >= 0,
                parts[1] != PairedLinks.plain || data.count == PairedLinks.keyLength
            else { return nil }
            self.init(
                id: parts[0], scheme: parts[1], data: Array(data), deviceId: parts[3], added: added, name: parts[5])
        }

        /// 5.2.9's `idHex TAB base64(key) TAB name`.
        init?(legacyLine line: String) {
            let parts = line.split(separator: "\t", maxSplits: 2, omittingEmptySubsequences: false).map(String.init)
            guard parts.count == 3, Link.isId(parts[0]),
                let key = Data(base64Encoded: parts[1]), key.count == PairedLinks.keyLength
            else { return nil }
            self.init(id: parts[0], scheme: PairedLinks.plain, data: Array(key), deviceId: "", added: 0, name: parts[2])
        }

        var line: String {
            "\(id)\t\(scheme)\t\(Data(data).base64EncodedString())\t\(deviceId)\t\(added)\t\(name)\n"
        }

        func with(deviceId: String) -> Link {
            Link(id: id, scheme: scheme, data: data, deviceId: deviceId, added: added, name: name)
        }

        func with(added: Int64) -> Link {
            Link(id: id, scheme: scheme, data: data, deviceId: deviceId, added: added, name: name)
        }

        func with(scheme: String, data: [UInt8]) -> Link {
            Link(id: id, scheme: scheme, data: data, deviceId: deviceId, added: added, name: name)
        }

        private static func isId(_ text: String) -> Bool {
            text.utf8.count == 32 && text.utf8.allSatisfy(Hex.isDigit)
        }
    }
}
