namespace Edgepad.Net;

internal sealed partial class RemoteHost
{
    /// <summary>
    /// Returns the TEXT 69 (<c>REMOTE_JOIN</c>) payload for <paramref name="linkId"/>:
    /// <c>1\naccountId\nlaptopDev</c> for a listed phone, or one the owner just ticked, when remote access is active, or empty for off.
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
                && (asked.Contains(linkId)
                    || record.Phones.Any(p => string.Equals(p.Link, linkId, StringComparison.OrdinalIgnoreCase)));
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
            if (existing is null && !asked.Contains(linkId))
            {
                return false;
            }

            if (phoneDev is null || pk is null)
            {
                _ = asked.Remove(linkId);
                if (existing is null)
                {
                    return true;
                }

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

                if (existing is not null && string.Equals(existing.Dev, phoneDev, StringComparison.Ordinal)
                    && string.Equals(existing.Pk, pk, StringComparison.Ordinal))
                {
                    return true;
                }

                var answered = new RemotePhone(linkId, phoneDev, pk, Listed: false);
                var updated = current with
                {
                    Phones = existing is null
                        ? [.. current.Phones, answered]
                        : [.. current.Phones.Select(p => ReferenceEquals(p, existing) ? answered with { Link = existing.Link } : p)],
                };
                if (!store.Save(updated))
                {
                    return false;
                }

                _ = asked.Remove(linkId);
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
