using System.Runtime.InteropServices;
using Edgepad.Controls;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Ui;
using LevelKind = Edgepad.Protocol.LevelKind; // The level overlay has one too.

namespace Edgepad.Streaming;

/// <summary>
/// The phone's screen arriving on its media socket, shown in the desktop window, one at a time: the newest replaces the
/// other, which is told BUSY; closing the window tells it STOPPED and keeps that phone out for a while. The window opens
/// at the first valid CONFIG, never before. What is clicked and typed there goes back on the same socket once the phone
/// allows it. Run on the socket's own thread. Nothing of the picture or of the input is logged.
/// </summary>
internal sealed class PhoneViewer : ISinkPicture, IDisposable
{
    private const int MaxWidth = 2560;
    private const int MaxHeight = 1440;
    private const int WindowWaitMs = 5000;
    private const int LogMs = 5000;
    private static readonly TimeSpan Silence = TimeSpan.FromSeconds(5);
    private static readonly TimeSpan DecoderWait = TimeSpan.FromSeconds(2);
    private static readonly TimeSpan TellPatience = TimeSpan.FromSeconds(1);
    private static readonly PictureSlot Slot = new();
    private static readonly ShareCooldown Cooldown = new();

    // How many of each media stream run now, by the stream's number.
    private static readonly int[] Running = new int[4];

    private readonly Action<byte[]> send;
    private readonly bool camera;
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
    private readonly ViewChain chain;
    private readonly RateTeller rate;
    private int width;
    private int height;
    private long pictures;
    private int counted;
    private long logged;
    private int told;
    private int delay;
    private double decodeMs;
    private double convertMs;
    private double presentMs;

    // Sound. What plays is swapped under soundGate; the socket's thread only reads it.
    private readonly Lock soundGate = new();
    private volatile PhoneSound? sound;
    private Task sending = Task.CompletedTask;
    private bool soundOver;
    private PhoneBluetoothSound? bluetooth;
    private string name = string.Empty;

    // The camera's recording: started on the window's thread, written by the stream's, ended by either.
    private Recorder? recorder;

    // The note that stays once the stream has ended.
    private string left = Strings.Window_Lost;

    private PhoneViewer(Action<byte[]> send, SynchronizationContext ui, string phone, Action close, CancellationToken ended, bool camera = false)
    {
        (this.send, this.ui, this.phone, this.close, this.ended, this.camera) = (send, ui, phone, close, ended, camera);
        closed = OnClosed;
        control = new PhoneControl(send);
        rate = new RateTeller(Send);
        chain = new ViewChain(
            OnCard, OnProcessor, () => Send(MediaWire.Encode(MediaType.Keyframe, [])), GraphicsTrial.For("viewer-graphics"));
    }

    /// <summary>Whether a picture of this stream is coming in.</summary>
    public static bool Showing(byte stream) => Volatile.Read(ref Running[stream]) > 0;

    /// <summary>The owner asked for the window: a phone it was closed on may share again.</summary>
    public static void Lift() => Cooldown.Lift();

    /// <summary>The owner closed the window this phone's picture was last in, streaming or not.</summary>
    public static void ClosedByOwner(string phone) => Cooldown.Closed(phone, Environment.TickCount64);

    public static void Run(
        FrameStream frames, SynchronizationContext ui, string phone, string name, byte stream, Action close, CancellationToken ended)
    {
        if (Cooldown.Refused(phone, Environment.TickCount64))
        {
            Tell(record => frames.SendRaw(record), MediaCode.Stopped, close);
            return;
        }

        using var viewer = new PhoneViewer(record => frames.SendRaw(record), ui, phone, close, ended) { name = name };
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

    /// <summary>
    /// The phone's camera in the window, fed by <see cref="CameraView"/> and not by a socket of its own.
    /// <paramref name="send"/> takes what a socket would have been sent; <paramref name="close"/> ends the view.
    /// </summary>
    public static PhoneViewer ForCamera(Action<byte[]> send, SynchronizationContext ui, Action close, CancellationToken ended) =>
        new(send, ui, string.Empty, close, ended, camera: true);

    public void Dispose()
    {
        sound?.Dispose();
        bluetooth?.Dispose();
        chain.Dispose();
    }

    public void Sound(bool offered)
    {
        if (window is not { } shownIn || turn is not { Replaced: false })
        {
            return;
        }

        if (!offered)
        {
            Play(false);
        }

        ui.Post(
            _ =>
            {
                if (offered)
                {
                    shownIn.OfferSound(this, name, Switch);
                }
                else
                {
                    shownIn.WithdrawSound(this);
                }
            },
            null);
    }

    // A phone on Android 9: the same button, and this laptop becomes its Bluetooth speaker.
    public void SoundElsewhere()
    {
        if (window is { } shownIn && turn is { Replaced: false })
        {
            ui.Post(_ => shownIn.OfferSound(this, name, SwitchBluetooth), null);
        }
    }

    // Dropped unless asked for: a piece may still arrive just after it was turned off.
    public void Audio(byte[] pcm) => sound?.Add(pcm);

    // Right after REQUEST, before there is a window: it opens on the main monitor, or is already somewhere.
    public void Requested() => rate.Tell(() => window?.Rate ?? DisplayModes.RateOf(Screen.PrimaryScreen?.DeviceName ?? string.Empty));

    public void Rate(int fps) => told = fps;

    public void Delay(int ms) => delay = ms;

    public void Configure(int width, int height)
    {
        // A decoder and its buffers are made for one size; the next picture makes them again.
        chain.Reset();
        if ((this.width, this.height) != (width, height))
        {
            StopRecording();
        }

        (this.width, this.height) = (width, height);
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

        if (Volatile.Read(ref recorder) is { } writing && !writing.Add(unit, width, height))
        {
            StopRecording();
        }

        if (chain.Path is { } way && way.Monitor != window!.Monitor)
        {
            chain.Moved();
        }

        try
        {
            if (chain.Show(unit, pictures++ * (TimeSpan.TicksPerSecond / 30)))
            {
                Count(chain.Path!);
            }
        }
        catch (NotSupportedException e)
        {
            Log.Write(e.Message);
            Refuse();
        }
    }

    public void Level(LevelKind kind, byte value)
    {
        if (window is { } shownIn)
        {
            ui.Post(_ => shownIn.Level(control, kind, value), null);
        }
    }

    public void Control(bool allowed)
    {
        control.Allow(allowed);
        if (window is { } shownIn)
        {
            ui.Post(_ => shownIn.Allows(control, allowed), null);
        }
    }

    public void Alive() => chain.Check();

    public void State(MediaCode code)
    {
        if (code == MediaCode.Live)
        {
            left = Strings.Window_Lost;
            return;
        }

        // Nothing of the phone's picture is kept: the decoder's pictures go too.
        StopRecording();
        chain.Reset();
        sound?.Clear();
        left = code switch
        {
            MediaCode.Blocked => Strings.Window_Locked,
            MediaCode.Stopped => Strings.Window_Waiting,
            _ => Strings.Window_Lost,
        };
        Say(left);
    }

    // The socket closes after a second whether or not the word got out: a send that stalls holds nothing.
    private static void Tell(Action<byte[]> send, MediaCode why, Action close)
    {
        using var limit = new System.Threading.Timer(_ => close(), null, TellPatience, Timeout.InfiniteTimeSpan);
        try
        {
            send(MediaWire.Encode(MediaType.State, [(byte)why]));
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or COMException or OperationCanceledException)
        {
            Log.Write($"A media socket closed before it could be told why: {e.Message}");
        }

        close();
    }

    private void Open()
    {
        if (!camera && Cooldown.Refused(phone, Environment.TickCount64))
        {
            Tell(send, MediaCode.Stopped, close);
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
                    shown.Holds(camera);
                    if (camera)
                    {
                        shown.CanRecord(this, ToggleRecording);
                    }
                    else
                    {
                        shown.Drive(control);
                    }

                    shown.FormClosed += closed;
                    shown.ScreenChanged += OnScreenChanged;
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
        OnScreenChanged();
        turn = Slot.Take(() => Tell(send, MediaCode.Busy, close));

        // The other stream's last picture goes at once.
        if (!turn.Replaced)
        {
            window.Rest();
        }
    }

    // The record button, on the window's thread.
    private void ToggleRecording()
    {
        if (window is not { } shownIn || StopRecording())
        {
            return;
        }

        try
        {
            Directory.CreateDirectory(SaveNames.Videos);
            Volatile.Write(ref recorder, Recorder.To(SaveNames.Next(SaveNames.Videos, ".mp4", DateTime.Now, File.Exists)));
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The recording did not start: {e.Message}");
            shownIn.Recorded(null);
            return;
        }

        shownIn.Recording();
        _ = Task.Run(() => Send(MediaWire.Encode(MediaType.Keyframe, [])));
    }

    // False when nothing records. Ended off the caller's thread, unless the stream is ending and must see it done.
    private bool StopRecording(bool now = false)
    {
        if (Interlocked.Exchange(ref recorder, null) is not { } ending || window is not { } shownIn)
        {
            return false;
        }

        void Finish()
        {
            ending.Dispose();
            ui.Post(_ => shownIn.Recorded(ending.Kept ? ending.Path : null), null);
        }

        if (now)
        {
            Finish();
        }
        else
        {
            _ = Task.Run(Finish);
        }

        return true;
    }

    // The speaker button, on the window's thread. One after another off it, so two presses cannot arrive swapped.
    private void Switch(bool on)
    {
        lock (soundGate)
        {
            if (soundOver)
            {
                return;
            }

            Play(on);
            var record = MediaWire.Encode(MediaType.Sound, [on ? (byte)1 : (byte)0]);
            sending = sending.ContinueWith(_ => Send(record), TaskScheduler.Default);
        }
    }

    // The speaker button for a phone whose sound comes over Bluetooth, on the window's thread. Nothing is sent to it.
    private void SwitchBluetooth(bool on)
    {
        lock (soundGate)
        {
            bluetooth?.Dispose();
            bluetooth = on && !soundOver ? PhoneBluetoothSound.For(name, NoBluetoothSound) : null;
        }
    }

    private void NoBluetoothSound(PhoneBluetoothSound ended, BluetoothSoundEnd why) =>
        ui.Post(_ => BluetoothEnded(ended, why), null);

    private void BluetoothEnded(PhoneBluetoothSound ended, BluetoothSoundEnd why)
    {
        lock (soundGate)
        {
            if (bluetooth != ended)
            {
                return;
            }

            bluetooth = null;
        }

        if (window is not { IsDisposed: false } shownIn)
        {
            return;
        }

        shownIn.SoundOff(this);
        if (why != BluetoothSoundEnd.Closed)
        {
            shownIn.Explain(why == BluetoothSoundEnd.NotPaired ? Strings.Window_SoundNotPaired.Fill(name) : Strings.Window_SoundFailed);
        }
    }

    private void Play(bool on)
    {
        lock (soundGate)
        {
            if (on && !soundOver)
            {
                sound ??= new PhoneSound();
            }
            else
            {
                sound?.Dispose();
                sound = null;
            }
        }
    }

    private void OnClosed(object? sender, FormClosedEventArgs e)
    {
        // Off the UI thread: a socket that stalls must not hold the window, and ending a session is not for it.
        _ = Task.Run(() => Tell(send, MediaCode.Stopped, close));
    }

    // From the window's thread or the socket's: sent from neither, so a stalled socket holds nothing.
    private void OnScreenChanged() => _ = Task.Run(() => rate.Tell(() => window?.Rate ?? 0));

    private void Send(byte[] record)
    {
        try
        {
            send(record);
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or COMException or OperationCanceledException)
        {
            Log.Write($"A media socket closed before a record could be sent: {e.Message}");
        }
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

    /// <summary>The stream is over: the window keeps a note. The socket's thread, or whoever feeds the camera.</summary>
    public void End()
    {
        lock (soundGate)
        {
            soundOver = true;
            Play(false);
            bluetooth?.Dispose();
            bluetooth = null;
        }

        StopRecording(now: true);
        chain.Reset();
        Say(left);
        if (asked is { } opening)
        {
            ui.Post(
                _ =>
                {
                    if (opening.IsCompletedSuccessfully)
                    {
                        opening.Result.FormClosed -= closed;
                        opening.Result.ScreenChanged -= OnScreenChanged;
                        opening.Result.Release(control);
                        opening.Result.Forget(this);
                        opening.Result.WithdrawSound(this);
                        opening.Result.Detach();
                    }
                },
                null);
        }

        turn?.Dispose();
        control.Stop();
    }

    // The card's way, or null when the window cannot give it a surface.
    private CardView? OnCard()
    {
        var shownIn = window!;
        var monitor = shownIn.Monitor;
        CardPicture? picture = null;
        var made = new TaskCompletionSource<nint>(TaskCreationOptions.RunContinuationsAsynchronously);
        ui.Post(
            _ =>
            {
                try
                {
                    // Drawn again off the window's thread: it never waits for the card.
                    made.SetResult(shownIn.NewSurface(() => _ = Task.Run(() => Volatile.Read(ref picture)?.Redraw())));
                }
                catch (Exception e)
                {
                    made.SetException(e);
                }
            },
            null);
        if (!made.Task.Wait(WindowWaitMs, ended))
        {
            return null;
        }

        var card = new CardPicture(made.Task.Result, monitor);
        H264Decoder? decoder = null;
        try
        {
            decoder = H264Decoder.TryCreate(width, height, card: card.Card);
        }
        finally
        {
            if (decoder is null)
            {
                card.Dispose();
            }
        }

        if (decoder is null)
        {
            return null;
        }

        Volatile.Write(ref picture, card);
        ui.Post(_ => shownIn.Grabs(this, card.Snapshot), null);
        var (across, down, mine) = (width, height, turn!);
        return new CardView(monitor, decoder, card, across, down, () =>
        {
            if (!dead)
            {
                shownIn.Presented(across, down, mine);
            }
        });
    }

    private ProcessorView? OnProcessor()
    {
        var (shownIn, mine, across, down) = (window!, turn!, width, height);
        return H264Decoder.TryCreate(width, height) is { } decoder
            ? new ProcessorView(shownIn.Monitor, decoder, width, height, bgra =>
            {
                if (!dead && !mine.Replaced)
                {
                    shownIn.Present(bgra, across, down, mine);
                }
            })
            : null;
    }

    // Every five seconds of pictures: how many were shown and what each stage took.
    private void Count(IViewPath way)
    {
        var now = Environment.TickCount64;
        if (logged == 0)
        {
            logged = now;
        }

        counted++;
        decodeMs += way.DecodeMs;
        convertMs += way.ConvertMs;
        presentMs += way.OnCard ? way.PresentMs : window!.TakePaintMs();
        if (now - logged >= LogMs)
        {
            Log.Write($"Phone picture {width}x{height} by the {(way.OnCard ? "graphics card" : "processor")}: "
                + $"{counted * 1000.0 / (now - logged):F1} pictures a second, decode {decodeMs / counted:F1} ms, "
                + $"convert {convertMs / counted:F1} ms, present {presentMs / counted:F1} ms, "
                + $"told {told} a second, delay {(delay == ushort.MaxValue ? "unknown" : $"{delay} ms")}");
            (logged, counted, decodeMs, convertMs, presentMs) = (now, 0, 0, 0, 0);
        }
    }

    private void Refuse()
    {
        left = Strings.Window_NoDecoder;
        throw new InvalidDataException("This laptop cannot show the phone's picture");
    }
}
