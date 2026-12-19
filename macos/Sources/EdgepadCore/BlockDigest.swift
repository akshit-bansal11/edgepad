import CryptoKit
import Foundation

/// The file digest with `bigfiles` in force: SHA-256 over the SHA-256 of each `blockBytes` block, joined in order, the
/// last block short. A file is then checked a block at a time, so a resume trusts the blocks it already has digests for
/// and re-reads only the unfinished tail. Held to protocol/transfer-vectors.txt, which the C# and Kotlin twins read
/// too.
public enum BlockDigest {
    public static let blockBytes = 8 * 1024 * 1024

    /// The file digest from the block digests, in order. No blocks (an empty file) is SHA-256 of nothing.
    static func combine(_ digests: [[UInt8]]) -> [UInt8] {
        var hash = SHA256()
        for digest in digests {
            hash.update(data: digest)
        }
        return Array(hash.finalize())
    }

    /// The file digest of the first `size` bytes of the file at `path` (all of it when shorter: a file that grew after
    /// its size was announced is hashed only as far as it is sent), read one block at a time; nil when it cannot be
    /// read or `stop` fired.
    static func of(path: String, size: UInt64 = .max, blockBytes: Int, stop: Cancellation) -> [UInt8]? {
        guard let file = FileHandle(forReadingAtPath: path) else { return nil }
        defer { try? file.close() }
        var digests: [[UInt8]] = []
        var left = size
        do {
            // read(upToCount:) answers nil at the end of the file, and an empty Data is treated the same.
            while left > 0, let block = try file.read(upToCount: Int(min(UInt64(blockBytes), left))), !block.isEmpty {
                if stop.isCancelled { return nil }
                left -= UInt64(block.count)
                digests.append(Array(SHA256.hash(data: block)))
            }
        } catch {
            return nil
        }
        return Self.combine(digests)
    }
}

/// Takes a file's bytes as they come, in any pieces, and keeps the digest of each block as it fills. `digest()` is the
/// `BlockDigest` of all of it, the unfinished block included.
final class BlockHasher {
    /// The digests of the finished blocks, in order.
    var done: [[UInt8]] = []

    private let blockBytes: Int
    private var block = SHA256()
    private var filled = 0

    init(blockBytes: Int) {
        self.blockBytes = blockBytes
    }

    /// Takes the next bytes; `finished` hears each block digest as its block fills.
    func append(_ data: Data, finished: (([UInt8]) -> Void)? = nil) {
        var rest = data[...]
        while !rest.isEmpty {
            let take = min(rest.count, blockBytes - filled)
            block.update(data: rest.prefix(take))
            filled += take
            rest = rest.dropFirst(take)
            if filled == blockBytes {
                let digest = Array(block.finalize())
                block = SHA256()
                filled = 0
                done.append(digest)
                finished?(digest)
            }
        }
    }

    func digest() -> [UInt8] {
        BlockDigest.combine(filled > 0 ? done + [Array(block.finalize())] : done)
    }
}
