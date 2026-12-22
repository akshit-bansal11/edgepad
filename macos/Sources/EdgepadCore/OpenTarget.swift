import Foundation

/// What "Open folder" shows once a transfer ends: `path` itself, or with `select` the folder holding it, with it picked
/// out. Pure.
public struct OpenTarget: Equatable {
    public let path: String
    public let select: Bool

    public init(path: String, select: Bool) {
        self.path = path
        self.select = select
    }

    /// What a send that began with `path` shows: a folder itself, a file picked out in its folder.
    public static func sent(_ path: String) -> OpenTarget {
        var isFolder: ObjCBool = false
        let exists = FileManager.default.fileExists(atPath: path, isDirectory: &isFolder)
        return OpenTarget(path: path, select: !(exists && isFolder.boolValue))
    }

    /// The received folder a saved file belongs to, or the file picked out in the save folder; nil for anything that is
    /// not inside `destination`. The names below it are the peer's, so nothing outside is ever offered.
    public static func received(destination: String, saved: String) -> OpenTarget? {
        guard saved.hasPrefix(destination + "/") else { return nil }
        let parts = saved.dropFirst(destination.count + 1).split(separator: "/", omittingEmptySubsequences: false)
        guard !parts.contains(where: { $0.isEmpty || $0 == "." || $0 == ".." }), let top = parts.first else {
            return nil
        }
        return OpenTarget(path: destination + "/" + top, select: parts.count == 1)
    }
}
