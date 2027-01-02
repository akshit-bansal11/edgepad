namespace Edgepad.Net;

internal sealed partial class RemoteHost
{
    /// <summary>
    /// Returns the TEXT 69 (<c>REMOTE_JOIN</c>) payload for <paramref name="linkId"/>:
    /// <c>1\naccountId\nlaptopDev</c> for a listed phone when remote access is active, or empty for off.
    /// Returns null when <paramref name="linkId"/> is not a valid id.
    /// </summary>
    public string? JoinMessage(string linkId)
    {
        if (!RemoteCrypto.IsId(linkId))
        {
            return null;
        }

        lock (gate)
        {
            if (disposed || activeRecord is not { On: true } record)
            {
                return "";
            }

            var allowed = !refused.Contains(linkId)
                && record.Phones.Any(p => string.Equals(p.Link, linkId, StringComparison.OrdinalIgnoreCase));
            return allowed ? RemoteJoin.Encode(record.AccountId, record.Dev) : "";
        }
    }

    /// <summary>
    /// Handles a TEXT 70 (<c>REMOTE_JOINED</c>) answer received from <paramref name="linkId"/> over a live,
    /// proved home network session. Persists the updated record and lets <see cref="Reconcile"/> update
    /// active sessions and mirror changes to the server.
    /// </summary>
    public bool HandleJoined(string linkId, string payload)
    {
        if (!RemoteCrypto.IsId(linkId) || !RemoteJoin.TryParseJoined(payload, out var accountId, out var phoneDev, out var pk))
        {
            return false;
        }

        var changed = false;
        lock (gate)
        {
            if (disposed
                || activeRecord is not { On: true } record
                || !string.Equals(record.AccountId, accountId, StringComparison.Ordinal)
                || refused.Contains(linkId))
            {
                return false;
            }

            var current = store.Load();
            if (current is not { On: true }
                || !string.Equals(current.AccountId, record.AccountId, StringComparison.Ordinal)
                || !string.Equals(current.Dev, record.Dev, StringComparison.Ordinal))
            {
                return false;
            }

            var existing = current.Phones.FirstOrDefault(p => string.Equals(p.Link, linkId, StringComparison.OrdinalIgnoreCase));
            if (existing is null)
            {
                return false;
            }

            if (phoneDev is null || pk is null)
            {
                var removed = current with { Phones = current.Phones.Where(p => !ReferenceEquals(p, existing)).ToList() };
                if (!store.Save(removed))
                {
                    return false;
                }

                changed = true;
            }
            else
            {
                if (string.Equals(phoneDev, current.Dev, StringComparison.Ordinal))
                {
                    return false;
                }

                if (current.Phones.Any(p => !ReferenceEquals(p, existing) && string.Equals(p.Dev, phoneDev, StringComparison.Ordinal)))
                {
                    return false;
                }

                if (string.Equals(existing.Dev, phoneDev, StringComparison.Ordinal)
                    && string.Equals(existing.Pk, pk, StringComparison.Ordinal))
                {
                    return true;
                }

                var updated = current with
                {
                    Phones = current.Phones
                        .Select(p => ReferenceEquals(p, existing) ? new RemotePhone(existing.Link, phoneDev, pk, Listed: false) : p)
                        .ToList(),
                };
                if (!store.Save(updated))
                {
                    return false;
                }

                changed = true;
            }
        }

        if (changed)
        {
            Reconcile();
        }

        return true;
    }
}
