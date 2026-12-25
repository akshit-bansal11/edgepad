using System.Buffers.Binary;

namespace Edgepad.DesktopApp;

/// <summary>
/// The frames on the pipe between the engine and the desktop app: kind u8, length u32 little-endian, payload. Kind 1 is one
/// UTF-8 JSON object; kind 2 is video, sent by the engine only.
/// </summary>
internal static class DesktopWire
{
    public const byte Json = 1;
    public const byte Video = 2;

    /// <summary>The largest frame the engine sends.</summary>
    public const int ToAppCap = 8 * 1024 * 1024;

    /// <summary>The largest frame the engine reads.</summary>
    public const int ToEngineCap = 1024 * 1024;

    private const int HeaderLength = 5;

    /// <summary>
    /// Reads one frame. An unknown kind, no payload or more than <paramref name="cap"/> bytes throws
    /// <see cref="InvalidDataException"/> before anything is allocated; a stream that ends throws <see cref="EndOfStreamException"/>.
    /// </summary>
    public static (byte Kind, byte[] Payload) Read(Stream input, int cap)
    {
        Span<byte> header = stackalloc byte[HeaderLength];
        input.ReadExactly(header);
        var kind = header[0];
        var length = BinaryPrimitives.ReadUInt32LittleEndian(header[1..]);
        if (kind is not (Json or Video) || length == 0 || length > cap)
        {
            throw new InvalidDataException($"A frame of kind {kind} and {length} bytes is not allowed");
        }

        var payload = new byte[length];
        input.ReadExactly(payload);
        return (kind, payload);
    }

    public static void Write(Stream output, byte kind, ReadOnlySpan<byte> payload)
    {
        Span<byte> header = stackalloc byte[HeaderLength];
        header[0] = kind;
        BinaryPrimitives.WriteUInt32LittleEndian(header[1..], (uint)payload.Length);
        output.Write(header);
        output.Write(payload);
    }
}
