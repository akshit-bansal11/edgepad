using System.Buffers.Binary;
using System.Diagnostics;
using System.Runtime.InteropServices;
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
    Action stoppedByOwner,
    Func<bool> stopped,
    Func<bool> replaced,
    Action close,
    Action<bool> asking,
    CancellationToken ended)
{
    private const int Fps = 30;
    private const int BlockedPollMs = 100;
    private const int AliveMs = 1000;
    private const int BarWaitMs = 5000;
    private const int LoggedFrames = 100;
    private const int FrameHeader = 7;
    private const int UnknownDelay = ushort.MaxValue;

    private readonly SendWindow window = new();
    private readonly SendWatch sends = new();

    // A send this long with the view no longer allowed is not waited for.
    private const long HeldMs = 500;
    private volatile bool keyAsked;
    private volatile bool readerDone;
    private volatile int delay = UnknownDelay;
    private int maxWidth;
    private int maxHeight;

    private bool Over => readerDone || ended.IsCancellationRequested;

    public void Run()
    {
        var (type, payload) = MediaWire.Read(frames.Input, fromSink: true);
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
                (type, payload) = MediaWire.Read(frames.Input, fromSink: true);
                if (type == MediaType.Ack)
                {
                    if (window.Ack(BinaryPrimitives.ReadUInt32LittleEndian(payload), Environment.TickCount64, out var milliseconds))
                    {
                        delay = Math.Min(milliseconds, UnknownDelay - 1);
                    }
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
        var shown = new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously);
        ViewingBar? bar = null;
        ui.Post(
            _ =>
            {
                try
                {
                    bar = new ViewingBar(phone, stoppedByOwner, cross: true);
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
                && (Over || bar is not { } up || Screen.PrimaryScreen is not { } main
                    || !MayLeave(up, new CapturedScreen(main.DeviceName, main.Bounds), DesktopGate.Now()))))
            {
                close();
            }
        }

        using var watch = new System.Threading.Timer(_ => Look(), null, SendWatch.Every, SendWatch.Every);
        try
        {
            // Touch and keys are refused in the states a picture is, asked as each arrives.
            if (platform is not null)
            {
                platform.Held = () => DesktopGate.Now() != LockState.Open;
            }

            if (shown.Task.Wait(BarWaitMs, ended))
            {
                // Named only once the card is up, and until this thread is done: the end cannot overtake the beginning.
                using var live = LiveViews.Shared.Begin(phone, stoppedByOwner);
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
            }

            // Posted after the one that shows it, so the bar exists by the time this runs.
            ui.Post(_ => bar?.Dismiss(), null);

            // Ends the reader too.
            close();
        }
    }

    private void Stream(ViewingBar bar)
    {
        ScreenCapture? capture = null;
        H264Encoder? encoder = null;
        CapturedScreen? screen = null;
        var pixels = Array.Empty<byte>();
        var nv12 = Array.Empty<byte>();
        var size = (W: 0, H: 0);
        var (stride, width, height) = (0, 0, 0);
        long arrivedAt = 0, fedStamp = 0, nextAlive = 0;
        var bitrate = SendWindow.StartBitrate;
        bool waiting = false, again = false, wantKey = false, blocked = false, live = false;
        var reason = "";
        var told = LockState.Open;
        double copyMs = 0, convertMs = 0, encodeMs = 0;
        var timed = 0;
        var pacer = new FramePacer(1000.0 / Fps);
        var clock = Stopwatch.StartNew();

        // The capture, the encoder and every picture go together: nothing of what was on screen is kept.
        void Drop()
        {
            capture?.Dispose();
            capture = null;
            encoder?.Dispose();
            encoder = null;
            pixels = [];
            (width, height, waiting, again, live) = (0, 0, false, false, false);
            platform?.EndView();
        }

        void Deliver(byte[] unit, long stamp)
        {
            if (unit.Length > MediaWire.MaxLength - FrameHeader || !MayLeave(bar, screen, DesktopGate.Now()))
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

            SendFrame(window.Sent(stamp), unit);
            if (++timed == LoggedFrames)
            {
                Log.Write($"Screen stream {size.W}x{size.H}, {LoggedFrames} frames: copy {copyMs / timed:F1} ms, convert {convertMs / timed:F1} ms, encode {encodeMs / timed:F1} ms on average");
                (copyMs, convertMs, encodeMs, timed) = (0, 0, 0, 0);
            }
        }

        try
        {
            while (!Over)
            {
                var now = Environment.TickCount64;
                if (stopped())
                {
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
                    ui.Post(_ => bar.Raise(), null);
                    SendRecord(MediaType.Alive, []);
                }

                var monitor = Screen.PrimaryScreen;
                CapturedScreen? current = monitor is null ? null : new CapturedScreen(monitor.DeviceName, monitor.Bounds);
                if (current != screen)
                {
                    Drop();
                    screen = current;
                    if (current is { } moved)
                    {
                        ui.Post(_ => bar.Place(moved.Bounds), null);
                    }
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
                if (!MayLeave(bar, screen, state))
                {
                    var why = WhyBlocked(state, bar, screen);
                    if (why != reason)
                    {
                        reason = why;
                        Log.Write($"The screen view is blocked: {why}");
                    }

                    if (!blocked)
                    {
                        blocked = true;
                        SendState(MediaCode.Blocked);
                        Drop();
                    }

                    Thread.Sleep(BlockedPollMs);
                    continue;
                }

                blocked = false;
                reason = "";
                if ((capture ??= ScreenCapture.TryStart(monitor!)) is not { } source)
                {
                    SendState(MediaCode.Failed);
                    return;
                }

                if (source.Poll())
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

                var next = window.NextBitrate(now);
                if (next != bitrate)
                {
                    bitrate = next;
                    encoder?.SetBitrate(bitrate);
                }

                // An output that came after its call returned: the last change of a screen that then stands still.
                if (window.CanSend && encoder?.Collect() is { } late)
                {
                    again = false;
                    Deliver(late, fedStamp);
                }

                var at = clock.Elapsed.TotalMilliseconds;
                if (!(waiting || ((again || wantKey) && width > 0)) || !window.CanSend || !pacer.Due(at))
                {
                    Thread.Sleep(4);
                    continue;
                }

                // A picture sent again is as old as this sending of it, not as the change that made it.
                var stamp = now;
                if (waiting)
                {
                    waiting = false;
                    var copy = Stopwatch.StartNew();
                    if (source.TryCopy(out var copied, out var copiedStride, out var copiedWidth, out var copiedHeight))
                    {
                        (pixels, stride, width, height, stamp) = (copied, copiedStride, copiedWidth, copiedHeight, arrivedAt);
                        copyMs += copy.Elapsed.TotalMilliseconds;
                    }
                }

                if (width == 0)
                {
                    continue;
                }

                var fit = FrameFit.Fit(width, height, maxWidth, maxHeight);
                if (encoder is null || fit != size)
                {
                    encoder?.Dispose();
                    size = fit;
                    encoder = H264Encoder.TryCreate(size.W, size.H, Fps, bitrate);
                    if (encoder is null)
                    {
                        SendState(MediaCode.NoEncoder);
                        return;
                    }

                    nv12 = new byte[size.W * size.H * 3 / 2];
                    var config = new byte[5];
                    BinaryPrimitives.WriteUInt16LittleEndian(config, (ushort)size.W);
                    BinaryPrimitives.WriteUInt16LittleEndian(config.AsSpan(2), (ushort)size.H);
                    config[4] = Fps;
                    SendRecord(MediaType.Config, config);
                    wantKey = true;
                }

                pacer.Took(at);
                var work = Stopwatch.StartNew();
                Nv12.FromBgra(pixels, stride, width, height, nv12, size.W, size.H);
                convertMs += work.Elapsed.TotalMilliseconds;
                work.Restart();
                fedStamp = stamp;
                var unit = encoder.Encode(nv12, now * TimeSpan.TicksPerMillisecond, wantKey);
                encodeMs += work.Elapsed.TotalMilliseconds;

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
            Drop();
            if (told == LockState.Asking)
            {
                asking(false);
            }
        }
    }

    // For the log: the lock and the bar, never what is on the screen or a device name.
    private static string WhyBlocked(LockState state, ViewingBar bar, CapturedScreen? screen) =>
        $"desktop {state}, monitor {screen is not null}, "
        + $"bar {(screen is { } shown ? ViewingBar.Probe(bar.Window, shown.Bounds) : default)}";

    private bool MayLeave(ViewingBar bar, CapturedScreen? screen, LockState state) => ViewGate.MayLeave(
        stopped(),
        replaced(),
        state,
        screen,
        screen is { } shown && ViewingBar.Probe(bar.Window, shown.Bounds).Shown);

    private void SendFrame(uint sequence, byte[] unit)
    {
        var payload = new byte[FrameHeader + unit.Length];
        BinaryPrimitives.WriteUInt32LittleEndian(payload, sequence);
        payload[4] = H264Encoder.HasNal(unit, 5) ? (byte)1 : (byte)0;
        BinaryPrimitives.WriteUInt16LittleEndian(payload.AsSpan(5), (ushort)delay);
        unit.CopyTo(payload, FrameHeader);
        SendRecord(MediaType.Frame, payload);
    }

    private void SendRecord(MediaType type, byte[] payload) => sends.Send(frames, MediaWire.Encode(type, payload));

    private void SendState(MediaCode code) => SendRecord(MediaType.State, [(byte)code]);

    private void TrySendState(MediaCode code)
    {
        try
        {
            SendState(code);
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or COMException or OperationCanceledException)
        {
            Log.Write($"The screen stream's socket was already closed: {e.Message}");
        }
    }
}
