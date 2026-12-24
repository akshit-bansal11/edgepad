using System.Diagnostics;
using System.Security.Cryptography;
using Edgepad.Trust;

namespace Edgepad.Net;

/// <summary>
/// Waits at the owner's relay for each paired phone, and hands a phone that resumes its pairing to
/// <paramref name="accept"/>, the same way <c>NetworkServer</c> does: the session's trust, PIN and hold rules are
/// unchanged. While a phone's main link lives, it waits for that phone's transfer and media sockets too.
///
/// With no address (<see cref="Use"/>), nothing here ever connects anywhere. Nothing of the address, the ids or the
/// tokens is logged: a failure is named by its exception's type only, since a message can carry the host's name.
/// </summary>
/// <param name="refusing">True while the owner holds phones off: nothing new is waited for or handed on.</param>
/// <param name="seen">Told the address of a phone that just came through, for the 30-day sweep.</param>
/// <param name="dial">Connects to the relay; a test passes its own.</param>
internal sealed class RelayHost(
    LinkIdentity identity,
    PairedLinks paired,
    Action<IPhoneLink> accept,
    Func<bool> refusing,
    Action<string> seen,
    Action<string> log,
    Func<RelayAddress, CancellationToken, Task<RelayPipe>>? dial = null,
    TimeSpan? firstDelay = null) : IDisposable
{
    private const string Main = "main";

    private static readonly TimeSpan MaxDelay = TimeSpan.FromSeconds(60);

    private static readonly TimeSpan LongWait = TimeSpan.FromMinutes(1);

    // Above the relay's own five minutes, so its 408 comes first.
    private static readonly TimeSpan WaitTimeout = TimeSpan.FromMinutes(6);

    private readonly Func<RelayAddress, CancellationToken, Task<RelayPipe>> dial = dial ?? RelayClient.DialAsync;
    private readonly TimeSpan firstDelay = firstDelay ?? TimeSpan.FromSeconds(2);

    private readonly Lock gate = new();
    private readonly Dictionary<string, Phone> phones = [];
    private RelayAddress? address;

    // Phones the owner stopped, until the address is saved again or Edgepad starts again.
    private readonly HashSet<string> refused = [];
    private Task changes = Task.CompletedTask;
    private bool disposed;

    /// <summary>
    /// A phone's first link from away opened, with its name, or its last one closed, with null. Called under this
    /// host's lock, in that order: it must only post the news on.
    /// </summary>
    public Action<string, string?>? Away { get; set; }

    /// <summary>The address in use, as TEXT 62 sends it: empty when remote access is off.</summary>
    public string AddressText => address?.Text ?? "";

    /// <summary>Takes a new address, null for off. Everything waiting or connected through the old one ends first.</summary>
    public void Use(RelayAddress? next)
    {
        lock (gate)
        {
            if (disposed)
            {
                return;
            }

            refused.Clear();
            StopAll();
            address = next;
        }

        Reconcile();
    }

    /// <summary>
    /// Runs <paramref name="tell"/> and then <see cref="Use"/>, off the caller's thread and one change at a time, so the
    /// last one asked for is the one left. Called from one thread.
    /// </summary>
    public Task Change(Action tell, RelayAddress? next) => changes = changes.ContinueWith(
        _ =>
        {
            try
            {
                tell();
            }
            catch (Exception e)
            {
                log($"The phone was not told of the new remote address: {e.GetType().Name}");
            }

            Use(next);
        },
        CancellationToken.None,
        TaskContinuationOptions.None,
        TaskScheduler.Default);

    /// <summary>Ends this phone's waits and links and starts no new one until the address is saved again.</summary>
    public void Refuse(string id)
    {
        lock (gate)
        {
            _ = refused.Add(id);
            if (phones.Remove(id, out var phone))
            {
                phone.Stop();
            }
        }
    }

    /// <summary>Starts afresh, for after a sleep: a connection made before it may be dead without knowing.</summary>
    public void Restart()
    {
        lock (gate)
        {
            StopAll();
        }

        Reconcile();
    }

    /// <summary>Brings the waits in line with the pairings: a forgotten or re-paired phone's end at once.</summary>
    public void Reconcile()
    {
        lock (gate)
        {
            var wanted = new Dictionary<string, string>();
            if (address is not null)
            {
                foreach (var (id, _) in paired.List())
                {
                    if (!refused.Contains(id) && paired.TryGet(id, out var key, out _))
                    {
                        wanted[id] = RelayKeys.Token(key);
                        CryptographicOperations.ZeroMemory(key);
                    }
                }
            }

            foreach (var (id, phone) in phones.ToList())
            {
                if (!wanted.TryGetValue(id, out var token) || token != phone.Token)
                {
                    _ = phones.Remove(id);
                    phone.Stop();
                }
            }

            foreach (var (id, token) in wanted)
            {
                if (!phones.ContainsKey(id))
                {
                    var phone = new Phone(id, token);
                    phones[id] = phone;
                    Start(address!, phone, Main, phone.Ended.Token);
                }
            }
        }
    }

    public void Dispose()
    {
        lock (gate)
        {
            disposed = true;
            StopAll();
            address = null;
        }
    }

    private void StopAll()
    {
        foreach (var phone in phones.Values)
        {
            phone.Stop();
        }

        phones.Clear();
    }

    private void Start(RelayAddress to, Phone phone, string kind, CancellationToken ended) =>
        _ = Task.Run(() => Wait(to, phone, kind, ended), CancellationToken.None);

    private async Task Wait(RelayAddress to, Phone phone, string kind, CancellationToken ended)
    {
        var delay = firstDelay;
        string? last = null;
        while (!ended.IsCancellationRequested)
        {
            RelayPipe? pipe = null;
            var handedOn = false;
            string? trouble = null;
            try
            {
                if (refusing())
                {
                    await Task.Delay(firstDelay, ended).ConfigureAwait(false);
                    continue;
                }

                if (paired.TryGet(phone.Id, out var key, out _))
                {
                    var id = RelayKeys.Id(key);
                    var token = RelayKeys.Token(key);
                    CryptographicOperations.ZeroMemory(key);
                    pipe = await dial(to, ended).ConfigureAwait(false);
                    using var limit = CancellationTokenSource.CreateLinkedTokenSource(ended);
                    limit.CancelAfter(WaitTimeout);
                    using var abort = limit.Token.Register(pipe.Abort);
                    var since = Stopwatch.GetTimestamp();
                    var status = await RelayClient.WaitAsync(pipe.Stream, to, id, token, kind, limit.Token).ConfigureAwait(false);
                    // Only a wait that really was one: a server that answers 408 at once would be redialled without end.
                    if (status == RelayClient.Expired && Stopwatch.GetElapsedTime(since) > LongWait)
                    {
                        delay = firstDelay;
                        continue;
                    }

                    if (status != RelayClient.Joined)
                    {
                        trouble = $"the relay answered {status}";
                    }
                    else
                    {
                        // The handshake has deadlines of its own; the wait's no longer applies.
                        limit.CancelAfter(Timeout.InfiniteTimeSpan);
                        handedOn = HandOn(to, phone, kind, pipe, ended);
                    }
                }
            }
            catch (Exception e)
            {
                // The top of a background loop: nothing may escape it. The type only, never the message.
                trouble = $"the relay could not be reached ({e.GetType().Name})";
            }
            finally
            {
                if (!handedOn && pipe is not null)
                {
                    pipe.Abort();
                    pipe.Stream.Dispose();
                }
            }

            if (ended.IsCancellationRequested)
            {
                return;
            }

            if (handedOn)
            {
                delay = firstDelay;
                last = null;
                continue;
            }

            // Once per new trouble, or a relay that is down would fill the log.
            if (trouble is not null && trouble != last)
            {
                log($"Remote access: {trouble}");
                last = trouble;
            }

            try
            {
                await Task.Delay(delay, ended).ConfigureAwait(false);
            }
            catch (OperationCanceledException)
            {
                return;
            }

            delay = delay * 2 < MaxDelay ? delay * 2 : MaxDelay;
        }
    }

    private bool HandOn(RelayAddress to, Phone phone, string kind, RelayPipe pipe, CancellationToken ended)
    {
        // The relay is not trusted to have paired the right two: only the phone waited for is answered at all.
        var result = LinkResponder.AcceptResume(pipe.Stream, identity, paired, PairedLinks.AddressOf(phone.Id), log, pipe.Abort);
        if (result is null)
        {
            return false;
        }

        RelayLink? link = null;
        link = new RelayLink(pipe.Abort, new DeviceIdTap(result.Secure, static _ => { }), result.Address, result.PhoneName, () => Closed(phone, link!, kind));
        lock (gate)
        {
            if (ended.IsCancellationRequested || refusing())
            {
                return false;
            }

            phone.Links.Add(link);
            if (kind == Main && phone.Mains++ == 0)
            {
                phone.Session = CancellationTokenSource.CreateLinkedTokenSource(phone.Ended.Token);
                Start(to, phone, "bulk", phone.Session.Token);
                Start(to, phone, "media", phone.Session.Token);
                Away?.Invoke(phone.Id, result.PhoneName);
            }
        }

        seen(result.Address);
        try
        {
            accept(link);
        }
        catch (Exception e)
        {
            log($"A phone from away could not be served: {e.GetType().Name}");
            link.Release();
        }

        return true;
    }

    private void Closed(Phone phone, RelayLink link, string kind)
    {
        lock (gate)
        {
            if (phone.Links.Remove(link) && kind == Main && --phone.Mains == 0)
            {
                phone.Session?.Cancel();
                phone.Session = null;
                Away?.Invoke(phone.Id, null);
            }
        }
    }

    // One paired phone's waits and links. Guarded by `gate`. ponytail: its token sources are never disposed, they
    // hold no timer or handle and a loop may still be reading one.
    private sealed class Phone(string id, string token)
    {
        public string Id => id;

        public string Token => token;

        public CancellationTokenSource Ended { get; } = new();

        public CancellationTokenSource? Session { get; set; }

        public List<RelayLink> Links { get; } = [];

        public int Mains { get; set; }

        public void Stop()
        {
            Ended.Cancel();
            foreach (var link in Links.ToList())
            {
                link.Close();
            }
        }
    }
}
