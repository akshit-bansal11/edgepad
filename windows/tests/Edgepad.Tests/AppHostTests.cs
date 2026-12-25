using System.Collections.Concurrent;
using System.Diagnostics;
using System.Globalization;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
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

    private AppHost Host(string script, TimeSpan? handshake = null, TimeSpan? signOutWait = null) =>
        Host(() => new ProcessStartInfo(Cmd, $"/d /c {script}"), handshake, signOutWait: signOutWait);

    private AppHost Host(
        Func<ProcessStartInfo> start,
        TimeSpan? handshake = null,
        SynchronizationContext? ui = null,
        Action? onReady = null,
        TimeSpan? signOutWait = null) => new(
        () =>
        {
            Interlocked.Increment(ref starts);
            started.Release();
            return start();
        },
        () => new HelloMessage(DesktopMessage.Protocol, "6.0.0"),
        ui ?? new Late(),
        new AppHostEvents((_, _) => commands.Release(), onReady ?? (() => ready.Release()), () => died.Release(), () => gaveUp.Release()))
        {
            HandshakeTimeout = handshake ?? TimeSpan.FromSeconds(30),
            SignOutWait = signOutWait ?? TimeSpan.FromSeconds(10),
        };

    /// <summary>The thread pool, for a callback that may come after its test has ended and let go of its signals.</summary>
    private sealed class Late : SynchronizationContext
    {
        public override void Post(SendOrPostCallback d, object? state) => ThreadPool.QueueUserWorkItem(_ =>
        {
            try
            {
                d(state);
            }
            catch (ObjectDisposedException)
            {
                // The test is over; nobody waits for this one.
            }
        });
    }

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
                DesktopWire.Write(file, DesktopWire.Json, Encoding.UTF8.GetBytes(message));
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
    public void NothingGoesOutBeforeTheState()
    {
        var received = Path.ChangeExtension(frames, ".in");
        Saying("""{"m":"hello","protocol":1,"version":"6.0.0"}""");
        // cmd cannot copy its input byte for byte; PowerShell says the hello, then saves all it is sent.
        var shell = PowerShell(
            $"$o = [Console]::OpenStandardOutput(); $b = [IO.File]::ReadAllBytes('{frames}'); $o.Write($b, 0, $b.Length); "
            + $"$o.Flush(); $f = [IO.File]::Create('{received}'); [Console]::OpenStandardInput().CopyTo($f); $f.Close()");
        using var ui = new Held();
        AppHost? running = null;
        using var host = Host(() => shell, ui: ui, onReady: () => running!.Send(State()));
        running = host;
        var update = new ShowMessage(DesktopPage.Home);
        host.Start();
        ui.AwaitPost();

        host.Send(update);
        ui.RunOne();
        host.Send(update);
        host.Stop();

        Assert.Equal(["hello", "state", "show", "quit"], Kinds(received));
        File.Delete(received);
    }

    private static ProcessStartInfo PowerShell(string script) => new(
        Path.Combine(Environment.SystemDirectory, "WindowsPowerShell", "v1.0", "powershell.exe"),
        $"-NoProfile -NonInteractive -EncodedCommand {Convert.ToBase64String(Encoding.Unicode.GetBytes(script))}");

    private static StateMessage State()
    {
        for (var dir = new DirectoryInfo(AppContext.BaseDirectory); dir is not null; dir = dir.Parent)
        {
            var fixture = Path.Combine(dir.FullName, "desktop", "protocol", "state.json");
            if (File.Exists(fixture))
            {
                return (StateMessage)JsonSerializer.Deserialize(File.ReadAllBytes(fixture), DesktopJson.Default.DesktopMessage)!;
            }
        }

        throw new FileNotFoundException("desktop/protocol/state.json was not found above the test output directory");
    }

    private static List<string> Kinds(string path)
    {
        using var file = File.OpenRead(path);
        var kinds = new List<string>();
        while (file.Position < file.Length)
        {
            kinds.Add((string)JsonNode.Parse(DesktopWire.Read(file, DesktopWire.ToAppCap).Payload)!["m"]!);
        }

        return kinds;
    }

    [Fact]
    public void StoppingStartsNothingAgain()
    {
        using var host = Host(Hang);
        host.Start();
        using var app = Process.GetProcessById(host.ProcessId!.Value);
        _ = app.SafeHandle;

        host.Stop();

        Assert.True(app.HasExited);
        Assert.False(died.Wait(TimeSpan.FromSeconds(1), TestContext.Current.CancellationToken));
        Assert.Equal(1, starts);
    }

    private static void Kill(AppHost host)
    {
        using var app = Process.GetProcessById(host.ProcessId!.Value);
        app.Kill(entireProcessTree: true);
    }

    [Fact]
    public void AfterACancelledSignOutACrashStartsTheAppAgain()
    {
        using var host = Host(Hang, signOutWait: TimeSpan.FromMilliseconds(200));
        host.Start();
        Assert.True(Heard(started));
        host.SignOutAsked();
        Thread.Sleep(500);

        Kill(host);

        Assert.True(Heard(died));
        Assert.True(Heard(started));
    }

    [Fact]
    public void ACrashWhileTheSignOutIsStillOpenIsHeardAtOnceAndRestartedAfterTheWait()
    {
        using var host = Host(Hang, signOutWait: TimeSpan.FromSeconds(3));
        host.Start();
        Assert.True(Heard(started));
        host.SignOutAsked();

        Kill(host);

        Assert.True(Heard(died));
        Assert.Equal(1, starts);
        Assert.True(Heard(started));
        Assert.Equal(0, died.CurrentCount);
    }

    [Fact]
    public void ACrashDuringASignOutIsHeardOnceAndStartsNothing()
    {
        using var host = Host(Hang, signOutWait: TimeSpan.FromSeconds(1));
        host.Start();
        host.SignOutAsked();

        Kill(host);
        Assert.True(Heard(died));
        host.SignedOut();

        Assert.False(died.Wait(TimeSpan.FromSeconds(3), TestContext.Current.CancellationToken));
        Assert.Equal(1, starts);
        Assert.Equal(0, gaveUp.CurrentCount);
    }

    [Fact]
    public void ClosingTheJobEndsTheAppButNotWhatItOpened()
    {
        // Waits for a line, so that what it opens starts after it is in the job.
        var shell = PowerShell(
            "$null = [Console]::ReadLine(); $i = New-Object Diagnostics.ProcessStartInfo("
            + $"'{Path.Combine(Environment.SystemDirectory, "ping.exe")}', '-n 60 127.0.0.1'); $i.UseShellExecute = $false; "
            + "$i.RedirectStandardOutput = $true; [Console]::Out.WriteLine([Diagnostics.Process]::Start($i).Id); Start-Sleep 60");
        using var app = Process.Start(AppHost.Harden(shell, elevated: false))!;
        var job = KillOnClose.Create();
        KillOnClose.Add(job, app);
        app.StandardInput.WriteLine();
        app.StandardInput.Flush();
        using var opened = Process.GetProcessById(int.Parse(app.StandardOutput.ReadLine()!, CultureInfo.InvariantCulture));
        _ = opened.SafeHandle;

        job.Dispose();

        Assert.True(app.WaitForExit(TimeSpan.FromSeconds(30)));
        Assert.False(opened.WaitForExit(TimeSpan.FromSeconds(1)));
        opened.Kill();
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
