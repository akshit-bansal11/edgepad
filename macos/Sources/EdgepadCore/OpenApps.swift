import Foundation

/// The body of `TextKind.openApps`: one "token TAB name" line per app, the apps open now first and then the apps already
/// added as macros, deduplicated by token and capped. The twin of the shared core's `OpenApps`. Each entry is a TEXT 21
/// payload, "token/name", as `ForegroundApp.encode` writes it, so the token is exactly what the foreground reporter says.
/// The body goes out as one or more TEXT frames of whole lines, each within `FrameCodec.maxTextBytes`, see `chunks`.
public enum OpenApps {
    public static let maxLines = 40

    /// Entries with no token (an empty payload) are skipped. A name has no tab or line break, which `encode` turned to spaces.
    public static func body(_ entries: [String]) -> String {
        var seen = Set<String>()
        var lines: [String] = []
        for entry in entries where !entry.isEmpty && lines.count < maxLines {
            let token = String(entry.prefix { $0 != "/" })
            guard seen.insert(token).inserted else { continue }
            lines.append(token + "\t" + entry.dropFirst(token.count + 1))
        }
        return lines.joined(separator: "\n")
    }

    /// Splits a body into the TEXT payloads that carry it: whole lines joined by LF, each within `FrameCodec.maxTextBytes`
    /// bytes of UTF-8. A line too long alone loses the end of its name, never its token. An empty body is one empty chunk.
    public static func chunks(_ body: String) -> [String] {
        var chunks: [String] = []
        var chunk = ""
        var bytes = 0
        for raw in body.split(separator: "\n") {
            let line = fit(String(raw))
            let size = line.utf8.count
            if bytes > 0 && bytes + 1 + size > FrameCodec.maxTextBytes {
                chunks.append(chunk)
                chunk = ""
                bytes = 0
            }
            if bytes > 0 {
                chunk += "\n"
                bytes += 1
            }
            chunk += line
            bytes += size
        }
        if bytes > 0 || chunks.isEmpty {
            chunks.append(chunk)
        }
        return chunks
    }

    private static func fit(_ line: String) -> String {
        guard line.utf8.count > FrameCodec.maxTextBytes, let tab = line.firstIndex(of: "\t") else { return line }
        let head = String(line[...tab])
        let name = String(line[line.index(after: tab)...])
        return head + FrameCodec.truncate(name, maxBytes: FrameCodec.maxTextBytes - head.utf8.count)
    }
}
