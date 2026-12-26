using System.Runtime.InteropServices;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Ui;

namespace Edgepad.Streaming;

/// <summary>
/// The phone's screen arriving on its media socket, shown in the desktop window, one at a time: the newest replaces the
/// other, which is told BUSY; closing the window tells it STOPPED and keeps that phone out for a while. The window opens
/// at the first valid CONFIG, never before. What is clicked and typed there goes back on the same socket once the phone
/// allows it. Run on the socket's own thread. Nothing of the picture or of the input is logged.
/// </summary>
internal sealed class PhoneViewer : ISinkPicture
{
    private const int MaxWidth = 2560;
    private const int MaxHeight = 1440;
    private const int WindowWaitMs = 5000;
    private const int LoggedPictures = 100;
    private static readonly TimeSpan Silence = TimeSpan.FromSeconds(5);
    private static readonly TimeSpan DecoderWait = TimeSpan.FromSeconds(2);
    private static readonly TimeSpan TellPatience = TimeSpan.FromSeconds(1);
    private static readonly PictureSlot Slot = new();
    private static readonly ShareCooldown Cooldown = new();

    // How many of each media stream run now, by the stream's number.
    private static readonly int[] Running = new int[4];

    private readonly FrameStream frames;
    private readonly SynchronizationContext ui;
    private readonly string phone;
    private readonly Action close;
    private readonly CancellationToken ended;
    private readonly FormClosedEventHandler closed;
    private readonly PhoneControl control;

    private volatile DesktopWindow? window;
    private Task<DesktopWindow>? asked;
    private volatile PictureSlot.Turn? turn;

    // The socket was given up on while this thread may still be inside the decoder.
    private volatile bool dead;
    private H264Decoder? decoder;
    private byte[] bgra = [];
    private int width;
    private int height;
    private long pictures;
    private int timed;
    private double decodeMs;
    private double convertMs;

    // The note that stays once the stream has ended.
    private string left = Strings.Window_Lost;

    private PhoneViewer(FrameStream frames, SynchronizationContext ui, string phone, Action close, CancellationToken ended)
    {
        (this.frames, this.ui, this.phone, this.close, this.ended) = (frames, ui, phone, close, ended);
        closed = OnClosed;
        control = new PhoneControl(record => frames.SendRaw(record));
    }

    /// <summary>Whether a picture of this stream is coming in.</summary>
    public static bool Showing(byte stream) => Volatile.Read(ref Running[stream]) > 0;

    /// <summary>The owner asked for the window: a phone it was closed on may share again.</summary>
    public static void Lift() => Cooldown.Lift();

    /// <summary>The owner closed the window this phone's picture was last in, streaming or not.</summary>
    public static void ClosedByOwner(string phone) => Cooldown.Closed(phone, Environment.TickCount64);

    public static void Run(FrameStream frames, SynchronizationContext ui, string phone, byte stream, Action close, CancellationToken ended)
    {
        if (Cooldown.Refused(phone, Environment.TickCount64))
        {
            Tell(frames, MediaCode.Stopped, close);
            return;
        }

        var viewer = new PhoneViewer(frames, ui, phone, close, ended);
        Interlocked.Increment(ref Running[stream]);
        try
        {
            MediaSink.Run(frames, viewer, MaxWidth, MaxHeight, Silence, viewer.GiveUp, phoneScreen: true);
        }
        finally
        {
            viewer.End();
            Interlocked.Decrement(ref Running[stream]);
        }
    }

    public void Configure(int width, int height)
    {
        Forget();
        (this.width, this.height, bgra) = (width, height, []);
        if (window is null)
        {
            Open();
        }
    }

    public void Show(byte[] unit)
    {
        if (dead || turn is not { Replaced: false } mine)
        {
            return;
        }

        if (!mine.Enter(DecoderWait))
        {
            if (mine.Replaced)
            {
                return;
            }

            // Dropping the unit would have the sink believe it was shown.
            throw new InvalidDataException("The decoder is still busy with the stream before");
        }

        if (decoder is null)
        {
            decoder = H264Decoder.TryCreate(width, height);
            if (decoder is null)
            {
                Refuse();
            }
        }

        if (bgra.Length == 0)
        {
            bgra = new byte[width * height * 4];
        }

        try
        {
            if (!decoder!.Decode(unit, pictures++ * (TimeSpan.TicksPerSecond / 30), width, height, bgra) || mine.Replaced || dead)
            {
                return;
            }
        }
        catch (NotSupportedException e)
        {
            Log.Write(e.Message);
            Refuse();
        }

        window!.Present(bgra, width, height, turn);
        decodeMs += decoder!.DecodeMs;
        convertMs += decoder.ConvertMs;
        if (++timed == LoggedPictures)
        {
            Log.Write($"Phone picture {width}x{height}, stride {decoder.Stride}, rows {decoder.Rows}, {LoggedPictures} pictures: decode {decodeMs / timed:F1} ms, convert {convertMs / timed:F1} ms, paint {window.TakePaintMs():F1} ms on average");
            (decodeMs, convertMs, timed) = (0, 0, 0);
        }
    }

    public void Control(bool allowed) => control.Allow(allowed);

    public void State(MediaCode code)
    {
        if (code == MediaCode.Live)
        {
            left = Strings.Window_Lost;
            return;
        }

        // Nothing of the phone's picture is kept: the decoder's pictures go too.
        Forget();
        left = code switch
        {
            MediaCode.Blocked => Strings.Window_Locked,
            MediaCode.Stopped => Strings.Window_Waiting,
            _ => Strings.Window_Lost,
        };
        Say(left);
    }

    // The socket closes after a second whether or not the word got out: a send that stalls holds nothing.
    private static void Tell(FrameStream frames, MediaCode why, Action close)
    {
        using var limit = new System.Threading.Timer(_ => close(), null, TellPatience, Timeout.InfiniteTimeSpan);
        try
        {
            frames.SendRaw(MediaWire.Encode(MediaType.State, [(byte)why]));
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or COMException or OperationCanceledException)
        {
            Log.Write($"A media socket closed before it could be told why: {e.Message}");
        }

        close();
    }

    private void Open()
    {
        if (Cooldown.Refused(phone, Environment.TickCount64))
        {
            Tell(frames, MediaCode.Stopped, close);
            throw new InvalidDataException("The window was closed on this phone a moment ago");
        }

        var opened = new TaskCompletionSource<DesktopWindow>(TaskCreationOptions.RunContinuationsAsynchronously);
        asked = opened.Task;
        ui.Post(
            _ =>
            {
                try
                {
                    // The session may have ended while this waited for the UI thread.
                    if (ended.IsCancellationRequested)
                    {
                        opened.SetCanceled();
                        return;
                    }

                    var shown = DesktopWindow.Open(activate: false);
                    shown.Attach(phone);
                    shown.Drive(control);
                    shown.FormClosed += closed;
                    opened.SetResult(shown);
                }
                catch (Exception e)
                {
                    opened.SetException(e);
                }
            },
            null);
        if (!opened.Task.Wait(WindowWaitMs, ended))
        {
            throw new IOException("The window did not open");
        }

        window = opened.Task.Result;
        turn = Slot.Take(() => Tell(frames, MediaCode.Busy, close));

        // The other stream's last picture goes at once.
        if (!turn.Replaced)
        {
            window.Rest();
        }
    }

    private void OnClosed(object? sender, FormClosedEventArgs e)
    {
        // Off the UI thread: a socket that stalls must not hold the window, and ending a session is not for it.
        _ = Task.Run(() => Tell(frames, MediaCode.Stopped, close));
    }

    // The source went silent, or the decoder hangs on this thread: the picture goes now, from the timer's thread.
    private void GiveUp()
    {
        dead = true;
        Say(left);
        close();
    }

    private void Say(string text)
    {
        if (turn is { Replaced: false })
        {
            window?.Note(text);
        }
    }

    private void End()
    {
        Forget();
        Say(left);
        if (asked is { } opening)
        {
            ui.Post(
                _ =>
                {
                    if (opening.IsCompletedSuccessfully)
                    {
                        opening.Result.FormClosed -= closed;
                        opening.Result.Release(control);
                        opening.Result.Detach();
                    }
                },
                null);
        }

        turn?.Dispose();
        control.Dispose();
    }

    private void Forget()
    {
        decoder?.Dispose();
        decoder = null;
        Array.Clear(bgra);
    }

    private void Refuse()
    {
        left = Strings.Window_NoDecoder;
        throw new InvalidDataException("This laptop cannot show the phone's picture");
    }
}
