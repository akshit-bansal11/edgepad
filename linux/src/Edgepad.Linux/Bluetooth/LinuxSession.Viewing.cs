using Edgepad.Platform;
using Edgepad.Protocol;
using Edgepad.Streaming;
using Edgepad.Ui;

namespace Edgepad.Bluetooth;

/// <summary>
/// The media sockets of a connected phone, held by its session and ended with it. Stream 1, this screen on the phone,
/// is the one served.
/// </summary>
internal sealed partial class LinuxSession
{
    private const byte ScreenStream = 1;
    private static readonly TimeSpan RefusalPatience = TimeSpan.FromSeconds(3);

    // Under mediaGate: the screen's socket, and the view running on it.
    private readonly Lock mediaGate = new();
    private LinuxSession? screenSocket;
    private ScreenStreamer? screenView;

    // The owner pressed Stop: this phone is shown no screen, on this link or a new one, until allowed again.
    private bool ViewBlocked => ViewBlocks.Shared.Blocked(Address);

    /// <summary>How a media socket finds the live session it may attach to; set by the host before the session starts.</summary>
    public Func<LinuxSession, byte, LinuxSession?>? LiveForMedia { get; set; }

    /// <summary>Makes <paramref name="socket"/> this session's screen socket; false when the session has ended or has no screen to offer.</summary>
    internal bool ReserveMedia(LinuxSession socket, byte kind)
    {
        LinuxSession? replaced;
        lock (mediaGate)
        {
            if (Volatile.Read(ref disposed) != 0 || kind != ScreenStream || !OnNetwork || FfmpegTool.Found is not { Unavailable: null })
            {
                return false;
            }

            replaced = screenSocket;
            screenSocket = socket;
        }

        CloseMedia(replaced);
        return true;
    }

    private void ReleaseMedia(LinuxSession socket)
    {
        lock (mediaGate)
        {
            if (ReferenceEquals(screenSocket, socket))
            {
                (screenSocket, screenView) = (null, null);
            }
        }
    }

    // ffmpeg is gone before this returns, so a quitting app leaves none behind.
    private void DisposeMedia()
    {
        LinuxSession? socket;
        ScreenStreamer? view;
        lock (mediaGate)
        {
            (socket, view) = (screenSocket, screenView);
            (screenSocket, screenView) = (null, null);
        }

        view?.End();
        CloseMedia(socket);
    }

    // Off the caller's thread, as a transfer socket is dropped.
    private static void CloseMedia(LinuxSession? socket)
    {
        if (socket is not null)
        {
            _ = Task.Run(socket.Dispose);
        }
    }

    // On the live session, run on the media socket's thread until either ends.
    private void ServeMedia(LinuxSession socket)
    {
        if (FfmpegTool.Found is not { Unavailable: null } offer)
        {
            return;
        }

        if (ViewBlocked)
        {
            MediaRefusal.Answer(socket.frames, MediaCode.Stopped, RefusalPatience, socket.Dispose);
            return;
        }

        var view = new ScreenStreamer(
            socket.frames,
            link.Label,
            offer,
            dispatcher.Platform as LinuxPlatform,
            () => ViewBlocks.Shared.Block(Address, link.Label),
            () => ViewBlocked,
            () => !Holds(socket),
            socket.Dispose,
            socket.ended.Token);
        lock (mediaGate)
        {
            if (!ReferenceEquals(screenSocket, socket))
            {
                return;
            }

            screenView = view;
        }

        view.Run();
    }

    private bool Holds(LinuxSession socket)
    {
        lock (mediaGate)
        {
            return ReferenceEquals(screenSocket, socket);
        }
    }

    // Names the screen in FEATURES, or why not in UNAVAILABLE, on a network link; the tool is first looked for here.
    private Action<Frame> OfferScreen(Action<Frame> send)
    {
        if (!OnNetwork)
        {
            return send;
        }

        FfmpegTool.Begin(Annotator.FeaturesChanged);
        return frame => send(Named(frame, FfmpegTool.Found));
    }

    internal static Frame Named(Frame frame, ScreenOffer? offer) => frame switch
    {
        Text { Kind: (byte)TextKind.Features } t when offer is { Unavailable: null } =>
            t with { Value = string.Join('/', t.Value, Feature.Screen) },
        Text { Kind: (byte)TextKind.Unavailable } t when offer is { Unavailable: { } reason } =>
            t with { Value = string.Join('/', new[] { t.Value, $"{Feature.Screen}:{reason}" }.Where(entry => entry.Length > 0)) },
        _ => frame,
    };
}
