import EdgepadCore
import Foundation

/// Copies macOS's own record of a crash of Edgepad since the previous start (~/Library/Logs/DiagnosticReports) into the
/// log, so a crash the process could not log itself leaves evidence. The previous start time is kept in last-start.txt
/// beside the log. Never throws; capped at 3 reports, 200 lines each.
enum CrashRecord {
    private static let maxReports = 3
    private static let maxLines = 200

    /// Reads and copies on a background queue, so startup is not slowed.
    static func copyNewAsync() {
        DispatchQueue.global(qos: .utility).async { copyNew() }
    }

    private static func copyNew() {
        let stamp = URL(fileURLWithPath: Log.filePath).deletingLastPathComponent()
            .appendingPathComponent("last-start.txt")
        let formatter = ISO8601DateFormatter()
        let last = (try? String(contentsOf: stamp, encoding: .utf8)).flatMap {
            formatter.date(from: $0.trimmingCharacters(in: .whitespacesAndNewlines))
        }
        do {
            try formatter.string(from: Date()).write(to: stamp, atomically: true, encoding: .utf8)
        } catch {
            Log.write("Last start time not kept: \(error.localizedDescription)")
        }
        guard let last else { return }

        let folder = FileManager.default.homeDirectoryForCurrentUser
            .appendingPathComponent("Library/Logs/DiagnosticReports")
        let keys: [URLResourceKey] = [.contentModificationDateKey]
        guard
            let files = try? FileManager.default.contentsOfDirectory(
                at: folder, includingPropertiesForKeys: keys)
        else { return }

        let recent =
            files
            .filter { $0.lastPathComponent.hasPrefix("Edgepad") && ["ips", "crash"].contains($0.pathExtension) }
            .compactMap { file -> (URL, Date)? in
                guard let date = (try? file.resourceValues(forKeys: Set(keys)))?.contentModificationDate,
                    date > last
                else { return nil }
                return (file, date)
            }
            .sorted { $0.1 > $1.1 }
            .prefix(maxReports)
        for (file, date) in recent {
            guard let text = try? String(contentsOf: file, encoding: .utf8) else { continue }
            let head = text.split(separator: "\n", omittingEmptySubsequences: false).prefix(maxLines)
            Log.write(
                "Crash record from \(file.lastPathComponent) (\(formatter.string(from: date))):\n"
                    + head.joined(separator: "\n"))
        }
    }
}
