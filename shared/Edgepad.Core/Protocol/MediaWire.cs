using System.Buffers.Binary;
using System.Text;
using System.Text.Unicode;
using Edgepad.Streaming;

namespace Edgepad.Protocol;

/// <summary>A record on a media socket. The source makes video, the sink shows it.</summary>
internal enum MediaType : byte
{
    /// <summary>Sink, first: maxWidth u16, maxHeight u16.</summary>
    Request = 1,

    /// <summary>Source, before the first frame and on every size change: width u16, height u16, fps u8.</summary>
    Config,

    /// <summary>Source: seq u32, flags u8 (bit 0 keyframe), delayMs u16 (0xFFFF unknown), Annex B H.264.</summary>
    Frame,

    /// <summary>Sink, once per frame, shown or dropped: seq u32.</summary>
    Ack,

    /// <summary>Sink: asks for a keyframe.</summary>
    Keyframe,

    /// <summary>Source: one <see cref="MediaCode"/>.</summary>
    State,

    /// <summary>Source, every second.</summary>
    Alive,

    /// <summary>Sink, the phone's screen only: state u8 (<see cref="PointerState"/>), x u16, y u16 across the picture.</summary>
    Pointer,

    /// <summary>Sink: x u16, y u16, dx i16, dy i16; 120 is one wheel notch.</summary>
    Scroll,

    /// <summary>Sink: UTF-8 text to type.</summary>
    Text,

    /// <summary>Sink: a <see cref="PhoneKey"/> u8, mods u8 (bit 0 shift, bit 1 ctrl).</summary>
    Key,

    /// <summary>Source: u8, whether the phone allows control.</summary>
    Control,

    /// <summary>A screen's sink, after REQUEST and on every change: maxFps u8 (24 to 120), fixed u8 (0 flexible, 1 fixed).</summary>
    Rate = 13,

    /// <summary>
    /// A screen's sound, either way, u8. From the source: 0 none can be sent, 1 it can be asked for; after CONFIG and on
    /// every change. From the sink: 1 send it, 0 stop. The phone's screen alone may also say
    /// <see cref="MediaWire.SoundElsewhere"/>.
    /// </summary>
    Sound,

    /// <summary>
    /// Source, only while the sink asked: raw PCM, 48000 Hz, stereo, signed 16-bit little-endian, interleaved. No ACK.
    /// Raw on purpose: 1.5 Mbit/s beside the video, no codec delay, no dependency. Opus is the way up for slow links.
    /// </summary>
    Audio,

    /// <summary>
    /// The second screen only. From the sink: a <see cref="SecondScreenMode"/> u8, the user's choice. From the source: the
    /// mode that is true now u8, flags u8 (<see cref="MediaWire.ModeAwaitingKeep"/>, <see cref="MediaWire.ModeNoDriver"/>).
    /// </summary>
    Mode,

    /// <summary>
    /// The phone's screen only, either way: a <see cref="LevelKind"/> u8, value u8 (0 to 100, or from the source
    /// <see cref="MediaWire.LevelFixed"/>). 17 stays reserved for TOUCH.
    /// </summary>
    Level = 18,
}

/// <summary>What a <see cref="MediaType.Level"/> record sets.</summary>
internal enum LevelKind : byte
{
    Volume,
    Brightness,
}

/// <summary>The state of a <see cref="MediaType.Pointer"/> record.</summary>
internal enum PointerState : byte
{
    Up,
    Down,
    Move,
    Cancel,
}

/// <summary>The key of a <see cref="MediaType.Key"/> record.</summary>
internal enum PhoneKey : byte
{
    Back = 1,
    Home,
    Recents,
    Enter,
    Backspace,
    Delete,
    Left,
    Right,
    Up,
    Down,
    Tab,
    LineStart,
    LineEnd,
    SelectAll,
    Copy,
    Cut,
    Notifications,
}

/// <summary>The code of a <see cref="MediaType.State"/> record.</summary>
internal enum MediaCode : byte
{
    Live = 1,
    Blocked,
    NoEncoder,
    Stopped,
    Busy,
    Failed,

    /// <summary>The laptop's camera only: there is none, or it was removed.</summary>
    NoCamera,

    /// <summary>The laptop's camera only: its system's privacy settings refuse it.</summary>
    Denied,
}

/// <summary>
/// The records of a media socket, after HELLO_ACK: type u8, length u32 little-endian, payload. The twin of the phone's
/// MediaWire; <c>protocol/media-vectors.txt</c> holds the bytes both are tested against.
/// </summary>
internal static class MediaWire
{
    public const int MaxLength = 2 * 1024 * 1024;

    /// <summary>The longest <see cref="MediaType.Text"/>.</summary>
    public const int MaxText = 1024;

    /// <summary>The longest <see cref="MediaType.Audio"/>: 40 ms. Its length is a multiple of four.</summary>
    public const int MaxAudio = 7680;

    /// <summary>A <see cref="MediaType.Level"/> value from the phone: it cannot be changed now.</summary>
    public const byte LevelFixed = 255;

    /// <summary>
    /// A phone's <see cref="MediaType.Sound"/> to a Windows laptop: it cannot capture its sound (Android 9), which the
    /// laptop can take over Bluetooth instead.
    /// </summary>
    public const byte SoundElsewhere = 2;

    /// <summary>A source's <see cref="MediaType.Mode"/> flag: the mode waits for Keep.</summary>
    public const byte ModeAwaitingKeep = 1;

    /// <summary>A source's <see cref="MediaType.Mode"/> flag: the driver is missing, so only duplicate works.</summary>
    public const byte ModeNoDriver = 2;

    private const int MaxLevel = 100;

    private const int HeaderLength = 5;

    /// <summary>A frame's sequence number, flags and delay, and at least one byte of video.</summary>
    private const int MinFrameLength = 8;

    /// <summary>One whole record.</summary>
    public static byte[] Encode(MediaType type, ReadOnlySpan<byte> payload)
    {
        if (payload.Length > MaxLength)
        {
            throw new ArgumentException($"A media record is at most {MaxLength} bytes", nameof(payload));
        }

        var record = new byte[HeaderLength + payload.Length];
        record[0] = (byte)type;
        BinaryPrimitives.WriteUInt32LittleEndian(record.AsSpan(1), (uint)payload.Length);
        payload.CopyTo(record.AsSpan(HeaderLength));
        return record;
    }

    /// <summary>
    /// Reads one record from the sink or from the source. An unknown type, a type that end does not send or a wrong
    /// length throws <see cref="InvalidDataException"/> before anything is allocated, and so does a control record with a
    /// value out of range; the caller closes the socket. The control and level records cross only on the phone's screen's
    /// socket; MODE, and a sink's ALIVE, only on the second screen's.
    /// </summary>
    public static (MediaType Type, byte[] Payload) Read(Stream input, bool fromSink, bool phoneScreen = false, bool secondScreen = false)
    {
        Span<byte> header = stackalloc byte[HeaderLength];
        input.ReadExactly(header);
        var type = (MediaType)header[0];
        var length = BinaryPrimitives.ReadUInt32LittleEndian(header[1..]);
        (bool Sink, int Min, int Max) rule = type switch
        {
            MediaType.Request => (true, 4, 4),
            MediaType.Config => (false, 5, 5),
            MediaType.Frame => (false, MinFrameLength, MaxLength),
            MediaType.Ack => (true, 4, 4),
            MediaType.Keyframe => (true, 0, 0),
            // Either end: a sink says why it is ending the stream.
            MediaType.State => (fromSink, 1, 1),
            // The second screen's sink sends it too.
            MediaType.Alive => (secondScreen && fromSink, 0, 0),
            MediaType.Pointer when phoneScreen => (true, 5, 5),
            MediaType.Scroll when phoneScreen => (true, 8, 8),
            MediaType.Text when phoneScreen => (true, 1, MaxText),
            MediaType.Key when phoneScreen => (true, 2, 2),
            MediaType.Control when phoneScreen => (false, 1, 1),
            MediaType.Rate => (true, 2, 2),
            MediaType.Sound => (fromSink, 1, 1),
            MediaType.Audio => (false, 4, MaxAudio),
            MediaType.Mode when secondScreen => (fromSink, fromSink ? 1 : 2, fromSink ? 1 : 2),
            MediaType.Level when phoneScreen => (fromSink, 2, 2),
            _ => throw new InvalidDataException($"Unknown media record {header[0]}"),
        };
        if (rule.Sink != fromSink || length < rule.Min || length > rule.Max)
        {
            throw new InvalidDataException($"Media record {header[0]} of {length} bytes is not allowed here");
        }

        var payload = new byte[length];
        input.ReadExactly(payload);
        var inRange = type switch
        {
            MediaType.Config => payload[4] is >= 1 and <= RateControl.MaxFps,
            MediaType.Rate => payload[0] is >= RateControl.MinFps and <= RateControl.MaxFps && payload[1] <= 1,
            MediaType.Pointer => payload[0] <= (byte)PointerState.Cancel,
            MediaType.Text => Typeable(payload),
            MediaType.Key => payload[0] is >= (byte)PhoneKey.Back and <= (byte)PhoneKey.Notifications && payload[1] <= 3,
            MediaType.Control => payload[0] <= 1,
            MediaType.Sound => payload[0] <= (phoneScreen && !fromSink ? SoundElsewhere : 1),
            MediaType.Audio => payload.Length % 4 == 0,
            MediaType.Mode => payload[0] <= (byte)SecondScreenMode.Extend
                && (payload.Length == 1 || payload[1] <= (ModeAwaitingKeep | ModeNoDriver)),
            MediaType.Level => payload[0] <= (byte)LevelKind.Brightness
                && (payload[1] <= MaxLevel || (payload[1] == LevelFixed && !fromSink)),
            _ => true,
        };
        return inRange ? (type, payload) : throw new InvalidDataException($"Media record {header[0]} is out of range");
    }

    private static bool Typeable(byte[] text) =>
        Utf8.IsValid(text) && !Encoding.UTF8.GetString(text).Any(c => char.IsControl(c) && c is not ('\n' or '\t'));
}
