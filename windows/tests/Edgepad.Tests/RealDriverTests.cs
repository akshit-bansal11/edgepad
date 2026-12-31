using System.Diagnostics;
using System.Globalization;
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
            await Timed("Start SecondScreenMode.Extend, 1600, 900, 60", session.Start(SecondScreenMode.Extend, 1600, 900, 60));
            AssertExtended(session, first, 1600, 900);

            // The phone turned: a monitor of the new shape.
            await Timed("Start SecondScreenMode.Extend, 900, 1600, 60", session.Start(SecondScreenMode.Extend, 900, 1600, 60));
            var upright = Find(session.Monitor!.Value)!.Value;
            Assert.Equal((900, 1600), (upright.Width, upright.Height));
            Note($"turned: {upright}");

            // What the streamer matches the monitor by: its device name, at the place it has now.
            var live = DisplayPaths.ShownBy(session.Monitor!.Value)!.Value;
            Assert.Equal(new Rectangle(upright.X, upright.Y, 900, 1600), live.Bounds);
            Assert.Contains(Screen.AllScreens, screen => screen.DeviceName == live.Device);
            await Timed("End", session.End());
            await Until("first screen alone after the end", () => Only(first.Target));

            await Timed("Start SecondScreenMode.Extend, 1280, 720, 60", session.Start(SecondScreenMode.Extend, 1280, 720, 60));
            AssertExtended(session, first, 1280, 720);
            var ours = session.Monitor!.Value;

            // Duplicate takes the monitor away: the phone is shown the laptop's own screen, which needs no clone.
            await Timed("Choose SecondScreenMode.Duplicate", session.Choose(SecondScreenMode.Duplicate));
            Assert.Equal((SecondScreenPhase.On, SecondScreenMode.Duplicate), session.State);
            Assert.Null(session.Monitor);
            await Until("first screen alone in duplicate", () => Only(first.Target));

            await Timed("Choose SecondScreenMode.Extend", session.Choose(SecondScreenMode.Extend));
            ours = session.Monitor!.Value;

            // Windows refusing Phone only: the mode that was on stays, is what the session says, and both screens stay.
            var layout = session.Layout;
            session.Layout = (mode, was, target, width, height, refresh) =>
                mode != SecondScreenMode.PhoneOnly && layout(mode, was, target, width, height, refresh);
            await Timed("Choose SecondScreenMode.PhoneOnly", session.Choose(SecondScreenMode.PhoneOnly));
            Assert.Equal((SecondScreenPhase.On, SecondScreenMode.Extend), session.State);
            Assert.Equal(2, DisplayPaths.Read().Count);
            session.Layout = layout;

            // Windows never returning from Phone only: the pings stop, and the driver takes the monitor away by itself.
            using (var hang = new ManualResetEventSlim())
            {
                session.Layout = (mode, was, target, width, height, refresh) =>
                {
                    var done = layout(mode, was, target, width, height, refresh);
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
            await Timed("Start SecondScreenMode.Extend, 1280, 720, 60", session.Start(SecondScreenMode.Extend, 1280, 720, 60));
            ours = session.Monitor!.Value;

            await Timed("Choose SecondScreenMode.PhoneOnly", session.Choose(SecondScreenMode.PhoneOnly));
            Assert.Equal((SecondScreenPhase.Trial, SecondScreenMode.PhoneOnly), session.State);
            Assert.True(Only(ours), Describe(DisplayPaths.Read()));
            await Timed("Keep", session.Keep());
            Assert.Equal(SecondScreenPhase.On, session.State.Phase);

            locked = true;
            Note($"locked in phone only -> first screen back: {await Until("back under a lock", () => Only(first.Target))}");
            locked = false;
            await Until("added again, extended", () => session.State == (SecondScreenPhase.On, SecondScreenMode.Extend) && Find(ours) is not null);

            await Timed("Choose SecondScreenMode.PhoneOnly", session.Choose(SecondScreenMode.PhoneOnly));
            Assert.True(Only(ours), Describe(DisplayPaths.Read()));
            var ending = session.End();
            Note($"end in phone only -> first screen back: {await Until("back after the end", () => Only(first.Target))}");
            await ending;

            await Timed("Start SecondScreenMode.LaptopOnly, 1280, 720, 60", session.Start(SecondScreenMode.LaptopOnly, 1280, 720, 60));
            Assert.Equal((SecondScreenPhase.On, SecondScreenMode.LaptopOnly), session.State);
            Assert.Null(session.Monitor);
            Assert.True(Only(first.Target), Describe(DisplayPaths.Read()));
            await Timed("End", session.End());

            // A thread that fails still puts the screens back and lets the monitor go.
            session.Layout = (_, _, _, _, _, _) => throw new InvalidOperationException("layout");
            await Assert.ThrowsAsync<InvalidOperationException>(() => session.Start(SecondScreenMode.Extend, 1280, 720, 60));
            session.Layout = layout;
            Assert.Equal(SecondScreenPhase.Off, session.State.Phase);
            Assert.Null(session.Monitor);
            await Until("first screen alone after a failure", () => Only(first.Target));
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

    // The runner has no H.264 encoder for the screen (STATE NoEncoder), so no test sink can be sent pictures here; this
    // runs what a view holds the monitor by, on the real clock.
    [Fact]
    public async Task APhoneThatGoesSilentGetsTheFirstScreenBackAndTheNextOneOpensAnew()
    {
        Assert.SkipUnless(Environment.GetEnvironmentVariable("EDGEPAD_DRIVER_CLIENT") is not null, "needs the installed driver");

        var first = SecondScreenLayout.Laptop(DisplayPaths.Screens(DisplayPaths.Read()));
        using var host = new SecondScreenHost();
        var (used, started) = host.Open("test phone", 1600, 900, 60);
        await started;
        await used!.Choose(SecondScreenMode.PhoneOnly);
        Note($"host, phone only: {Describe(DisplayPaths.Read())}");

        // No ALIVE from here on.
        Note($"silent phone in phone only -> first screen back: {await Until("back after the silence", () => Only(first.Target))}");
        await Until("the silent session ended", () => used.State.Phase == SecondScreenPhase.Off);

        // An ended session is opened anew: after Remove and Set up its handle would be dead.
        var (fresh, again) = host.Open("test phone", 1600, 900, 60);
        await again;
        Assert.NotSame(used, fresh);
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
        Note($"monitor listed: {await Until("the monitor is listed", () => DisplayPaths.Listed(ours))}");
        // Arranged by Windows too: a layout applied before that is overwritten (CI, windows-2022).
        Note($"monitor active: {await Until("the monitor is active", () => DisplayPaths.Active(ours))}");
        var started = Stopwatch.GetTimestamp();
        var applied = DisplayPaths.Apply(SecondScreenMode.PhoneOnly, before, ours, 1280, 720, 60);
        Note(string.Create(CultureInfo.InvariantCulture, $"apply phone only: {Stopwatch.GetElapsedTime(started).TotalSeconds:F2} s"));
        if (!applied)
        {
            // In the test's own log: an assert's message is cut short in the runner's output.
            Note($"phone only refused at {DateTime.UtcNow:HH:mm:ss.fff}\n{AppLog()}");
        }

        Assert.True(applied, $"phone only refused: {Describe(DisplayPaths.Read())}");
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

    private static async Task Timed(string what, Task task)
    {
        var started = Stopwatch.GetTimestamp();
        await task;
        Note(string.Create(CultureInfo.InvariantCulture, $"{what}: {Stopwatch.GetElapsedTime(started).TotalSeconds:F2} s"));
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
