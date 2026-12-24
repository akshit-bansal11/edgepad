namespace Edgepad.Bluetooth;

/// <summary>
/// The media sockets of a connected phone: one per stream, held by its session and ended with it. No stream is offered
/// yet, so none is ever reserved.
/// </summary>
internal sealed partial class Session
{
    // Under watchGate, indexed by stream: the media socket this session holds for it.
    private readonly Session?[] mediaOwners = new Session?[4];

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

    private static bool Offers(byte kind) => false;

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

    // A media socket's whole life after HELLO_ACK, run on its own session's thread.
    private void RunMedia(Session live, byte kind) => live.ServeMedia(this, kind);

    private void ServeMedia(Session socket, byte kind) => Log.Write($"Media socket of {socket.address}: stream {kind} has no server for {address}");
}
