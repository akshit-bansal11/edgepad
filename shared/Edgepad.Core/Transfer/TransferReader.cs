using Edgepad.Net;
using Edgepad.Protocol;

namespace Edgepad.Transfer;

/// <summary>
/// The frames of a transfer socket, read big. Consecutive XFER_CHUNKs of one file that are already here come out as one
/// <see cref="XferChunk"/> of up to a record's bytes, so the receiver locks, writes and hashes once for dozens of wire
/// chunks. That longer chunk never goes on the wire. It waits for nothing: what has arrived is handed on at once.
/// </summary>
internal sealed class TransferReader(Stream input)
{
    private readonly byte[] buffer = new byte[2 * LinkWire.MaxRecordPlain];
    private readonly byte[] merged = new byte[LinkWire.MaxRecordPlain];
    private int start;
    private int end;

    /// <summary>The next frame; throws as <see cref="FrameStream.ReadFrame"/> does.</summary>
    public Frame Read()
    {
        while (true)
        {
            if (TryChunks() is { } chunk)
            {
                return chunk;
            }

            if (TryFrame() is { } frame)
            {
                return frame;
            }

            Fill();
        }
    }

    /// <summary>The speed lab's F: takes <paramref name="count"/> raw bytes off the stream and drops them.</summary>
    public void Skip(long count, Action alive)
    {
        while (count > 0)
        {
            if (end == start)
            {
                Fill();
                alive();
            }

            var take = (int)Math.Min(count, end - start);
            start += take;
            count -= take;
        }
    }

    private XferChunk? TryChunks()
    {
        byte first = 0;
        ulong from = 0;
        var filled = 0;
        while (FrameCodec.TryXferChunk(buffer.AsSpan(start, end - start), out var id, out var offset, out var data, out var size)
            && (filled == 0 || (id == first && offset == from + (ulong)filled && filled + data.Length <= merged.Length)))
        {
            if (filled == 0)
            {
                first = id;
                from = offset;
            }

            data.CopyTo(merged.AsSpan(filled));
            filled += data.Length;
            start += size;
        }

        return filled == 0 ? null : new XferChunk(first, from, merged[..filled]);
    }

    private Frame? TryFrame()
    {
        if (end == start)
        {
            return null;
        }

        var type = buffer[start];
        var length = FrameCodec.PayloadLength(type);
        if (length == FrameCodec.LengthPrefixed)
        {
            if (end - start < 1 + FrameCodec.TextHeaderLength)
            {
                return null;
            }

            length = FrameCodec.TextHeaderLength + buffer[start + 2];
        }
        else if (length < 0)
        {
            throw new InvalidDataException($"Unknown frame type 0x{type:x2}");
        }

        if (end - start < 1 + length)
        {
            return null;
        }

        var frame = FrameCodec.Decode(type, buffer.AsSpan(start + 1, length));
        start += 1 + length;
        return frame;
    }

    private void Fill()
    {
        buffer.AsSpan(start, end - start).CopyTo(buffer);
        end -= start;
        start = 0;
        var read = input.Read(buffer, end, buffer.Length - end);
        if (read == 0)
        {
            throw new EndOfStreamException("The phone closed the connection");
        }

        end += read;
    }
}
