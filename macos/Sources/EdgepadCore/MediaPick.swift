import Foundation

/// One media player as the Mac sees it at one moment. `id` stays the same while the player runs and is never a title;
/// `inFront` says one of its windows is in front.
public struct MediaPlayer: Equatable {
    public let id: String
    public let playing: Bool
    public let inFront: Bool

    public init(id: String, playing: Bool, inFront: Bool) {
        self.id = id
        self.playing = playing
        self.inFront = inFront
    }
}

/// Which player the phone's media card shows, by the same rules as shared/Edgepad.Core/Media/MediaPick.cs on
/// Windows and Linux:
/// 1. exactly one player playing: that one;
/// 2. several playing: the playing one in front; with none of them in front, the one that started playing last; a tie
///    keeps the previous choice;
/// 3. nothing playing: the one player open, in front or not (a lone paused player stays on the card); with several
///    open, the one in front; with none or several in front (two displays put a player on top of each), the previous
///    choice while it is still open, so a player paused from the phone stays on the card and Play reaches it; else
///    nothing.
public final class MediaPick {
    /// When each playing player started playing; a player leaves when it stops.
    private var since: [String: Double] = [:]

    /// The id the last `choose` picked; nil for nothing.
    public private(set) var chosen: String?

    public init() {}

    /// Picks from `players` at `now`, any clock that only goes forward, and remembers the answer. Logs one line when
    /// the answer changes: counts and the player's id, never a title.
    @discardableResult
    public func choose(_ players: [MediaPlayer], now: Double) -> String? {
        let playingIds = Set(players.filter { $0.playing }.map { $0.id })
        since = since.filter { playingIds.contains($0.key) }
        for id in playingIds where since[id] == nil {
            since[id] = now
        }
        let next = Self.rule(players, since: since, previous: chosen)
        if next != chosen {
            let playing = players.filter { $0.playing }.count
            let front = players.filter { $0.inFront }.count
            Log.write(
                "Media card: \(next ?? "nothing") (\(players.count) players, \(playing) playing, \(front) in front)")
        }
        chosen = next
        return next
    }

    /// The rules themselves, from the players, when each playing one started, and the previous choice.
    public static func rule(_ players: [MediaPlayer], since: [String: Double], previous: String?) -> String? {
        let playing = players.filter { $0.playing }
        if playing.isEmpty {
            if players.count == 1 { return players[0].id }
            let front = players.filter { $0.inFront }
            if front.count == 1 { return front[0].id }
            if let previous, players.contains(where: { $0.id == previous }) { return previous }
            return nil
        }
        if playing.count == 1 { return playing[0].id }
        let inFront = playing.filter { $0.inFront }
        let pool = inFront.isEmpty ? playing : inFront
        let latest = pool.map { since[$0.id] ?? 0 }.max() ?? 0
        let tied = pool.filter { (since[$0.id] ?? 0) == latest }
        if tied.count > 1, let previous, tied.contains(where: { $0.id == previous }) {
            return previous
        }
        return tied[0].id
    }
}
