using System.Globalization;
using System.Text.RegularExpressions;
using Edgepad.Power;
using Edgepad.Protocol;

namespace Edgepad.Controls;

/// <summary>
/// Batteries of the connected devices Windows keeps no level for: HID devices with a standard battery field, Bluetooth
/// LE devices with the Battery Service, and the Cosmic Byte Helios mouse, the only device anything is written to.
/// <para>
/// One memory for the whole process (<see cref="Shared"/>), so no phone, reconnect or second phone asks a device again
/// sooner than <see cref="Every"/>. A device that cannot tell a level is looked at once while it stays connected. The
/// reads run in the background and only while a session has joined; <see cref="Append"/> itself only lists what is
/// connected.
/// </para>
/// </summary>
internal sealed partial class DeviceBatteries : IDisposable
{
    internal static readonly TimeSpan Every = TimeSpan.FromMinutes(10);

    // A device that has just appeared is still being set up.
    internal static readonly TimeSpan Settle = TimeSpan.FromSeconds(5);

    // A sleeping mouse does not answer, so its last level outlives one silent read. A receiver whose mouse is off looks the same.
    private const int SilentReads = 2;

    private const string HeliosName = "Cosmic Byte Helios";
    private const string HeliosKey = "helios";
    private const string BlePrefix = "ble:";

    private readonly Func<HashSet<string>> present;
    private readonly Func<string, CancellationToken, Task<Node?>> read;
    private readonly Func<TimeSpan, CancellationToken, Task> delay;
    private readonly Func<long> clock;
    private readonly Action<string> log;
    private readonly object gate = new();
    private int? heliosLevel; // Outlives the entry, so a reconnect does not bring a jump back.
    private readonly Dictionary<string, Entry> entries = new(StringComparer.OrdinalIgnoreCase);
    private readonly List<Action> listeners = [];
    private CancellationTokenSource stop = new();
    private string? logged;
    private bool running;

    internal DeviceBatteries(
        Func<HashSet<string>> present,
        Func<string, CancellationToken, Task<Node?>> read,
        Func<TimeSpan, CancellationToken, Task> delay,
        Func<long> clock,
        Action<string> log)
    {
        this.present = present;
        this.read = read;
        this.delay = delay;
        this.clock = clock;
        this.log = log;
    }

    public static DeviceBatteries Shared { get; } =
        new(Present, ReadDeviceAsync, Task.Delay, () => Environment.TickCount64, Log.Write);

    /// <summary>The background read in progress, or the last one.</summary>
    internal Task Refreshing { get; private set; } = Task.CompletedTask;

    /// <summary>
    /// A session that wants the list: <paramref name="changed"/> is raised when a read changes it. Disposing leaves;
    /// when the last one has, reading stops. What was read is kept for the next.
    /// </summary>
    public IDisposable Join(Action changed)
    {
        lock (gate)
        {
            listeners.Add(changed);
        }

        return new Membership(this, changed);
    }

    /// <summary>
    /// Adds the devices still connected that have a level, except those whose Bluetooth address is in
    /// <paramref name="listed"/>, and starts a read when one is due.
    /// </summary>
    public void Append(List<BatteryEntry> list, IReadOnlySet<string> listed)
    {
        lock (gate)
        {
            var here = present();
            foreach (var gone in entries.Keys.Where(id => !here.Contains(id)).ToList())
            {
                entries.Remove(gone);
            }

            var now = clock();
            foreach (var id in here)
            {
                if (!entries.ContainsKey(id))
                {
                    entries[id] = new Entry { DueAt = now + (long)Settle.TotalMilliseconds };
                }
            }

            foreach (var d in Visible())
            {
                if (!(d.Address is { } address && listed.Contains(address)))
                {
                    list.Add(new BatteryEntry(d.Kind, d.Level, false, d.Name));
                }
            }

            // A new device is waited for, one already read only asked again once it is due.
            if (!running && listeners.Count > 0 && entries.Values.Any(e => !e.Done && (!e.Asked || e.DueAt <= now)))
            {
                running = true;
                var token = stop.Token;
                Refreshing = Task.Run(() => RefreshAsync(token));
            }
        }
    }

    public void Dispose()
    {
        lock (gate)
        {
            listeners.Clear();
            stop.Cancel();
            stop.Dispose();
            stop = new CancellationTokenSource();
        }
    }

    private void Leave(Action changed)
    {
        lock (gate)
        {
            if (listeners.Remove(changed) && listeners.Count == 0)
            {
                stop.Cancel();
                stop.Dispose();
                stop = new CancellationTokenSource();
            }
        }
    }

    private async Task RefreshAsync(CancellationToken token)
    {
        try
        {
            List<Device> before;
            lock (gate)
            {
                before = Visible();
            }

            while (!token.IsCancellationRequested)
            {
                string? id = null;
                Entry? entry = null;
                long wait = 0;
                lock (gate)
                {
                    var now = clock();
                    var next = entries.Where(e => !e.Value.Done && (!e.Value.Asked || e.Value.DueAt <= now))
                        .OrderBy(e => e.Value.DueAt)
                        .FirstOrDefault();
                    if (next.Value is null)
                    {
                        break;
                    }

                    wait = next.Value.DueAt - now;
                    if (wait <= 0)
                    {
                        (id, entry) = (next.Key, next.Value);
                        entry.Asked = true;
                        entry.DueAt = now + (long)Every.TotalMilliseconds;
                    }
                }

                if (id is null || entry is null)
                {
                    await delay(TimeSpan.FromMilliseconds(wait), token).ConfigureAwait(false);
                    continue;
                }

                await AskAsync(id, entry, token).ConfigureAwait(false);
            }

            bool differs;
            Action[] toTell;
            lock (gate)
            {
                differs = !Visible().SequenceEqual(before);
                toTell = [.. listeners];
            }

            if (differs)
            {
                foreach (var changed in toTell)
                {
                    changed();
                }
            }
        }
        catch (Exception) when (token.IsCancellationRequested)
        {
            // The last phone left during the read: nothing went wrong.
        }
        catch (Exception e)
        {
            // Top-level boundary of the background read: what is known stays.
            LogOnce($"Device batteries unreadable: {e.GetType().Name}");
        }
        finally
        {
            lock (gate)
            {
                running = false;
            }
        }
    }

    private async Task AskAsync(string id, Entry entry, CancellationToken token)
    {
        Node? node = null;
        var failed = false;
        try
        {
            node = await read(id, token).ConfigureAwait(false);
        }
        catch (Exception e) when (!token.IsCancellationRequested)
        {
            failed = true;
            LogOnce($"Device battery unreadable: {e.GetType().Name}");
        }

        // An entry dropped meanwhile is not read again, so what is written to it here is never seen.
        lock (gate)
        {
            // Nothing there to ask, or a device that cannot tell: not opened again while it stays connected.
            entry.Done = !failed && node is not { CanReport: true };
            entry.Node = node ?? entry.Node;
            if (node?.Level is { } level)
            {
                if (node.Key == HeliosKey)
                {
                    heliosLevel = HeliosLevel(heliosLevel, level, node.Receiver);
                }

                entry.Level = level;
                entry.Silent = 0;
            }
            else if (++entry.Silent >= SilentReads)
            {
                entry.Level = null;
            }
        }
    }

    /// <summary>One device per vendor and product (the Helios's cable and receiver ids being one), only those with a level.</summary>
    private List<Device> Visible() =>
        entries.Values.Where(e => e.Node is not null)
            .GroupBy(e => e.Node!.Key)
            .Where(g => g.Any(e => e.Level is not null))
            .OrderBy(g => g.Key, StringComparer.Ordinal)
            .Select(g => new Device(
                // Mice and keyboards often carry both collections (macro keys, a scroll dial); the mouse one wins.
                g.Select(e => e.Node!.Kind).OrderBy(Rank).First(),
                g.Select(e => e.Node!.Name).FirstOrDefault(n => n.Length > 0) ?? "",
                // The Helios's newest kept level, not an older one its other id still holds.
                g.Key == HeliosKey ? heliosLevel!.Value : g.First(e => e.Level is not null).Level!.Value,
                g.Select(e => e.Node!.Address).FirstOrDefault(a => a is not null)))
            .ToList();

    private static int Rank(string kind) => kind == BatteryKind.Mouse ? 0 : kind == BatteryKind.Other ? 2 : 1;

    private void LogOnce(string message)
    {
        if (Interlocked.Exchange(ref logged, message) != message)
        {
            log(message);
        }
    }

    /// <summary>What a HID interface is, from its ids and the usage of its top collection.</summary>
    internal static Node HidNode(ushort vid, ushort pid, ushort page, ushort usage, string product, bool canReport, int? level)
    {
        if (IsHelios(vid, pid))
        {
            return new Node(HeliosKey, BatteryKind.Mouse, HeliosName, canReport, level, Receiver: vid == 0xA8A5);
        }

        var kind = (page, usage) switch
        {
            (1, 2) => BatteryKind.Mouse,
            (1, 6) => BatteryKind.Keyboard,
            _ => BatteryKind.Other,
        };
        return new Node(string.Create(CultureInfo.InvariantCulture, $"{vid:x4}:{pid:x4}"), kind, product, canReport, level);
    }

    internal static bool IsHelios(ushort vid, ushort pid) => vid is 0xA8A4 or 0xA8A5 && pid == 0x2255;

    // On its receiver the mouse answers a few points apart within seconds (89, then 93), so only a charge-sized rise counts.
    internal static int HeliosLevel(int? kept, int read, bool receiver) =>
        receiver && kept is { } last && read > last && read < last + 10 ? last : read;

    /// <summary>The name is asked only of a device that can tell its level; the Helios's is known.</summary>
    internal static bool AsksName(int batteryFields, bool helios) => batteryFields > 0 && !helios;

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

    /// <summary>One thing asked: a HID interface or a Bluetooth LE device. <paramref name="Key"/> joins the parts of one device.</summary>
    internal sealed record Node(string Key, string Kind, string Name, bool CanReport, int? Level, string? Address = null, bool Receiver = false);

    private sealed record Device(string Kind, string Name, int Level, string? Address);

    private sealed class Entry
    {
        public Node? Node { get; set; }

        public int? Level { get; set; }

        public int Silent { get; set; }

        public bool Asked { get; set; }

        public bool Done { get; set; }

        public long DueAt { get; set; }
    }

    private sealed class Membership(DeviceBatteries owner, Action changed) : IDisposable
    {
        public void Dispose() => owner.Leave(changed);
    }
}
