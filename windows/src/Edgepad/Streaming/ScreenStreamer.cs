using System.Buffers.Binary;
using System.Diagnostics;
using System.Runtime.InteropServices;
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
    Action close,
    CancellationToken ended)
{
    private const int Fps = 30;
    private const int FrameGap = 1000 / Fps;
    private const int LockPollMs = 500;
    private const int AliveMs = 1000;
    private const int BarWaitMs = 5000;
    private const int LoggedFrames = 100;
    private const int FrameHeader = 7;
    private const int UnknownDelay = ushort.MaxValue;
    private const int MinAsked = 160;
    private const int MaxAsked = 4096;
    private const uint DesktopSwitchDesktop = 0x0100;

    private readonly SendWindow window = new();
    private volatile bool stopAsked;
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
                    throw new InvalidDataException("A viewer sent a second REQUEST");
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
                bar = new ViewingBar(phone, () => stopAsked = true);
                bar.Show();
                shown.SetResult();
            },
            null);
        SystemEvents.SessionSwitch += OnSwitch;
        try
        {
            if (shown.Task.Wait(BarWaitMs, ended))
            {
                Stream();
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
            Watched(null);

            // Posted after the one that shows it, so the bar exists by the time this runs.
            ui.Post(_ => bar?.Dismiss(), null);

            // Ends the reader too.
            close();
        }
    }

    private void Stream()
    {
        ScreenCapture? capture = null;
        H264Encoder? encoder = null;
        var held = Array.Empty<byte>();
        var nv12 = Array.Empty<byte>();
        var size = (W: 0, H: 0);
        var (heldWidth, heldHeight) = (0, 0);
        long capturedAt = 0, nextLockCheck = 0, nextAlive = 0, lastEncode = 0;
        var bitrate = SendWindow.StartBitrate;
        bool fresh = false, wantKey = false, blocked = false, live = false;
        double copyMs = 0, convertMs = 0, encodeMs = 0;
        var timed = 0;
        try
        {
            while (!Over)
            {
                var now = Environment.TickCount64;
                if (stopAsked)
                {
                    stoppedByOwner();
                    TrySendState(MediaCode.Stopped);
                    return;
                }

                if (now >= nextAlive)
                {
                    nextAlive = now + AliveMs;
                    SendRecord(MediaType.Alive, []);
                }

                if (now >= nextLockCheck)
                {
                    nextLockCheck = now + LockPollMs;
                    var locked = sessionLocked || !InputDesktopOpens();
                    if (locked && !blocked)
                    {
                        // The held picture and the capture go: nothing of the desktop behind the lock is kept or sent.
                        SendState(MediaCode.Blocked);
                        Watched(null);
                        capture?.Dispose();
                        capture = null;
                        held = [];
                        (heldWidth, heldHeight, fresh, live) = (0, 0, false, false);
                    }
                    else if (!locked && blocked)
                    {
                        wantKey = true;
                    }

                    blocked = locked;
                }

                if (blocked)
                {
                    Thread.Sleep(LockPollMs / 5);
                    continue;
                }

                var monitor = Screen.PrimaryScreen;
                capture ??= monitor is null ? null : ScreenCapture.TryStart(monitor);
                if (monitor is null || capture is null)
                {
                    SendState(MediaCode.Failed);
                    return;
                }

                var copy = Stopwatch.StartNew();
                if (capture.TryLatest(out var bgra, out var width, out var height))
                {
                    copyMs += copy.Elapsed.TotalMilliseconds;
                    var bytes = width * height * 4;
                    if (held.Length != bytes)
                    {
                        held = new byte[bytes];
                    }

                    Array.Copy(bgra, held, bytes);
                    (heldWidth, heldHeight, fresh, capturedAt) = (width, height, true, now);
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

                if (heldWidth == 0 || !(fresh || wantKey) || !window.CanSend || now - lastEncode < FrameGap)
                {
                    Thread.Sleep(4);
                    continue;
                }

                var fit = FrameFit.Fit(heldWidth, heldHeight, maxWidth, maxHeight);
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

                lastEncode = now;
                var clock = Stopwatch.StartNew();
                Nv12.FromBgra(held, heldWidth * 4, heldWidth, heldHeight, nv12, size.W, size.H);
                convertMs += clock.Elapsed.TotalMilliseconds;
                clock.Restart();
                var unit = encoder.Encode(nv12, now * TimeSpan.TicksPerMillisecond, wantKey);
                encodeMs += clock.Elapsed.TotalMilliseconds;

                // The encoder remembers an asked key frame; a picture it gave nothing for stays to be fed again.
                wantKey = false;
                if (unit is null || unit.Length > MediaWire.MaxLength - FrameHeader)
                {
                    continue;
                }

                fresh = false;
                if (!live)
                {
                    SendState(MediaCode.Live);
                    live = true;
                }

                Watched(monitor.Bounds);
                SendFrame(window.Sent(capturedAt), unit);
                if (++timed == LoggedFrames)
                {
                    Log.Write($"Screen stream {size.W}x{size.H}, {LoggedFrames} frames: copy {copyMs / timed:F1} ms, convert {convertMs / timed:F1} ms, encode {encodeMs / timed:F1} ms on average");
                    (copyMs, convertMs, encodeMs, timed) = (0, 0, 0, 0);
                }
            }
        }
        finally
        {
            capture?.Dispose();
            encoder?.Dispose();
        }
    }

    // Where the phone's POINT lands; nowhere while nothing is shown to it.
    private void Watched(Rectangle? screen)
    {
        if (platform is not null)
        {
            platform.ViewedScreen = screen;
        }
    }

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

    // UAC's secure desktop never reaches SessionSwitch; only this poll sees it.
    private static bool InputDesktopOpens()
    {
        var desktop = OpenInputDesktop(0, false, DesktopSwitchDesktop);
        if (desktop == 0)
        {
            return false;
        }

        _ = CloseDesktop(desktop);
        return true;
    }

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial nint OpenInputDesktop(uint flags, [MarshalAs(UnmanagedType.Bool)] bool inherit, uint access);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool CloseDesktop(nint desktop);
}
