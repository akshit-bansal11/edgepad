using Edgepad.Dispatch;
using Edgepad.Protocol;
using Edgepad.Streaming;

namespace Edgepad.Bluetooth;

/// <summary>
/// The media sockets of a connected phone: one per stream, held by its session and ended with it. Stream 1, this
/// screen on the phone, streams 2 and 3, the phone's screen and camera here, and stream 4, this camera on the phone, are
/// served.
/// </summary>
internal sealed partial class Session
{
    // Under watchGate, indexed by stream: the media socket this session holds for it.
    private readonly Session?[] mediaOwners = new Session?[5];

    /// <summary>The tray's thread, for what a stream shows on screen.</summary>
    internal SynchronizationContext? Ui { get; set; }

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
    private static readonly TimeSpan RefusalPatience = TimeSpan.FromSeconds(3);

    // The owner pressed Stop: this session is shown the screen no more. A viewer that asks again is told so.
    private volatile bool viewBlocked;

    private bool Offers(byte kind) =>
        OnNetwork && ((kind == ScreenStream && ScreenCapture.Supported) || (kind is PhoneStream or CameraStream or LaptopCameraStream && Ui is not null));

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
    }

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

    // On the live session, run on the media socket's thread until either ends.
    private void ServeMedia(Session socket, byte kind)
    {
        if (kind is PhoneStream or CameraStream && Ui is { } window)
        {
            PhoneViewer.Run(socket.frames, window, address, kind, socket.Dispose, socket.ended.Token);
            return;
        }

        if (kind == LaptopCameraStream && Ui is { } cards)
        {
            ServeLaptopCamera(socket, cards);
            return;
        }

        // With nowhere to show the bar there is no view.
        if (kind != ScreenStream || Ui is not { } ui)
        {
            Log.Write($"Media socket of {socket.address}: stream {kind} has no server for {address}");
            return;
        }

        if (viewBlocked)
        {
            MediaRefusal.Answer(socket.frames, MediaCode.Stopped, RefusalPatience, socket.Dispose);
            return;
        }

        new ScreenStreamer(
            socket.frames,
            link.Label,
            ui,
            dispatcher.Platform as WindowsPlatform,
            () => viewBlocked = true,
            () => viewBlocked,
            () => !Holds(socket, kind),
            socket.Dispose,
            ScreenAsking,
            socket.ended.Token).Run();
    }
}
