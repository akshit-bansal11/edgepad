import Foundation

/// The relative path of a file inside a folder the other device sends: `Top/sub/file.txt` in the XFER_BEGIN name. It
/// comes from the other device, so it is untrusted; this is the one place it is made safe. The `WIREPATH` pairs in
/// protocol/transfer-vectors.txt pin it, and the shared core and the phone read the same file.
public enum WirePath {
    /// The most segments, the file's own name included.
    public static let maxSegments = 16
    /// The most UTF-8 bytes of the whole path: the XFER_BEGIN name the wire itself allows.
    public static let maxBytes = 247
    /// The most files one folder may hold, on the sending and the receiving side alike.
    public static let maxFiles = 20_000

    /// The path with every segment made a safe file name (`SafeFileName.clean`), or nil when it is refused: empty, over
    /// `maxBytes` or `maxSegments`, a segment that is empty, `.` or `..` (so a leading, trailing or doubled `/` too), a
    /// segment with a colon, a backslash or a control character, or one that is a Windows device name or nothing once
    /// cleaned. Split on scalars, so a mark after a `/` cannot hide it.
    public static func clean(_ wire: String?) -> String? {
        guard let wire, !wire.isEmpty, wire.utf8.count <= maxBytes else { return nil }
        let segments = wire.unicodeScalars.split(separator: "/", omittingEmptySubsequences: false)
        guard segments.count <= maxSegments else { return nil }
        var cleaned: [String] = []
        for segment in segments {
            let raw = String(segment)
            guard !raw.isEmpty, raw != ".", raw != ".." else { return nil }
            guard !segment.contains(where: { $0 == ":" || $0 == "\\" || $0.properties.generalCategory == .control })
            else { return nil }
            guard let name = SafeFileName.clean(raw) else { return nil }
            cleaned.append(name)
        }
        return cleaned.joined(separator: "/")
    }
}

/// TEXT 50 XFER_FOLDER, `files/bytes/name`: what a sender promises about the folder whose files follow.
public struct FolderAnnouncement: Equatable {
    /// The sender's file count. A promise: the receiver enforces its own caps.
    public let files: Int
    /// The sender's byte total.
    public let bytes: UInt64
    /// The top folder's name, already a safe single segment.
    public let name: String

    public init(files: Int, bytes: UInt64, name: String) {
        self.files = files
        self.bytes = bytes
        self.name = name
    }

    /// The payload of the TEXT frame.
    public var format: String { "\(files)/\(bytes)/\(name)" }

    /// Nil for anything but two plain decimal numbers and one safe folder name without a `/`.
    public static func parse(_ value: String) -> FolderAnnouncement? {
        let parts = value.split(separator: "/", maxSplits: 2, omittingEmptySubsequences: false)
        guard parts.count == 3, parts[0].allSatisfy(\.isASCIIDigit), parts[1].allSatisfy(\.isASCIIDigit),
            let files = Int(parts[0]), let bytes = UInt64(parts[1]), !parts[2].contains("/"),
            let name = WirePath.clean(String(parts[2]))
        else { return nil }
        return FolderAnnouncement(files: files, bytes: bytes, name: name)
    }
}

extension Character {
    fileprivate var isASCIIDigit: Bool { self >= "0" && self <= "9" }
}
