namespace Edgepad.Streaming;

/// <summary>
/// Cuts an Annex B H.264 stream into access units at its access unit delimiters (nal_unit_type 9, ITU-T H.264 7.4.1.2.3),
/// which both encoders are told to write (<c>-aud 1</c>). A unit is complete only once the next delimiter is seen, so one
/// frame is always held back. Emulation prevention keeps a start code from appearing inside a unit.
/// </summary>
internal sealed class AccessUnits(int maxLength)
{
    private const int Delimiter = 9;
    private const int Idr = 5;

    private byte[] buffer = new byte[64 * 1024];
    private int length;
    private int scanned;
    private bool started;

    /// <summary>Takes what the encoder wrote and gives the units it completed; past the limit without a delimiter it throws.</summary>
    public IReadOnlyList<byte[]> Push(ReadOnlySpan<byte> data)
    {
        if (length + data.Length > buffer.Length)
        {
            Array.Resize(ref buffer, Math.Max(buffer.Length * 2, length + data.Length));
        }

        data.CopyTo(buffer.AsSpan(length));
        length += data.Length;

        List<byte[]> units = [];
        while (scanned + 3 < length)
        {
            if (buffer[scanned] != 0 || buffer[scanned + 1] != 0 || buffer[scanned + 2] != 1 || (buffer[scanned + 3] & 0x1F) != Delimiter)
            {
                scanned++;
                continue;
            }

            // A four byte start code's leading zero belongs to the unit that begins here.
            var at = scanned > 0 && buffer[scanned - 1] == 0 ? scanned - 1 : scanned;
            // A delimiter right after a delimiter, before any slice, is part of the same unit.
            if (started && !Holds(buffer.AsSpan(0, at), 1, Idr))
            {
                scanned += 3;
                continue;
            }

            if (started && at > 0)
            {
                units.Add(buffer[..at]);
            }

            started = true;
            buffer.AsSpan(at, length - at).CopyTo(buffer);
            length -= at;
            scanned = scanned - at + 3;
        }

        if (length > maxLength)
        {
            throw new InvalidDataException($"The encoder wrote over {maxLength} bytes without an access unit delimiter");
        }

        return units;
    }

    /// <summary>Whether the unit holds an IDR slice, so a decoder can start at it.</summary>
    public static bool IsKeyframe(ReadOnlySpan<byte> unit) => Holds(unit, Idr, Idr);

    private static bool Holds(ReadOnlySpan<byte> unit, int type, int or)
    {
        for (var i = 0; i + 3 < unit.Length; i++)
        {
            if (unit[i] == 0 && unit[i + 1] == 0 && unit[i + 2] == 1 && ((unit[i + 3] & 0x1F) == type || (unit[i + 3] & 0x1F) == or))
            {
                return true;
            }
        }

        return false;
    }
}
