using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Ui;

namespace Edgepad.Streaming;

/// <summary>
/// The phone's screen arriving on its media socket, shown in the desktop window. Run on the socket's own thread. The
/// window and the decoder live only while it runs or the owner keeps the window open; closing the window closes the
/// socket. Nothing about the picture is logged.
/// </summary>
internal sealed class PhoneViewer : ISinkPicture, IDisposable
{
    private const int MaxWidth = 1920;
    private const int MaxHeight = 1080;
    private const int WindowWaitMs = 5000;
    private static readonly TimeSpan Silence = TimeSpan.FromSeconds(5);

    private readonly DesktopWindow window;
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
        FormClosedEventHandler closed = (_, _) => close();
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
        try
        {
            MediaSink.Run(frames, viewer, MaxWidth, MaxHeight, Silence, close);
        }
        finally
        {
            ui.Post(_ => viewer.window.FormClosed -= closed, null);
            viewer.window.Note(viewer.left);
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
                window.Present(bgra, width, height);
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
        window.Note(left);
    }

    public void Dispose() => Forget();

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
