using System.Buffers.Binary;
using System.Diagnostics;
using System.Globalization;
using System.Net;
using System.Net.Sockets;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.SecondScreen;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// Act as display against the installed driver, on the CI runner only (driver/test/runner-test.ps1): it changes the displays.
/// </summary>
public sealed class RealDriverTests
{
    // The phone never goes silent and the trial never runs out while Windows takes its time.
    private sealed class Stopped : TimeProvider
    {
        public override long GetTimestamp() => 0;
    }

    private volatile bool locked;

    [Fact]
    public async Task TheFourModesAndTheWayBack()
    {
        var client = Environment.GetEnvironmentVariable("EDGEPAD_DRIVER_CLIENT");
        Assert.SkipUnless(client is not null, "needs the installed driver");

        var before = DisplayPaths.Read();
        Note($"screens at start: {Describe(before)}");
        var first = SecondScreenLayout.Laptop(DisplayPaths.Screens(before));

        var driver = VirtualScreen.Open(out var state);
        Assert.Equal(DriverState.Ready, state);
        using (var session = new SecondScreenSession(driver!, new Stopped(), () => locked ? LockState.Locked : LockState.Open))
        {
            await session.Start(SecondScreenMode.Extend, 1600, 900, 60);
            AssertExtended(session, first, 1600, 900);

            // The phone turned: the same monitor, upright.
            var same = session.Monitor;
            await session.Start(SecondScreenMode.Extend, 900, 1600, 60);
            Assert.Equal(same, session.Monitor);
            var upright = Find(same!.Value)!.Value;
            Assert.Equal((900, 1600), (upright.Width, upright.Height));
            Note($"turned: {upright}");
            await session.End();
            await Until("first screen alone after the end", () => Only(first.Target));

            await session.Start(SecondScreenMode.Extend, 1280, 720, 60);
            AssertExtended(session, first, 1280, 720);
            var ours = session.Monitor!.Value;

            // Duplicate takes the monitor away: the phone is shown the laptop's own screen, which needs no clone.
            await session.Choose(SecondScreenMode.Duplicate);
            Assert.Equal((SecondScreenPhase.On, SecondScreenMode.Duplicate), session.State);
            Assert.Null(session.Monitor);
            await Until("first screen alone in duplicate", () => Only(first.Target));

            await session.Choose(SecondScreenMode.Extend);
            ours = session.Monitor!.Value;

            // Windows refusing Phone only: the mode that was on stays, is what the session says, and both screens stay.
            var layout = session.Layout;
            session.Layout = (mode, was, target, width, height, refresh, turned) =>
                mode != SecondScreenMode.PhoneOnly && layout(mode, was, target, width, height, refresh, turned);
            await session.Choose(SecondScreenMode.PhoneOnly);
            Assert.Equal((SecondScreenPhase.On, SecondScreenMode.Extend), session.State);
            Assert.Equal(2, DisplayPaths.Read().Count);
            session.Layout = layout;

            // Windows never returning from Phone only: the pings stop, and the driver takes the monitor away by itself.
            using (var hang = new ManualResetEventSlim())
            {
                session.Layout = (mode, was, target, width, height, refresh, turned) =>
                {
                    var done = layout(mode, was, target, width, height, refresh, turned);
                    hang.Wait(TestContext.Current.CancellationToken);
                    return done;
                };
                var stuck = session.Choose(SecondScreenMode.PhoneOnly);
                await Until("phone only applied", () => Only(ours));
                Note($"worker stuck in phone only -> first screen back: {await Until("back by the watchdog", () => Only(first.Target))}");
                session.Layout = layout;
                hang.Set();
                await stuck;
            }

            // The refused ping ends the session; start again for what follows.
            await Until("ended after the watchdog", () => session.State.Phase == SecondScreenPhase.Off);
            await session.Start(SecondScreenMode.Extend, 1280, 720, 60);
            ours = session.Monitor!.Value;

            await session.Choose(SecondScreenMode.PhoneOnly);
            Assert.Equal((SecondScreenPhase.Trial, SecondScreenMode.PhoneOnly), session.State);
            Assert.True(Only(ours), Describe(DisplayPaths.Read()));
            await session.Keep();
            Assert.Equal(SecondScreenPhase.On, session.State.Phase);

            locked = true;
            Note($"locked in phone only -> first screen back: {await Until("back under a lock", () => Only(first.Target))}");
            locked = false;
            await Until("added again, extended", () => session.State == (SecondScreenPhase.On, SecondScreenMode.Extend) && Find(ours) is not null);

            await session.Choose(SecondScreenMode.PhoneOnly);
            Assert.True(Only(ours), Describe(DisplayPaths.Read()));
            var ending = session.End();
            Note($"end in phone only -> first screen back: {await Until("back after the end", () => Only(first.Target))}");
            await ending;

            await session.Start(SecondScreenMode.LaptopOnly, 1280, 720, 60);
            Assert.Equal((SecondScreenPhase.On, SecondScreenMode.LaptopOnly), session.State);
            Assert.Null(session.Monitor);
            Assert.True(Only(first.Target), Describe(DisplayPaths.Read()));
            await session.End();
        }

        // The safeguard by itself: nothing but the monitor going away.
        using (var screen = VirtualScreen.Open(out _)!)
        {
            var ours = screen.Add(1280, 720, 60)!.Value;
            await PhoneOnly(before, ours);
            screen.Remove();
            Note($"REMOVE in phone only -> first screen back: {await Until("back after REMOVE", () => Only(first.Target))}");
        }

        await KillTheHolder(client!, before, first);

        await Until("first screen as it was", () => DisplayPaths.Screens(DisplayPaths.Read()) is [var only] && only == first);
        Note($"screens at end: {Describe(DisplayPaths.Read())}");
    }

    /// <summary>The whole laptop side, from the media socket's records to the monitor, with a test sink for a phone.</summary>
    [Fact]
    public async Task ATestSinkGetsTheSecondScreenAndDroppingItBringsTheFirstScreenBack()
    {
        Assert.SkipUnless(Environment.GetEnvironmentVariable("EDGEPAD_DRIVER_CLIENT") is not null, "needs the installed driver");

        var first = SecondScreenLayout.Laptop(DisplayPaths.Screens(DisplayPaths.Read()));
        var ui = new TaskCompletionSource<SynchronizationContext>();
        var loop = new Thread(() =>
        {
            using var context = new WindowsFormsSynchronizationContext();
            SynchronizationContext.SetSynchronizationContext(context);
            ui.SetResult(context);
            Application.Run();
        })
        { IsBackground = true };
        loop.SetApartmentState(ApartmentState.STA);
        loop.Start();

        using var listener = new TcpListener(IPAddress.Loopback, 0);
        listener.Start();
        using var phone = new TcpClient();
        await phone.ConnectAsync((IPEndPoint)listener.LocalEndpoint, TestContext.Current.CancellationToken);
        using var laptop = await listener.AcceptTcpClientAsync(TestContext.Current.CancellationToken);
        var sink = phone.GetStream();
        sink.ReadTimeout = 30_000;
        using var host = new SecondScreenHost();
        var source = laptop.GetStream();
        var streamer = new ScreenStreamer(
            new FrameStream(source, source), "test sink", await ui.Task, null, () => { }, () => false, () => false, laptop.Close, _ => { },
            TestContext.Current.CancellationToken)
        {
            Second = (width, height, rate) => host.Open("test sink", width, height, rate),
        };
        var laptopSide = new Thread(() =>
        {
            try
            {
                streamer.Run();
            }
            catch (Exception e) when (e is IOException or ObjectDisposedException)
            {
                // The sink left.
            }
        })
        { IsBackground = true };

        var gate = new Lock();
        void Say(MediaType type, params byte[] payload)
        {
            lock (gate)
            {
                sink.Write(MediaWire.Encode(type, payload));
            }
        }

        laptopSide.Start();
        Say(MediaType.Request, 0x40, 0x06, 0x84, 0x03); // 1600 x 900
        Say(MediaType.Rate, 60, 0);
        using var alive = new System.Threading.Timer(_ => Say(MediaType.Alive), null, TimeSpan.FromSeconds(1), TimeSpan.FromSeconds(1));

        // The size of the next CONFIG, once a picture of that size and the mode have both arrived.
        (int Width, int Height) Picture(SecondScreenMode mode)
        {
            (int Width, int Height) size = default;
            var told = false;
            var framed = false;
            var started = Stopwatch.GetTimestamp();
            while (true)
            {
                var (type, payload) = MediaWire.Read(sink, fromSink: false, secondScreen: true);
                if (type == MediaType.Config)
                {
                    framed = false;
                    size = (BinaryPrimitives.ReadUInt16LittleEndian(payload), BinaryPrimitives.ReadUInt16LittleEndian(payload.AsSpan(2)));
                }
                else if (type == MediaType.Mode)
                {
                    // Phone only counts once Keep is asked for.
                    told |= payload[0] == (byte)mode && (mode != SecondScreenMode.PhoneOnly || payload[1] == MediaWire.ModeAwaitingKeep);
                }
                else if (type == MediaType.State)
                {
                    Assert.True(payload[0] == (byte)MediaCode.Live, $"STATE {(MediaCode)payload[0]}\n{AppLog()}");
                }
                else if (type == MediaType.Frame)
                {
                    Say(MediaType.Ack, payload[..4]);
                    framed = true;
                }

                // The picture stands still: the mode's flag may follow the last frame.
                if (told && framed && size != default)
                {
                    return size;
                }

                Assert.True(Stopwatch.GetElapsedTime(started) < TimeSpan.FromSeconds(30), $"no picture in {mode}\n{AppLog()}");
            }
        }

        Assert.Equal((1600, 900), Picture(SecondScreenMode.Extend));
        Note($"test sink, extend: frames of 1600x900, screens {Describe(DisplayPaths.Read())}");
        Say(MediaType.Mode, (byte)SecondScreenMode.PhoneOnly);
        Assert.Equal((1600, 900), Picture(SecondScreenMode.PhoneOnly));
        Say(MediaType.Mode, (byte)SecondScreenMode.PhoneOnly); // Keep
        Assert.False(Only(first.Target), Describe(DisplayPaths.Read()));
        Note($"test sink, phone only: frames, screens {Describe(DisplayPaths.Read())}");

        var (used, _) = host.Open("test sink", 1600, 900, 60);
        await alive.DisposeAsync();
        phone.Close();
        Note($"test sink dropped in phone only -> first screen back: {await Until("back after the drop", () => Only(first.Target))}");
        // An ended session is opened anew: after Remove and Set up its handle is dead.
        await Until("the silent session ended", () => used!.State.Phase == SecondScreenPhase.Off);
        var (fresh, started) = host.Open("test sink", 1600, 900, 60);
        await started;
        Assert.NotSame(used, fresh);

        (await ui.Task).Post(_ => Application.ExitThread(), null);
    }

    private static async Task KillTheHolder(string client, IReadOnlyList<DisplayPaths.ActivePath> before, ShownScreen first)
    {
        using var holder = Process.Start(new ProcessStartInfo(client, "hold") { RedirectStandardOutput = true })!;
        try
        {
            // "LUID-low LUID-high target".
            var said = holder.StandardOutput.ReadLine()!.Split(' ');
            var low = uint.Parse(said[0], CultureInfo.InvariantCulture);
            long high = int.Parse(said[1], CultureInfo.InvariantCulture);
            var ours = new ScreenId((high << 32) | low, uint.Parse(said[2], CultureInfo.InvariantCulture));
            await PhoneOnly(before, ours);
            holder.Kill();
            Note($"process killed in phone only -> first screen back: {await Until("back after the kill", () => Only(first.Target))}");
        }
        finally
        {
            holder.Kill();
        }
    }

    private static async Task PhoneOnly(IReadOnlyList<DisplayPaths.ActivePath> before, ScreenId ours)
    {
        await Until("the monitor is listed", () => DisplayPaths.Listed(ours));
        var applied = DisplayPaths.Apply(SecondScreenMode.PhoneOnly, before, ours, 1280, 720, 60);
        Assert.True(applied, $"phone only refused: {Describe(DisplayPaths.Read())}\n{AppLog()}");
        Assert.True(Only(ours), Describe(DisplayPaths.Read()));
    }

    private static void AssertExtended(SecondScreenSession session, ShownScreen first, int width, int height)
    {
        var now = DisplayPaths.Read();
        Note($"extend {width}x{height}: {Describe(now)}");
        Assert.Equal((SecondScreenPhase.On, SecondScreenMode.Extend), session.State);
        Assert.Equal(2, now.Count);
        Assert.Contains(now, path => path.Screen == first);
        var ours = now.Single(path => path.Screen.Target == session.Monitor);
        Assert.Equal((width, height), (ours.Screen.Width, ours.Screen.Height));
        Assert.Equal((first.X + first.Width, first.Y), (ours.Screen.X, ours.Screen.Y));
        Assert.Equal(((uint)width, (uint)height), (ours.Target!.Value.SignalWidth, ours.Target.Value.SignalHeight));
    }

    private static ShownScreen? Find(ScreenId target) =>
        DisplayPaths.Read().Where(path => path.Screen.Target == target).Select(path => (ShownScreen?)path.Screen).FirstOrDefault();

    private static bool Only(ScreenId target) => DisplayPaths.Read() is [var only] && only.Screen.Target == target;

    private static string Describe(IReadOnlyList<DisplayPaths.ActivePath> paths) =>
        string.Join("; ", DisplayPaths.Screens(paths).Select(screen => screen.ToString()));

    private static async Task<string> Until(string what, Func<bool> condition)
    {
        var started = Stopwatch.GetTimestamp();
        while (!condition())
        {
            Assert.True(Stopwatch.GetElapsedTime(started) < TimeSpan.FromSeconds(30), $"{what}: {Describe(DisplayPaths.Read())}");
            await Task.Delay(50, TestContext.Current.CancellationToken);
        }

        return string.Create(CultureInfo.InvariantCulture, $"{Stopwatch.GetElapsedTime(started).TotalSeconds:F2} s");
    }

    private static string AppLog()
    {
        if (!File.Exists(Log.FilePath))
        {
            return "(nothing logged)";
        }

        using var log = new FileStream(Log.FilePath, FileMode.Open, FileAccess.Read, FileShare.ReadWrite | FileShare.Delete);
        using var reader = new StreamReader(log);
        return reader.ReadToEnd();
    }

    private static void Note(string line)
    {
        if (Environment.GetEnvironmentVariable("EDGEPAD_DRIVER_LOG") is { } log)
        {
            File.AppendAllText(log, line + Environment.NewLine);
        }
    }
}
