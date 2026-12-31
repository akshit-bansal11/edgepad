using System.Buffers.Binary;
using System.Diagnostics;
using Edgepad.Protocol;

namespace Edgepad.Streaming;

/// <summary>How one of the phone's pictures stands.</summary>
internal enum PhoneVideoState { Live, Waiting, Locked, Asking, Lost, Off }

/// <summary>Why the phone cannot be asked for its picture.</summary>
internal enum StreamRefusal
{
    NoPhone,

    /// <summary>The phone is linked by Bluetooth.</summary>
    NeedsNetwork,

    /// <summary>The Edgepad on the phone does not hear asks.</summary>
    OldPhone,
}

/// <summary>
/// The phone's screen (2) and camera (3) as one session knows them: what it asked for, what the phone said, and whether
/// there is anything a stop has to end. <paramref name="send"/> sends one TEXT 65 payload and may block; no caller waits
/// for it longer than <paramref name="limit"/>.
/// </summary>
internal sealed class PhoneStreams(Action<string> send, TimeSpan limit, ShareCooldown? cooldown = null, string phone = "", Func<long>? clock = null, PhoneAsks? asks = null)
{
    /// <summary>How long a start may go unanswered while the phone asks its owner.</summary>
    public const long AnswerMs = 60_000;

    /// <summary>How long the picture may take after the yes, or stay away once lost.</summary>
    public const long PictureMs = 15_000;

    private readonly long[] due = new long[4];

    // What this laptop asked for, which nothing the phone says can add to.
    private readonly PhoneAsks asked = asks ?? new();
    private readonly ShareCooldown stopped = cooldown ?? new();
    private readonly Func<long> now = clock ?? (() => Environment.TickCount64);
    private readonly Lock gate = new();
    private readonly StreamState[] said = new StreamState[4];
    private readonly bool[] running = new bool[4];
    private readonly bool[] showing = new bool[4];

    /// <summary>Why a start cannot be asked for, or null.</summary>
    public static StreamRefusal? Refusal(bool linked, bool network, bool knowsStreams) =>
        !linked ? StreamRefusal.NoPhone : !network ? StreamRefusal.NeedsNetwork : !knowsStreams ? StreamRefusal.OldPhone : null;

    /// <summary>The phone's word for it, or live while its picture arrives without one.</summary>
    public StreamState State(int stream)
    {
        StreamState ended;
        lock (gate)
        {
            if (showing[stream] || !Pending(said[stream]) || now() < due[stream])
            {
                return said[stream] == StreamState.Off && showing[stream] ? StreamState.Live : said[stream];
            }

            // A start that got no answer or no picture ends here, with a reason, and the phone is told, which closes its
            // question. A camera question nobody answered is a no, so that it is not put again and again.
            said[stream] = stream == 3 && said[stream] == StreamState.Asking ? StreamState.Denied : StreamState.Error;
            running[stream] = false;
            ended = said[stream];
        }

        asked.Close(Key(stream));
        Post(StreamMessages.Ask(Kind(stream), start: false));
        return ended;
    }

    public void Ask(int stream, bool front = false)
    {
        // Asked for here: what was stopped here may come again.
        stopped.Lift(Key(stream));
        asked.Open(Key(stream));
        lock (gate)
        {
            running[stream] = true;
            said[stream] = StreamState.Asking;
            due[stream] = now() + AnswerMs;
        }

        Post(StreamMessages.Ask(Kind(stream), start: true, front));
    }

    /// <summary>
    /// Asks again, the other way round, for a picture asked for or arriving. Nothing about the stream changes: the picture
    /// stays and no answer is waited for. Does nothing with no such picture.
    /// </summary>
    public void Turn(int stream, bool front)
    {
        lock (gate)
        {
            if (!running[stream])
            {
                return;
            }
        }

        Post(StreamMessages.Ask(Kind(stream), start: true, front));
    }

    /// <summary>One stop for a stream that was asked for or is arriving; false when there is nothing to stop.</summary>
    public bool Stop(int stream, bool always = false)
    {
        asked.Close(Key(stream));
        lock (gate)
        {
            // Off whatever it was: the socket is taken from its reader, which then says nothing more.
            said[stream] = StreamState.Off;
            showing[stream] = false;
            if (!running[stream] && !always)
            {
                return false;
            }

            running[stream] = false;
        }

        Post(StreamMessages.Ask(Kind(stream), start: false));
        return true;
    }

    /// <summary>The person stopped this stream here: the phone cannot put it straight back, on this link or a new one.</summary>
    public void Block(int stream) => Bar(asked, stopped, phone, stream, now());

    /// <summary><see cref="Block"/> where there is no session.</summary>
    public static void Bar(PhoneAsks asked, ShareCooldown stopped, string phone, int stream, long nowMs)
    {
        asked.Close(Key(phone, stream));
        stopped.Closed(Key(phone, stream), nowMs);
    }

    /// <summary>The link is gone without a stop: what was asked for stands a little longer, for the phone to resume.</summary>
    public void Lost()
    {
        asked.Lost(Key(2), now());
        asked.Lost(Key(3), now());
    }

    /// <summary>
    /// Whether a media socket for the stream is read. A camera is one this laptop asked for and the ask still stands; an
    /// older phone, which hears no asks, starts its own.
    /// </summary>
    public bool Accepts(int stream, bool hearsAsks)
    {
        return !stopped.Refused(Key(stream), now()) && (stream != 3 || !hearsAsks || asked.Holds(Key(stream), now()));
    }

    public void StopAll()
    {
        Stop(2);
        Stop(3);
    }

    /// <summary>A TEXT 66 payload. The stream the phone says is over, or null.</summary>
    public int? Heard(string text)
    {
        if (!StreamMessages.TryParseState(text, out var kind, out var state))
        {
            return null;
        }

        var stream = kind == StreamKind.Screen ? 2 : 3;
        var going = state is StreamState.Asking or StreamState.Starting or StreamState.Live;
        if (!going)
        {
            asked.Close(Key(stream));
        }
        else if (stream == 3 && !asked.Holds(Key(stream), now()))
        {
            return null;
        }

        lock (gate)
        {
            running[stream] = going;
            if (!going)
            {
                showing[stream] = false;

                // The phone's off, answering the stop of a start that ran out, does not take the reason away.
                if (state != StreamState.Off || said[stream] is not (StreamState.Error or StreamState.Denied))
                {
                    said[stream] = state;
                }

                return stream;
            }

            // Each step gets its limit once: a phone repeating itself does not extend it.
            if ((state == StreamState.Asking) != (said[stream] == StreamState.Asking) || !Pending(said[stream]))
            {
                due[stream] = now() + (state == StreamState.Asking ? AnswerMs : PictureMs);
            }

            said[stream] = state;
            return null;
        }
    }

    /// <summary>The stream's media socket is being read, or no longer is.</summary>
    public void Showing(int stream, bool on)
    {
        // A resumed stream is the same request going on.
        if (on && asked.Holds(Key(stream), now()))
        {
            asked.Open(Key(stream));
        }

        lock (gate)
        {
            showing[stream] = on;
            running[stream] = on || said[stream] is StreamState.Asking or StreamState.Starting;
            if (!on)
            {
                due[stream] = now() + PictureMs;
            }
        }
    }

    private static bool Pending(StreamState state) => state is StreamState.Asking or StreamState.Starting or StreamState.Live;

    private string Key(int stream) => Key(phone, stream);

    private static string Key(string phone, int stream) => $"{phone}/{stream}";

    private static StreamKind Kind(int stream) => stream == 2 ? StreamKind.Screen : StreamKind.Camera;

    // Off this thread, so that a link that has stopped taking bytes holds up neither the window nor a quit.
    private void Post(string text) => Task.Run(() => send(text)).Wait(limit);
}

/// <summary>
/// The streams this laptop has asked a phone for and not ended. Kept past a session, so that a camera the phone resumes
/// after a lost link is still one that was asked for.
/// </summary>
internal sealed class PhoneAsks
{
    public const long Grace = 10_000;

    private readonly Lock gate = new();
    private readonly Dictionary<string, long> until = new(StringComparer.OrdinalIgnoreCase);

    public void Open(string key)
    {
        lock (gate)
        {
            until[key] = long.MaxValue;
        }
    }

    public void Close(string key)
    {
        lock (gate)
        {
            until.Remove(key);
        }
    }

    public void Lost(string key, long nowMs)
    {
        lock (gate)
        {
            if (until.TryGetValue(key, out var end) && end == long.MaxValue)
            {
                until[key] = nowMs + Grace;
            }
        }
    }

    public bool Holds(string key, long nowMs)
    {
        lock (gate)
        {
            return until.TryGetValue(key, out var end) && nowMs < end;
        }
    }
}

/// <summary>
/// The end of a picture the app was given. One lost by accident is said lost, then off once when
/// <paramref name="grace"/> passes with none back; one ended on purpose is off at once.
/// </summary>
internal sealed class VideoEnd(TimeSpan grace)
{
    private readonly Lock gate = new();
    private readonly int[] era = new int[4];

    /// <summary>A picture of the stream is coming in again.</summary>
    public void Arrived(int stream)
    {
        lock (gate)
        {
            era[stream]++;
        }
    }

    public void Gone(int stream, bool onPurpose, IPhoneVideoOut output)
    {
        lock (gate)
        {
            var mine = ++era[stream];
            output.State(stream, onPurpose ? PhoneVideoState.Off : PhoneVideoState.Lost, 0, 0);
            if (!onPurpose)
            {
                _ = Later(stream, mine, output);
            }
        }
    }

    private async Task Later(int stream, int mine, IPhoneVideoOut output)
    {
        await Task.Delay(grace).ConfigureAwait(false);
        lock (gate)
        {
            if (era[stream] == mine)
            {
                output.State(stream, PhoneVideoState.Off, 0, 0);
            }
        }
    }
}

/// <summary>Where the phone's pictures go. Called on a media socket's thread.</summary>
internal interface IPhoneVideoOut
{
    void State(int stream, PhoneVideoState state, int width, int height);

    /// <summary>One unit, framed for the app. True: the phone is to send a key frame.</summary>
    bool Unit(int stream, bool key, byte[] frame);
}

/// <summary>Where the phone's camera goes: to the webcam. Its screen is shown by the laptop's own window instead.</summary>
internal static class PhoneVideo
{
    public static IPhoneVideoOut? Camera { get; set; }

    public static IPhoneVideoOut? For(int stream) => stream == 3 ? Camera : null;
}

/// <summary>
/// One media socket's records as the app takes them. <paramref name="current"/> is false once the stream was stopped or
/// taken over, and nothing is passed on from then.
/// </summary>
internal sealed class AppPicture(int stream, IPhoneVideoOut output, Func<bool> current, Action askKey) : ISinkPicture
{
    private const int Header = 10;

    private readonly Stopwatch clock = Stopwatch.StartNew();
    private int width;
    private int height;

    public void Configure(int width, int height)
    {
        (this.width, this.height) = (width, height);
        Tell(PhoneVideoState.Live);
    }

    public void Show(byte[] unit)
    {
        if (!current())
        {
            return;
        }

        var key = IsKey(unit);
        var frame = new byte[Header + unit.Length];
        frame[0] = (byte)stream;
        frame[1] = key ? (byte)1 : (byte)0;
        BinaryPrimitives.WriteUInt64LittleEndian(frame.AsSpan(2), (ulong)clock.Elapsed.TotalMicroseconds);
        unit.CopyTo(frame, Header);
        if (output.Unit(stream, key, frame))
        {
            askKey();
        }
    }

    public void State(MediaCode code)
    {
        if (code != MediaCode.Live)
        {
            Tell(code switch
            {
                MediaCode.Blocked => PhoneVideoState.Locked,
                MediaCode.Stopped => PhoneVideoState.Waiting,
                _ => PhoneVideoState.Lost,
            });
        }
        else if (width > 0)
        {
            Tell(PhoneVideoState.Live);
        }
    }

    // An IDR picture (5), or the parameters the phone puts before one (7).
    private static bool IsKey(ReadOnlySpan<byte> unit)
    {
        for (var i = 0; i + 3 < unit.Length; i++)
        {
            if (unit[i] == 0 && unit[i + 1] == 0 && unit[i + 2] == 1 && (unit[i + 3] & 0x1f) is 5 or 7)
            {
                return true;
            }
        }

        return false;
    }

    private void Tell(PhoneVideoState state)
    {
        if (current())
        {
            var live = state == PhoneVideoState.Live;
            output.State(stream, state, live ? width : 0, live ? height : 0);
        }
    }
}

/// <summary>
/// The units waiting for the app: at most two a stream, then none until the next key frame, which is asked for. A
/// stream starts at a key frame. Never blocks.
/// </summary>
internal sealed class VideoQueue(Func<long>? clock = null)
{
    private const int MostWaiting = 2;

    // A key frame asked for and not seen is asked for again, a few times; the phone sends one by itself only every 10 s.
    internal const long AskAgainMs = 500;
    internal const int MostAsks = 5;

    private readonly Func<long> now = clock ?? (() => Environment.TickCount64);
    private readonly long[] askedAt = new long[4];

    private readonly Lock gate = new();
    private readonly Queue<(int Stream, byte[] Frame)> units = new();
    private readonly int[] waiting = new int[4];
    private readonly bool[] flowing = new bool[4];
    private readonly int[] asks = new int[4];

    /// <summary>Whether the unit was taken; <paramref name="ask"/> when a key frame is to be asked for.</summary>
    public bool Offer(int stream, bool key, byte[] frame, out bool ask)
    {
        lock (gate)
        {
            ask = false;
            if (waiting[stream] < MostWaiting && (key || flowing[stream]))
            {
                flowing[stream] = true;
                if (key)
                {
                    asks[stream] = 0;
                }

                waiting[stream]++;
                units.Enqueue((stream, frame));
                return true;
            }

            flowing[stream] = false;
            ask = asks[stream] == 0 || (asks[stream] < MostAsks && now() - askedAt[stream] >= AskAgainMs);
            if (ask)
            {
                asks[stream]++;
                askedAt[stream] = now();
            }

            return false;
        }
    }

    public byte[]? Take()
    {
        lock (gate)
        {
            if (!units.TryDequeue(out var next))
            {
                return null;
            }

            waiting[next.Stream]--;
            return next.Frame;
        }
    }

    /// <summary>The app's decoder needs a key frame: the next unit that is not one asks for it.</summary>
    public void Want(int stream)
    {
        lock (gate)
        {
            flowing[stream] = false;
            asks[stream] = 0;
        }
    }
}
