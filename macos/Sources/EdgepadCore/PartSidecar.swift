import Foundation

/// The block digests of a part file, kept beside it as `name.size.part.blocks` so a resume re-reads only the unfinished
/// tail block. A 16-byte header (the part's length and the bit pattern of its modification time, little-endian), then
/// 32 bytes per finished block. The header is written only when the part is closed; while it is open it says
/// "unsealed", so a part left by a crash, or changed since it was closed, does not match and is hashed again in full.
/// The Swift mirror of the shared core's `PartSidecar`.
///
/// The digests are trusted as they were taken when the blocks first arrived: the link's encryption covered them in
/// transit, and the length and time catch a part that was written to since. A part damaged on disk without either
/// changing is not caught.
final class PartSidecar {
    static let fileExtension = ".blocks"

    private static let headerBytes = 16
    private static let digestBytes = 32
    private static let unsealed: Int64 = -1

    private let partPath: String
    private var file: FileHandle?

    private init(partPath: String, file: FileHandle) {
        self.partPath = partPath
        self.file = file
    }

    private var sidecarPath: String { partPath + Self.fileExtension }

    /// The digests of the whole blocks of the part at `partPath`, or nil when there is no sidecar or it does not match
    /// the part as it is now. Read before the part is opened.
    static func load(_ partPath: String, blockBytes: Int) -> [[UInt8]]? {
        guard let data = FileManager.default.contents(atPath: partPath + Self.fileExtension),
            let stamp = Self.stamp(of: partPath),
            data.count >= Self.headerBytes, (data.count - Self.headerBytes) % Self.digestBytes == 0
        else { return nil }
        let bytes = [UInt8](data)
        let count = (bytes.count - Self.headerBytes) / Self.digestBytes
        guard Self.int64(bytes, at: 0) == stamp.length, Self.int64(bytes, at: 8) == stamp.time,
            Int64(count) == stamp.length / Int64(blockBytes)
        else { return nil }
        return (0..<count).map { i in
            let start = Self.headerBytes + i * Self.digestBytes
            return Array(bytes[start..<(start + Self.digestBytes)])
        }
    }

    /// A new, unsealed sidecar for the part, holding `digests` so far. Nil when it cannot be written: the transfer goes
    /// on without one, and a later resume hashes the part in full.
    static func create(_ partPath: String, digests: [[UInt8]]) -> PartSidecar? {
        var contents = Self.header(length: Self.unsealed, time: 0)
        for digest in digests {
            contents += digest
        }
        let path = partPath + Self.fileExtension
        guard
            FileManager.default.createFile(
                atPath: path, contents: Data(contents), attributes: [.posixPermissions: 0o600]),
            let file = FileHandle(forWritingAtPath: path)
        else { return nil }
        do {
            try file.seekToEnd()
        } catch {
            try? file.close()
            return nil
        }
        return PartSidecar(partPath: partPath, file: file)
    }

    /// Appends the digest of the next finished block. A write that fails drops the sidecar.
    func add(_ digest: [UInt8]) {
        guard let file else { return }
        do {
            try file.write(contentsOf: Data(digest))
        } catch {
            delete()
        }
    }

    /// The part is closed and kept: the header now vouches for its length and time. A write that fails drops the
    /// sidecar.
    func seal() {
        guard let file else { return }
        do {
            guard let stamp = Self.stamp(of: partPath) else { throw CocoaError(.fileReadUnknown) }
            // The digests reach the disk before the header that vouches for them.
            try file.synchronize()
            try file.seek(toOffset: 0)
            try file.write(contentsOf: Data(Self.header(length: stamp.length, time: stamp.time)))
            try file.close()
            self.file = nil
        } catch {
            delete()
        }
    }

    /// The part is gone (saved or deleted), or the sidecar failed: it goes too. One that will not delete is purged by
    /// age with the parts.
    func delete() {
        close()
        try? FileManager.default.removeItem(atPath: sidecarPath)
    }

    func close() {
        try? file?.close()
        file = nil
    }

    /// The part's length and the bit pattern of its modification time, or nil when it cannot be read.
    private static func stamp(of partPath: String) -> (length: Int64, time: Int64)? {
        guard let attributes = try? FileManager.default.attributesOfItem(atPath: partPath),
            let length = (attributes[.size] as? NSNumber)?.int64Value,
            let modified = attributes[.modificationDate] as? Date
        else { return nil }
        return (length, Int64(bitPattern: modified.timeIntervalSinceReferenceDate.bitPattern))
    }

    private static func header(length: Int64, time: Int64) -> [UInt8] {
        Self.littleEndian(length) + Self.littleEndian(time)
    }

    private static func littleEndian(_ value: Int64) -> [UInt8] {
        (0..<8).map { UInt8(truncatingIfNeeded: value >> ($0 * 8)) }
    }

    private static func int64(_ bytes: [UInt8], at offset: Int) -> Int64 {
        (0..<8).reduce(Int64(0)) { value, i in value | (Int64(bytes[offset + i]) << (i * 8)) }
    }
}
