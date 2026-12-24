/// The features go out in two frames, TEXT 64 `featuresMore` and then TEXT 9, because with everything on they pass
/// `FrameCodec.maxTextBytes`. The phone's features are both together. The twin of the shared core's `FeatureList`.
enum FeatureList {
    /// The pair to send, in this order: TEXT 64 with the whole tokens that do not fit TEXT 9, sent empty too so that it
    /// replaces the last one, then TEXT 9. The tests hold every token there is to these two frames.
    static func frames(_ tokens: [String]) -> [Frame] {
        var first: [String] = []
        var more: [String] = []
        // Each token costs itself and a slash; the first has none, which the one spare byte of room covers.
        var room = FrameCodec.maxTextBytes + 1
        for token in tokens {
            let cost = token.utf8.count + 1
            if cost <= room {
                first.append(token)
                room -= cost
            } else {
                more.append(token)
            }
        }
        return [
            .text(kind: TextKind.featuresMore.rawValue, value: more.joined(separator: "/")),
            .text(kind: TextKind.features.rawValue, value: first.joined(separator: "/")),
        ]
    }
}
