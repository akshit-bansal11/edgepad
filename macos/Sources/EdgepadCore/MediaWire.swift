/// A record on a media socket. The source makes video, the sink shows it.
public enum MediaType: UInt8 {
    /// Sink, first: maxWidth u16, maxHeight u16.
    case request = 1
    /// Source, before the first frame and on every size change: width u16, height u16, fps u8.
    case config
    /// Source: seq u32, flags u8 (bit 0 keyframe), delayMs u16 (0xFFFF unknown), Annex B H.264.
    case frame
    /// Sink, once per frame, shown or dropped: seq u32.
    case ack
    /// Sink: asks for a keyframe.
    case keyframe
    /// Source: one `MediaCode`.
    case state
    /// Source, every second.
    case alive
    /// Sink, streams 1 and 2: maxFps u8 (24...120), fixed u8 (0 flexible, 1 fixed). After REQUEST and on a change.
    case rate = 13
    /// A screen's sound, either way: u8. A Mac never offers its own, so no sink asks it for any.
    case sound
    /// Source, only while asked: raw PCM, 48000 Hz, stereo, 16-bit little-endian, 4 to 7680 bytes.
    case audio
    /// Stream 5 only. Sink: mode u8 (0...3). Source: mode u8, flags u8 (bit 0 waiting for Keep, bit 1 no driver).
    case mode
    /// Stream 2 only, either way: kind u8 (0 volume, 1 brightness), value u8 (0...100, or 255 from the source).
    /// 17 stays reserved.
    case level = 18
}

/// The code of a `MediaType.state` record.
public enum MediaCode: UInt8 {
    case live = 1
    case blocked
    case noEncoder
    case stopped
    case busy
    case failed
}

public struct MediaRecord: Equatable {
    public let type: MediaType
    public let payload: [UInt8]
}

/// The records of a media socket, after HELLO_ACK: type u8, length u32 little-endian, payload. The twin of the shared
/// core's `MediaWire`; `protocol/media-vectors.txt` holds the bytes both are tested against.
public enum MediaWire {
    public static let maxLength = 2 * 1024 * 1024
    static let headerLength = 5
    /// A frame's sequence number, flags and delay, and at least one byte of video.
    private static let minFrameLength = 8

    public struct Refused: Error {}

    /// One whole record. The payload is at most `maxLength` bytes; the caller holds it to that.
    public static func encode(_ type: MediaType, _ payload: [UInt8]) -> [UInt8] {
        precondition(payload.count <= maxLength, "A media record is at most 2 MiB")
        return [type.rawValue] + littleEndian(UInt32(payload.count)) + payload
    }

    public static func littleEndian<T: FixedWidthInteger>(_ value: T) -> [UInt8] {
        (0..<(T.bitWidth / 8)).map { UInt8(truncatingIfNeeded: value >> ($0 * 8)) }
    }

    public static func number(_ bytes: ArraySlice<UInt8>) -> Int {
        bytes.reversed().reduce(0) { $0 << 8 | Int($1) }
    }

    /// Takes the first whole record off `buffer`, or nil until there is one. An unknown type, a type the reading end's
    /// peer does not send or a wrong length throws as soon as the header is in, before anything more is held, and the
    /// caller closes the socket. `fromSink` says which end wrote the bytes.
    public static func next(
        _ buffer: inout [UInt8], fromSink: Bool, phoneScreen: Bool = false, secondScreen: Bool = false
    ) throws -> MediaRecord? {
        guard buffer.count >= headerLength else { return nil }
        guard let type = MediaType(rawValue: buffer[0]) else { throw Refused() }
        let length = number(buffer[1..<headerLength])
        let rule: (sink: Bool, min: Int, max: Int)
        switch type {
        case .request: rule = (true, 4, 4)
        case .config: rule = (false, 5, 5)
        case .frame: rule = (false, minFrameLength, maxLength)
        case .ack: rule = (true, 4, 4)
        case .keyframe: rule = (true, 0, 0)
        // Either end: a sink says why it is ending the stream.
        case .state: rule = (fromSink, 1, 1)
        // The second screen's sink sends it too.
        case .alive: rule = (secondScreen && fromSink, 0, 0)
        case .rate: rule = (true, 2, 2)
        case .sound: rule = (fromSink, 1, 1)
        case .audio: rule = (false, 4, 7680)
        case .mode:
            guard secondScreen else { throw Refused() }
            rule = (fromSink, fromSink ? 1 : 2, fromSink ? 1 : 2)
        case .level:
            guard phoneScreen else { throw Refused() }
            rule = (fromSink, 2, 2)
        }
        guard rule.sink == fromSink, length >= rule.min, length <= rule.max else { throw Refused() }
        guard buffer.count >= headerLength + length else { return nil }
        let record = MediaRecord(type: type, payload: Array(buffer[headerLength..<(headerLength + length)]))
        switch type {
        case .rate:
            guard (24...120).contains(record.payload[0]), record.payload[1] <= 1 else { throw Refused() }
        case .config:
            guard (1...120).contains(record.payload[4]) else { throw Refused() }
        case .sound:
            guard record.payload[0] <= 1 else { throw Refused() }
        case .audio:
            guard record.payload.count % 4 == 0 else { throw Refused() }
        case .mode:
            guard record.payload[0] <= 3, record.payload.count == 1 || record.payload[1] <= 3 else { throw Refused() }
        case .level:
            let value = record.payload[1]
            guard record.payload[0] <= 1, value <= 100 || (value == 255 && !fromSink) else { throw Refused() }
        default:
            break
        }
        buffer.removeFirst(headerLength + length)
        return record
    }
}
