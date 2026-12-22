import Foundation

/// One notification from the phone (BLOB PHONE_NOTIFICATION), decoded and trusted no further than the phone codec's own
/// caps. The phone is not trusted to have folded its text: every field is cut and folded again here, so this Mac shows
/// at most what the phone's encoder could have sent. Held in memory only for as long as it takes to show; never written
/// to disk or the log. The Swift mirror of the shared core's `PhoneNotification`.
public struct PhoneNotification: Equatable {
    public static let maxAppCodePoints = 40
    public static let maxTitleCodePoints = 60
    public static let maxBodyCodePoints = 200
    /// The most bytes a body may carry.
    public static let maxBytes = 1024
    public static let maxIdLength = 32
    /// The flags field is lowercase letters; ones this Mac does not know are ignored, so the phone can add more.
    public static let maxFlags = 8

    /// The phone's handle for it, echoed in a TEXT NOTIFY_REPLY: 1 to `maxIdLength` ASCII letters, digits, '-' or '_'.
    public let id: String
    /// Flag "r": the phone's notification has a reply action.
    public let canReply: Bool
    public let app: String
    public let title: String
    public let body: String

    public init(id: String, canReply: Bool, app: String, title: String, body: String) {
        self.id = id
        self.canReply = canReply
        self.app = app
        self.title = title
        self.body = body
    }

    /// Reads a label `id/flags` and a body `app LF title LF body`. Nil for a malformed label, a body over `maxBytes`,
    /// bytes that are not UTF-8, a missing LF, or a title and body with nothing to show.
    public static func decode(label: String, data: [UInt8]) -> PhoneNotification? {
        // Unicode scalars, not characters: "\r\n" is one character, and the phone's grammar is in code points.
        let scalars = label.unicodeScalars
        guard data.count <= Self.maxBytes, let slash = scalars.firstIndex(of: "/") else { return nil }
        let id = scalars[..<slash]
        let flags = scalars[scalars.index(after: slash)...]
        guard (1...Self.maxIdLength).contains(id.count), id.allSatisfy(Self.isIdScalar), flags.count <= Self.maxFlags,
            flags.allSatisfy({ ("a"..."z").contains($0) }), let text = String(bytes: data, encoding: .utf8)
        else { return nil }

        // Three parts at most, so a line feed inside the body stays in the body and is folded to a space with the rest.
        let parts = text.unicodeScalars.split(separator: "\n", maxSplits: 2, omittingEmptySubsequences: false)
            .map { String(Substring($0)) }
        guard parts.count == 3 else { return nil }
        let title = fold(parts[1], Self.maxTitleCodePoints)
        let body = fold(parts[2], Self.maxBodyCodePoints)
        guard !isBlank(title) || !isBlank(body) else { return nil }
        return PhoneNotification(
            id: String(Substring(id)), canReply: flags.contains("r"), app: fold(parts[0], Self.maxAppCodePoints),
            title: title, body: body)
    }

    /// The TEXT NOTIFY_REPLY value for the notification `id`: the id, a tab, then the text cut to the body's cap with
    /// control characters as spaces, and to what a frame holds, on a whole character, so what goes out is what fits.
    public static func reply(id: String, text: String) -> String {
        let head = "\(id)\t"
        var room = FrameCodec.maxTextBytes - head.utf8.count
        var kept = ""
        for character in fold(text, Self.maxBodyCodePoints) {
            room -= character.utf8.count
            if room < 0 {
                break
            }
            kept.append(character)
        }
        return head + kept
    }

    /// The first `maxCodePoints` code points, with control characters as spaces.
    static func fold(_ value: String, _ maxCodePoints: Int) -> String {
        var scalars = String.UnicodeScalarView()
        for scalar in value.unicodeScalars.prefix(maxCodePoints) {
            scalars.append(scalar.properties.generalCategory == .control ? " " : scalar)
        }
        return String(scalars)
    }

    private static func isIdScalar(_ scalar: Unicode.Scalar) -> Bool {
        ("a"..."z").contains(scalar) || ("A"..."Z").contains(scalar) || ("0"..."9").contains(scalar) || scalar == "-"
            || scalar == "_"
    }

    private static func isBlank(_ text: String) -> Bool {
        text.unicodeScalars.allSatisfy { $0.properties.isWhitespace }
    }
}

/// The "Show phone notifications" switch, off until the owner turns it on. While on, this Mac names FEATURE phonenotify
/// and shows what the phone sends; nothing of a notification is kept.
public enum PhoneNotifySetting {
    static let key = "showPhoneNotifications"

    public static func isOn(_ defaults: UserDefaults = .standard) -> Bool {
        defaults.bool(forKey: Self.key)
    }

    public static func set(_ on: Bool, _ defaults: UserDefaults = .standard) {
        defaults.set(on, forKey: Self.key)
    }
}
