using System.Buffers.Binary;
using System.Drawing;
using System.Text;
using Edgepad.Protocol;

namespace Edgepad.Streaming;

/// <summary>
/// What the laptop sends to a phone's screen it controls: one ordered queue, so nothing blocks the UI thread. Nothing is
/// taken before the phone allows it. Pointer moves leave at most one per <see cref="MoveEveryMs"/>, the newest; scrolling
/// is summed to one per <see cref="ScrollEveryMs"/>; a full queue gives up moves and scrolls first, never an up. Any
/// thread may call. Nothing of it is logged.
/// </summary>
/// <param name="send">Writes one record, on a thread of this object's own; null for a test that takes them itself.</param>
internal sealed class PhoneControl(Action<byte[]>? send)
{
    internal const int MoveEveryMs = 8;
    internal const int ScrollEveryMs = 16;
    internal const int Limit = 64;
    internal const int MaxPaste = 16 * 1024;

    // Under gate, which the sending thread also waits on.
    private readonly object gate = new();
    private readonly List<Item> queue = [];
    private bool allowed;
    private bool held;
    private bool over;
    private Thread? pump;
    private long movedAt = -MoveEveryMs;
    private long scrolledAt = -ScrollEveryMs;

    public bool Allowed
    {
        get
        {
            lock (gate)
            {
                return allowed;
            }
        }
    }

    /// <summary>
    /// A point of the window in 0..65535 across the picture drawn at <paramref name="target"/>. Outside it there is
    /// none, unless <paramref name="clamp"/>, as for a drag that left the picture.
    /// </summary>
    public static (ushort X, ushort Y)? Map(Point point, Rectangle target, bool clamp)
    {
        if (target.Width <= 0 || target.Height <= 0 || (!clamp && !target.Contains(point)))
        {
            return null;
        }

        return (Across(point.X - target.Left, target.Width), Across(point.Y - target.Top, target.Height));

        static ushort Across(int at, int length) =>
            (ushort)Math.Round(Math.Clamp(at, 0, length - 1) * 65535.0 / Math.Max(1, length - 1));
    }

    /// <summary>
    /// <paramref name="text"/> as TEXT payloads, cut between characters, with other control characters left out; null
    /// when it is more than <see cref="MaxPaste"/> bytes.
    /// </summary>
    public static IReadOnlyList<byte[]>? Cut(string text)
    {
        var clean = string.Concat(text.ReplaceLineEndings("\n").Where(c => !char.IsControl(c) || c is '\n' or '\t'));
        var bytes = Encoding.UTF8.GetBytes(clean);
        if (bytes.Length > MaxPaste)
        {
            return null;
        }

        var pieces = new List<byte[]>();
        for (var start = 0; start < bytes.Length;)
        {
            var end = Math.Min(start + MediaWire.MaxText, bytes.Length);
            while (end < bytes.Length && (bytes[end] & 0xC0) == 0x80)
            {
                end--;
            }

            pieces.Add(bytes[start..end]);
            start = end;
        }

        return pieces;
    }

    /// <summary>The phone's CONTROL. Refused, a running press and all that waits are dropped.</summary>
    public void Allow(bool allow)
    {
        lock (gate)
        {
            allowed = allow;
            if (!allow)
            {
                held = false;
                queue.Clear();
            }
        }
    }

    public void Press(ushort x, ushort y)
    {
        lock (gate)
        {
            if (allowed && !held)
            {
                held = Add(Pointer(PointerState.Down, x, y));
            }
        }
    }

    public void Move(ushort x, ushort y)
    {
        lock (gate)
        {
            if (!held)
            {
                return;
            }

            var move = Pointer(PointerState.Move, x, y);
            if (queue is [.., { IsMove: true }])
            {
                queue[^1] = move;
            }
            else
            {
                Add(move);
            }
        }
    }

    public void Release(ushort x, ushort y) => End(PointerState.Up, x, y);

    /// <summary>The press is not to count: capture, focus or the picture went.</summary>
    /// <returns>Whether a press was running.</returns>
    public bool Cancel() => End(PointerState.Cancel, 0, 0);

    public void Scroll(ushort x, ushort y, int dx, int dy)
    {
        lock (gate)
        {
            if (!allowed)
            {
                return;
            }

            if (queue is [.., { Type: MediaType.Scroll } last])
            {
                queue[^1] = last with { X = x, Y = y, Dx = last.Dx + dx, Dy = last.Dy + dy };
            }
            else
            {
                Add(new Item(MediaType.Scroll, X: x, Y: y, Dx: dx, Dy: dy));
            }
        }
    }

    public void Key(PhoneKey key, bool shift = false, bool ctrl = false)
    {
        lock (gate)
        {
            if (allowed)
            {
                Add(new Item(MediaType.Key, [(byte)key, (byte)((shift ? 1 : 0) | (ctrl ? 2 : 0))]));
            }
        }
    }

    /// <summary>Sets the phone's volume or brightness, 0 to 100.</summary>
    public void Level(LevelKind kind, byte value)
    {
        lock (gate)
        {
            if (allowed)
            {
                Add(new Item(MediaType.Level, [(byte)kind, value]));
            }
        }
    }

    /// <summary>Typed or pasted text; false when it is too long to send, and none of it is.</summary>
    public bool Type(string text)
    {
        if (Cut(text) is not { } pieces)
        {
            return false;
        }

        lock (gate)
        {
            if (allowed)
            {
                // All of it or none: moves and scrolls give way, nothing else does.
                if (queue.Count(queued => !queued.IsMove && queued.Type != MediaType.Scroll) + pieces.Count > Limit)
                {
                    return false;
                }

                foreach (var piece in pieces)
                {
                    Add(new Item(MediaType.Text, piece));
                }
            }
        }

        return true;
    }

    /// <summary>
    /// The next record due at <paramref name="now"/> (milliseconds), or null and how long to wait for one;
    /// <see cref="Timeout.Infinite"/> when nothing waits.
    /// </summary>
    internal byte[]? Next(long now, out int wait)
    {
        lock (gate)
        {
            wait = Timeout.Infinite;
            if (queue.Count == 0)
            {
                return null;
            }

            var item = queue[0];

            // Held back only while nothing follows: whatever does must not wait, and must not pass it.
            if (queue.Count == 1)
            {
                var due = item.IsMove ? movedAt + MoveEveryMs : item.Type == MediaType.Scroll ? scrolledAt + ScrollEveryMs : now;
                if (due > now)
                {
                    wait = (int)(due - now);
                    return null;
                }
            }

            queue.RemoveAt(0);
            if (item.IsMove)
            {
                movedAt = now;
            }
            else if (item.Type == MediaType.Scroll)
            {
                scrolledAt = now;
            }

            return item.Record();
        }
    }

    public void Stop()
    {
        lock (gate)
        {
            over = true;
            Monitor.PulseAll(gate);
        }
    }

    private static Item Pointer(PointerState state, ushort x, ushort y) => new(MediaType.Pointer, State: state, X: x, Y: y);

    private bool End(PointerState state, ushort x, ushort y)
    {
        lock (gate)
        {
            if (!held)
            {
                return false;
            }

            held = false;
            Add(Pointer(state, x, y));
            return true;
        }
    }

    // Under gate. False when the queue is full of things that may not be given up for this one.
    private bool Add(Item item)
    {
        if (over)
        {
            return false;
        }

        if (queue.Count >= Limit)
        {
            var spare = queue.FindIndex(queued => queued.IsMove || queued.Type == MediaType.Scroll);
            if (spare >= 0)
            {
                queue.RemoveAt(spare);
            }
            else if (item.Type != MediaType.Pointer || item.State is not (PointerState.Up or PointerState.Cancel))
            {
                return false;
            }
        }

        queue.Add(item);
        if (send is not null && pump is null)
        {
            pump = new Thread(Pump) { IsBackground = true, Name = "Phone control" };
            pump.Start();
        }

        Monitor.PulseAll(gate);
        return true;
    }

    private void Pump()
    {
        while (true)
        {
            byte[]? record;
            lock (gate)
            {
                if (over)
                {
                    return;
                }

                record = Next(Environment.TickCount64, out var wait);
                if (record is null)
                {
                    Monitor.Wait(gate, wait);
                    continue;
                }
            }

            try
            {
                send!(record);
            }
            catch (Exception e) when (e is IOException or ObjectDisposedException or OperationCanceledException or System.Runtime.InteropServices.COMException)
            {
                // The socket is gone; its reading thread ends the stream.
                return;
            }
        }
    }

    private readonly record struct Item(
        MediaType Type, byte[]? Bytes = null, PointerState State = PointerState.Up, ushort X = 0, ushort Y = 0, int Dx = 0, int Dy = 0)
    {
        public bool IsMove => Type == MediaType.Pointer && State == PointerState.Move;

        public byte[] Record()
        {
            if (Bytes is not null)
            {
                return MediaWire.Encode(Type, Bytes);
            }

            var payload = new byte[Type == MediaType.Pointer ? 5 : 8];
            var at = payload.AsSpan(Type == MediaType.Pointer ? 1 : 0);
            BinaryPrimitives.WriteUInt16LittleEndian(at, X);
            BinaryPrimitives.WriteUInt16LittleEndian(at[2..], Y);
            if (Type == MediaType.Pointer)
            {
                payload[0] = (byte)State;
            }
            else
            {
                BinaryPrimitives.WriteInt16LittleEndian(at[4..], (short)Math.Clamp(Dx, short.MinValue, short.MaxValue));
                BinaryPrimitives.WriteInt16LittleEndian(at[6..], (short)Math.Clamp(Dy, short.MinValue, short.MaxValue));
            }

            return MediaWire.Encode(Type, payload);
        }
    }
}
