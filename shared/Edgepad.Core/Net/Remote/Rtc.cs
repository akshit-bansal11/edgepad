using System.Runtime.InteropServices;
using System.Text;

namespace Edgepad.Net;

/// <summary>
/// One direct connection through native/shim (edgepad_rtc.h says what each call does). STUN only, never TURN.
/// The library is loaded by the first call, so nothing of it is touched while remote access is off.
/// </summary>
internal sealed class RtcPeer : IDisposable
{
    public const int MaxSdp = 4096;

    private readonly int handle;
    private bool disposed;

    /// <param name="stunUrl"><c>stun:host:port</c>, or empty for this network's addresses only.</param>
    public RtcPeer(string stunUrl = "")
    {
        var url = Encoding.UTF8.GetBytes(stunUrl);
        handle = RtcNative.Check(RtcNative.ep_peer_new(url, url.Length));
    }

    /// <summary>True once the connection failed or ended.</summary>
    public bool Failed => RtcNative.ep_peer_failed(handle) != 0;

    /// <summary>The offer, once the addresses are gathered. Open the first channel before it.</summary>
    public string Offer(TimeSpan timeout)
    {
        var sdp = new byte[MaxSdp];
        var length = RtcNative.Check(RtcNative.ep_peer_offer(handle, sdp, sdp.Length, RtcNative.Ms(timeout)));
        return Encoding.UTF8.GetString(sdp, 0, length);
    }

    public string Answer(string offer, TimeSpan timeout)
    {
        var from = Encoding.UTF8.GetBytes(offer);
        var sdp = new byte[MaxSdp];
        var length = RtcNative.Check(RtcNative.ep_peer_answer(handle, from, from.Length, sdp, sdp.Length, RtcNative.Ms(timeout)));
        return Encoding.UTF8.GetString(sdp, 0, length);
    }

    public void AcceptAnswer(string answer)
    {
        var sdp = Encoding.UTF8.GetBytes(answer);
        RtcNative.Check(RtcNative.ep_peer_accept_answer(handle, sdp, sdp.Length));
    }

    /// <summary>A new channel: reliable and ordered, or unordered and dropped after <paramref name="lifetimeMs"/>.</summary>
    public RtcChannel Open(string label, int lifetimeMs = 0)
    {
        var name = Encoding.UTF8.GetBytes(label);
        return new RtcChannel(RtcNative.Check(RtcNative.ep_channel_new(handle, name, name.Length, lifetimeMs)));
    }

    /// <summary>The next channel the other side opened; null when none came in time or the connection is gone.</summary>
    public RtcChannel? AcceptChannel(TimeSpan timeout)
    {
        var channel = RtcNative.ep_channel_accept(handle, RtcNative.Ms(timeout));
        return channel > 0 ? new RtcChannel(channel) : null;
    }

    public void Dispose()
    {
        if (!disposed)
        {
            disposed = true;
            RtcNative.ep_peer_close(handle);
        }
    }
}

/// <summary>
/// One data channel as a stream. Writes are cut into messages; reads give the bytes back whatever the messages were.
/// One reader and one writer at a time. Disposing it ends a read that is waiting.
/// </summary>
internal sealed class RtcChannel(int handle) : Stream
{
    public const int MaxMessage = 65536;

    // What each write is cut into.
    private const int WriteSize = 16384;

    private readonly byte[] message = new byte[MaxMessage];
    private int at;
    private int length;
    private volatile bool disposed;

    public override bool CanRead => true;

    public override bool CanSeek => false;

    public override bool CanWrite => true;

    public override bool CanTimeout => true;

    /// <summary>Milliseconds a <see cref="Read(byte[], int, int)"/> waits before an <see cref="IOException"/>.</summary>
    public override int ReadTimeout { get; set; } = Timeout.Infinite;

    public string Label
    {
        get
        {
            var name = new byte[32];
            var size = RtcNative.Check(RtcNative.ep_channel_label(handle, name, name.Length));
            return Encoding.UTF8.GetString(name, 0, size);
        }
    }

    public override long Length => throw new NotSupportedException();

    public override long Position
    {
        get => throw new NotSupportedException();
        set => throw new NotSupportedException();
    }

    public bool WaitOpen(TimeSpan timeout) => RtcNative.ep_channel_wait_open(handle, RtcNative.Ms(timeout)) == 1;

    public override int Read(byte[] buffer, int offset, int count)
    {
        ValidateBufferArguments(buffer, offset, count);
        if (count == 0)
        {
            return 0;
        }

        var since = Environment.TickCount64;
        while (at == length)
        {
            ObjectDisposedException.ThrowIf(disposed, this);

            // In steps, as the native call waits a minute at most.
            var wait = ReadTimeout == Timeout.Infinite ? 1000 : Math.Max(0, ReadTimeout - (Environment.TickCount64 - since));
            var got = RtcNative.ep_recv(handle, message, message.Length, (int)Math.Min(wait, 1000));
            if (got == RtcNative.Timeout)
            {
                if (ReadTimeout != Timeout.Infinite && Environment.TickCount64 - since >= ReadTimeout)
                {
                    throw new IOException("The direct connection was silent for too long");
                }

                continue;
            }

            // An unknown handle here is a channel disposed while this read waited.
            if (got <= 0)
            {
                return 0;
            }

            at = 0;
            length = got;
        }

        var take = Math.Min(count, length - at);
        Array.Copy(message, at, buffer, offset, take);
        at += take;
        return take;
    }

    public override void Write(byte[] buffer, int offset, int count)
    {
        ValidateBufferArguments(buffer, offset, count);
        ObjectDisposedException.ThrowIf(disposed, this);
        while (count > 0)
        {
            var size = Math.Min(count, WriteSize);
            var part = buffer.AsSpan(offset, size).ToArray();
            if (RtcNative.ep_send(handle, part, part.Length) != size)
            {
                throw new IOException("The direct connection is closed");
            }

            offset += size;
            count -= size;
        }
    }

    public override void Flush()
    {
    }

    public override long Seek(long offset, SeekOrigin origin) => throw new NotSupportedException();

    public override void SetLength(long value) => throw new NotSupportedException();

    protected override void Dispose(bool disposing)
    {
        if (!disposed)
        {
            disposed = true;
            RtcNative.ep_channel_close(handle);
        }

        base.Dispose(disposing);
    }
}

// Byte arrays and ints only, each array with its length: nothing is marshalled and no pointer is kept.
internal static class RtcNative
{
    public const int Timeout = -1;

    private const string Library = "edgepad_rtc";

    public static int Ms(TimeSpan timeout) => (int)Math.Clamp(timeout.TotalMilliseconds, 0, 60_000);

    // The code only: nothing of what was sent or received.
    public static int Check(int result) => result >= 0 ? result : throw new IOException($"The direct connection failed ({result})");

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern int ep_peer_new(byte[] stunUrl, int stunLength);

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern int ep_peer_offer(int peer, byte[] sdp, int capacity, int timeoutMs);

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern int ep_peer_answer(int peer, byte[] offer, int offerLength, byte[] sdp, int capacity, int timeoutMs);

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern int ep_peer_accept_answer(int peer, byte[] sdp, int sdpLength);

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern int ep_peer_failed(int peer);

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern void ep_peer_close(int peer);

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern int ep_channel_new(int peer, byte[] label, int labelLength, int lifetimeMs);

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern int ep_channel_accept(int peer, int timeoutMs);

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern int ep_channel_label(int channel, byte[] label, int capacity);

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern int ep_channel_wait_open(int channel, int timeoutMs);

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern int ep_send(int channel, byte[] data, int length);

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern int ep_recv(int channel, byte[] data, int capacity, int timeoutMs);

    [DllImport(Library, CallingConvention = CallingConvention.Cdecl)]
    public static extern void ep_channel_close(int channel);
}
