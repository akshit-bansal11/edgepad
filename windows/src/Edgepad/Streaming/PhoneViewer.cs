using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Ui;

namespace Edgepad.Streaming;

/// <summary>
/// The phone's screen or camera arriving on its media socket, shown in the desktop window, one at a time: the newest
/// replaces the other, which is told BUSY; closing the window tells it STOPPED. Run on the socket's own thread. The
/// window and the decoder live only while it runs or the owner keeps the window open; closing the window closes the
/// socket. Nothing about the picture is logged.
/// </summary>
internal sealed class PhoneViewer : ISinkPicture, IDisposable
{
    private const int MaxWidth = 1920;
    private const int MaxHeight = 1080;
    private const int WindowWaitMs = 5000;
    private static readonly TimeSpan Silence = TimeSpan.FromSeconds(5);
    private static readonly TimeSpan DecoderWait = TimeSpan.FromSeconds(2);
    private static readonly PictureSlot Slot = new();

    private readonly DesktopWindow window;
    private PictureSlot.Turn? turn;
    private H264Decoder? decoder;
    private byte[] bgra = [];
    private int width;
    private int height;
    private long pictures;

    // The note that stays once the stream has ended.
    private string left = Strings.Window_Lost;

    private PhoneViewer(DesktopWindow window) => this.window = window;

    public static void Run(FrameStream frames, SynchronizationContext ui, Action close, CancellationToken ended)
    {
        var opened = new TaskCompletionSource<DesktopWindow>(TaskCreationOptions.RunContinuationsAsynchronously);
        // Off the thread that asks: a socket that stalls must hold up neither the window nor the stream that replaces this one.
        void Leave(MediaCode why) => Task.Run(() => Tell(frames, why, close));
        FormClosedEventHandler closed = (_, _) => Leave(MediaCode.Stopped);
        ui.Post(
            _ =>
            {
                try
                {
                    var window = DesktopWindow.Open(activate: false);
                    window.FormClosed += closed;
                    opened.SetResult(window);
                }
                catch (Exception e)
                {
                    opened.SetException(e);
                }
            },
            null);
        if (!opened.Task.Wait(WindowWaitMs, ended))
        {
            return;
        }

        using var viewer = new PhoneViewer(opened.Task.Result);
        using var turn = Slot.Take(() => Tell(frames, MediaCode.Busy, close));
        viewer.turn = turn;

        // The other stream's last picture goes at once.
        viewer.window.Rest();
        try
        {
            MediaSink.Run(frames, viewer, MaxWidth, MaxHeight, Silence, close);
        }
        finally
        {
            ui.Post(_ => viewer.window.FormClosed -= closed, null);
            viewer.Forget();
            if (!turn.Replaced)
            {
                viewer.window.Note(viewer.left);
            }
        }
    }

    public void Configure(int width, int height)
    {
        (this.width, this.height) = (width, height);
        bgra = new byte[width * height * 4];
        Forget();
    }

    public void Show(byte[] unit)
    {
        if (turn!.Replaced || !turn.Enter(DecoderWait))
        {
            return;
        }

        if (decoder is null)
        {
            decoder = H264Decoder.TryCreate(width, height);
            if (decoder is null)
            {
                Refuse();
            }
        }

        try
        {
            if (decoder!.Decode(unit, pictures++ * (TimeSpan.TicksPerSecond / 30), width, height, bgra))
            {
                if (!turn.Replaced)
                {
                    window.Present(bgra, width, height);
                }
            }
        }
        catch (NotSupportedException e)
        {
            Log.Write(e.Message);
            Refuse();
        }
    }

    public void State(MediaCode code)
    {
        if (code == MediaCode.Live)
        {
            return;
        }

        // Nothing of the phone's screen is kept: the decoder's pictures go too.
        Forget();
        left = code switch
        {
            MediaCode.Blocked => Strings.Window_Locked,
            MediaCode.Stopped => Strings.Window_Waiting,
            _ => Strings.Window_Lost,
        };
        if (!turn!.Replaced)
        {
            window.Note(left);
        }
    }

    public void Dispose() => Forget();

    private static void Tell(FrameStream frames, MediaCode why, Action close)
    {
        try
        {
            frames.SendRaw(MediaWire.Encode(MediaType.State, [(byte)why]));
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or System.Runtime.InteropServices.COMException or OperationCanceledException)
        {
            Log.Write($"A media socket closed before it could be told why: {e.Message}");
        }

        close();
    }

    private void Forget()
    {
        decoder?.Dispose();
        decoder = null;
    }

    private void Refuse()
    {
        left = Strings.Window_NoDecoder;
        throw new InvalidDataException("This laptop cannot show the phone's screen");
    }
}
