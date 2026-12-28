/// The macro editor's search: the first name that holds what is typed, ignoring case; only when none does, the first
/// that holds it with one letter wrong, missing or extra.
public enum MacroSearch {
    /// Below this a single wrong letter would match almost anything.
    private static let shortest = 3

    public static func first(_ query: String, in names: [String]) -> Int? {
        guard !query.isEmpty else { return nil }
        let wanted = Array(query.lowercased())
        if let exact = names.firstIndex(where: { $0.lowercased().contains(query.lowercased()) }) {
            return exact
        }
        guard wanted.count >= shortest else { return nil }
        return names.firstIndex { near(wanted, Array($0.lowercased())) }
    }

    private static func near(_ wanted: [Character], _ name: [Character]) -> Bool {
        (0..<name.count).contains { start in
            (wanted.count - 1...wanted.count + 1).contains { length in
                start + length <= name.count && oneApart(wanted, Array(name[start..<start + length]))
            }
        }
    }

    /// Whether one change, at most, turns `a` into `b`.
    private static func oneApart(_ a: [Character], _ b: [Character]) -> Bool {
        var head = 0
        while head < a.count && head < b.count && a[head] == b[head] {
            head += 1
        }
        var tail = 0
        while tail < a.count - head && tail < b.count - head && a[a.count - 1 - tail] == b[b.count - 1 - tail] {
            tail += 1
        }
        return max(a.count, b.count) - head - tail <= 1
    }
}
