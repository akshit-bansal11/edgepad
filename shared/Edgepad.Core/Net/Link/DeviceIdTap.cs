using System.Text;
using Edgepad.Protocol;
using Edgepad.Trust;

namespace Edgepad.Net;

/// <summary>
/// A network link's encrypted stream as the session reads and writes it, with TEXT 43 DEVICE_ID taken out on the way
/// in. The device id belongs to the pairing this link proved, which only the link knows, so it is handled here and
/// neither the session nor the dispatcher ever sees it. Only the first one after this laptop sent HELLO_ACK counts:
/// the phone is trusted and past its PIN by then. Any other, and one that is not 32 lowercase hex characters, is
/// dropped and counted in <see cref="Dropped"/>. Every other byte passes through unchanged, a whole frame at a time;
/// writes pass straight through and are only watched for HELLO_ACK. A link whose first frame is BULK_HELLO is a
/// transfer socket, which carries no device id: from then on every frame passes through, TEXT 43 too, so the transfer
/// host closes the socket on it as the protocol says. A link whose first frame is MEDIA_HELLO is a media socket: after
/// that one frame its bytes are media records, not frames, and pass through unread. Read from the session's one read thread.
/// </summary>
internal sealed class DeviceIdTap(Stream inner, Action<string> onDeviceId) : Stream
{
    private static readonly byte TextType = TypeOf(new Text((byte)TextKind.DeviceId, ""));
    private static readonly byte HelloAckType = TypeOf(new HelloAck(0));
    private static readonly byte BulkHelloType = TypeOf(new BulkHello(0));
    private static readonly byte MediaHelloType = TypeOf(new MediaHello(0, 0));

    // One whole frame, served from `start` to `end`; a TEXT 43 is never put here.
    private readonly byte[] frame = new byte[1 + FrameCodec.MaxFrameLength];
    private int start;
    private int end;

    // Set by the first write of HELLO_ACK, on whichever thread sends it.
    private volatile bool live;
    private bool taken;
    private int dropped;

    // Read thread only: whether a frame has been read yet, and whether the first was BULK_HELLO or MEDIA_HELLO.
    private bool started;
    private bool bulk;
    private bool media;

    /// <summary>TEXT 43 frames not acted on: before HELLO_ACK, after the first, or malformed.</summary>
    public int Dropped => Volatile.Read(ref dropped);

    public override bool CanRead => true;

    public override bool CanSeek => false;

    public override bool CanWrite => true;

    public override long Length => throw new NotSupportedException();

    public override long Position
    {
        get => throw new NotSupportedException();
        set => throw new NotSupportedException();
    }

    public override int Read(byte[] buffer, int offset, int count) => Read(buffer.AsSpan(offset, count));

    public override int Read(Span<byte> buffer)
    {
        if (buffer.IsEmpty)
        {
            return 0;
        }

        while (start == end)
        {
            if (media)
            {
                return inner.Read(buffer);
            }

            if (!Fill())
            {
                return 0;
            }
        }

        var count = Math.Min(buffer.Length, end - start);
        frame.AsSpan(start, count).CopyTo(buffer);
        start += count;
        return count;
    }

    public override int ReadByte()
    {
        Span<byte> one = stackalloc byte[1];
        return Read(one) == 0 ? -1 : one[0];
    }

    public override void Write(byte[] buffer, int offset, int count) => Write(buffer.AsSpan(offset, count));

    public override void Write(ReadOnlySpan<byte> buffer)
    {
        // FrameStream writes each frame whole, in one call, so a write starts with its frame's type.
        if (!buffer.IsEmpty && buffer[0] == HelloAckType)
        {
            live = true;
        }

        inner.Write(buffer);
    }

    public override void Flush() => inner.Flush();

    public override long Seek(long offset, SeekOrigin origin) => throw new NotSupportedException();

    public override void SetLength(long value) => throw new NotSupportedException();

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            inner.Dispose();
        }

        base.Dispose(disposing);
    }

    private static byte TypeOf(Frame sample)
    {
        Span<byte> bytes = stackalloc byte[FrameCodec.MaxFrameLength];
        _ = FrameCodec.Encode(sample, bytes);
        return bytes[0];
    }

    /// <summary>
    /// Reads the next whole frame from the phone; false at the end of the stream. A type this laptop does not know is
    /// passed on as its one byte, for the session's reader to refuse as it always has.
    /// </summary>
    private bool Fill()
    {
        start = 0;
        end = 0;
        var type = inner.ReadByte();
        if (type < 0)
        {
            return false;
        }

        frame[0] = (byte)type;
        var length = FrameCodec.PayloadLength((byte)type);
        if (length == FrameCodec.LengthPrefixed)
        {
            inner.ReadExactly(frame, 1, FrameCodec.TextHeaderLength);
            length = FrameCodec.TextHeaderLength + frame[2];
            inner.ReadExactly(frame, 1 + FrameCodec.TextHeaderLength, frame[2]);
        }
        else if (length > 0)
        {
            inner.ReadExactly(frame, 1, length);
        }

        end = 1 + Math.Max(length, 0);
        if (!started)
        {
            started = true;
            bulk = type == BulkHelloType;
            media = type == MediaHelloType;
        }

        if (!bulk && type == TextType && frame[1] == (byte)TextKind.DeviceId)
        {
            Take(Encoding.ASCII.GetString(frame, 1 + FrameCodec.TextHeaderLength, frame[2]));
            end = 0;
        }

        return true;
    }

    private void Take(string deviceId)
    {
        if (!live || taken || !PairedLinks.IsDeviceId(deviceId))
        {
            // Silent: a malformed id is never logged, and nor is a well-formed one.
            Interlocked.Increment(ref dropped);
            return;
        }

        taken = true;
        onDeviceId(deviceId);
    }
}
