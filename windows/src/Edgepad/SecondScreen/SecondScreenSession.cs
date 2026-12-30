using System.Collections.Concurrent;
using System.Diagnostics;
using Edgepad.Streaming;
using Microsoft.Win32;

namespace Edgepad.SecondScreen;

/// <summary>
/// Act as display on this laptop: <see cref="SecondScreenRules"/> carried out on Windows. One thread of its own makes every call,
/// one at a time, so no caller's thread waits for Windows. Ending takes the monitor away at once, whatever is under way.
/// </summary>
internal sealed class SecondScreenSession : IDisposable
{
    private readonly VirtualScreen screen;
    private readonly SecondScreenRules rules;
    private readonly Func<LockState> desktop;
    private readonly BlockingCollection<Action> work = [];
    private readonly Thread worker;
    private readonly System.Threading.Timer ticks;

    // The worker's own.
    private List<DisplayPaths.ActivePath>? before;
    private ScreenId? ours;
    private (int Width, int Height, int Refresh) size;
    private (SecondScreenPhase Phase, SecondScreenMode Mode) told;

    private volatile bool ended;
    private volatile Task removing = Task.CompletedTask;
    private int tickWaiting;
    private bool disposed;

    internal SecondScreenSession(VirtualScreen screen, TimeProvider clock, Func<LockState> desktop)
    {
        this.screen = screen;
        this.desktop = desktop;
        rules = new(clock);
        worker = new(Run) { IsBackground = true, Name = "second screen" };
        worker.Start();
        ticks = new(_ => Tick(), null, TimeSpan.FromMilliseconds(250), TimeSpan.FromMilliseconds(250));
        screen.Lost += OnLost;
        SystemEvents.DisplaySettingsChanged += OnDisplays;
        SystemEvents.PowerModeChanged += OnPower;
        SystemEvents.SessionEnding += OnSessionEnding;
    }

    /// <summary>Raised on its own thread when the phase or the mode changes; Off means it has ended.</summary>
    public event Action<SecondScreenPhase, SecondScreenMode>? Changed;

    /// <summary>Null when the driver is not installed or speaks another version.</summary>
    public static SecondScreenSession? Open(out DriverState state) =>
        VirtualScreen.Open(out state) is { } screen ? new(screen, TimeProvider.System, DesktopGate.Now) : null;

    public (SecondScreenPhase Phase, SecondScreenMode Mode) State => (rules.Phase, rules.Mode);

    /// <summary>Our monitor while it is there; read it after a <see cref="Changed"/> or a finished task.</summary>
    public ScreenId? Monitor => ours;

    /// <summary>Adds the monitor at this size and rate, in this mode. The task ends when Windows has done it.</summary>
    public Task Start(SecondScreenMode mode, int width, int height, int refresh)
    {
        ended = false;
        return Post(() =>
        {
            if (rules.Phase == SecondScreenPhase.Off)
            {
                size = (width, height, refresh);
                Do(rules.Start(mode));
            }
        });
    }

    public Task Choose(SecondScreenMode mode) => Post(() => Do(rules.Choose(mode)));

    /// <summary>The phone's user sees the picture: Phone only stays.</summary>
    public Task Keep() => Post(() => Do(rules.Keep()));

    /// <summary>A sign of life from the phone. Five seconds without one ends it.</summary>
    public void Alive() => rules.Alive();

    public Task End()
    {
        ended = true;
        removing = Task.Run(screen.Remove);
        return Post(() => Do(rules.End()));
    }

    public void Dispose()
    {
        if (disposed)
        {
            return;
        }

        disposed = true;
        SystemEvents.DisplaySettingsChanged -= OnDisplays;
        SystemEvents.PowerModeChanged -= OnPower;
        SystemEvents.SessionEnding -= OnSessionEnding;
        screen.Lost -= OnLost;
        ticks.Dispose();
        _ = End();
        work.CompleteAdding();
        var done = worker.Join(TimeSpan.FromSeconds(10));
        // Closing the handle takes the monitor away even if the thread is stuck in Windows.
        screen.Dispose();
        if (done)
        {
            work.Dispose();
        }
    }

    private void OnLost() => _ = End();

    private void OnDisplays(object? sender, EventArgs e) => _ = Post(Observe);

    private void OnPower(object sender, PowerModeChangedEventArgs e)
    {
        if (e.Mode == PowerModes.Suspend)
        {
            _ = End();
        }
    }

    private void OnSessionEnding(object sender, SessionEndingEventArgs e) => _ = End();

    private void Tick()
    {
        if (Interlocked.Exchange(ref tickWaiting, 1) != 0)
        {
            return;
        }

        _ = Post(() =>
        {
            Volatile.Write(ref tickWaiting, 0);
            if (rules.Phase != SecondScreenPhase.Off)
            {
                Do(rules.Desktop(desktop() == LockState.Open));
                Do(rules.Tick());
            }
        });
    }

    private Task Post(Action action)
    {
        var done = new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously);
        try
        {
            work.Add(() =>
            {
                try
                {
                    action();
                    Tell();
                    done.SetResult();
                }
                catch (Exception e)
                {
                    // Whatever went wrong, the laptop's own screen comes first.
                    Log.Write($"second screen failed: {e}");
                    screen.Remove();
                    _ = rules.End();
                    Tell();
                    done.SetException(e);
                }
            });
        }
        catch (Exception e) when (e is InvalidOperationException or ObjectDisposedException)
        {
            done.SetCanceled();
        }

        return done.Task;
    }

    private void Run()
    {
        foreach (var item in work.GetConsumingEnumerable())
        {
            item();
        }
    }

    private void Tell()
    {
        var now = (rules.Phase, rules.Mode);
        if (now != told)
        {
            told = now;
            Changed?.Invoke(now.Phase, now.Mode);
        }
    }

    private void Do(SecondScreenAct act)
    {
        switch (act.Step)
        {
            case SecondScreenStep.Add:
                Add(act.Mode);
                break;
            case SecondScreenStep.Apply:
                Apply(act.Mode);
                break;
            case SecondScreenStep.Remove:
                screen.Remove();
                ours = null;
                break;
            case SecondScreenStep.End:
                PutBack();
                break;
        }
    }

    private void Add(SecondScreenMode mode)
    {
        removing.Wait();
        if (ended)
        {
            return;
        }

        before ??= DisplayPaths.Read();
        ours = before.Count == 0 ? null : screen.Add(size.Width, size.Height, size.Refresh);
        if (ours is not { } monitor || !Within(TimeSpan.FromSeconds(10), () => ended || DisplayPaths.Listed(monitor)))
        {
            Do(rules.End());
            return;
        }

        Apply(mode);
    }

    private void Apply(SecondScreenMode mode)
    {
        if (ended)
        {
            // An End overtaken during Add: what was just added goes again.
            screen.Remove();
            return;
        }

        if (before is null || ours is not { } monitor)
        {
            return;
        }

        _ = DisplayPaths.Apply(mode, before, monitor, size.Width, size.Height, size.Refresh);
        if (DisplayPaths.Current(before, monitor) is { } actual)
        {
            Do(rules.Applied(mode, actual));
        }
    }

    private void Observe()
    {
        if (!ended && before is not null && ours is { } monitor && DisplayPaths.Listed(monitor)
            && DisplayPaths.Current(before, monitor) is { } actual)
        {
            Do(rules.Observed(actual));
        }
    }

    private void PutBack()
    {
        removing.Wait();
        screen.Remove();
        if (before is not null)
        {
            if (ours is { } monitor)
            {
                _ = Within(TimeSpan.FromSeconds(5), () => !DisplayPaths.Listed(monitor));
            }

            DisplayPaths.Restore(before);
        }

        ours = null;
        before = null;
    }

    private static bool Within(TimeSpan limit, Func<bool> condition)
    {
        var started = Stopwatch.GetTimestamp();
        while (!condition())
        {
            if (Stopwatch.GetElapsedTime(started) >= limit)
            {
                return false;
            }

            Thread.Sleep(50);
        }

        return true;
    }
}
