using System.Security.Cryptography;
using System.Text;

namespace Edgepad.Net;

internal sealed partial class RemoteHost
{
    /// <summary>
    /// Brings the active phone list and peers in line with <see cref="RemoteStore"/> and <see cref="PairedLinks"/>:
    /// removes missing, unpaired, or re-paired phones locally and on the server, and sends <c>add</c> for newly
    /// joined unlisted phones.
    /// </summary>
    public void Reconcile()
    {
        RemoteSignal? signal = null;
        List<string> toRemove = [];
        List<(string Dev, string Pk)> toAdd = [];
        Action<RemoteState>? handler = null;
        RemoteState next = RemoteState.Off;
        var teardown = new PendingTeardown();

        lock (gate)
        {
            if (disposed || activeRecord is not { } oldRecord)
            {
                return;
            }

            var stored = store.Load();
            if (stored is not { On: true }
                || stored.AccountId != oldRecord.AccountId
                || stored.Dev != oldRecord.Dev)
            {
                activeRecord = null;
                addInFlight.Clear();
                StopLoopLocked();
                StopAllPeersLocked(teardown);
                (handler, next) = SetStateLocked(RemoteState.Off);
            }
            else
            {
                ReconcilePhonesLocked(oldRecord, stored, toRemove, toAdd, teardown);
                signal = currentSignal;
            }
        }

        teardown.Finish(log);
        DrainAway();
        handler?.Invoke(next);
        if (signal is not null && (toRemove.Count > 0 || toAdd.Count > 0))
        {
            _ = Task.Run(() => SendMirrorCommandsAsync(signal, toRemove, toAdd), CancellationToken.None);
        }
    }

    private void ReconcilePhonesLocked(
        RemoteRecord oldRecord,
        RemoteRecord stored,
        List<string> toRemove,
        List<(string Dev, string Pk)> toAdd,
        PendingTeardown teardown)
    {
        var pairedTokens = ReadPairedTokensLocked();
        var storedKeys = new HashSet<(string Dev, string Link)>(StoredPhoneKeyComparer.Instance);
        foreach (var sp in stored.Phones)
        {
            _ = storedKeys.Add((sp.Dev, sp.Link));
        }

        var removedDevs = new HashSet<string>(StringComparer.Ordinal);
        foreach (var oldPhone in oldRecord.Phones)
        {
            if (!storedKeys.Contains((oldPhone.Dev, oldPhone.Link)))
            {
                if (removedDevs.Add(oldPhone.Dev))
                {
                    toRemove.Add(oldPhone.Dev);
                }

                _ = addInFlight.Remove(oldPhone.Dev);
                if (phones.TryGetValue(oldPhone.Link, out var entry))
                {
                    StopSessionsByDevLocked(entry, oldPhone.Dev, teardown);
                }
            }
        }

        var kept = new List<RemotePhone>(stored.Phones.Count);
        var changed = false;
        foreach (var phone in stored.Phones)
        {
            if (!pairedTokens.TryGetValue(phone.Link, out var currentToken))
            {
                changed = true;
                if (removedDevs.Add(phone.Dev))
                {
                    toRemove.Add(phone.Dev);
                }

                _ = addInFlight.Remove(phone.Dev);
                if (phones.TryGetValue(phone.Link, out var entry))
                {
                    StopPhoneSessionsLocked(entry, teardown);
                }

                continue;
            }

            kept.Add(phone);
            if (refused.Contains(phone.Link))
            {
                if (phones.TryGetValue(phone.Link, out var entry))
                {
                    StopPhoneSessionsLocked(entry, teardown);
                }

                continue;
            }

            if (phones.TryGetValue(phone.Link, out var activeEntry))
            {
                StopMismatchedSessionsLocked(activeEntry, phone.Dev, phone.Pk, currentToken, teardown);
            }

            if (!phone.Listed && state == RemoteState.Online && currentSignal is not null && addInFlight.Add(phone.Dev))
            {
                toAdd.Add((phone.Dev, phone.Pk));
            }
        }

        if (changed)
        {
            var updated = stored with { Phones = kept };
            activeRecord = store.Save(updated) ? updated : stored;
        }
        else
        {
            activeRecord = stored;
        }
    }

    private async Task<bool> HandleOkAsync(RemoteSignal signal, IReadOnlyList<SignalDevice> devices, CancellationToken cancellationToken)
    {
        List<string> toRemove = [];
        List<(string Dev, string Pk)> toAdd = [];
        var teardown = new PendingTeardown();

        lock (gate)
        {
            if (activeRecord is not { } record)
            {
                return false;
            }

            if (!devices.Any(d => d.Role == "laptop" && d.Dev == record.Dev))
            {
                return false;
            }

            var pairedTokens = ReadPairedTokensLocked();
            var serverPhones = new Dictionary<string, SignalDevice>(StringComparer.Ordinal);
            foreach (var d in devices)
            {
                if (d.Role == "phone")
                {
                    serverPhones[d.Dev] = d;
                }
            }

            var kept = new List<RemotePhone>(record.Phones.Count);
            var changed = false;

            foreach (var phone in record.Phones)
            {
                if (!pairedTokens.TryGetValue(phone.Link, out var currentToken))
                {
                    changed = true;
                    _ = addInFlight.Remove(phone.Dev);
                    if (phones.TryGetValue(phone.Link, out var entry))
                    {
                        StopPhoneSessionsLocked(entry, teardown);
                    }

                    if (serverPhones.ContainsKey(phone.Dev))
                    {
                        toRemove.Add(phone.Dev);
                    }

                    continue;
                }

                if (serverPhones.ContainsKey(phone.Dev))
                {
                    _ = addInFlight.Remove(phone.Dev);
                    if (phones.TryGetValue(phone.Link, out var entry))
                    {
                        StopMismatchedSessionsLocked(entry, phone.Dev, phone.Pk, currentToken, teardown);
                    }

                    if (!phone.Listed)
                    {
                        changed = true;
                        kept.Add(phone with { Listed = true });
                    }
                    else
                    {
                        kept.Add(phone);
                    }
                }
                else if (phone.Listed)
                {
                    // Previously listed on the server and now gone: delete locally.
                    changed = true;
                    _ = addInFlight.Remove(phone.Dev);
                    if (phones.TryGetValue(phone.Link, out var entry))
                    {
                        StopPhoneSessionsLocked(entry, teardown);
                    }
                }
                else
                {
                    kept.Add(phone);
                    if (addInFlight.Add(phone.Dev))
                    {
                        toAdd.Add((phone.Dev, phone.Pk));
                    }
                }
            }

            var localDevs = new HashSet<string>(kept.Select(p => p.Dev), StringComparer.Ordinal);
            foreach (var serverDev in serverPhones.Keys)
            {
                if (!localDevs.Contains(serverDev) && !toRemove.Contains(serverDev))
                {
                    toRemove.Add(serverDev);
                }
            }

            if (changed)
            {
                var updated = record with { Phones = kept };
                activeRecord = store.Save(updated) ? updated : record with { Phones = kept };
            }
        }

        teardown.Finish(log);
        DrainAway();

        foreach (var dev in toRemove)
        {
            await signal.SendRemoveAsync(dev, cancellationToken).ConfigureAwait(false);
        }

        foreach (var (dev, pk) in toAdd)
        {
            await signal.SendAddAsync(dev, pk, cancellationToken).ConfigureAwait(false);
        }

        return true;
    }

    private bool HandleRemoved(string dev)
    {
        var teardown = new PendingTeardown();
        var accountRemoved = false;

        lock (gate)
        {
            if (activeRecord is not { } record || dev == record.Dev)
            {
                accountRemoved = true;
            }
            else if (record.Phones.FirstOrDefault(p => p.Dev == dev) is { } removed)
            {
                _ = addInFlight.Remove(dev);
                if (phones.TryGetValue(removed.Link, out var entry))
                {
                    StopSessionsByDevLocked(entry, dev, teardown);
                }

                var updated = record with { Phones = record.Phones.Where(p => p.Dev != dev).ToList() };
                _ = store.Save(updated);
                activeRecord = updated;
            }
        }

        teardown.Finish(log);
        DrainAway();
        return accountRemoved;
    }

    private async Task SendMirrorCommandsAsync(RemoteSignal signal, List<string> toRemove, List<(string Dev, string Pk)> toAdd)
    {
        try
        {
            using var limit = new CancellationTokenSource(SignInTimeout);
            foreach (var dev in toRemove)
            {
                await signal.SendRemoveAsync(dev, limit.Token).ConfigureAwait(false);
            }

            foreach (var (dev, pk) in toAdd)
            {
                await signal.SendAddAsync(dev, pk, limit.Token).ConfigureAwait(false);
            }
        }
        catch (Exception e)
        {
            log($"Remote access: could not update device list ({e.GetType().Name})");
        }
    }

    private bool IsPhoneActiveLocked(string accountId, string ownDev, string dev, string pk, string link) =>
        !disposed
        && activeRecord is { } record
        && string.Equals(record.AccountId, accountId, StringComparison.Ordinal)
        && string.Equals(record.Dev, ownDev, StringComparison.Ordinal)
        && !refused.Contains(link)
        && record.Phones.Any(p =>
            string.Equals(p.Dev, dev, StringComparison.Ordinal)
            && string.Equals(p.Pk, pk, StringComparison.Ordinal)
            && string.Equals(p.Link, link, StringComparison.OrdinalIgnoreCase));

    private bool TryGetPairingToken(string link, out string token)
    {
        token = "";
        if (!paired.TryGet(link, out var pairingKey, out _))
        {
            return false;
        }

        try
        {
            token = RelayKeys.Token(pairingKey);
            return true;
        }
        finally
        {
            CryptographicOperations.ZeroMemory(pairingKey);
        }
    }

    private Dictionary<string, string> ReadPairedTokensLocked()
    {
        var tokens = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        foreach (var (id, _) in paired.List())
        {
            if (TryGetPairingToken(id, out var token))
            {
                tokens[id] = token;
            }
        }

        return tokens;
    }

    private static bool TokensEqual(string a, string b) =>
        CryptographicOperations.FixedTimeEquals(Encoding.UTF8.GetBytes(a), Encoding.UTF8.GetBytes(b));
}
