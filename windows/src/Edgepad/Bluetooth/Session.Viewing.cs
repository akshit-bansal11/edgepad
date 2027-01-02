using Edgepad.Dispatch;
using Edgepad.Protocol;
using Edgepad.SecondScreen;
using Edgepad.Streaming;

namespace Edgepad.Bluetooth;

/// <summary>
/// The media sockets of a connected phone: one per stream, held by its session and ended with it. Stream 1, this
/// screen on the phone, streams 2 and 3, the phone's screen and camera here, stream 4, this camera on the phone, and
/// stream 5, the phone as a second screen, are served.
/// </summary>
internal sealed partial class Session
{
    // Under watchGate, indexed by stream: the media socket this session holds for it.
    private readonly Session?[] mediaOwners = new Session?[6];

    /// <summary>The tray's thread, for what a stream shows on screen.</summary>
    internal SynchronizationContext? Ui { get; set; }

    /// <summary>Tells the person here that the shot the phone asked for needs Share clipboard. Any thread.</summary>
    internal Action? ShotNeedsClipboard { get; set; }

    /// <summary>The phone said no to its camera: its switch, its owner's answer or its permission, which the reply does not tell apart.</summary>
    internal Action? CameraRefused { get; set; }

    /// <summary>
    /// Makes <paramref name="socket"/> this session's media socket for <paramref name="kind"/>; false when the session has
    /// ended or does not offer the stream. One already held is closed.
    /// </summary>
    internal bool ReserveMedia(Session socket, byte kind)
    {
        Session? replaced;
        lock (watchGate)
        {
            if (disposed || kind >= mediaOwners.Length || !Offers(kind))
            {
                return false;
            }

            replaced = mediaOwners[kind];
            mediaOwners[kind] = socket;
        }

        DropMedia(replaced);
        return true;
    }

    internal void ReleaseMedia(Session socket)
    {
        lock (watchGate)
        {
            var held = Array.IndexOf(mediaOwners, socket);
            if (held >= 0)
            {
                mediaOwners[held] = null;
            }
        }
    }

    private volatile IReadOnlyList<string> unavailable = [];
    private const byte ScreenStream = 1;
    private const byte PhoneStream = 2;
    private const byte CameraStream = 3;
    private const byte SecondScreenStream = 5;
    private static readonly TimeSpan RefusalPatience = TimeSpan.FromSeconds(3);


    private bool Offers(byte kind) =>
        OnNetwork && ((kind == ScreenStream && ScreenCapture.Supported) || (kind is PhoneStream or CameraStream or LaptopCameraStream && Ui is not null)
            || (kind == SecondScreenStream && OffersSecondScreen));

    internal bool OffersSecondScreen => SecondScreenShape.Offered(OnNetwork, Remote, Guest) && ScreenCapture.Supported && Ui is not null;

    private bool NamesSecondScreen => SecondScreenShape.Named(Remote, Guest) && ScreenCapture.Supported && Ui is not null
        && DriverSetup.Installed;

    // False once another socket took the stream, or this session ended.
    private bool Holds(Session socket, byte kind)
    {
        lock (watchGate)
        {
            return mediaOwners[kind] == socket;
        }
    }

    // Off the caller's thread, as a transfer socket is dropped.
    private static void DropMedia(Session? socket)
    {
        if (socket is not null)
        {
            _ = Task.Run(socket.Dispose);
        }
    }

    private void DisposeMedia()
    {
        // Hung up on purpose, or said goodbye: no monitor waits for this phone. A lost link leaves it its 5 seconds.
        if (hungUp || saidGoodbye)
        {
            SecondScreenHost.Shared.End(address);
        }

        Session?[] held;
        lock (watchGate)
        {
            held = [.. mediaOwners];
            Array.Clear(mediaOwners);
        }

        foreach (var socket in held)
        {
            DropMedia(socket);
        }

        // Their own threads no longer hold them, so it is said here: off at once when hung up on purpose.
        foreach (var stream in new[] { PhoneStream, CameraStream })
        {
            if (held[stream] is not null && PhoneVideo.For(stream) is { } output)
            {
                Ends.Gone(stream, hungUp, output);
            }
        }
    }

    private static readonly VideoEnd Ends = new(TimeSpan.FromMilliseconds(PhoneAsks.Grace));

    // TEXT 24 is a whole list each time: what this laptop cannot offer at all, and the prompt while it is up.
    private void ScreenAsking(bool up) => Guarded(() =>
    {
        List<string> entries = [.. unavailable];
        if (up)
        {
            entries.Add($"{Feature.Screen}:{UnavailableReason.Asking}");
        }

        Send(new Text((byte)TextKind.Unavailable, string.Join('/', entries)));
    });

    // A media socket's whole life after HELLO_ACK, run on its own session's thread.
    private void RunMedia(Session live, byte kind) => live.ServeMedia(this, kind);

    private PhoneStreams? phoneStreams;

    /// <summary>The phone's own screen and camera, as far as this session knows.</summary>
    internal PhoneStreams Streams => LazyInitializer.EnsureInitialized(
        ref phoneStreams,
        () => new PhoneStreams(text => Guarded(() => Send(new Text((byte)TextKind.StreamAsk, text))), TimeSpan.FromSeconds(1), Stopped, address, asks: Asked));

    // Kept past a session, so that a phone cannot reconnect around a stop.
    private static readonly ShareCooldown Stopped = new();
    private static readonly PhoneAsks Asked = new();

    /// <summary>Why the phone cannot be asked for its picture, or null.</summary>
    internal StreamRefusal? StreamRefusal => PhoneStreams.Refusal(linked: true, OnNetwork, dispatcher.PhoneFeatures.Count > 0);

    /// <summary>Asks, and says null; or says why it cannot.</summary>
    internal StreamRefusal? AskStream(int stream, bool front)
    {
        var refusal = StreamRefusal;
        if (refusal is null)
        {
            Streams.Ask(stream, front);
        }

        return refusal;
    }

    /// <summary>Turns the phone's camera round, if it was asked for or is arriving.</summary>
    internal void TurnStream(int stream, bool front) => Streams.Turn(stream, front);

    /// <summary>A stop with no session to tell: the ask is closed and the phone's picture refused for a while.</summary>
    internal static void BarStream(string phone, int stream) => PhoneStreams.Bar(Asked, Stopped, phone, stream, Environment.TickCount64);

    /// <summary>Tells the phone to stop, then closes the stream's socket, so that no video follows.</summary>
    internal void StopStream(int stream, bool always = false)
    {
        Streams.Block(stream);
        Streams.Stop(stream, always);

        // The socket goes whatever the phone last said: this end never takes its word for it.
        DropStream(stream);
        if (PhoneVideo.For(stream) is { } output)
        {
            Ends.Gone(stream, onPurpose: true, output);
        }
    }

    private bool DropStream(int stream)
    {
        Session? socket;
        lock (watchGate)
        {
            socket = mediaOwners[stream];
            mediaOwners[stream] = null;
        }

        DropMedia(socket);
        return socket is not null;
    }

    /// <summary>TEXT 66: a stream the phone says is over loses its socket too.</summary>
    internal void HeardStream(string text)
    {
        if (StreamMessages.TryParseState(text, out var kind, out var state) && kind == StreamKind.Camera && state == StreamState.Denied)
        {
            CameraRefused?.Invoke();
        }

        if (Streams.Heard(text) is { } over && DropStream(over) && PhoneVideo.For(over) is { } output)
        {
            Ends.Gone(over, onPurpose: true, output);
        }
    }

    // The phone's picture, read on the media socket's thread and passed on.
    private void ShowPhone(Session socket, byte kind)
    {
        if (PhoneVideo.For(kind) is not { } output)
        {
            return;
        }

        if (!Streams.Accepts(kind, dispatcher.PhoneFeatures.Count > 0))
        {
            MediaRefusal.Tell(socket.frames, MediaCode.Stopped, RefusalPatience, socket.Dispose);
            return;
        }

        var picture = new AppPicture(
            kind,
            output,
            () => Holds(socket, kind),
            () => socket.frames.SendRaw(MediaWire.Encode(MediaType.Keyframe, [])));
        Streams.Showing(kind, true);
        Ends.Arrived(kind);
        try
        {
            MediaSink.Run(socket.frames, picture, 2560, 1440, TimeSpan.FromSeconds(5), socket.Dispose);
        }
        finally
        {
            // A socket another has replaced says nothing about the stream any more.
            if (Holds(socket, kind))
            {
                Streams.Showing(kind, false);
                Ends.Gone(kind, onPurpose: false, output);
            }
        }
    }

    // The phone's screen, shown in a window of its own.
    private void ShowScreen(Session socket)
    {
        if (Ui is not { } ui)
        {
            return;
        }

        if (!Streams.Accepts(PhoneStream, dispatcher.PhoneFeatures.Count > 0))
        {
            MediaRefusal.Tell(socket.frames, MediaCode.Stopped, RefusalPatience, socket.Dispose);
            return;
        }

        Streams.Showing(PhoneStream, true);
        try
        {
            PhoneViewer.Run(socket.frames, ui, address, link.Label, PhoneStream, socket.Dispose, socket.ended.Token);
        }
        finally
        {
            // A socket another has replaced says nothing about the stream any more.
            if (Holds(socket, PhoneStream))
            {
                Streams.Showing(PhoneStream, false);
            }
        }
    }

    // On the live session, run on the media socket's thread until either ends.
    private void ServeMedia(Session socket, byte kind)
    {
        if (kind == PhoneStream)
        {
            ShowScreen(socket);
            return;
        }

        if (kind == CameraStream)
        {
            ShowPhone(socket, kind);
            return;
        }

        if (kind == LaptopCameraStream && Ui is { } cards)
        {
            ServeLaptopCamera(socket, cards);
            return;
        }

        // With nowhere to show the bar there is no view.
        if (kind is not (ScreenStream or SecondScreenStream) || Ui is not { } ui)
        {
            Log.Write($"Media socket of {socket.address}: stream {kind} has no server for {address}");
            return;
        }

        new ScreenStreamer(
            socket.frames,
            link.Label,
            ui,
            dispatcher.Platform as WindowsPlatform,
            () => !ScreenSwitch.In(pin.Folder).Enabled,
            () => !Holds(socket, kind),
            socket.Dispose,
            ScreenAsking,
            socket.ended.Token)
        {
            Second = kind == SecondScreenStream ? (width, height, rate) => SecondScreenHost.Shared.Open(address, width, height, rate) : null,
        }.Run();
    }
}
