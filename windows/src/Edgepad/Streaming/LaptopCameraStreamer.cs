using System.Buffers.Binary;
using System.Diagnostics;
using System.Runtime.InteropServices;
using Edgepad.Net;
using Edgepad.Protocol;

namespace Edgepad.Streaming;

/// <summary>An open camera. <see cref="IDisposable.Dispose"/> closes it, from any thread.</summary>
internal interface ICamera : IDisposable
{
    int Width { get; }

    int Height { get; }

    /// <summary>The newest NV12 picture not yet taken, or null. Throws <see cref="CameraUnavailableException"/>.</summary>
    byte[]? Take();
}

/// <summary>The card saying which phone uses the camera. Disposing takes it down.</summary>
internal interface ICameraCard : IDisposable
{
    /// <summary>The card, or its mark, is really in front of the owner now.</summary>
    bool InView { get; }

    /// <summary>Once a second: keep it on top.</summary>
    void Tick();
}

/// <summary>Why the camera gives no picture, as the code the phone is told.</summary>
internal sealed class CameraUnavailableException(MediaCode code, string message) : Exception(message)
{
    public MediaCode Code { get; } = code;
}

/// <summary>What a camera view needs of the machine; a test gives fakes.</summary>
internal sealed record CameraSeams(
    Func<LockState> Gate,
    Func<Action, ICameraCard?> ShowCard,
    Func<int, int, ICamera> Open,
    Func<int, int, int, IPictureEncoder?> Encoder);

/// <summary>
/// One phone watching this laptop's camera over its media socket. <see cref="Run"/> reads the phone's records on the
/// caller's thread while a second thread encodes and sends. The camera is open only while pictures may leave: the switch
/// on, Windows neither locked nor asking, and the card in view; anything else closes it at once.
/// </summary>
internal sealed class LaptopCameraStreamer(
    FrameStream frames,
    LaptopCamera owner,
    string phone,
    string address,
    CameraSeams seams,
    Func<bool> replaced,
    Action close,
    CancellationToken ended)
{
    private const int Fps = 30;
    private const int MaxWidth = 1920;
    private const int MaxHeight = 1080;
    private const int BlockedPollMs = 100;
    private const int AliveMs = 1000;
    private const int NoPictureMs = 5000;
    private const int FrameHeader = 7;
    private const int UnknownDelay = ushort.MaxValue;

    private readonly SendWindow window = new();
    private readonly SendWatch sends = new();
    private volatile bool keyAsked;

    // The owner pressed Stop on this view. It ends this one only: the next one the phone asks for is served.
    private volatile bool stopAsked;

    private void Stop() => stopAsked = true;
    private volatile bool readerDone;
    private volatile int delay = UnknownDelay;
    private ICamera? camera;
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

        var (width, height) = FrameFit.ParseRequest(payload);
        (maxWidth, maxHeight) = (Math.Min(width, MaxWidth), Math.Min(height, MaxHeight));

        var sender = new Thread(Send) { IsBackground = true, Name = "edgepad-camera" };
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
            CloseCamera();
            sender.Join(TimeSpan.FromSeconds(1));
        }
    }

    private void Send()
    {
        var held = false;
        ICameraCard? card = null;

        // Off and a dropped link close the camera from where they happen, not when the loop next comes round.
        void Switched()
        {
            if (!owner.Enabled)
            {
                CloseCamera();
            }
        }

        owner.Switched += Switched;
        using var gone = ended.Register(CloseCamera);

        // Stop, the lock and the card are asked here too: the loop below asks nothing while a send of its own blocks.
        void Look()
        {
            if (!owner.Enabled || stopAsked || replaced() || Over
                || (Volatile.Read(ref camera) is not null && (seams.Gate() != LockState.Open || card?.InView != true)))
            {
                CloseCamera();
            }

            if (sends.StalledMs > SendWatch.LimitMs)
            {
                close();
            }
        }

        using var watch = new ViewWatch(
            Look,
            () =>
            {
                CloseCamera();
                close();
            });
        try
        {
            if (!owner.Enabled || stopAsked)
            {
                SendState(MediaCode.Stopped);
                return;
            }

            if (!(held = owner.TryTake(this, address, phone)))
            {
                SendState(MediaCode.Busy);
                return;
            }

            owner.StopWith(this, Stop);
            card = seams.ShowCard(Stop);
            if (card is null)
            {
                Log.Write("The camera card did not show; nothing is sent");
                Tell(MediaCode.Failed);
                return;
            }

            Stream(card);
        }
        catch (CameraUnavailableException e)
        {
            Log.Write($"The camera cannot be used: {e.Message}");

            // Closing it on purpose makes a read in flight fail: the reason is the closing, not the camera.
            TryTell(!owner.Enabled || stopAsked ? MediaCode.Stopped : e.Code);
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or OperationCanceledException)
        {
            // The viewer or the session left while a record was on its way.
        }
        catch (Exception e)
        {
            // A thread of its own: anything that escaped would end the app.
            Log.Write($"The camera stream to a phone failed: {e}");
            TryTell(MediaCode.Failed);
        }
        finally
        {
            owner.Switched -= Switched;
            CloseCamera();
            card?.Dispose();
            if (held)
            {
                owner.Release(this);
            }

            // Ends the reader too.
            close();
        }
    }

    private void Stream(ICameraCard card)
    {
        IPictureEncoder? encoder = null;
        var bitrate = SendWindow.StartBitrate;
        bool blocked = false, live = false, wantKey = false;
        long nextAlive = 0, lastPicture = 0, fedStamp = 0;
        var pacer = new FramePacer(1000.0 / Fps);
        var clock = Stopwatch.StartNew();

        void Drop()
        {
            CloseCamera();
            encoder?.Dispose();
            encoder = null;
            live = false;
        }

        void Deliver(byte[] unit, long stamp)
        {
            if (unit.Length > MediaWire.MaxLength - FrameHeader || !MayLeave(card))
            {
                // The viewer misses this one, so the next it gets must stand alone.
                wantKey = true;
                return;
            }

            if (!live)
            {
                Tell(MediaCode.Live);
                live = true;
            }

            SendFrame(window.Sent(stamp), unit);
        }

        try
        {
            while (!Over)
            {
                var now = Environment.TickCount64;
                if (!owner.Enabled || stopAsked)
                {
                    Drop();
                    Tell(MediaCode.Stopped);
                    return;
                }

                if (replaced())
                {
                    return;
                }

                if (now >= nextAlive)
                {
                    nextAlive = now + AliveMs;
                    card.Tick();
                    SendRecord(MediaType.Alive, []);
                }

                if (!MayLeave(card))
                {
                    if (!blocked)
                    {
                        blocked = true;
                        Drop();
                        Tell(MediaCode.Blocked);
                    }

                    Thread.Sleep(BlockedPollMs);
                    continue;
                }

                blocked = false;
                var source = Volatile.Read(ref camera);
                if (source is null)
                {
                    source = seams.Open(maxWidth, maxHeight);
                    Volatile.Write(ref camera, source);
                    lastPicture = Environment.TickCount64;

                    // Switched off or gone while it was opening.
                    if (!owner.Enabled || Over)
                    {
                        CloseCamera();
                        continue;
                    }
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

                if (window.CanSend && encoder?.Collect() is { } late)
                {
                    Deliver(late, fedStamp);
                }

                // Newest wins: a picture there is no room for is taken and dropped, never queued.
                byte[]? taken;
                try
                {
                    taken = source.Take();
                }
                catch (CameraUnavailableException) when (Volatile.Read(ref camera) != source)
                {
                    // Closed from the timer under this read: the next round says why.
                    continue;
                }

                if (taken is not { } picture)
                {
                    if (now - lastPicture > NoPictureMs)
                    {
                        throw new CameraUnavailableException(MediaCode.Failed, "it gave no picture");
                    }

                    Thread.Sleep(4);
                    continue;
                }

                lastPicture = now;
                var at = clock.Elapsed.TotalMilliseconds;
                if (!window.CanSend || !pacer.Due(at))
                {
                    continue;
                }

                if (encoder is null)
                {
                    encoder = seams.Encoder(source.Width, source.Height, bitrate);
                    if (encoder is null)
                    {
                        Drop();
                        Tell(MediaCode.NoEncoder);
                        return;
                    }

                    var config = new byte[5];
                    BinaryPrimitives.WriteUInt16LittleEndian(config, (ushort)source.Width);
                    BinaryPrimitives.WriteUInt16LittleEndian(config.AsSpan(2), (ushort)source.Height);
                    config[4] = Fps;
                    SendRecord(MediaType.Config, config);
                    wantKey = true;
                }

                pacer.Took(at);
                fedStamp = now;
                var unit = encoder.Encode(picture, now * TimeSpan.TicksPerMillisecond, wantKey);
                wantKey = false;
                if (unit is not null)
                {
                    Deliver(unit, now);
                }
            }
        }
        finally
        {
            Drop();
        }
    }

    private bool MayLeave(ICameraCard card) =>
        owner.Enabled && !stopAsked && !replaced() && !Over && seams.Gate() == LockState.Open && card.InView;

    private void CloseCamera() => Interlocked.Exchange(ref camera, null)?.Dispose();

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

    private void Tell(MediaCode code)
    {
        owner.Report(this, code);
        SendState(code);
    }

    private void TryTell(MediaCode code)
    {
        try
        {
            Tell(code);
        }
        catch (Exception e) when (e is IOException or ObjectDisposedException or COMException or OperationCanceledException)
        {
            Log.Write($"The camera stream's socket was already closed: {e.Message}");
        }
    }
}
