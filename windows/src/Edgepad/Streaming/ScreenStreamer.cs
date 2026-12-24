using System.Buffers.Binary;
using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Text;
using Edgepad.Dispatch;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Ui;
using Microsoft.Win32;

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
    CancellationToken ended)
{
    private const int Fps = 30;
    private const int BlockedPollMs = 100;
    private const int AliveMs = 1000;
    private const int BarWaitMs = 5000;
    private const int LoggedFrames = 100;
    private const int FrameHeader = 7;
    private const int UnknownDelay = ushort.MaxValue;
    private const int MinAsked = 160;
    private const int MaxAsked = 4096;
    private const uint DesktopReadSwitch = 0x0101; // DESKTOP_READOBJECTS, DESKTOP_SWITCHDESKTOP
    private const int UserObjectName = 2; // UOI_NAME

    private readonly SendWindow window = new();
    private volatile bool keyAsked;
    private volatile bool sessionLocked;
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

        (maxWidth, maxHeight) = ParseRequest(payload);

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

    /// <summary>The viewer's largest picture from its REQUEST; a side outside 160..4096 closes the socket.</summary>
    internal static (int W, int H) ParseRequest(ReadOnlySpan<byte> payload)
    {
        var width = BinaryPrimitives.ReadUInt16LittleEndian(payload);
        var height = BinaryPrimitives.ReadUInt16LittleEndian(payload[2..]);
        if (width is < MinAsked or > MaxAsked || height is < MinAsked or > MaxAsked)
        {
            throw new InvalidDataException($"A viewer asked for {width}x{height}");
        }

        return (width, height);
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
                    bar = new ViewingBar(phone, stoppedByOwner);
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
        SystemEvents.SessionSwitch += OnSwitch;
        try
        {
            if (shown.Task.Wait(BarWaitMs, ended))
            {
                Stream(bar!);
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
            SystemEvents.SessionSwitch -= OnSwitch;
            platform?.EndView();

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
            if (unit.Length > MediaWire.MaxLength - FrameHeader || !MayLeave(bar, screen))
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

                if (!MayLeave(bar, screen))
                {
                    var why = WhyBlocked(bar, screen);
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
        }
    }

    // For the log: the lock and the bar, never what is on the screen or a device name.
    private string WhyBlocked(ViewingBar bar, CapturedScreen? screen) =>
        $"session locked {sessionLocked}, input desktop is the user's {OnDefaultDesktop()}, monitor {screen is not null}, "
        + $"bar {(screen is { } shown ? ViewingBar.Probe(bar.Window, shown.Bounds) : default)}";

    private bool MayLeave(ViewingBar bar, CapturedScreen? screen) => ViewGate.MayLeave(
        stopped(),
        replaced(),
        sessionLocked || !OnDefaultDesktop(),
        screen,
        screen is { } shown ? ViewingBar.Probe(bar.Window, shown.Bounds) : default);

    private void SendFrame(uint sequence, byte[] unit)
    {
        var payload = new byte[FrameHeader + unit.Length];
        BinaryPrimitives.WriteUInt32LittleEndian(payload, sequence);
        payload[4] = H264Encoder.HasNal(unit, 5) ? (byte)1 : (byte)0;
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
        catch (Exception e) when (e is IOException or ObjectDisposedException or COMException or OperationCanceledException)
        {
            Log.Write($"The screen stream's socket was already closed: {e.Message}");
        }
    }

    private void OnSwitch(object? sender, SessionSwitchEventArgs e)
    {
        if (e.Reason == SessionSwitchReason.SessionLock)
        {
            sessionLocked = true;
        }
        else if (e.Reason == SessionSwitchReason.SessionUnlock)
        {
            sessionLocked = false;
        }
    }

    // UAC's secure desktop never reaches SessionSwitch; only asking sees it. The input desktop must be the user's own.
    private static bool OnDefaultDesktop()
    {
        var desktop = OpenInputDesktop(0, false, DesktopReadSwitch);
        if (desktop == 0)
        {
            return false;
        }

        var name = new byte[64];
        var read = GetUserObjectInformationW(desktop, UserObjectName, name, name.Length, out var needed);
        _ = CloseDesktop(desktop);
        return read && Encoding.Unicode.GetString(name, 0, Math.Clamp(needed, 0, name.Length)).TrimEnd('\0') == "Default";
    }

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial nint OpenInputDesktop(uint flags, [MarshalAs(UnmanagedType.Bool)] bool inherit, uint access);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool GetUserObjectInformationW(nint handle, int index, [Out] byte[] information, int length, out int needed);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool CloseDesktop(nint desktop);
}
