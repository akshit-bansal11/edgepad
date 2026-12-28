using System.Globalization;
using System.Text.RegularExpressions;
using Edgepad.Power;
using Edgepad.Protocol;

namespace Edgepad.Controls;

/// <summary>
/// Batteries of the connected devices Windows keeps no level for: HID devices with a standard battery field, Bluetooth
/// LE devices with the Battery Service, and the Cosmic Byte Helios mouse, the only device anything is written to.
/// The slow reads run in the background. Each <see cref="Append"/> only lists what is connected, so a device that is
/// gone leaves at once, and a new one starts a read at once.
/// </summary>
internal sealed partial class DeviceBatteries : IDisposable
{
    internal static readonly TimeSpan Every = TimeSpan.FromMinutes(5);

    // A sleeping mouse does not answer, so its last level stays for a while. A receiver whose mouse is off looks the same.
    internal static readonly TimeSpan SilentFor = TimeSpan.FromMinutes(15);

    private static readonly TimeSpan HidLimit = TimeSpan.FromSeconds(1);
    private static readonly TimeSpan BleLimit = TimeSpan.FromSeconds(5);
    private const string HeliosName = "Cosmic Byte Helios";
    private const string HeliosKey = "helios";
    private const string BlePrefix = "ble:";

    private readonly Func<HashSet<string>> present;
    private readonly Func<CancellationToken, Task<List<Device>>> scan;
    private readonly Func<long> clock;
    private readonly Action changed;
    private readonly Action<string> log;
    private readonly object gate = new();
    private readonly CancellationTokenSource stop = new();
    private readonly CancellationToken stopped;
    private List<Device> devices = [];
    private HashSet<string> known = new(StringComparer.OrdinalIgnoreCase);
    private long? startedAt;
    private bool running;
    private bool disposed;

    public DeviceBatteries(Action changed, Action<string> log)
        : this(Present, token => ScanAsync(log, token), () => Environment.TickCount64, changed, log)
    {
    }

    internal DeviceBatteries(
        Func<HashSet<string>> present,
        Func<CancellationToken, Task<List<Device>>> scan,
        Func<long> clock,
        Action changed,
        Action<string> log)
    {
        this.present = present;
        this.scan = scan;
        this.clock = clock;
        this.changed = changed;
        this.log = log;
        stopped = stop.Token;
    }

    /// <summary>The background read in progress, or the last one.</summary>
    internal Task Refreshing { get; private set; } = Task.CompletedTask;

    /// <summary>
    /// Adds the devices still connected with a level from the last read, except those whose Bluetooth address is in
    /// <paramref name="listed"/>. Starts a read when something new is connected or the last one is <see cref="Every"/> old.
    /// </summary>
    public void Append(List<BatteryEntry> entries, IReadOnlySet<string> listed)
    {
        var here = present();
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            devices.RemoveAll(d => !d.Ids.Any(here.Contains));
            var now = clock();
            if (!running && (startedAt is not { } at || now - at >= Every.TotalMilliseconds || !here.IsSubsetOf(known)))
            {
                running = true;
                startedAt = now;
                known = here;
                Refreshing = Task.Run(RefreshAsync);
            }
            else
            {
                // What left is new again when it returns; what arrived during a read is still new on the next call.
                known.IntersectWith(here);
            }

            foreach (var d in devices)
            {
                if (d.Level is { } level && now - d.Answered < SilentFor.TotalMilliseconds
                    && !(d.Address is { } address && listed.Contains(address)))
                {
                    entries.Add(new BatteryEntry(d.Kind, level, false, d.Name));
                }
            }
        }
    }

    public void Dispose()
    {
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            disposed = true;
        }

        stop.Cancel();
        stop.Dispose();
    }

    private async Task RefreshAsync()
    {
        try
        {
            var found = await scan(stopped).ConfigureAwait(false);
            bool differs;
            lock (gate)
            {
                if (disposed)
                {
                    return;
                }

                var next = Merge(devices, found, clock());
                differs = !next.Select(Shown).SequenceEqual(devices.Select(Shown));
                devices = next;
            }

            if (differs)
            {
                changed();
            }
        }
        catch (Exception) when (stopped.IsCancellationRequested)
        {
            // The phone left during the read: nothing went wrong.
        }
        catch (Exception e)
        {
            // Top-level boundary of the background read: the last list stays.
            log($"Device batteries unreadable: {e.GetType().Name}");
        }
        finally
        {
            lock (gate)
            {
                running = false;
            }
        }

        static (string, string, string, int?) Shown(Device d) => (d.Key, d.Kind, d.Name, d.Level);
    }

    /// <summary>A device that did not answer keeps its last level and the time it gave it; one never heard from is left out.</summary>
    internal static List<Device> Merge(List<Device> previous, List<Device> found, long now)
    {
        List<Device> next = [];
        foreach (var d in found)
        {
            if (d.Level is not null)
            {
                next.Add(d with { Answered = now });
            }
            else if (previous.Find(p => p.Key == d.Key) is { } last)
            {
                next.Add(d with { Level = last.Level, Answered = last.Answered });
            }
        }

        return next;
    }

    /// <summary>One device per vendor and product, the Helios's cable and receiver ids being one.</summary>
    internal static List<Device> Group(IEnumerable<HidNode> nodes) =>
        nodes.GroupBy(n => IsHelios(n.Vid, n.Pid) ? HeliosKey : string.Create(CultureInfo.InvariantCulture, $"{n.Vid:x4}:{n.Pid:x4}"))
            .Select(g => new Device(
                g.Key,
                g.Select(n => n.Path).ToArray(),
                null,
                g.Key == HeliosKey ? BatteryKind.Mouse : KindOf(g),
                g.Key == HeliosKey ? HeliosName : g.Select(n => n.Product).FirstOrDefault(p => p.Length > 0) ?? "",
                g.Select(n => n.Level).FirstOrDefault(l => l is not null)))
            .ToList();

    private static string KindOf(IEnumerable<HidNode> nodes)
    {
        // Mice and keyboards often carry both collections (macro keys, a scroll dial); the mouse one wins.
        if (nodes.Any(n => n is { UsagePage: 1, Usage: 2 }))
        {
            return BatteryKind.Mouse;
        }

        return nodes.Any(n => n is { UsagePage: 1, Usage: 6 }) ? BatteryKind.Keyboard : BatteryKind.Other;
    }

    internal static bool IsHelios(ushort vid, ushort pid) => vid is 0xA8A4 or 0xA8A5 && pid == 0x2255;

    /// <summary>
    /// A generic "Battery Strength" uses the range the device declares; the Battery System charge usages are percentages
    /// already. Null for a value outside its range.
    /// </summary>
    internal static int? ToPercent(ushort page, uint raw, int min, int max)
    {
        if (page == 0x85 || max <= min)
        {
            return raw <= 100 ? (int)raw : null;
        }

        if (raw < min || raw > max)
        {
            return null;
        }

        return (int)Math.Round(100.0 * ((long)raw - min) / ((long)max - min));
    }

    /// <summary>False for a short report and for the other packets the mouse sends by itself. Byte 9 is the percentage.</summary>
    internal static bool TryHeliosReply(ReadOnlySpan<byte> reply, out int? percent)
    {
        percent = null;
        if (reply.Length < 10 || reply[1] != 0xAA || reply[2] != 0x30)
        {
            return false;
        }

        percent = reply[9] <= 100 ? reply[9] : null;
        return true;
    }

    [GeneratedRegex("hid#vid_([0-9a-f]{4})&pid_([0-9a-f]{4})", RegexOptions.IgnoreCase | RegexOptions.CultureInvariant)]
    private static partial Regex UsbHidPath();

    internal sealed record Device(
        string Key, string[] Ids, string? Address, string Kind, string Name, int? Level, long Answered = 0);

    internal sealed record HidNode(string Path, ushort Vid, ushort Pid, ushort UsagePage, ushort Usage, string Product, int? Level);
}
