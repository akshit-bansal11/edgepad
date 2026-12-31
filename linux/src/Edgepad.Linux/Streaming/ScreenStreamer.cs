using System.Buffers.Binary;
using System.Drawing;
using Edgepad.Native;
using Edgepad.Net;
using Edgepad.Platform;
using Edgepad.Protocol;
using Edgepad.Ui;

namespace Edgepad.Streaming;

/// <summary>
/// One phone watching the primary screen over its media socket, by the rules of the Windows streamer.
/// <see cref="Run"/> reads the phone's records on the caller's thread while a second thread reads ffmpeg and sends; only
/// those two touch the socket. Nothing is captured until the bar saying who is watching is on screen, nor while the
/// screen is locked. ffmpeg cannot be asked for a key frame, another bit rate or another frame rate, so each starts it
/// again; the phone keeps its last picture meanwhile.
/// </summary>
internal sealed class ScreenStreamer(
    FrameStream frames,
    string phone,
    ScreenOffer offer,
    LinuxPlatform? platform,
    Func<bool> replaced,
    Action close,
    CancellationToken ended)
{
    private const int PollMs = 50;
    private const int BlockedPollMs = 100;

    // The owner pressed Stop on this view. It ends this one only: the next one the phone asks for is served.
    private volatile bool stopAsked;
    private const int AliveMs = 1000;
    private const int BarWaitMs = 5000;
    private const int MapWaitMs = 1000;
    private const int StallMs = 3000;
    private const int HoldMs = 200;
    private const int StopGraceMs = 1000;
    private const int MaxFailedStarts = 3;
    private const int RestartMs = 2000;
    private const int MaxBehindMs = 500;
    private const int LogMs = 5000;
    private const int FrameHeader = 7;
    private const int UnknownDelay = ushort.MaxValue;

    private readonly SendWindow window = new();
    private readonly RateControl rate = new();
    private readonly Lock childGate = new();
    private ChildStream? child;
    private bool ending;
    private volatile bool keyAsked;
    private volatile bool readerDone;
    private volatile int delay = UnknownDelay;
    private int maxWidth;
    private int maxHeight;

    private bool Over => readerDone || ended.IsCancellationRequested || Volatile.Read(ref ending);

    public void Run()
    {
        var (type, payload) = MediaWire.Read(frames.Input, fromSink: true);
        if (type != MediaType.Request)
        {
            throw new InvalidDataException("A viewer's first record is not REQUEST");
        }

        (maxWidth, maxHeight) = FrameFit.ParseRequest(payload);

        var sender = new Thread(Send) { IsBackground = true, Name = "edgepad-screen" };
        sender.Start();
        try
        {
            while (true)
            {
                (type, payload) = MediaWire.Read(frames.Input, fromSink: true);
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
                    rate.Ask(payload[0], payload[1] == 1);
                }
                else if (type == MediaType.Sound)
                {
                    // This laptop never offers its sound, so there is nothing to start or stop.
                }
                else if (type == MediaType.Keyframe)
                {
                    keyAsked = true;
                }
                else
                {
                    throw new InvalidDataException("A viewer sent a second REQUEST");
                }
            }
        }
        finally
        {
            readerDone = true;
            _ = sender.Join(TimeSpan.FromSeconds(1));
        }
    }

    /// <summary>Ends the view at once, from any thread: ffmpeg is gone when this returns.</summary>
    public void End()
    {
        lock (childGate)
        {
            Volatile.Write(ref ending, true);
            child?.Kill();
        }
    }

    // In the click itself; the sender says STATE 4, and a socket too stalled for that is closed.
    private void Stop()
    {
        stopAsked = true;
        _ = Task.Delay(StopGraceMs).ContinueWith(
            _ =>
            {
                End();
                close();
            },
            TaskScheduler.Default);
    }

    private void Send()
    {
        var bar = new ViewingBar(phone, Stop);

        // While this view is open, a locked screen takes no input from the phone either.
        platform?.BeginScreenView();
        try
        {
            if (bar.Show().Wait(BarWaitMs, ended))
            {
                AwaitMapped(bar);
                Stream(bar);
            }
            else
            {
                Log.Write("The viewing bar did not show; nothing is sent");
                TrySendState(MediaCode.Failed);
            }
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
            platform?.EndScreenView();
            bar.Dismiss();

            // Ends the reader too.
            close();
        }
    }

    private static Rectangle? PrimaryScreen() =>
        Annotator.PrimaryBounds is { } b ? new Rectangle(b.X, b.Y, b.Width, b.Height) : null;

    // The window manager maps the bar a moment after it is asked to; a view must not begin as blocked for that.
    private void AwaitMapped(ViewingBar bar)
    {
        var until = Environment.TickCount64 + MapWaitMs;
        while (!Over && Environment.TickCount64 < until && !(PrimaryScreen() is { } screen && bar.Probe(screen).Shown))
        {
            Thread.Sleep(PollMs);
        }
    }

    private void Stream(ViewingBar bar)
    {
        using var lockState = new ScreenLock();
        ChildStream? source = null;
        var units = new AccessUnits(MediaWire.MaxLength - FrameHeader);
        Rectangle? screen = null;
        var size = (W: 0, H: 0);
        var bitrate = SendWindow.StartBitrate;
        long nextAlive = 0, lastUnit = 0, lastStart = 0;
        var lag = new LagLimit();
        var running = new RunningRate();
        var clock = new CaptureClock(FfmpegTool.Fps);
        var configuredFps = 0;
        var screenHz = 0;
        var failedStarts = 0;
        long loggedAt = 0, behindMs = 0, heldMs = 0;
        var pictures = 0;
        bool blocked = false, live = false, delivered = false;

        bool MayLeave() => ViewGate.MayLeave(
            stopAsked,
            replaced(),
            lockState.Locked(),
            screen is { } bounds ? new CapturedScreen("primary", bounds) : null,
            screen is { } shown ? bar.Probe(shown) : default);

        // Another picture or another rate: only ffmpeg goes.
        void Restart()
        {
            lock (childGate)
            {
                source?.Dispose();
                source = child = null;
                delivered = false;
            }
        }

        // Nothing of the screen may show: the capture goes, and touch and held buttons with it.
        void Drop()
        {
            Restart();
            (live, size, lastStart) = (false, default, 0);
            platform?.EndView();
        }

        try
        {
            while (!Over)
            {
                var now = Environment.TickCount64;
                if (stopAsked)
                {
                    Drop();
                    TrySendState(MediaCode.Stopped);
                    return;
                }

                if (replaced())
                {
                    return;
                }

                if (now >= nextAlive)
                {
                    nextAlive = now + AliveMs;
                    bar.Raise();
                    // Unknown is taken as 60.
                    screenHz = X11.RefreshRate() is > 0 and var hz ? hz : RateControl.StartFps;
                    SendRecord(MediaType.Alive, []);
                }

                var current = PrimaryScreen();
                if (current != screen)
                {
                    Drop();
                    screen = current;
                    if (current is { } moved)
                    {
                        bar.Place(moved);
                    }
                }

                if (!MayLeave())
                {
                    if (!blocked)
                    {
                        blocked = true;
                        Log.Write("The screen view is blocked: locked, or the viewing bar is not on screen");
                        SendState(MediaCode.Blocked);
                        Drop();
                    }

                    Thread.Sleep(BlockedPollMs);
                    continue;
                }

                blocked = false;
                rate.Bound(screenHz, lag.Fps);
                rate.Tick(now);
                window.Limit = rate.InFlight;
                if (now - loggedAt >= LogMs)
                {
                    if (pictures > 0)
                    {
                        Log.Write($"Screen view: {pictures * 1000 / (now - loggedAt)} pictures a second, step {rate.Fps} (ffmpeg {running.Fps}), {bitrate / 1000} kbit/s, "
                            + $"round trip {rate.RoundTripMs} ms, capture and encode lag {behindMs / pictures} ms, wait for the window {heldMs / pictures} ms");
                    }

                    (loggedAt, pictures, behindMs, heldMs) = (now, 0, 0, 0);
                }

                // ffmpeg started again is a key frame and a new rate, so whatever the phone asks does it only this often.
                var mayRestart = now - lastStart >= RestartMs;

                // A higher rate waits for a start that happens anyway.
                var rateDue = running.Due(rate.Fps, now);
                if (source is not null && mayRestart && (rate.Bitrate < bitrate || rateDue))
                {
                    Restart();
                }

                // A capture that has sent nothing yet begins with a key frame anyway.
                if (keyAsked && (!delivered || mayRestart))
                {
                    keyAsked = false;
                    if (delivered)
                    {
                        Restart();
                    }
                }

                var bounds = screen!.Value;
                if (source is null)
                {
                    if (!window.CanSend || now - lastStart < RestartMs)
                    {
                        Thread.Sleep(PollMs);
                        continue;
                    }

                    var fit = FrameFit.Fit(bounds.Width, bounds.Height, maxWidth, maxHeight);
                    var fps = running.Start(rate.Fps, now);
                    if (fit != size || fps != configuredFps)
                    {
                        (size, configuredFps) = (fit, fps);
                        var config = new byte[5];
                        BinaryPrimitives.WriteUInt16LittleEndian(config, (ushort)size.W);
                        BinaryPrimitives.WriteUInt16LittleEndian(config.AsSpan(2), (ushort)size.H);
                        config[4] = (byte)fps;
                        SendRecord(MediaType.Config, config);
                    }

                    bitrate = rate.Bitrate;
                    var arguments = FfmpegTool.CaptureArguments(offer.Encoder!, Environment.GetEnvironmentVariable("DISPLAY")!, bounds, size, bitrate, fps);
                    lock (childGate)
                    {
                        if (ending)
                        {
                            return;
                        }

                        // setpriv has the kernel kill ffmpeg should this process die without doing it.
                        source = child = offer.Setpriv is { } setpriv
                            ? ChildStream.Start(setpriv, ["--pdeathsig", "KILL", "--", offer.Ffmpeg, .. arguments])
                            : ChildStream.Start(offer.Ffmpeg, arguments);
                    }

                    if (source is null)
                    {
                        SendState(MediaCode.Failed);
                        return;
                    }

                    units = new AccessUnits(MediaWire.MaxLength - FrameHeader);
                    lastUnit = lastStart = Environment.TickCount64;
                    clock = new CaptureClock(fps);
                }

                // Every time round, so a view that replaced this one and ended it cannot leave touch with nowhere to go.
                if (live)
                {
                    platform?.View(bounds);
                }

                foreach (var unit in units.Push(source.Read(TimeSpan.FromMilliseconds(PollMs))))
                {
                    var arrived = lastUnit = Environment.TickCount64;
                    var captured = clock.Captured(arrived);
                    failedStarts = 0;
                    if (!window.CanSend)
                    {
                        rate.Missed();
                    }

                    while (!window.CanSend && !Over && !stopAsked && Environment.TickCount64 - arrived < HoldMs)
                    {
                        Thread.Sleep(4);
                    }

                    // A unit left out breaks every later one up to a key frame: start again once there is room.
                    // Too far behind the screen (acknowledgements slow, ffmpeg held back): only a new start catches up.
                    var behind = arrived - captured > MaxBehindMs && arrived - lastStart >= RestartMs;
                    if (behind)
                    {
                        lag.RestartedForLag(arrived, running.Fps);
                        running.Forget();
                    }

                    if (behind || !window.CanSend || Over || !MayLeave())
                    {
                        Restart();
                        break;
                    }

                    if (!live)
                    {
                        SendState(MediaCode.Live);
                        live = true;
                    }

                    var leaving = Environment.TickCount64;
                    rate.Sent();
                    pictures++;
                    behindMs += arrived - captured;
                    heldMs += leaving - arrived;
                    SendFrame(window.Sent(captured, leaving), unit);
                    delivered = true;
                }

                if (source is null)
                {
                    continue;
                }

                if (Environment.TickCount64 - lastUnit >= StallMs)
                {
                    Log.Write("The screen encoder gave nothing for 3 s");
                    SendState(MediaCode.Failed);
                    return;
                }

                if (source.Ended)
                {
                    // A screen just changed ends the capture before this laptop has heard of its new size.
                    if (++failedStarts >= MaxFailedStarts)
                    {
                        Log.Write("The screen encoder keeps ending");
                        SendState(MediaCode.Failed);
                        return;
                    }

                    Restart();
                    Thread.Sleep(500);
                }
            }
        }
        finally
        {
            Drop();
        }
    }

    private void SendFrame(uint sequence, byte[] unit)
    {
        var payload = new byte[FrameHeader + unit.Length];
        BinaryPrimitives.WriteUInt32LittleEndian(payload, sequence);
        payload[4] = AccessUnits.IsKeyframe(unit) ? (byte)1 : (byte)0;
        BinaryPrimitives.WriteUInt16LittleEndian(payload.AsSpan(5), (ushort)delay);
        unit.CopyTo(payload, FrameHeader);
        SendRecord(MediaType.Frame, payload);
    }

    private void SendRecord(MediaType type, byte[] payload) => frames.SendRaw(MediaWire.Encode(type, payload));

    private void SendState(MediaCode code) => SendRecord(MediaType.State, [(byte)code]);

    private void TrySendState(MediaCode code)
    {
        try
        {
            SendState(code);
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or OperationCanceledException)
        {
            Log.Write($"The screen stream's socket was already closed: {e.Message}");
        }
    }
}
