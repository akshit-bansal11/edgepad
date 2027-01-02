using System.Buffers.Binary;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

// A fake camera, card, lock and encoder: no real camera is ever opened.
[Collection("pool")]
public sealed class LaptopCameraTests : IDisposable
{
    private readonly string folder = Directory.CreateTempSubdirectory("edgepad-tests-").FullName;
    private readonly LaptopCamera camera;
    private readonly List<FakeCamera> opened = [];

    private volatile LockState desktop = LockState.Open;
    private volatile bool inView = true;
    private volatile bool noCard;
    private volatile CameraUnavailableException? refusal;
    private Action? stop;
    private volatile bool stall;
    private readonly ManualResetEventSlim blocked = new();

    public LaptopCameraTests()
    {
        camera = LaptopCamera.In(folder);
        camera.Set(true);
    }

    public void Dispose()
    {
        blocked.Dispose();
        Directory.Delete(folder, recursive: true);
    }

    [Fact]
    public void TheSwitchIsOffUntilTheOwnerTurnsItOn()
    {
        var other = Directory.CreateTempSubdirectory("edgepad-tests-").FullName;
        Assert.False(LaptopCamera.In(other).Enabled);
        Directory.Delete(other, recursive: true);
    }

    [Fact]
    public async Task APictureLeavesOnlyAfterTheCardAndStopCloses()
    {
        var view = Watch("Pixel");
        view.UntilFrame();
        Assert.Equal(MediaCode.Live, view.LastState);
        Assert.True(camera.Status.Live);
        Assert.Equal("Pixel", camera.Status.Phone);

        stop!();
        view.Until(MediaCode.Stopped);
        await view.Done;
        Assert.True(Assert.Single(opened).Closed);
        Assert.Null(camera.Status.Phone);
    }

    [Fact]
    public async Task AfterAStopTheNextViewIsServedAndTheSwitchStays()
    {
        var view = Watch("Pixel");
        view.UntilFrame();
        stop!();
        view.Until(MediaCode.Stopped);
        await view.Done;

        Assert.True(camera.Enabled);
        var next = Watch("Pixel");
        next.UntilFrame();
        await next.Leave();
    }

    [Fact]
    public async Task OffOpensNothing()
    {
        camera.Set(false);
        var view = Watch("Pixel");
        view.Until(MediaCode.Stopped);
        await view.Done;
        Assert.Empty(opened);
    }

    [Fact]
    public async Task SwitchingOffStopsAView()
    {
        var view = Watch("Pixel");
        view.UntilFrame();
        camera.Set(false);
        Assert.True(Assert.Single(opened).Closed);
        view.Until(MediaCode.Stopped);
        await view.Done;
    }

    [Theory]
    [InlineData((int)LockState.Locked)]
    [InlineData((int)LockState.Asking)]
    public async Task ALockedOrAskingLaptopOpensNothingUntilItIsOpen(int state)
    {
        desktop = (LockState)state;
        var view = Watch("Pixel");
        view.Until(MediaCode.Blocked);
        Assert.Empty(opened);

        desktop = LockState.Open;
        view.UntilFrame();
        await view.Leave();
        Assert.True(Assert.Single(opened).Closed);
    }

    [Fact]
    public async Task LockingDuringAViewClosesTheCamera()
    {
        var view = Watch("Pixel");
        view.UntilFrame();
        desktop = LockState.Locked;
        view.Until(MediaCode.Blocked);
        Assert.True(Assert.Single(opened).Closed);
        await view.Leave();
    }

    [Fact]
    public async Task ACardOutOfViewOpensNothing()
    {
        inView = false;
        var view = Watch("Pixel");
        view.Until(MediaCode.Blocked);
        Assert.Empty(opened);
        await view.Leave();
    }

    [Fact]
    public async Task NoCardIsNoPicture()
    {
        noCard = true;
        var view = Watch("Pixel");
        view.Until(MediaCode.Failed);
        await view.Done;
        Assert.Empty(opened);
    }

    [Fact]
    public async Task ADroppedLinkClosesTheCamera()
    {
        var view = Watch("Pixel");
        view.UntilFrame();
        await view.Leave();
        Assert.True(Assert.Single(opened).Closed);
    }

    [Theory]
    [InlineData("stop")]
    [InlineData("lock")]
    [InlineData("card")]
    public async Task ASendThatBlocksDoesNotKeepTheCameraOpen(string what)
    {
        var view = Watch("Pixel");
        view.UntilFrame();
        stall = true;
        Assert.True(blocked.Wait(5000, TestContext.Current.CancellationToken));

        switch (what)
        {
            case "stop":
                stop!();
                break;
            case "lock":
                desktop = LockState.Locked;
                break;
            default:
                inView = false;
                break;
        }

        Assert.True(SpinWait.SpinUntil(() => opened[0].Closed, 1000));
        await view.Leave();
    }

    [Theory]
    [InlineData("stop")]
    [InlineData("lock")]
    [InlineData("card")]
    public async Task AStarvedPoolDoesNotKeepTheCameraOpen(string what)
    {
        var view = Watch("Pixel");
        view.UntilFrame();
        stall = true;
        Assert.True(blocked.Wait(5000, TestContext.Current.CancellationToken));

        // Every worker waits, and so does whatever is queued behind them.
        using (var release = new ManualResetEventSlim())
        using (var left = new CountdownEvent(2000))
        {
            for (var i = 0; i < 2000; i++)
            {
                ThreadPool.UnsafeQueueUserWorkItem(
                    _ =>
                    {
                        release.Wait();
                        left.Signal();
                    },
                    null);
            }

            switch (what)
            {
                case "stop":
                    stop!();
                    break;
                case "lock":
                    desktop = LockState.Locked;
                    break;
                default:
                    inView = false;
                    break;
            }

            var closed = SpinWait.SpinUntil(() => opened[0].Closed, 1000);
            release.Set();
            Assert.True(left.Wait(30_000, TestContext.Current.CancellationToken));
            Assert.True(closed);
        }

        await view.Leave();
    }

    [Fact]
    public async Task ASecondPhoneIsToldBusy()
    {
        var first = Watch("Pixel", "AA");
        first.UntilFrame();
        var second = Watch("Galaxy", "BB");
        second.Until(MediaCode.Busy);
        await second.Done;
        Assert.Equal("Pixel", camera.Status.Phone);
        Assert.Single(opened);
        await first.Leave();
    }

    [Theory]
    [InlineData((int)MediaCode.NoCamera)]
    [InlineData((int)MediaCode.Busy)]
    [InlineData((int)MediaCode.Denied)]
    public async Task ACameraThatWillNotOpenSaysWhy(int code)
    {
        refusal = new CameraUnavailableException((MediaCode)code, "refused");
        var view = Watch("Pixel");
        view.Until((MediaCode)code);
        await view.Done;
        Assert.Equal((MediaCode)code, camera.Status.Reason);
        Assert.Null(camera.Status.Phone);
    }

    [Fact]
    public async Task ACameraThatDisappearsSaysSo()
    {
        var view = Watch("Pixel");
        view.UntilFrame();
        opened[0].Gone = true;
        view.Until(MediaCode.NoCamera);
        await view.Done;
        Assert.True(opened[0].Closed);
    }

    [Theory]
    [InlineData(new[] { "Edgepad Camera", "Integrated Camera" }, 1)]
    [InlineData(new[] { "Integrated Camera", "USB Camera" }, 0)]
    [InlineData(new[] { "Edgepad Camera (Windows Virtual Camera)" }, -1)]
    [InlineData(new string[0], -1)]
    public void EdgepadsOwnCameraIsNeverChosen(string[] names, int chosen) => Assert.Equal(chosen, CameraChoice.Camera(names));

    [Fact]
    public void TheFormatIsTheLargestInside1080PreferringNv12()
    {
        CameraFormat[] formats = [new(2560, 1440, 30, true), new(1280, 720, 30, true), new(1920, 1080, 30, false), new(1920, 1080, 30, true)];
        Assert.Equal(3, CameraChoice.Format(formats));
        Assert.Equal(1, CameraChoice.Format([new(1920, 1080, 5, true), new(1280, 720, 30, true)]));
        Assert.Equal(0, CameraChoice.Format([new(2560, 1440, 30, false), new(3840, 2160, 30, true)]));
        Assert.Equal(-1, CameraChoice.Format([]));
    }

    [Theory]
    [InlineData(0x80070005u, (int)MediaCode.Denied)]
    [InlineData(0xC00D3EA2u, (int)MediaCode.NoCamera)]
    [InlineData(0xC00D3704u, (int)MediaCode.Busy)]
    [InlineData(0x80004005u, (int)MediaCode.Failed)]
    public void AFailureIsItsOwnReason(uint hresult, int code) =>
        Assert.Equal((MediaCode)code, CameraChoice.Reason(unchecked((int)hresult)));

    private View Watch(string phone, string address = "AA")
    {
        var (sink, laptop) = Duplex.Create();
        var output = new Stalling(laptop, () => stall, blocked);
        var seams = new CameraSeams(
            () => desktop,
            stopped =>
            {
                stop = stopped;
                return noCard ? null : new FakeCard(this);
            },
            (_, _) =>
            {
                if (refusal is { } why)
                {
                    throw why;
                }

                var made = new FakeCamera();
                opened.Add(made);
                return made;
            },
            (_, _, _) => new FakeEncoder());
        var streamer = new LaptopCameraStreamer(
            new FrameStream(laptop, output),
            camera,
            phone,
            address,
            seams,
            () => false,
            () =>
            {
                output.Dispose();
                laptop.Dispose();
            },
            CancellationToken.None);
        var done = Task.Run(
            () =>
            {
                try
                {
                    streamer.Run();
                }
                catch (Exception e) when (e is IOException or ObjectDisposedException)
                {
                    // The socket closed under the reader, as a real one does.
                }
            },
            TestContext.Current.CancellationToken);
        var view = new View(sink, done, output);
        view.Ask();
        return view;
    }

    // A phone that stops reading: a write waits until the socket is closed, then fails.
    private sealed class Stalling(Stream inner, Func<bool> stalled, ManualResetEventSlim blocked) : Stream
    {
        private readonly TaskCompletionSource closed = new();

        public override bool CanRead => false;

        public override bool CanSeek => false;

        public override bool CanWrite => true;

        public override long Length => throw new NotSupportedException();

        public override long Position { get => throw new NotSupportedException(); set => throw new NotSupportedException(); }

        public override void Write(byte[] buffer, int offset, int count) => Write(buffer.AsSpan(offset, count));

        public override void Write(ReadOnlySpan<byte> buffer)
        {
            if (stalled())
            {
                blocked.Set();
                closed.Task.Wait();
                throw new IOException("The socket was closed");
            }

            inner.Write(buffer);
        }

        public override void Flush() => inner.Flush();

        public override int Read(byte[] buffer, int offset, int count) => throw new NotSupportedException();

        public override long Seek(long offset, SeekOrigin origin) => throw new NotSupportedException();

        public override void SetLength(long value) => throw new NotSupportedException();

        protected override void Dispose(bool disposing)
        {
            closed.TrySetResult();
            base.Dispose(disposing);
        }
    }

    private sealed class View(Stream sink, Task done, Stream output)
    {
        private readonly FrameStream frames = new(sink, sink);

        public Task Done => done;

        public MediaCode? LastState { get; private set; }

        public void Ask() => frames.SendRaw(MediaWire.Encode(MediaType.Request, [0x00, 0x05, 0xD0, 0x02]));

        public void Until(MediaCode code)
        {
            var deadline = Environment.TickCount64 + 10_000;
            while (Next() != MediaType.State || LastState != code)
            {
                Assert.True(Environment.TickCount64 < deadline, $"No {code}; the last state was {LastState}");
            }
        }

        public void UntilFrame()
        {
            var deadline = Environment.TickCount64 + 10_000;
            while (Next() != MediaType.Frame)
            {
                Assert.True(Environment.TickCount64 < deadline, $"No frame; the last state was {LastState}");
            }
        }

        public async Task Leave()
        {
            output.Dispose();
            sink.Dispose();
            await done;
        }

        // Every frame is acknowledged, so the window never fills.
        private MediaType Next()
        {
            var (type, payload) = MediaWire.Read(sink, fromSink: false);
            if (type == MediaType.State)
            {
                LastState = (MediaCode)payload[0];
            }
            else if (type == MediaType.Frame)
            {
                frames.SendRaw(MediaWire.Encode(MediaType.Ack, BitConverter.GetBytes(BinaryPrimitives.ReadUInt32LittleEndian(payload))));
            }

            return type;
        }
    }

    private sealed class FakeCard(LaptopCameraTests test) : ICameraCard
    {
        public bool InView => test.inView;

        public void Tick()
        {
        }

        public void Dispose()
        {
        }
    }

    private sealed class FakeCamera : ICamera
    {
        public volatile bool Closed;
        public volatile bool Gone;

        public int Width => 320;

        public int Height => 240;

        public byte[]? Take()
        {
            if (Gone)
            {
                throw new CameraUnavailableException(MediaCode.NoCamera, "removed");
            }

            Thread.Sleep(5);
            return Closed ? null : new byte[Width * Height * 3 / 2];
        }

        public void Dispose() => Closed = true;
    }

    private sealed class FakeEncoder : IPictureEncoder
    {
        public byte[]? Encode(ReadOnlySpan<byte> nv12, long time100ns, bool keyframe) => [0, 0, 0, 1, 0x65];

        public byte[]? Collect() => null;

        public void SetBitrate(int bitsPerSecond)
        {
        }

        public void Dispose()
        {
        }
    }
}

// Alone: one of its tests takes every thread of the pool.
[CollectionDefinition("pool", DisableParallelization = true)]
public sealed class WholePool;
