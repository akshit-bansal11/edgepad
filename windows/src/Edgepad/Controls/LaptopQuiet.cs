using Edgepad.Trust;
using NAudio.CoreAudioApi;

namespace Edgepad.Controls;

/// <summary>What <see cref="LaptopQuiet"/> needs of the speakers, a device at a time by its id.</summary>
internal interface IOutputMute
{
    /// <summary>The default output's id, or null when there is none.</summary>
    string? DefaultId();

    /// <summary>Null when the device is not there.</summary>
    bool? Muted(string id);

    bool SetMute(string id, bool muted);

    /// <summary><paramref name="unmuted"/> runs, on any thread, each time the device is seen not muted.</summary>
    IDisposable? WatchUnmute(string id, Action unmuted);
}

/// <summary>
/// The laptop's speakers, quiet while a phone plays its sound. Only a mute of its own making is ever undone: an output
/// muted before stays muted, and once the owner unmutes by hand it is left to them. A marker file names the muted
/// device while the mute lasts, so that a start after a crash puts it back. Any thread.
/// </summary>
internal sealed class LaptopQuiet(IOutputMute outputs, string marker) : IDisposable
{
    private readonly Lock gate = new();
    private int holders;
    private string? seen;
    private string? mine;
    private IDisposable? watch;

    // Set by the device's notification, which takes no lock: unregistering waits for it.
    private volatile bool touched;

    public static LaptopQuiet Shared { get; } = new(
        new AudioEndpoint(DataFlow.Render),
        Path.Combine(UserFolder.Current, "muted-output.txt"));

    /// <summary>The default output's id, or null when there is none.</summary>
    public string? Output() => outputs.DefaultId();

    /// <summary>Mutes the default output, unless someone already holds it.</summary>
    public void Hold()
    {
        lock (gate)
        {
            if (++holders == 1)
            {
                Mute();
            }
        }
    }

    /// <summary>After a change of default output: the old one is restored and the new one muted.</summary>
    public void Follow()
    {
        lock (gate)
        {
            if (holders > 0 && outputs.DefaultId() != seen)
            {
                Restore();
                Mute();
            }
        }
    }

    public void LetGo()
    {
        lock (gate)
        {
            if (holders > 0 && --holders == 0)
            {
                Restore();
            }
        }
    }

    public void Dispose() => End();

    /// <summary>Edgepad is quitting: whoever holds it, the speakers go back now.</summary>
    public void End()
    {
        lock (gate)
        {
            if (holders > 0)
            {
                holders = 0;
                Restore();
            }
        }
    }

    /// <summary>At start: a marker left behind is a mute an earlier run never undid.</summary>
    public void Recover()
    {
        lock (gate)
        {
            try
            {
                if (holders == 0 && File.Exists(marker) && outputs.SetMute(File.ReadAllText(marker), false))
                {
                    File.Delete(marker);
                }
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                Log.Write($"The muted speakers' marker could not be read: {e.Message}");
            }
        }
    }

    // Under gate.
    private void Mute()
    {
        touched = false;
        seen = outputs.DefaultId();
        if (seen is not { } id || outputs.Muted(id) != false)
        {
            return;
        }

        // ponytail: the marker holds one device; a restore that failed on an unplugged one is forgotten by the next mute.
        try
        {
            Directory.CreateDirectory(Path.GetDirectoryName(marker)!);
            File.WriteAllText(marker, id);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            // A mute that could not be undone after a crash is not made: the sound goes on both.
            Log.Write($"The speakers are not muted, their marker could not be written: {e.Message}");
            return;
        }

        if (!outputs.SetMute(id, true))
        {
            Forget();
            return;
        }

        mine = id;
        watch = outputs.WatchUnmute(id, () =>
        {
            touched = true;
            Forget();
        });
    }

    // Under gate.
    private void Restore()
    {
        watch?.Dispose();
        watch = null;
        if (mine is { } id && !touched)
        {
            // Unmuted already, by hand before the notification came: nothing to do.
            var muted = outputs.Muted(id);
            if (muted == false || (muted == true && outputs.SetMute(id, false)))
            {
                Forget();
            }
        }

        mine = null;
        seen = null;
    }

    private void Forget()
    {
        try
        {
            File.Delete(marker);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The muted speakers' marker could not be removed: {e.Message}");
        }
    }
}
