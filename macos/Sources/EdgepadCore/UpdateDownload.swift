import CryptoKit
import Foundation

/// Fetches release files, and nothing else. https only, from GitHub's own hosts, with every redirect followed by
/// hand so each hop is checked, and a byte cap enforced both on the announced length and on the bytes actually
/// read. Every failure returns nil and leaves no partial file; the caller then installs nothing.
public enum UpdateDownload {
    public static let maxSumsBytes = 64 * 1024
    public static let maxSignatureBytes = 1024
    public static let maxAssetBytes = 200 * 1024 * 1024
    /// The longest the whole install, download included, may take.
    public static let assetTimeout: TimeInterval = 20 * 60

    /// What a progress display shows before the asset's download has started: the signed list is still being
    /// fetched. Otherwise a report is a percent (0 to 100) or, when the server announced no length, `-1 - megabytes`,
    /// so a frozen 0% never stands in for a download that is moving.
    public static let checking = Int.min

    private static let maxRedirects = 5
    private static let chunkBytes = 81920
    private static let megabyte = 1024 * 1024

    /// The body of `url`, at most `maxBytes` long; nil on any failure.
    public static func getBytes(_ url: URL, maxBytes: Int, session: URLSession = .shared) async -> Data? {
        do {
            let (bytes, _) = try await open(url, maxBytes: maxBytes, timeout: 30, session: session)
            var data = Data()
            for try await byte in bytes {
                if data.count >= maxBytes {
                    throw DownloadError.refused("The download is longer than allowed.")
                }
                data.append(byte)
            }
            return data
        } catch {
            Log.write("A release file could not be fetched: \(error.localizedDescription)")
            return nil
        }
    }

    /// Writes `url` to `destPath` + ".download" and returns its SHA-256, or nil on any failure (the half-written
    /// file is removed). It never renames: the caller moves the file into place only after the hash matches
    /// the signed list.
    public static func download(
        _ url: URL, to destPath: String, maxBytes: Int, progress: ((Int) -> Void)? = nil, session: URLSession = .shared
    ) async -> Data? {
        let temp = destPath + ".download"
        do {
            let (bytes, announced) = try await open(url, maxBytes: maxBytes, timeout: assetTimeout, session: session)
            guard FileManager.default.createFile(atPath: temp, contents: nil) else {
                throw DownloadError.refused("The file could not be created.")
            }
            let file = try FileHandle(forWritingTo: URL(fileURLWithPath: temp))
            defer { try? file.close() }
            var hasher = SHA256()
            var buffer = Data()
            var total = 0
            var last = -1
            var lastMegabytes = 0
            let name = url.lastPathComponent
            Log.write("Downloading \(name): \(announced > 0 ? "\(announced) bytes" : "size not announced")")
            progress?(announced > 0 ? 0 : -1)
            for try await byte in bytes {
                buffer.append(byte)
                total += 1
                if total > maxBytes {
                    throw DownloadError.refused("The download is longer than allowed.")
                }
                if buffer.count >= chunkBytes {
                    try file.write(contentsOf: buffer)
                    hasher.update(data: buffer)
                    buffer.removeAll(keepingCapacity: true)
                    if announced > 0 {
                        let percent = min(100, Int(Int64(total) * 100 / announced))
                        if percent != last {
                            last = percent
                            progress?(percent)
                        }
                    } else if total / megabyte != lastMegabytes {
                        lastMegabytes = total / megabyte
                        progress?(-1 - lastMegabytes)
                    }
                }
            }
            try file.write(contentsOf: buffer)
            hasher.update(data: buffer)
            Log.write("Downloaded \(name): \(total) bytes")
            return Data(hasher.finalize())
        } catch {
            Log.write("A release file could not be downloaded: \(error.localizedDescription)")
            try? FileManager.default.removeItem(atPath: temp)
            return nil
        }
    }

    /// Whether `url` may be fetched: https, no credentials or odd port, on GitHub's own hosts.
    public static func isAllowed(_ url: URL) -> Bool {
        guard url.scheme == "https", url.port == nil || url.port == 443, url.user == nil, url.password == nil,
            let host = url.host?.lowercased()
        else {
            return false
        }
        return ["github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com"].contains(host)
    }

    private enum DownloadError: Error, LocalizedError {
        case refused(String)

        var errorDescription: String? {
            switch self {
            case .refused(let why): return why
            }
        }
    }

    /// Follows up to five redirects by hand, checking every hop. Returns the body stream and the announced
    /// length (-1 when none).
    private static func open(
        _ start: URL, maxBytes: Int, timeout: TimeInterval, session: URLSession
    ) async throws -> (URLSession.AsyncBytes, Int64) {
        var current = start
        for hop in 0...maxRedirects {
            guard isAllowed(current) else {
                throw DownloadError.refused("The address is not an https address on GitHub.")
            }
            let request = URLRequest(url: current, timeoutInterval: timeout)
            let (bytes, response) = try await session.bytes(for: request, delegate: NoRedirects())
            guard let http = response as? HTTPURLResponse else {
                throw DownloadError.refused("The answer was not HTTP.")
            }
            if [301, 302, 303, 307, 308].contains(http.statusCode) {
                guard let location = http.value(forHTTPHeaderField: "Location"),
                    let next = URL(string: location, relativeTo: current)?.absoluteURL
                else {
                    throw DownloadError.refused("A redirect named no address.")
                }
                if hop == maxRedirects {
                    throw DownloadError.refused("Too many redirects.")
                }
                current = next
                continue
            }
            guard (200...299).contains(http.statusCode) else {
                throw DownloadError.refused("The server answered \(http.statusCode).")
            }
            if http.expectedContentLength > Int64(maxBytes) {
                throw DownloadError.refused("The download announces more than allowed.")
            }
            return (bytes, http.expectedContentLength)
        }
        throw DownloadError.refused("Too many redirects.")
    }
}

extension UpdateDownload {
    private enum Raced<T: Sendable>: Sendable {
        case finished(T)
        case expired
    }

    /// Runs `work` and returns its result, or nil when it has not finished after `seconds`; the work is then
    /// cancelled. A stalled body read never ends by itself, so the deadline has to wrap the whole job.
    public static func withDeadline<T: Sendable>(
        _ seconds: TimeInterval, _ work: @escaping @Sendable () async -> T
    ) async -> T? {
        let winner = await withTaskGroup(of: Raced<T>.self) { group -> Raced<T> in
            group.addTask { .finished(await work()) }
            group.addTask {
                try? await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000))
                return .expired
            }
            let first = await group.next() ?? .expired
            group.cancelAll()
            return first
        }
        if case .finished(let value) = winner { return value }
        return nil
    }
}
