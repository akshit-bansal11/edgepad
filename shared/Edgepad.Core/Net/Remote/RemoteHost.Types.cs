namespace Edgepad.Net;

/// <summary>Overall connection state of <see cref="RemoteHost"/>.</summary>
internal enum RemoteState
{
    Off,
    Connecting,
    Online,
    SetUpAgain,
}

/// <summary>Abstraction over <see cref="RtcChannel"/> so unit tests can run without the native library.</summary>
internal interface IRemoteChannel : IDisposable
{
    /// <summary>The channel's label.</summary>
    string Label { get; }

    /// <summary>The stream carrying this channel's bytes.</summary>
    Stream Stream { get; }
}

/// <summary>Wraps a native <see cref="RtcChannel"/> as an <see cref="IRemoteChannel"/>.</summary>
internal sealed class NativeRemoteChannel(RtcChannel inner) : IRemoteChannel
{
    /// <inheritdoc />
    public string Label => inner.Label;

    /// <inheritdoc />
    public Stream Stream => inner;

    /// <inheritdoc />
    public void Dispose() => inner.Dispose();
}

/// <summary>Abstraction over <see cref="RtcPeer"/> so unit tests can run without the native library.</summary>
internal interface IRemotePeer : IDisposable
{
    /// <summary>True once the underlying peer connection has failed or ended.</summary>
    bool Failed { get; }

    /// <summary>Creates an SDP answer for <paramref name="offer"/> after ICE gathering finishes.</summary>
    string Answer(string offer, TimeSpan timeout);

    /// <summary>Returns the next incoming data channel, or null on timeout or close.</summary>
    RtcChannel? AcceptChannel(TimeSpan timeout);

    /// <summary>Returns the next incoming data channel abstraction, or null on timeout or close.</summary>
    IRemoteChannel? AcceptRemoteChannel(TimeSpan timeout) =>
        AcceptChannel(timeout) is { } channel ? new NativeRemoteChannel(channel) : null;
}

internal sealed partial class RemoteHost
{
    private bool IsAtAnswerCapacityLocked(string link)
    {
        if (pendingAnswers >= MaxPendingAnswers)
        {
            return true;
        }

        var activeSessions = phones.TryGetValue(link, out var entry) ? entry.Sessions.Count : 0;
        _ = pendingAnswersByPhone.TryGetValue(link, out var inFlight);
        return activeSessions + inFlight >= MaxPeersPerPhone;
    }

    private bool TryReserveAnswerSlotLocked(string link)
    {
        if (IsAtAnswerCapacityLocked(link))
        {
            return false;
        }

        _ = pendingAnswersByPhone.TryGetValue(link, out var inFlight);
        pendingAnswers++;
        pendingAnswersByPhone[link] = inFlight + 1;
        return true;
    }

    private void ReleaseAnswerSlotLocked(string link)
    {
        if (pendingAnswers > 0)
        {
            pendingAnswers--;
        }

        if (pendingAnswersByPhone.TryGetValue(link, out var inFlight))
        {
            if (inFlight <= 1)
            {
                _ = pendingAnswersByPhone.Remove(link);
            }
            else
            {
                pendingAnswersByPhone[link] = inFlight - 1;
            }
        }
    }

    private void StopSessionLocked(PeerSession session, PendingTeardown teardown)
    {
        if (!session.MarkStopped())
        {
            return;
        }

        _ = session.Phone.Sessions.Remove(session);
        if (session.Mains > 0)
        {
            var dropped = session.Mains;
            session.Mains = 0;
            session.Phone.Mains -= dropped;
            if (session.Phone.Mains == 0)
            {
                EnqueueAwayLocked(session.Link, null);
            }
        }

        teardown.Links.AddRange(session.Links);
        session.Links.Clear();
        session.OpenChannels = 0;
        teardown.Peers.Add(session.Peer);
    }

    private void StopPhoneSessionsLocked(PhoneState entry, PendingTeardown teardown)
    {
        foreach (var session in entry.Sessions.ToList())
        {
            StopSessionLocked(session, teardown);
        }
    }

    private void StopSessionsByDevLocked(PhoneState entry, string dev, PendingTeardown teardown)
    {
        foreach (var session in entry.Sessions.ToList())
        {
            if (string.Equals(session.Dev, dev, StringComparison.Ordinal))
            {
                StopSessionLocked(session, teardown);
            }
        }
    }

    private void StopMismatchedSessionsLocked(PhoneState entry, string dev, string pk, string currentToken, PendingTeardown teardown)
    {
        foreach (var session in entry.Sessions.ToList())
        {
            if (!string.Equals(session.Dev, dev, StringComparison.Ordinal)
                || !string.Equals(session.Pk, pk, StringComparison.Ordinal)
                || !TokensEqual(session.PairingToken, currentToken))
            {
                StopSessionLocked(session, teardown);
            }
        }
    }

    private void StopAllPeersLocked(PendingTeardown teardown)
    {
        foreach (var phone in phones.Values)
        {
            StopPhoneSessionsLocked(phone, teardown);
        }

        phones.Clear();
    }

    private void EnqueueAwayLocked(string link, string? name) => awayQueue.Enqueue((link, name));

    private void DrainAway()
    {
        (string Link, string? Name) item;
        Action<string, string?>? handler;
        lock (gate)
        {
            if (awayDraining || awayQueue.Count == 0)
            {
                return;
            }

            awayDraining = true;
            item = awayQueue.Dequeue();
            handler = Away;
        }

        while (true)
        {
            try
            {
                handler?.Invoke(item.Link, item.Name);
            }
            catch (Exception e)
            {
                log($"Remote access: away handler failed ({e.GetType().Name})");
            }

            lock (gate)
            {
                if (awayQueue.Count == 0)
                {
                    awayDraining = false;
                    return;
                }

                item = awayQueue.Dequeue();
                handler = Away;
            }
        }
    }

    private readonly record struct AttemptResult(bool StopForDenied, bool StopRemoved, bool Created, long OnlineSince, string? Trouble);

    private sealed class StoredPhoneKeyComparer : IEqualityComparer<(string Dev, string Link)>
    {
        public static readonly StoredPhoneKeyComparer Instance = new();

        public bool Equals((string Dev, string Link) x, (string Dev, string Link) y) =>
            string.Equals(x.Dev, y.Dev, StringComparison.Ordinal)
            && string.Equals(x.Link, y.Link, StringComparison.OrdinalIgnoreCase);

        public int GetHashCode((string Dev, string Link) obj) =>
            HashCode.Combine(
                StringComparer.Ordinal.GetHashCode(obj.Dev),
                StringComparer.OrdinalIgnoreCase.GetHashCode(obj.Link));
    }

    private sealed class NativeRemotePeer(RtcPeer inner) : IRemotePeer
    {
        public bool Failed => inner.Failed;

        public string Answer(string offer, TimeSpan timeout) => inner.Answer(offer, timeout);

        public RtcChannel? AcceptChannel(TimeSpan timeout) => inner.AcceptChannel(timeout);

        public void Dispose() => inner.Dispose();
    }

    private sealed class PhoneState(string link)
    {
        public string Link => link;

        public List<PeerSession> Sessions { get; } = [];

        public int Mains { get; set; }

        public int OpenChannels { get; set; }
    }

    private sealed class PeerSession(
        string accountId,
        string ownDev,
        string dev,
        string pk,
        string link,
        string pairingToken,
        IRemotePeer peer,
        PhoneState phone,
        CancellationToken ended)
    {
        private int stopped;

        public string AccountId => accountId;

        public string OwnDev => ownDev;

        public string Dev => dev;

        public string Pk => pk;

        public string Link => link;

        public string PairingToken => pairingToken;

        public IRemotePeer Peer => peer;

        public PhoneState Phone => phone;

        public CancellationToken Ended => ended;

        public List<RelayLink> Links { get; } = [];

        public int Mains { get; set; }

        public int OpenChannels { get; set; }

        public bool Stopped => Volatile.Read(ref stopped) != 0;

        public bool MarkStopped() => Interlocked.Exchange(ref stopped, 1) == 0;
    }

    private sealed class PendingTeardown
    {
        public List<RelayLink> Links { get; } = [];

        public List<IRemotePeer> Peers { get; } = [];

        public void Finish(Action<string> log)
        {
            foreach (var link in Links)
            {
                try
                {
                    link.Close();
                }
                catch (Exception e)
                {
                    log($"Remote access: could not close link ({e.GetType().Name})");
                }
            }

            foreach (var peer in Peers)
            {
                try
                {
                    peer.Dispose();
                }
                catch (Exception e)
                {
                    log($"Remote access: could not dispose peer ({e.GetType().Name})");
                }
            }
        }
    }

    // Owns one connection loop's CancellationTokenSource and disposes it only after the loop finishes.
    private sealed class RunHandle : IDisposable
    {
        private readonly CancellationTokenSource cts = new();
        private readonly Lock sync = new();
        private bool finished;

        public CancellationToken Token => cts.Token;

        public void Cancel()
        {
            lock (sync)
            {
                if (!finished)
                {
                    cts.Cancel();
                }
            }
        }

        public void Dispose()
        {
            lock (sync)
            {
                finished = true;
                cts.Dispose();
            }
        }
    }
}
