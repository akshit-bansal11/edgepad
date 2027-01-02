using System.Buffers.Binary;
using System.Diagnostics;
using System.Globalization;
using System.Runtime.InteropServices;
using Edgepad.Controls;
using Edgepad.Dispatch;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Ui;

namespace Edgepad.Streaming;

/// <summary>
/// One phone watching the primary screen over its media socket. <see cref="Run"/> reads the phone's records on the
/// caller's thread while a second thread captures, encodes and sends; only those two touch the socket. Nothing is
/// captured until the bar saying who is watching is on screen, nor while Windows is locked or asking for consent.
/// </summary>
internal sealed partial class ScreenStreamer(
    FrameStream frames,
    string phone,
    SynchronizationContext ui,
    WindowsPlatform? platform,
    Func<bool> switchedOff,
    Func<bool> replaced,
    Action close,
    Action<bool> asking,
    CancellationToken ended)
{
    private const int BlockedPollMs = 100;
    // How often the lock, the bar and the monitor are looked at; every picture that leaves is asked about besides.
    private const int LookMs = 15;
    private const int IdleMs = 4;

    // One picture gets only its share of a second's bits, which leaves the text of a screen that then stands still blurry: sent again, it sharpens.
    private const int SharpenTimes = 12;

    private const int LogMs = 5000;
    private const int AliveMs = 1000;
    private const int BarWaitMs = 5000;
    // How long a phone told that the driver is missing has to close by itself.
    private const int NoDriverWaitMs = 3000;

    private const int FrameHeader = 7;
    private static readonly System.Text.CompositeFormat OnPhone = System.Text.CompositeFormat.Parse(Strings.Viewing_SecondScreen);
    private const int UnknownDelay = ushort.MaxValue;

    private readonly SendWindow window = new();
    private readonly SendWatch sends = new();
    private readonly RateControl rate = new();
    // The outbox's Add, set by the sending thread, which owns the outbox.
    private Action<byte[], Func<bool>?>? post;
    private Action<byte[], Func<bool>>? postAudio;
    private Action? clearAudio;

    // Sound: asked for by the reading thread; all else is the sending thread's.
    private const int SoundRetryMs = 1000;
    private volatile bool soundAsked;
    private bool soundSaid;
    private string? soundBroken;
    private long soundRetry;

    // A send this long with the view no longer allowed is not waited for.
    private const long HeldMs = 500;
    private volatile bool keyAsked;

    // The owner pressed Stop on this view. It ends this one only: the next one the phone asks for is served.
    private volatile bool stopAsked;

    private void Stop() => stopAsked = true;

    // Stop, or the owner's switch: either ends the view.
    private bool Stopped => stopAsked || switchedOff();
    private volatile bool readerDone;
    private volatile int delay = UnknownDelay;
    private int maxWidth;
    private int maxHeight;

    private bool Over => readerDone || ended.IsCancellationRequested;

    public void Run()
    {
        var (type, payload) = MediaWire.Read(frames.Input, fromSink: true, secondScreen: Second is not null);
        if (type != MediaType.Request)
        {
            throw new InvalidDataException("A viewer's first record is not REQUEST");
        }

        (maxWidth, maxHeight) = FrameFit.ParseRequest(payload);

        var sender = new Thread(Send) { IsBackground = true, Name = "edgepad-screen" };
        sender.SetApartmentState(ApartmentState.MTA);
        sender.Start();
        try
        {
            while (true)
            {
                (type, payload) = MediaWire.Read(frames.Input, fromSink: true, secondScreen: Second is not null);
                if (type == MediaType.Ack)
                {
                    if (window.Ack(BinaryPrimitives.ReadUInt32LittleEndian(payload), Environment.TickCount64, out var milliseconds, out var roundTrip))
                    {
                        delay = Math.Min(milliseconds, UnknownDelay - 1);
                        rate.Acked(roundTrip);
                    }
                }
                else if (type == MediaType.Rate)
                {
                    rate.Ask(payload[0], payload[1] != 0);
                    askedRate = payload[0];
                    rated.TrySetResult();
                }
                else if (type == MediaType.Alive)
                {
                    view?.Alive();
                }
                else if (type == MediaType.Mode)
                {
                    // Without the driver there is nothing to choose.
                    leaving = payload[0] == (byte)SecondScreenMode.LaptopOnly;
                    _ = view?.Choose((SecondScreenMode)payload[0]);
                }
                else if (type == MediaType.Sound)
                {
                    soundAsked = payload[0] == 1;
                }
                else if (type == MediaType.Keyframe)
                {
                    keyAsked = true;
                }
                else
                {
                    throw new InvalidDataException("A viewer sent a second REQUEST or a STATE");
                }
            }
        }
        finally
        {
            readerDone = true;
            sender.Join(TimeSpan.FromSeconds(1));
        }
    }

    private void Send()
    {
        if (switchedOff())
        {
            SayAndClose(MediaType.State, [(byte)MediaCode.Stopped]);
            return;
        }

        if (Second is not null)
        {
            try
            {
                StartSecond(ended);
            }
            catch (OperationCanceledException)
            {
                close();
                return;
            }

            // Nothing is shared without the driver: no bar, no picture, only the word that it is missing.
            if (view is null)
            {
                SayAndClose(MediaType.Mode, [(byte)SecondScreenMode.LaptopOnly, MediaWire.ModeNoDriver]);
                return;
            }
        }

        var shown = new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously);
        ViewingBar? bar = null;
        ui.Post(
            _ =>
            {
                try
                {
                    var says = Second is null ? null : string.Format(CultureInfo.CurrentCulture, OnPhone, phone);
                    bar = new ViewingBar(phone, Stop, cross: true, says: says);
                    bar.Show();
                    shown.SetResult();
                }
                catch (Exception e)
                {
                    // Handed to the sending thread, which ends the view: nothing is shown without the bar.
                    shown.SetException(e);
                }
            },
            null);

        // The loop asks nothing while a send of its own blocks, and the capture is its thread's alone: closing the socket
        // fails the send, and the capture ends there and then.
        void Look()
        {
            var stalled = sends.StalledMs;
            if (stalled > SendWatch.LimitMs || (stalled > HeldMs
                && (Over || bar is not { } up || Shown() is not { } main
                    || !MayLeave(up, new CapturedScreen(main.DeviceName, main.Bounds), DesktopGate.Now()))))
            {
                close();
            }
        }

        using var watch = new ViewWatch(Look, close);
        ScreenOutbox? outbox = null;
        try
        {
            outbox = new ScreenOutbox(frames, sends, close);
            post = outbox.Add;
            (postAudio, clearAudio) = (outbox.AddAudio, outbox.ClearAudio);
            // Touch and keys are refused in the states a picture is, asked as each arrives.
            if (platform is not null)
            {
                platform.Held = () => DesktopGate.Now() != LockState.Open;

                // The second screen with nothing of it shown: a touch would land wherever the laptop's pointer is.
                platform.Unaimed = Second is null ? null : () => platform.ViewedScreen is null;
            }

            if (shown.Task.Wait(BarWaitMs, ended))
            {
                // Named only once the card is up, and until this thread is done: the end cannot overtake the beginning.
                using var live = LiveViews.Shared.Begin(phone, Stop);
                Stream(bar!);
            }
            else
            {
                Log.Write("The viewing bar did not show; nothing is sent");
                TrySendState(MediaCode.Failed);
            }
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException)
        {
            // The viewer left while a record was on its way; the session says that the view ended.
        }
        catch (OperationCanceledException)
        {
            // The session ended while the bar was on its way.
        }
        catch (Exception e)
        {
            // A thread of its own: anything that escaped would end the app.
            Log.Write($"The screen stream to a phone failed: {e}");
            TrySendState(MediaCode.Failed);
        }
        finally
        {
            platform?.EndView();

            // A view that replaced this one has set its own.
            if (platform is not null && !replaced())
            {
                platform.Held = null;
                platform.Unaimed = null;
            }

            EndSecond(replaced(), Stopped);

            // Posted after the one that shows it, so the bar exists by the time this runs.
            ui.Post(_ => bar?.Dismiss(), null);

            // What is queued goes first, then the close ends the reader too.
            outbox?.Dispose();
            close();
        }
    }

    private void Stream(ViewingBar bar)
    {
        FallbackPath? path = null;
        var trial = GraphicsTrial.For("screen-graphics");
        CapturedScreen? screen = null;
        Screen? monitor = null;
        Rectangle? barOn = null;
        var size = (W: 0, H: 0);
        var (fps, screenFps, pacedFps, bitrate) = (0, 0, 0, 0);
        long arrivedAt = 0, fedStamp = 0, nextAlive = 0, nextLook = 0, logAt = 0;
        bool waiting = false, again = false, wantKey = false, blocked = false, live = false, configured = false;
        var sharpen = 0;
        var reason = "";
        var told = LockState.Open;
        double copyMs = 0, convertMs = 0, encodeMs = 0, missAt = 0;
        var (pictures, fed) = (0, 0);
        var pacer = new FramePacer(1000.0 / RateControl.StartFps);
        var clock = Stopwatch.StartNew();
        using var pause = new PreciseWait();

        LaptopSound? sound = null;

        // Every time round: captures while the phone asks for it, and makes nothing while it does not.
        void Sound(long now)
        {
            if (!soundAsked || !configured || !soundSaid)
            {
                StopSound();
                return;
            }

            if (sound is not null && (!sound.Stale || now < soundRetry))
            {
                return;
            }

            soundRetry = now + SoundRetryMs;
            var started = sound is null ? (sound = LaptopSound.TryStart(SendAudio)) is not null : sound.Restart();
            if (!started)
            {
                soundBroken = LaptopQuiet.Shared.Output();
                StopSound();
                AnnounceSound(again: false);
            }
        }

        void StopSound()
        {
            sound?.Dispose();
            sound = null;
            clearAudio?.Invoke();
        }

        // The capture, the encoder and every picture go together: nothing of what was on screen is kept.
        void Drop()
        {
            path?.Dispose();
            path = null;
            (waiting, again, live, sharpen) = (false, false, false, 0);
            platform?.EndView();
        }

        void Deliver(byte[] unit, long stamp)
        {
            var from = screen;
            if (unit.Length > MediaWire.MaxLength - FrameHeader || !MayLeave(bar, from, DesktopGate.Now()))
            {
                // The viewer misses this one, so the next it gets must stand alone.
                wantKey = true;
                return;
            }

            if (!live)
            {
                SendState(MediaCode.Live);
                live = true;
            }

            SendFrame(window.Sent(stamp, Environment.TickCount64), unit, () => MayLeave(bar, from, DesktopGate.Now()));
            rate.Sent();
            pictures++;
        }

        try
        {
            while (!Over)
            {
                var now = Environment.TickCount64;
                if (Stopped)
                {
                    TrySendState(MediaCode.Stopped);
                    return;
                }

                if (replaced() || SecondOver)
                {
                    // Not for an end by silence, sleep or the owner: only when it could not be set up.
                    if (view?.Failure is not null)
                    {
                        TrySendState(MediaCode.Failed);
                    }

                    return;
                }

                // Before anything of a new mode: the phone uncovers its picture by it.
                if (TellMode(configured) && path is not null)
                {
                    // The buttons come up and nothing is aimed at until a picture of the new mode has left.
                    Drop();
                }

                if (now >= nextAlive)
                {
                    nextAlive = now + AliveMs;
                    ui.Post(_ => bar.Raise(), null);
                    SendRecord(MediaType.Alive, []);
                    if (configured)
                    {
                        AnnounceSound(again: false);
                    }
                }

                if (now >= nextLook)
                {
                    nextLook = now + LookMs;
                    monitor = Shown();
                    CapturedScreen? current = monitor is null ? null : new CapturedScreen(monitor.DeviceName, monitor.Bounds);
                    if (current != screen)
                    {
                        Drop();
                        screen = current;
                        if (current is { } moved)
                        {
                            screenFps = DisplayModes.RateOf(moved.Device);
                        }
                    }

                    // The bar goes where the picture comes from; the second screen's on the laptop's, or the phone's while it is alone.
                    var home = Second is null ? screen?.Bounds : Screen.PrimaryScreen?.Bounds;
                    if (home is { } place && home != barOn)
                    {
                        barOn = home;
                        ui.Post(_ => bar.Place(place), null);
                    }

                    var state = DesktopGate.Now();
                    if ((state == LockState.Asking) != (told == LockState.Asking))
                    {
                        asking(state == LockState.Asking);
                    }

                    // Locked to asking and back is news of its own, so the phone is told again.
                    if (state != told && blocked)
                    {
                        blocked = false;
                    }

                    told = state;
                    if (Second is not null && state == LockState.Open && (screen is not { } here || !Here(here)))
                    {
                        // Laptop only, or the monitor is still on its way: nothing to send, and nothing is wrong.
                        StopSound();
                        if (path is not null)
                        {
                            Drop();
                        }

                        nextLook = 0;
                        Thread.Sleep(BlockedPollMs);
                        continue;
                    }

                    if (!MayLeave(bar, screen, state))
                    {
                        var why = WhyBlocked(state, bar, screen);
                        if (why != reason)
                        {
                            reason = why;
                            Log.Write($"The screen view is blocked: {why}");
                        }

                        // Nothing is heard of a screen that may not be seen.
                        StopSound();
                        if (!blocked)
                        {
                            blocked = true;
                            SendState(MediaCode.Blocked);
                            Drop();
                        }

                        nextLook = 0;
                        Thread.Sleep(BlockedPollMs);
                        continue;
                    }

                    blocked = false;
                    reason = "";
                }

                Sound(now);

                if (path is null)
                {
                    var shown = monitor!;
                    path = FallbackPath.Start(() => GraphicsPath.TryStart(shown), () => ProcessorPath.TryStart(shown), trial);
                    if (path is null)
                    {
                        SendState(MediaCode.Failed);
                        return;
                    }
                }

                if (path.Poll())
                {
                    (waiting, arrivedAt) = (true, now);
                }

                // Every time round, so a view that replaced this one and ended it cannot leave touch with nowhere to go.
                if (live && platform is not null)
                {
                    platform.ViewedScreen = screen?.Bounds;
                }

                if (keyAsked)
                {
                    keyAsked = false;
                    wantKey = true;
                }

                rate.Bound(screenFps, path.MaxFps);
                rate.Tick(now);
                window.Limit = rate.InFlight;
                if (rate.Bitrate != bitrate)
                {
                    bitrate = rate.Bitrate;
                    path.SetBitrate(bitrate);
                }

                if (now >= logAt)
                {
                    if (pictures > 0)
                    {
                        var made = Math.Max(1, fed);
                        Log.Write($"Screen stream {size.W}x{size.H} by the {(path.OnCard ? "graphics card" : "processor")}: "
                            + $"{pictures * 1000.0 / LogMs:F1} pictures a second, step {fps}, {bitrate / 1e6:F1} Mbit/s, round trip {rate.RoundTripMs} ms, "
                            + $"copy {copyMs / made:F1} ms, convert {convertMs / made:F1} ms, encode {encodeMs / made:F1} ms");
                    }

                    logAt = now + LogMs;
                    (copyMs, convertMs, encodeMs, pictures, fed) = (0, 0, 0, 0, 0);
                }

                // An output that came after its call returned: the last change of a screen that then stands still.
                if (window.CanSend && path.Collect() is { } late)
                {
                    again = false;
                    Deliver(late, fedStamp);
                }

                if (rate.Fps != pacedFps)
                {
                    pacedFps = rate.Fps;
                    pacer = new FramePacer(1000.0 / pacedFps);
                }

                var at = clock.Elapsed.TotalMilliseconds;
                if (!(waiting || ((again || wantKey || sharpen > 0) && path.Source.W > 0)))
                {
                    pause.Sleep(IdleMs);
                    continue;
                }

                if (!pacer.Due(at) || !window.CanSend)
                {
                    // Once for each picture that was due; the newest waits for room and is not queued.
                    if ((waiting || again || wantKey) && pacer.Due(at) && at >= missAt)
                    {
                        missAt = at + (1000.0 / pacedFps);
                        rate.Missed();
                    }

                    pause.Sleep(1);
                    continue;
                }

                // A picture sent again is as old as this sending of it, not as the change that made it.
                var stamp = now;
                var work = Stopwatch.StartNew();
                if (waiting)
                {
                    waiting = false;
                    if (path.Take())
                    {
                        stamp = arrivedAt;
                        sharpen = SharpenTimes;
                    }
                }
                else if (sharpen > 0)
                {
                    sharpen--;
                }

                var copied = work.Elapsed.TotalMilliseconds;
                var (width, height) = path.Source;
                if (width == 0)
                {
                    continue;
                }

                var fit = Second is null
                    ? FrameFit.Fit(width, height, maxWidth, maxHeight)
                    : FrameFit.FitEither(width, height, maxWidth, maxHeight);
                if (!path.Ready || fit != size || pacedFps != fps)
                {
                    (size, fps) = (fit, pacedFps);
                    if (!path.Open(size.W, size.H, fps, bitrate))
                    {
                        SendState(MediaCode.NoEncoder);
                        return;
                    }

                    if (!path.Ready)
                    {
                        continue;
                    }

                    var config = new byte[5];
                    BinaryPrimitives.WriteUInt16LittleEndian(config, (ushort)size.W);
                    BinaryPrimitives.WriteUInt16LittleEndian(config.AsSpan(2), (ushort)size.H);
                    config[4] = (byte)Math.Min(fps, RateControl.MaxFps);
                    SendRecord(MediaType.Config, config);
                    configured = true;
                    AnnounceSound(again: true);
                    toldMode = null;
                    _ = TellMode(configured);
                    wantKey = true;
                    // Making the encoder is not the picture's work.
                    work.Restart();
                    copied = 0;
                }

                pacer.Took(at);
                fedStamp = stamp;
                var before = work.Elapsed.TotalMilliseconds;
                var unit = path.Encode(now * TimeSpan.TicksPerMillisecond, wantKey);
                var total = work.Elapsed.TotalMilliseconds;
                if (path.Ready)
                {
                    rate.Worked(total);
                    copyMs += copied;
                    convertMs += path.ConvertMs;
                    encodeMs += total - before - path.ConvertMs;
                    fed++;
                }

                // The encoder remembers an asked key frame; a picture it gave nothing for stays to be fed again.
                wantKey = false;
                again = unit is null;
                if (unit is not null)
                {
                    Deliver(unit, stamp);
                }
            }
        }
        finally
        {
            StopSound();
            Drop();
            if (told == LockState.Asking)
            {
                asking(false);
            }
        }
    }

    // SOUND: whether this laptop's can be asked for. None is, and the phone asks anew, once it cannot.
    private void AnnounceSound(bool again)
    {
        var output = LaptopQuiet.Shared.Output();
        var can = output is not null && output != soundBroken;
        if (!can)
        {
            soundAsked = false;
        }

        if (again || can != soundSaid)
        {
            soundSaid = can;
            SendRecord(MediaType.Sound, [can ? (byte)1 : (byte)0]);
        }
    }

    // On the capture's thread. Asked again as each record leaves: a lock between two looks sends nothing.
    private void SendAudio(byte[] pcm) => postAudio?.Invoke(
        MediaWire.Encode(MediaType.Audio, pcm),
        () => soundAsked && !Stopped && !replaced() && DesktopGate.Now() == LockState.Open);

    // For the log: the lock and the bar, never what is on the screen or a device name.
    private string WhyBlocked(LockState state, ViewingBar bar, CapturedScreen? screen) =>
        $"desktop {state}, monitor {screen is not null}, "
        + $"bar {screen is { } shown && BarShown(bar, shown)}";

    private bool MayLeave(ViewingBar bar, CapturedScreen? screen, LockState state) => ViewGate.MayLeave(
        Stopped,
        replaced(),
        state,
        screen,
        screen is { } shown && Here(shown) && BarShown(bar, shown));

    private void SendFrame(uint sequence, byte[] unit, Func<bool> mayLeave)
    {
        var payload = new byte[FrameHeader + unit.Length];
        BinaryPrimitives.WriteUInt32LittleEndian(payload, sequence);
        payload[4] = H264Encoder.HasNal(unit, 5) ? (byte)1 : (byte)0;
        BinaryPrimitives.WriteUInt16LittleEndian(payload.AsSpan(5), (ushort)delay);
        unit.CopyTo(payload, FrameHeader);
        SendRecord(MediaType.Frame, payload, () =>
        {
            if (mayLeave())
            {
                return true;
            }

            // The viewer misses this one: its place is free again, and the next it gets must stand alone.
            window.Ack(sequence, Environment.TickCount64, out _);
            keyAsked = true;
            return false;
        });
    }

    private void SendRecord(MediaType type, byte[] payload, Func<bool>? mayLeave = null) => post?.Invoke(MediaWire.Encode(type, payload), mayLeave);

    private void SendState(MediaCode code) => SendRecord(MediaType.State, [(byte)code]);

    private void TrySendState(MediaCode code)
    {
        try
        {
            SendState(code);
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or COMException or OperationCanceledException or InvalidOperationException)
        {
            Log.Write($"The screen stream's socket was already closed: {e.Message}");
        }
    }
}
