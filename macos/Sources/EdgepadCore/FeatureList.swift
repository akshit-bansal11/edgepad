/// `TextKind.features` is one frame that replaces the last one, so the list must fit `FrameCodec.maxTextBytes`. When it
/// does not, whole tokens are left out, least needed first. The twin of the shared core's `FeatureList`.
enum FeatureList {
    /// Left out first is last here. No phone reads qrpair.
    private static let shed: [Feature] = [.mediaSwitch, .running, .screenPeek, .hibernate, .qrPair]

    static func fit(_ tokens: [String]) -> String {
        var joined = tokens.joined(separator: "/")
        guard joined.utf8.count > FrameCodec.maxTextBytes else { return joined }
        let names = shed.map(\.rawValue)
        var kept = tokens.filter { !names.contains($0) } + names.filter(tokens.contains)
        var dropped: [String] = []
        while joined.utf8.count > FrameCodec.maxTextBytes {
            dropped.append(kept.removeLast())
            joined = kept.joined(separator: "/")
        }
        Log.write("Features: no room in one frame for \(dropped.joined(separator: ", "))")
        return joined
    }
}
