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
///    open, the previous choice while it is still open, so a player paused from the phone stays on the card and Play
///    reaches it, whichever window is on top; with no previous choice, the one in front; else nothing.
public final class MediaPick {
    /// When each playing player started playing; a player leaves when it stops.
    private var since: [String: Double] = [:]

    /// The open players in the order they were first seen: the order the phone's swipe cycles through.
    private var order: [String] = []

    /// A manual choice and when it was made; see `pin`.
    private var pinned: String?
    private var pinnedAt: Double = 0

    /// The id the last `choose` picked; nil for nothing.
    public private(set) var chosen: String?

    public init() {}

    /// How many players are open, as of the last `choose`.
    public var count: Int { order.count }

    /// The chosen player's 0-based place among the open ones; 0 when nothing is chosen.
    public var index: Int { chosen.flatMap { order.firstIndex(of: $0) } ?? 0 }

    /// A manual choice at `now`. It holds until another player starts playing after it or the pinned player closes;
    /// then the usual rules take over again.
    public func pin(_ id: String, now: Double) {
        pinned = id
        pinnedAt = now
        chosen = id
    }

    /// Pins the next (+1) or previous (-1) open player, wrapping. False, and nothing changed, with fewer than two.
    @discardableResult
    public func switchPlayer(_ delta: Int, now: Double) -> Bool {
        guard order.count >= 2 else { return false }
        let next = order[((index + delta) % order.count + order.count) % order.count]
        pin(next, now: now)
        return true
    }

    /// True while a pin made at `at` on `id` still stands: the player is open and no other one started playing since.
    /// The pinned player starting itself, from Play on the card, keeps it.
    static func pinHolds(_ players: [MediaPlayer], since: [String: Double], id: String?, at: Double) -> Bool {
        guard let id else { return false }
        return players.contains { $0.id == id } && !since.contains { $0.key != id && $0.value > at }
    }

    /// Picks from `players` at `now`, any clock that only goes forward, and remembers the answer. Logs one line when
    /// the answer changes: counts and the player's id, never a title.
    @discardableResult
    public func choose(_ players: [MediaPlayer], now: Double) -> String? {
        let playingIds = Set(players.filter { $0.playing }.map { $0.id })
        since = since.filter { playingIds.contains($0.key) }
        for id in playingIds where since[id] == nil {
            since[id] = now
        }
        let open = Set(players.map { $0.id })
        order.removeAll { !open.contains($0) }
        for player in players where !order.contains(player.id) {
            order.append(player.id)
        }
        if !Self.pinHolds(players, since: since, id: pinned, at: pinnedAt) {
            pinned = nil
        }
        let next = pinned ?? Self.rule(players, since: since, previous: chosen)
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
            if let previous, players.contains(where: { $0.id == previous }) { return previous }
            let front = players.filter { $0.inFront }
            if front.count == 1 { return front[0].id }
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
