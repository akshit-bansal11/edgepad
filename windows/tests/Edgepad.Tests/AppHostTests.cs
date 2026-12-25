using System.Collections.Concurrent;
using System.Diagnostics;
using Edgepad.DesktopApp;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The app is stood in for by cmd.exe: it can end, hang, or type prepared frames to its output.</summary>
public sealed class AppHostTests : IDisposable
{
    private static readonly string Cmd = Path.Combine(Environment.SystemDirectory, "cmd.exe");

    private static readonly string Hang = $"{Path.Combine(Environment.SystemDirectory, "ping.exe")} -n 60 127.0.0.1 >nul";

    private readonly string frames = Path.GetTempFileName();
    private readonly SemaphoreSlim ready = new(0);
    private readonly SemaphoreSlim died = new(0);
    private readonly SemaphoreSlim gaveUp = new(0);
    private readonly SemaphoreSlim commands = new(0);
    private readonly SemaphoreSlim started = new(0);
    private int starts;

    public void Dispose()
    {
        started.Dispose();
        File.Delete(frames);
        ready.Dispose();
        died.Dispose();
        gaveUp.Dispose();
        commands.Dispose();
    }

    private AppHost Host(string script, TimeSpan? handshake = null) =>
        Host(() => new ProcessStartInfo(Cmd, $"/d /c {script}"), handshake);

    private AppHost Host(
        Func<ProcessStartInfo> start, TimeSpan? handshake = null, SynchronizationContext? ui = null, Action? onReady = null) => new(
        () =>
        {
            Interlocked.Increment(ref starts);
            started.Release();
            return start();
        },
        () => new HelloMessage(DesktopMessage.Protocol, "6.0.0"),
        ui ?? new SynchronizationContext(),
        new AppHostEvents((_, _) => commands.Release(), onReady ?? (() => ready.Release()), () => died.Release(), () => gaveUp.Release()))
    {
        HandshakeTimeout = handshake ?? TimeSpan.FromSeconds(30),
    };

    /// <summary>A UI context that runs nothing until the test does.</summary>
    private sealed class Held : SynchronizationContext, IDisposable
    {
        private readonly BlockingCollection<Action> posted = [];

        public override void Post(SendOrPostCallback d, object? state) => posted.Add(() => d(state));

        /// <summary>Runs the next callback, waiting for it.</summary>
        public void RunOne()
        {
            Assert.True(posted.TryTake(out var next, 30_000, TestContext.Current.CancellationToken));
            next();
        }

        /// <summary>Returns once something is waiting to run.</summary>
        public void AwaitPost() => Assert.True(SpinWait.SpinUntil(() => posted.Count > 0, TimeSpan.FromSeconds(30)));

        public void Dispose() => posted.Dispose();
    }

    private static bool Heard(SemaphoreSlim signal) => signal.Wait(TimeSpan.FromSeconds(30), TestContext.Current.CancellationToken);

    private string Saying(params string[] messages)
    {
        using (var file = File.Create(frames))
        {
            foreach (var message in messages)
            {
                DesktopWire.Write(file, DesktopWire.Json, System.Text.Encoding.UTF8.GetBytes(message));
            }
        }

        return $"type \"{frames}\" & {Hang}";
    }

    [Fact]
    public void AnAppThatKeepsEndingIsStartedThreeMoreTimes()
    {
        using var host = Host("exit");

        host.Start();

        Assert.True(Heard(gaveUp));
        Assert.Equal(4, starts);
    }

    [Theory]
    [InlineData(typeof(InvalidDataException))]
    [InlineData(typeof(ArgumentException))]
    public void AStartThatThrowsIsOneFailedStart(Type thrown)
    {
        using var host = Host(() => throw (Exception)Activator.CreateInstance(thrown)!);

        host.Start();

        Assert.True(Heard(gaveUp));
        Assert.Equal(4, starts);
    }

    [Theory]
    [InlineData(typeof(InvalidDataException))]
    [InlineData(typeof(ArgumentException))]
    public void ARestartThatThrowsIsOneFailedStart(Type thrown)
    {
        using var host = Host(() => starts == 1
            ? new ProcessStartInfo(Cmd, "/d /c exit")
            : throw (Exception)Activator.CreateInstance(thrown)!);

        host.Start();

        Assert.True(Heard(gaveUp));
        Assert.Equal(4, starts);
    }

    [Theory]
    [InlineData(AppHost.PendingLimit, false)]
    [InlineData(AppHost.PendingLimit + 1, true)]
    public void CommandsTheUiHasNotHandledAreCounted(int count, bool ended)
    {
        using var ui = new Held();
        string[] flood =
        [
            """{"m":"hello","protocol":1,"version":"6.0.0"}""",
            .. Enumerable.Repeat("""{"m":"command","id":1,"command":{"type":"refresh"}}""", count),
        ];
        var script = Saying(flood);
        using var host = Host(() => new ProcessStartInfo(Cmd, $"/d /c {script}"), ui: ui);

        host.Start();

        Assert.True(Heard(started));
        Assert.Equal(ended, started.Wait(TimeSpan.FromSeconds(5), TestContext.Current.CancellationToken));
    }

    [Fact]
    public void StoppingStartsNothingAgain()
    {
        using var host = Host(Hang);
        host.Start();

        host.Stop();

        Assert.False(died.Wait(TimeSpan.FromSeconds(1), TestContext.Current.CancellationToken));
        Assert.Equal(1, starts);
    }

    [Fact]
    public void AnAppThatNeverSaysHelloIsEnded()
    {
        using var host = Host(Hang, TimeSpan.FromMilliseconds(500));

        host.Start();

        Assert.True(Heard(died));
    }

    [Fact]
    public void AHelloAndACommandAreHeard()
    {
        using var host = Host(Saying(
            """{"m":"hello","protocol":1,"version":"6.0.0"}""",
            """{"m":"command","id":1,"command":{"type":"refresh"}}"""));

        host.Start();

        Assert.True(Heard(ready));
        Assert.True(Heard(commands));
    }

    [Fact]
    public void AnotherVersionIsEnded()
    {
        using var host = Host(Saying("""{"m":"hello","protocol":1,"version":"5.0.0"}"""));

        host.Start();

        Assert.True(Heard(died));
        Assert.Equal(0, ready.CurrentCount);
    }

    [Fact]
    public void WhatIsNoFrameEndsTheApp()
    {
        using var host = Host($"echo hello& {Hang}");

        host.Start();

        Assert.True(Heard(died));
    }

    [Fact]
    public void AnElevatedChildGetsNoWebViewSettings()
    {
        var info = new ProcessStartInfo(Cmd);
        info.Environment["WEBVIEW2_BROWSER_EXECUTABLE_FOLDER"] = @"C:\x";

        AppHost.Harden(info, elevated: true);

        Assert.DoesNotContain(info.Environment.Keys, key => key.StartsWith("WEBVIEW2_", StringComparison.OrdinalIgnoreCase));
    }

    [Fact]
    public void ABareProgramNameIsRefused() =>
        Assert.Throws<ArgumentException>(() => AppHost.Harden(new ProcessStartInfo("cmd.exe"), elevated: false));
}
