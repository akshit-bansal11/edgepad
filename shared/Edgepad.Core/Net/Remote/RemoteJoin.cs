namespace Edgepad.Net;

/// <summary>Encodes TEXT 69 (<c>REMOTE_JOIN</c>) and parses TEXT 70 (<c>REMOTE_JOINED</c>). Never logs payloads.</summary>
internal static class RemoteJoin
{
    /// <summary>TEXT 69 payload turning remote access on for a phone.</summary>
    public static string Encode(string accountId, string laptopDev)
    {
        if (!RemoteCrypto.IsId(accountId) || !RemoteCrypto.IsId(laptopDev))
        {
            throw new ArgumentException("A remote join value has the wrong shape");
        }

        return $"1\n{accountId}\n{laptopDev}";
    }

    /// <summary>Parses a TEXT 70 payload: either <c>accountId\nphoneDev\npk</c> or <c>no\naccountId</c>.</summary>
    public static bool TryParseJoined(string payload, out string accountId, out string? phoneDev, out string? pk)
    {
        accountId = "";
        phoneDev = null;
        pk = null;
        if (string.IsNullOrEmpty(payload) || payload.Contains('\r', StringComparison.Ordinal))
        {
            return false;
        }

        var parts = payload.Split('\n');
        if (parts.Length == 2 && string.Equals(parts[0], "no", StringComparison.Ordinal) && RemoteCrypto.IsId(parts[1]))
        {
            accountId = parts[1];
            return true;
        }

        if (parts.Length == 3
            && RemoteCrypto.IsId(parts[0])
            && RemoteCrypto.IsId(parts[1])
            && RemoteCrypto.IsPublicKey(parts[2]))
        {
            accountId = parts[0];
            phoneDev = parts[1];
            pk = parts[2];
            return true;
        }

        return false;
    }
}
