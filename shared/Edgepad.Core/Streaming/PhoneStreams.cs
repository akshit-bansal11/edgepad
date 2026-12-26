using Edgepad.Protocol;

namespace Edgepad.Streaming;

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
        lock (gate)
        {
            if (showing[stream] || !Pending(said[stream]) || now() < due[stream])
            {
                return said[stream] == StreamState.Off && showing[stream] ? StreamState.Live : said[stream];
            }

            // A start that got no answer or no picture ends here, with a reason, and the phone is told.
            said[stream] = StreamState.Error;
            running[stream] = false;
        }

        asked.Close(Key(stream));
        Post(StreamMessages.Ask(Kind(stream), start: false));
        return StreamState.Error;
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

    /// <summary>One stop for a stream that was asked for or is arriving; false when there is nothing to stop.</summary>
    public bool Stop(int stream)
    {
        asked.Close(Key(stream));
        lock (gate)
        {
            // Off whatever it was: the socket is taken from its reader, which then says nothing more.
            said[stream] = StreamState.Off;
            showing[stream] = false;
            if (!running[stream])
            {
                return false;
            }

            running[stream] = false;
        }

        Post(StreamMessages.Ask(Kind(stream), start: false));
        return true;
    }

    /// <summary>The person stopped this stream here: the phone cannot put it straight back, on this link or a new one.</summary>
    public void Block(int stream)
    {
        asked.Close(Key(stream));
        stopped.Closed(Key(stream), now());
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
                if (state != StreamState.Off || said[stream] != StreamState.Error)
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

    private string Key(int stream) => $"{phone}/{stream}";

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
