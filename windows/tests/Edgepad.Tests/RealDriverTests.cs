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
            await session.Start(SecondScreenMode.Extend, 1600, 900, 60);
            AssertExtended(session, first, 1600, 900);
            await session.End();
            await Until("first screen alone after the end", () => Only(first.Target));

            await session.Start(SecondScreenMode.Extend, 1280, 720, 60);
            AssertExtended(session, first, 1280, 720);
            var ours = session.Monitor!.Value;

            // Duplicate is not checked: here our monitor is on another graphics adapter than the screen, and
            // SetDisplayConfig answers error 87 (invalid parameter) to a target that shares a source across the two.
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
            Assert.True(DisplayPaths.Listed(session.Monitor!.Value));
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
