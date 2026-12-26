/// Why a frame could not be understood. The caller closes the connection on any of them.
public enum ProtocolError: Error, Equatable {
    case unknownType(UInt8)
    case wrongLength(type: UInt8, expected: Int, got: Int)
    case badMagic
    case badFlag(UInt8)
    /// A PIN_ANSWER byte above 9. It carries no value: a rejected byte is still part of somebody's PIN.
    case badDigit
    case textLengthMismatch
    /// A FILE_BEGIN or BLOB_BEGIN too short to hold its size.
    case fileBeginTooShort
    /// An XFER_BEGIN too short to hold its size, or an XFER_CHUNK too short to hold an offset and a byte.
    case xferTooShort
    /// A transfer frame with id 0, which is never a transfer.
    case badTransferId
}

/// How many payload bytes follow a type byte.
public enum PayloadLength: Equatable {
    case fixed(Int)
    /// TEXT and the file and blob BEGIN and CHUNK frames: two header bytes (an id, a length), then as many bytes as
    /// the length says.
    case lengthPrefixed
    case unknown
}

/// Frame layout: one type byte, then a payload whose length is fixed by the type, except TEXT, whose two
/// header bytes (kind, length) say how much UTF-8 follows. Little-endian. `protocol/frames.txt` holds the
/// golden bytes every app is tested against.
public enum FrameCodec {
    public static let maxTextBytes = 255
    public static let textHeaderLength = 2

    private static let helloType: UInt8 = 0x01
    private static let helloAckType: UInt8 = 0x02
    private static let pinRequestType: UInt8 = 0x03
    private static let pinAnswerType: UInt8 = 0x04
    private static let moveType: UInt8 = 0x10
    private static let pointerButtonType: UInt8 = 0x11
    private static let scrollType: UInt8 = 0x12
    private static let zoomType: UInt8 = 0x13
    private static let runActionType: UInt8 = 0x20
    private static let setValueType: UInt8 = 0x21
    private static let keyType: UInt8 = 0x22
    private static let padStateType: UInt8 = 0x23
    private static let penType: UInt8 = 0x24
    private static let pingType: UInt8 = 0x30
    private static let pongType: UInt8 = 0x31
    private static let stateType: UInt8 = 0x40
    private static let textType: UInt8 = 0x41
    private static let fileBeginType: UInt8 = 0x50
    private static let fileChunkType: UInt8 = 0x51
    private static let fileEndType: UInt8 = 0x52
    private static let fileResultType: UInt8 = 0x53
    private static let blobBeginType: UInt8 = 0x54
    private static let blobChunkType: UInt8 = 0x55
    private static let blobEndType: UInt8 = 0x56
    private static let bulkHelloType: UInt8 = 0x05
    private static let xferBeginType: UInt8 = 0x57
    private static let xferChunkType: UInt8 = 0x58
    private static let xferEndType: UInt8 = 0x59
    private static let xferStatusType: UInt8 = 0x5A
    private static let mediaHelloType: UInt8 = 0x06
    private static let pointType: UInt8 = 0x14

    /// FILE_BEGIN's size field, ahead of the name in the length-prefixed part.
    private static let fileSizeBytes = 4
    /// The most one FILE_CHUNK carries: the 255 bytes a TEXT does, so no frame grows past the longest TEXT.
    public static let maxChunkBytes = maxTextBytes
    /// The most of a name one FILE_BEGIN carries: what is left of the 255 bytes after the size.
    public static let maxFileNameBytes = maxTextBytes - fileSizeBytes
    public static let sha256Bytes = 32
    /// XFER_BEGIN's size and XFER_CHUNK's offset: a u64, ahead of the name or the data in the length-prefixed part.
    private static let xferNumberBytes = 8
    /// The most of a name one XFER_BEGIN carries: what is left of the 255 bytes after the size.
    public static let maxXferNameBytes = maxTextBytes - xferNumberBytes
    /// The most one XFER_CHUNK carries: what is left of the 255 bytes after the offset.
    public static let maxXferChunkBytes = maxTextBytes - xferNumberBytes

    /// PAD_STATE is the longest fixed payload at 12 bytes, so 13 on the wire.
    public static func payloadLength(_ type: UInt8) -> PayloadLength {
        switch type {
        case helloType, bulkHelloType:
            return .fixed(5)
        case helloAckType, runActionType, fileResultType:
            return .fixed(1)
        case xferEndType:
            return .fixed(1 + sha256Bytes)
        case xferStatusType:
            return .fixed(2 + xferNumberBytes)
        case pointerButtonType, zoomType, setValueType:
            return .fixed(2)
        case stateType, keyType, pinRequestType:
            return .fixed(3)
        case moveType, scrollType:
            return .fixed(4)
        case pinAnswerType:
            return .fixed(Pin.length)
        case pingType, pongType:
            return .fixed(8)
        case padStateType:
            return .fixed(12)
        case penType:
            return .fixed(5)
        case mediaHelloType:
            return .fixed(6)
        case pointType:
            return .fixed(4)
        case fileEndType, blobEndType:
            return .fixed(sha256Bytes)
        case textType, fileBeginType, fileChunkType, blobBeginType, blobChunkType, xferBeginType, xferChunkType:
            return .lengthPrefixed
        default:
            return .unknown
        }
    }

    /// One XFER_CHUNK appended to `frames`, the bytes `encode` gives, with no frame or array of its own.
    static func appendXferChunk(to frames: inout [UInt8], id: UInt8, offset: UInt64, data: ArraySlice<UInt8>) {
        precondition(id != 0, "A transfer id is 1 to 255")
        precondition((1...maxXferChunkBytes).contains(data.count), "A transfer chunk is 1 to 247 bytes")
        frames.append(xferChunkType)
        frames.append(id)
        frames.append(UInt8(truncatingIfNeeded: xferNumberBytes + data.count))
        for byte in 0..<xferNumberBytes {
            frames.append(UInt8(truncatingIfNeeded: offset >> UInt64(byte * 8)))
        }
        frames.append(contentsOf: data)
    }

    public static func encode(_ frame: Frame) -> [UInt8] {
        switch frame {
        case .hello(let version):
            return [helloType] + ProtocolConstants.magic + [version]
        case .helloAck(let version):
            return [helloAckType, version]
        case .move(let dx, let dy):
            return [moveType] + littleEndian(dx) + littleEndian(dy)
        case .pointerButton(let id, let down):
            return [pointerButtonType, id, down ? 1 : 0]
        case .scroll(let dx, let dy):
            return [scrollType] + littleEndian(dx) + littleEndian(dy)
        case .zoom(let delta):
            return [zoomType] + littleEndian(delta)
        case .runAction(let id):
            return [runActionType, id]
        case .setValue(let control, let value):
            return [setValueType, control, value]
        case .ping(let time):
            return [pingType] + littleEndian(time)
        case .pong(let time):
            return [pongType] + littleEndian(time)
        case .state(let control, let value, let flags):
            return [stateType, control, value, flags]
        case .text(let kind, let value):
            let body = Array(truncate(value).utf8)
            return [textType, kind, UInt8(truncatingIfNeeded: body.count)] + body
        case .key(let code, let down):
            return [keyType] + littleEndian(code) + [down ? 1 : 0]
        case .padState(let buttons, let lt, let rt, let lx, let ly, let rx, let ry):
            // The XINPUT_GAMEPAD field order exactly: wButtons, bLeftTrigger, bRightTrigger, then the four
            // thumb axes. A Mac only ever decodes PAD_STATE, but the fixture makes every codec prove both
            // directions on every line.
            var out: [UInt8] = [padStateType]
            out += littleEndian(buttons)
            out += [lt, rt]
            out += littleEndian(lx)
            out += littleEndian(ly)
            out += littleEndian(rx)
            out += littleEndian(ry)
            return out
        case .pen(let x, let y, let state):
            var out: [UInt8] = [penType]
            out += littleEndian(x)
            out += littleEndian(y)
            out.append(state)
            return out
        case .pinRequest(let attemptsLeft, let lockedSeconds):
            return [pinRequestType, attemptsLeft] + littleEndian(lockedSeconds)
        case .fileBegin(let type, let size, let name):
            // TEXT's shape: the type id, then one length byte counting the size and the name together.
            let body = Array(truncate(name, maxBytes: maxFileNameBytes).utf8)
            let length = UInt8(truncatingIfNeeded: fileSizeBytes + body.count)
            return [fileBeginType, type, length] + littleEndian(size) + body
        case .fileChunk(let seq, let data):
            precondition(data.count <= maxChunkBytes, "A chunk is at most \(maxChunkBytes) bytes")
            return [fileChunkType, seq, UInt8(truncatingIfNeeded: data.count)] + data
        case .fileEnd(let sha256):
            precondition(sha256.count == sha256Bytes, "A SHA-256 is \(sha256Bytes) bytes")
            return [fileEndType] + sha256
        case .fileResult(let status):
            return [fileResultType, status]
        case .blobBegin(let kind, let size, let label):
            // The same three shapes as the file frames, under their own type bytes.
            let body = Array(truncate(label, maxBytes: maxFileNameBytes).utf8)
            let length = UInt8(truncatingIfNeeded: fileSizeBytes + body.count)
            return [blobBeginType, kind, length] + littleEndian(size) + body
        case .blobChunk(let seq, let data):
            precondition(data.count <= maxChunkBytes, "A chunk is at most \(maxChunkBytes) bytes")
            return [blobChunkType, seq, UInt8(truncatingIfNeeded: data.count)] + data
        case .blobEnd(let sha256):
            precondition(sha256.count == sha256Bytes, "A SHA-256 is \(sha256Bytes) bytes")
            return [blobEndType] + sha256
        case .mediaHello(let version, let kind):
            return [mediaHelloType] + ProtocolConstants.magic + [version, kind]
        case .pointAt(let x, let y):
            return [pointType, UInt8(truncatingIfNeeded: x), UInt8(truncatingIfNeeded: x >> 8)]
                + [UInt8(truncatingIfNeeded: y), UInt8(truncatingIfNeeded: y >> 8)]
        case .bulkHello(let version):
            return [bulkHelloType] + ProtocolConstants.magic + [version]
        case .xferBegin(let id, let size, let name):
            // TEXT's header again: the id, then one length byte counting the u64 and the name together.
            precondition(id != 0, "A transfer id is 1 to 255")
            let body = Array(truncate(name, maxBytes: maxXferNameBytes).utf8)
            let length = UInt8(truncatingIfNeeded: xferNumberBytes + body.count)
            return [xferBeginType, id, length] + littleEndian(size) + body
        case .xferChunk(let id, let offset, let data):
            precondition(id != 0, "A transfer id is 1 to 255")
            precondition(
                (1...maxXferChunkBytes).contains(data.count), "A transfer chunk is 1 to \(maxXferChunkBytes) bytes")
            let length = UInt8(truncatingIfNeeded: xferNumberBytes + data.count)
            return [xferChunkType, id, length] + littleEndian(offset) + data
        case .xferEnd(let id, let sha256):
            precondition(id != 0, "A transfer id is 1 to 255")
            precondition(sha256.count == sha256Bytes, "A SHA-256 is \(sha256Bytes) bytes")
            return [xferEndType, id] + sha256
        case .xferStatus(let id, let status, let offset):
            precondition(id != 0, "A transfer id is 1 to 255")
            return [xferStatusType, id, status] + littleEndian(offset)
        case .pinAnswer(let pin):
            // Each digit goes out as its value 0...9, not its ASCII code, so these bytes can never read as text.
            return [pinAnswerType] + pin.digits
        }
    }

    /// Decodes one frame. `payload` excludes the type byte; for TEXT it starts with the two header bytes
    /// (kind, length). Anything malformed throws, and the caller drops the connection.
    public static func decode(type: UInt8, payload: [UInt8]) throws -> Frame {
        switch payloadLength(type) {
        case .unknown:
            throw ProtocolError.unknownType(type)
        case .lengthPrefixed:
            return try decodePrefixed(type, payload)
        case .fixed(let expected):
            guard payload.count == expected else {
                throw ProtocolError.wrongLength(type: type, expected: expected, got: payload.count)
            }
        }

        switch type {
        case helloType, bulkHelloType:
            guard Array(payload[0..<4]) == ProtocolConstants.magic else {
                throw ProtocolError.badMagic
            }
            return type == helloType ? .hello(version: payload[4]) : .bulkHello(version: payload[4])
        case mediaHelloType:
            guard Array(payload[0..<4]) == ProtocolConstants.magic else {
                throw ProtocolError.badMagic
            }
            return .mediaHello(version: payload[4], kind: payload[5])
        case pointType:
            return .pointAt(x: uint16(payload, 0), y: uint16(payload, 2))
        case xferEndType:
            return .xferEnd(id: try transferId(payload[0]), sha256: Array(payload[1...]))
        case xferStatusType:
            return .xferStatus(id: try transferId(payload[0]), status: payload[1], offset: uint64(payload, 2))
        case helloAckType:
            return .helloAck(version: payload[0])
        case moveType:
            return .move(dx: int16(payload, 0), dy: int16(payload, 2))
        case pointerButtonType:
            return .pointerButton(id: payload[0], down: try flag(payload[1]))
        case scrollType:
            return .scroll(dx: int16(payload, 0), dy: int16(payload, 2))
        case zoomType:
            return .zoom(delta: int16(payload, 0))
        case runActionType:
            return .runAction(id: payload[0])
        case setValueType:
            return .setValue(control: payload[0], value: payload[1])
        case keyType:
            return .key(code: uint16(payload, 0), down: try flag(payload[2]))
        case pingType:
            return .ping(time: int64(payload))
        case pongType:
            return .pong(time: int64(payload))
        case stateType:
            return .state(control: payload[0], value: payload[1], flags: payload[2])
        case padStateType:
            // Nothing here can be out of range, so nothing here throws: every field spans its whole width,
            // and an undefined button bit is an unknown id, which is dropped and counted rather than an error.
            return .padState(
                buttons: uint16(payload, 0),
                lt: payload[2],
                rt: payload[3],
                lx: int16(payload, 4),
                ly: int16(payload, 6),
                rx: int16(payload, 8),
                ry: int16(payload, 10)
            )
        case penType:
            // Nothing here throws: x and y span their whole width, and a state above 2 is for the dispatcher to
            // drop and count, since closing the link would take the whole session down for a newer phone's state.
            return .pen(x: uint16(payload, 0), y: uint16(payload, 2), state: payload[4])
        case pinRequestType:
            return .pinRequest(attemptsLeft: payload[0], lockedSeconds: uint16(payload, 1))
        case pinAnswerType:
            guard let pin = Pin(digits: payload) else {
                throw ProtocolError.badDigit
            }
            return .pinAnswer(pin)
        case fileEndType:
            return .fileEnd(sha256: payload)
        case fileResultType:
            return .fileResult(status: payload[0])
        case blobEndType:
            return .blobEnd(sha256: payload)
        default:
            throw ProtocolError.unknownType(type)
        }
    }

    /// The longest prefix of `value` made of whole Unicode scalars whose UTF-8 fits `maxTextBytes`. One pass that
    /// stops at the limit, so a million-character string is not measured whole, and never between the halves
    /// of a character, which would go out as a replacement character. Every codec cuts by the same rule, so
    /// both sides send the same bytes for the same text.
    public static func truncate(_ value: String, maxBytes: Int = maxTextBytes) -> String {
        var kept = String.UnicodeScalarView()
        var bytes = 0
        for scalar in value.unicodeScalars {
            let width = utf8Width(scalar)
            if bytes + width > maxBytes {
                break
            }
            bytes += width
            kept.append(scalar)
        }
        return String(kept)
    }

    /// TEXT, FILE_BEGIN, FILE_CHUNK, BLOB_BEGIN and BLOB_CHUNK: an id byte, a length byte, then that many bytes. The
    /// length is checked once here for all of them, so a header that lies closes the link whatever frame it heads.
    private static func decodePrefixed(_ type: UInt8, _ payload: [UInt8]) throws -> Frame {
        guard payload.count >= textHeaderLength, payload.count == textHeaderLength + Int(payload[1]) else {
            throw ProtocolError.textLengthMismatch
        }
        let body = Array(payload[textHeaderLength...])
        switch type {
        case fileBeginType:
            guard body.count >= fileSizeBytes else {
                throw ProtocolError.fileBeginTooShort
            }
            let size = UInt32(body[0]) | UInt32(body[1]) << 8 | UInt32(body[2]) << 16 | UInt32(body[3]) << 24
            let name = String(decoding: body[fileSizeBytes...], as: UTF8.self)
            return .fileBegin(type: payload[0], size: size, name: name)
        case fileChunkType:
            return .fileChunk(seq: payload[0], data: body)
        case blobBeginType:
            guard body.count >= fileSizeBytes else {
                throw ProtocolError.fileBeginTooShort
            }
            let size = UInt32(body[0]) | UInt32(body[1]) << 8 | UInt32(body[2]) << 16 | UInt32(body[3]) << 24
            let label = String(decoding: body[fileSizeBytes...], as: UTF8.self)
            return .blobBegin(kind: payload[0], size: size, label: label)
        case blobChunkType:
            return .blobChunk(seq: payload[0], data: body)
        case xferBeginType:
            guard body.count >= xferNumberBytes else {
                throw ProtocolError.xferTooShort
            }
            let name = String(decoding: body[xferNumberBytes...], as: UTF8.self)
            return .xferBegin(id: try transferId(payload[0]), size: uint64(body, 0), name: name)
        case xferChunkType:
            guard body.count > xferNumberBytes else {
                throw ProtocolError.xferTooShort
            }
            return .xferChunk(
                id: try transferId(payload[0]), offset: uint64(body, 0), data: Array(body[xferNumberBytes...]))
        default:
            // Invalid UTF-8 becomes U+FFFD rather than an error, so a bad title cannot drop the connection.
            return .text(kind: payload[0], value: String(decoding: body, as: UTF8.self))
        }
    }

    /// Only 0 and 1 are legal: a flag with two legal values out of 256 means a corrupt stream, not a newer app.
    private static func flag(_ value: UInt8) throws -> Bool {
        switch value {
        case 0:
            return false
        case 1:
            return true
        default:
            throw ProtocolError.badFlag(value)
        }
    }

    /// Id 0 is a protocol error on every transfer frame: it closes the link, as a bad length does.
    private static func transferId(_ id: UInt8) throws -> UInt8 {
        guard id != 0 else {
            throw ProtocolError.badTransferId
        }
        return id
    }

    private static func utf8Width(_ scalar: Unicode.Scalar) -> Int {
        switch scalar.value {
        case 0..<0x80:
            return 1
        case 0x80..<0x800:
            return 2
        case 0x800..<0x10000:
            return 3
        default:
            return 4
        }
    }

    private static func uint16(_ bytes: [UInt8], _ at: Int) -> UInt16 {
        UInt16(bytes[at]) | UInt16(bytes[at + 1]) << 8
    }

    private static func int16(_ bytes: [UInt8], _ at: Int) -> Int16 {
        Int16(bitPattern: uint16(bytes, at))
    }

    private static func uint64(_ bytes: [UInt8], _ at: Int) -> UInt64 {
        var value: UInt64 = 0
        for index in 0..<8 {
            value |= UInt64(bytes[at + index]) << UInt64(index * 8)
        }
        return value
    }

    private static func int64(_ bytes: [UInt8]) -> Int64 {
        var value: UInt64 = 0
        for index in 0..<8 {
            value |= UInt64(bytes[index]) << UInt64(index * 8)
        }
        return Int64(bitPattern: value)
    }

    private static func littleEndian(_ value: UInt16) -> [UInt8] {
        [UInt8(truncatingIfNeeded: value), UInt8(truncatingIfNeeded: value >> 8)]
    }

    private static func littleEndian(_ value: Int16) -> [UInt8] {
        littleEndian(UInt16(bitPattern: value))
    }

    private static func littleEndian(_ value: UInt32) -> [UInt8] {
        (0..<4).map { UInt8(truncatingIfNeeded: value >> UInt32($0 * 8)) }
    }

    private static func littleEndian(_ value: UInt64) -> [UInt8] {
        (0..<8).map { UInt8(truncatingIfNeeded: value >> UInt64($0 * 8)) }
    }

    private static func littleEndian(_ value: Int64) -> [UInt8] {
        littleEndian(UInt64(bitPattern: value))
    }
}
