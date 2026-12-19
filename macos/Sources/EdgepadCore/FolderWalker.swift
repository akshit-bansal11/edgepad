import Foundation

/// One file to send: where it is on this Mac, and the name the phone gets (`Top/sub/file.txt` in a folder).
public struct SendItem: Equatable {
    public let path: String
    public let wireName: String

    public init(path: String, wireName: String) {
        self.path = path
        self.wireName = wireName
    }
}

/// What `FolderWalker.walk` found. `items` is empty when `tooMany`.
public struct FolderPlan: Equatable {
    /// The top folder's name on the wire; nil when the folder has no usable name.
    public let top: String?
    /// The files, in a stable order, with their wire names.
    public let items: [SendItem]
    /// Their total size.
    public let bytes: UInt64
    /// Entries left out: a name or depth the wire refuses, or something unreadable.
    public let skipped: Int
    /// The folder holds more than the file limit: nothing is sent, and the caller says so.
    public let tooMany: Bool
}

/// Lists a folder's files for sending, as `SendItem`s named `Top/sub/file`. The Swift mirror of the shared core's
/// `FolderWalker`.
public enum FolderWalker {
    private struct State {
        var items: [SendItem] = []
        var bytes: UInt64 = 0
        var skipped = 0
        var tooMany = false
    }

    /// Every file under `root`, in byte order of its name, so a retry sends the same order. Empty folders, symbolic
    /// links and anything that is not a plain file or folder are skipped, and so is a path `WirePath.clean` refuses
    /// once each name is cleaned. More than `maxFiles` files is refused whole.
    public static func walk(_ root: String, maxFiles: Int = WirePath.maxFiles) -> FolderPlan {
        let top = SafeFileName.clean((root as NSString).lastPathComponent)
        var state = State()
        if let top, FileManager.default.fileExists(atPath: root) {
            visit(root, wire: top, maxFiles: maxFiles, state: &state)
        }
        return state.tooMany
            ? FolderPlan(top: top, items: [], bytes: 0, skipped: state.skipped, tooMany: true)
            : FolderPlan(top: top, items: state.items, bytes: state.bytes, skipped: state.skipped, tooMany: false)
    }

    private static func visit(_ directory: String, wire: String, maxFiles: Int, state: inout State) {
        let manager = FileManager.default
        guard let names = try? manager.contentsOfDirectory(atPath: directory) else {
            state.skipped += 1
            return
        }
        for name in names.sorted(by: { Array($0.utf8).lexicographicallyPrecedes(Array($1.utf8)) }) {
            if state.tooMany { return }
            let path = "\(directory)/\(name)"
            guard let attributes = try? manager.attributesOfItem(atPath: path),
                let type = attributes[.type] as? FileAttributeType
            else {
                state.skipped += 1
                continue
            }
            guard type == .typeRegular || type == .typeDirectory else { continue }
            // Cleaned here as the receiver cleans a single file's name: "/" in a Finder name is ":" on disk, and the
            // path check refuses a colon whole, for the drive letter it could be.
            guard let clean = SafeFileName.clean(name), let child = WirePath.clean("\(wire)/\(clean)") else {
                state.skipped += 1
                continue
            }
            if type == .typeDirectory {
                visit(path, wire: child, maxFiles: maxFiles, state: &state)
            } else if state.items.count >= maxFiles {
                state.tooMany = true
            } else {
                state.bytes += (attributes[.size] as? NSNumber)?.uint64Value ?? 0
                state.items.append(SendItem(path: path, wireName: child))
            }
        }
    }
}
