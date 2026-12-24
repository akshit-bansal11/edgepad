using Edgepad.Net;
using Edgepad.Transfer;

namespace Edgepad.Network;

/// <summary>The radio half of the direct link; a fake in tests.</summary>
internal interface IDirectRadio
{
    /// <summary>
    /// Brings up the lab's <paramref name="way"/> and returns this laptop's address in the group; null when it cannot.
    /// <paramref name="peer"/> is the linked phone's Wi-Fi Direct name, never logged. Blocks.
    /// </summary>
    string? Start(string ssid, string passphrase, int way, string peer);

    /// <summary>The group's frequency in MHz, or 0 and why it is not known. Asked once the group is up.</summary>
    (int Mhz, string Why) Frequency();

    /// <summary>Takes the group down. Safe when none is up.</summary>
    void Stop();

    /// <summary>Whether a group started here is still up: not stopped, not aborted by Windows.</summary>
    bool Up { get; }
}

/// <summary>
/// The one direct link of this laptop: at most one group, for the session that asked for it, taken down when that
/// session ends or when no transfer socket has used it for <see cref="IdleLimit"/>. Idle, it holds no timer and no
/// radio. A process that dies takes the group with it, as Windows drops a publisher with its process.
/// </summary>
internal sealed class DirectHost(IDirectRadio radio, Func<long>? clock = null) : IDisposable
{
    /// <summary>How long the group stays up with no transfer socket, so a join or the next batch finds it.</summary>
    internal static readonly TimeSpan IdleLimit = TimeSpan.FromSeconds(60);

    /// <summary>The least time between two starts, however often a phone asks.</summary>
    internal static readonly TimeSpan StartSpacing = TimeSpan.FromSeconds(10);

    private readonly Func<long> now = clock ?? (() => Environment.TickCount64);
    private readonly Lock gate = new();

    // Start and Stop of the radio never overlap. Never taken while holding gate.
    private readonly Lock radioGate = new();

    private object? owner;
    private string offer = "";
    private int ownerWay;
    private bool starting;
    private long? lastStart;
    private long? idleSince;
    private Func<bool>? inUse;
    private System.Threading.Timer? watch;

    /// <summary>
    /// The TEXT 60 payload for <paramref name="asker"/>, starting the group when none is up; empty when there is none to
    /// give. Blocks while the radio starts.
    /// </summary>
    /// <param name="alive">False once the asker has ended.</param>
    /// <param name="busy">Whether a transfer socket is attached to the asker now.</param>
    /// <param name="ask">TEXT 59's payload, <c>way\nphone name</c>; empty is way 1.</param>
    public string Ask(object asker, Func<bool> alive, Func<bool> busy, string ask = "")
    {
        var parts = ask.Split('\n');
        var way = int.TryParse(parts[0], out var named) ? named : 1;
        var peer = parts.Length > 1 ? parts[1] : "";
        bool another;
        lock (gate)
        {
            another = ReferenceEquals(owner, asker) && ownerWay != way;
        }

        // The phone went on to its next way: the last one goes first, and the spacing is not for this.
        if (another)
        {
            Stop(asker);
            lock (gate)
            {
                lastStart = null;
            }
        }

        var held = false;
        lock (gate)
        {
            if (!alive())
            {
                return "";
            }

            if (ReferenceEquals(owner, asker) && offer.Length > 0)
            {
                idleSince = null;
                held = true;
            }
        }

        if (held)
        {
            return OfferFor(asker);
        }

        lock (gate)
        {
            if (owner is not null || starting || now() - lastStart < (long)StartSpacing.TotalMilliseconds)
            {
                return "";
            }

            owner = asker;
            ownerWay = way;
            inUse = busy;
            starting = true;
            lastStart = now();
        }

        var (ssid, passphrase) = DirectOffer.NewCredentials();
        string? ip = null;
        (int Mhz, string Why) group = (0, "");
        var failed = false;
        try
        {
            lock (radioGate)
            {
                ip = radio.Start(ssid, passphrase, way, peer);
                if (ip is not null)
                {
                    group = radio.Frequency();
                }
            }
        }
        finally
        {
            lock (gate)
            {
                starting = false;
                if (ip is not null && ReferenceEquals(owner, asker) && alive())
                {
                    // Held to the phone's own rule, so a strange adapter address is never offered.
                    offer = DirectOffer.Parse(DirectOffer.Format(ssid, passphrase, ip, group.Mhz))?.Format() ?? "";
                    // Way 2 pairs by device name, so the phone must know which peer is this laptop.
                    if (way == 2 && offer.Length > 0)
                    {
                        offer = $"{offer}\n{System.Net.Dns.GetHostName()}";
                    }
                }

                if (offer.Length > 0)
                {
                    idleSince = null;
                    var every = TimeSpan.FromSeconds(5);
                    watch = new System.Threading.Timer(_ => Tick(), null, every, every);
                    Log.Write(group.Mhz > 0
                        ? $"Direct link started, offering {group.Mhz} MHz"
                        : $"Direct link started, no frequency to offer: {group.Why}");
                }
                else
                {
                    owner = null;
                    failed = true;
                }
            }

            if (failed)
            {
                StopRadio();
            }
        }

        return OfferFor(asker);
    }

    /// <summary>Whether <paramref name="local"/> is this laptop's address in the group offered.</summary>
    public bool Serves(System.Net.IPAddress? local)
    {
        if (local is null)
        {
            return false;
        }

        var address = local.IsIPv4MappedToIPv6 ? local.MapToIPv4() : local;
        lock (gate)
        {
            return offer.Contains($"\n{address}\n", StringComparison.Ordinal);
        }
    }

    // The offer held for this asker, never one whose group has stopped or been aborted.
    private string OfferFor(object asker)
    {
        lock (gate)
        {
            if (!ReferenceEquals(owner, asker))
            {
                return "";
            }

            if (radio.Up)
            {
                return offer;
            }

            Clear();
        }

        StopRadio();
        return "";
    }

    /// <summary>Takes the group down if <paramref name="asker"/> holds it.</summary>
    public void Stop(object asker)
    {
        lock (gate)
        {
            if (!ReferenceEquals(owner, asker))
            {
                return;
            }

            // A start still running sees this and stops the radio itself.
            var running = starting;
            Clear();
            if (running)
            {
                return;
            }
        }

        StopRadio();
    }

    /// <summary>The watchdog's step: stops a group nothing has used for <see cref="IdleLimit"/>.</summary>
    internal void Tick()
    {
        object idle;
        lock (gate)
        {
            if (owner is null || offer.Length == 0 || inUse is null)
            {
                return;
            }

            if (inUse())
            {
                idleSince = null;
                return;
            }

            idleSince ??= now();
            if (now() - idleSince < (long)IdleLimit.TotalMilliseconds)
            {
                return;
            }

            idle = owner;
        }

        Stop(idle);
    }

    public void Dispose()
    {
        object? held;
        lock (gate)
        {
            held = owner;
        }

        if (held is not null)
        {
            Stop(held);
        }
    }

    // Under gate.
    private void Clear()
    {
        owner = null;
        offer = "";
        inUse = null;
        idleSince = null;
        watch?.Dispose();
        watch = null;
    }

    private void StopRadio()
    {
        lock (radioGate)
        {
            radio.Stop();
        }

        Log.Write("Direct link stopped");
    }
}
