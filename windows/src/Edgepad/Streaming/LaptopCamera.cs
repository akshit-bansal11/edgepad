using System.Collections.Concurrent;
using Edgepad.Protocol;
using Edgepad.Trust;

namespace Edgepad.Streaming;

/// <summary>
/// Where "a phone uses this laptop's camera" stands. <paramref name="Phone"/> is the phone holding the camera, or null;
/// <paramref name="Reason"/> is the last thing told to a phone, <see cref="MediaCode.Live"/> while pictures leave.
/// </summary>
internal readonly record struct LaptopCameraStatus(bool On, string? Phone, MediaCode? Reason)
{
    public bool Live => Phone is not null && Reason == MediaCode.Live;
}

/// <summary>
/// The owner's switch "Let phones use this laptop's camera" (<c>laptop-camera.txt</c>, off when unset), and the one view
/// that may hold the camera at a time. One per settings folder, for the sessions and for whatever shows the switch.
/// Any thread; the events are raised on the thread that made the change.
/// </summary>
internal sealed class LaptopCamera
{
    private static readonly ConcurrentDictionary<string, LaptopCamera> Folders = new(StringComparer.OrdinalIgnoreCase);

    /// <summary>How long a phone that reconnects waits for its own earlier view to let the camera go.</summary>
    private static readonly TimeSpan OwnWait = TimeSpan.FromSeconds(2);

    private readonly Setting setting;
    private readonly object gate = new();
    private object? holder;
    private string? address;
    private string? phone;
    private MediaCode? reason;
    private Action? stop;

    private LaptopCamera(string path) => setting = new Setting(path);

    public static LaptopCamera In(string directory) =>
        Folders.GetOrAdd(directory, folder => new LaptopCamera(Path.Combine(folder, "laptop-camera.txt")));

    /// <summary>The switch moved.</summary>
    public event Action? Switched;

    /// <summary>The switch, the holder or the reason changed.</summary>
    public event Action? Changed;

    public bool Enabled => setting.Enabled;

    public LaptopCameraStatus Status
    {
        get
        {
            lock (gate)
            {
                return new(Enabled, phone, reason);
            }
        }
    }

    /// <summary>Takes effect at once; off stops a view. False means the next launch will not remember it.</summary>
    public bool Set(bool on)
    {
        var saved = setting.Set(on);
        Switched?.Invoke();
        Changed?.Invoke();
        return saved;
    }

    /// <summary>Holds the camera for <paramref name="who"/>; false while another phone has it.</summary>
    internal bool TryTake(object who, string from, string name)
    {
        lock (gate)
        {
            var until = Environment.TickCount64 + (long)OwnWait.TotalMilliseconds;
            while (holder is not null)
            {
                var left = until - Environment.TickCount64;
                if (address != from || left <= 0)
                {
                    return false;
                }

                Monitor.Wait(gate, (int)left);
            }

            (holder, address, phone, reason) = (who, from, name, null);
        }

        Changed?.Invoke();
        return true;
    }

    /// <summary>How the owner stops the view <paramref name="who"/> holds.</summary>
    internal void StopWith(object who, Action action)
    {
        lock (gate)
        {
            if (holder == who)
            {
                stop = action;
            }
        }
    }

    /// <summary>Stops the view that holds the camera, as its card's Stop does.</summary>
    public void StopHolder()
    {
        Action? action;
        lock (gate)
        {
            action = stop;
        }

        action?.Invoke();
    }

    internal void Report(object who, MediaCode code)
    {
        lock (gate)
        {
            if (holder != who || reason == code)
            {
                return;
            }

            reason = code;
        }

        Changed?.Invoke();
    }

    internal void Release(object who)
    {
        lock (gate)
        {
            if (holder != who)
            {
                return;
            }

            (holder, address, phone, stop) = (null, null, null, null);
            Monitor.PulseAll(gate);
        }

        Changed?.Invoke();
    }

    private sealed class Setting(string path) : SwitchFile(path, "laptop camera", whenUnset: false);
}
