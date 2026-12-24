using System.Security.Cryptography;
using System.Text.RegularExpressions;

namespace Edgepad.Transfer;

/// <summary>
/// TEXT 60 DIRECT_OFFER: the Wi-Fi Direct group a laptop hosts for a big transfer, as <c>ssid\npassphrase\nip</c>. The
/// passphrase is a secret: it is never logged or stored, which is why this is no record and has no ToString of its own.
/// </summary>
internal sealed partial class DirectOffer
{
    private const string Alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    private DirectOffer(string ssid, string passphrase, string ip)
    {
        Ssid = ssid;
        Passphrase = passphrase;
        Ip = ip;
    }

    public string Ssid { get; }

    public string Passphrase { get; }

    /// <summary>The laptop's address in the group.</summary>
    public string Ip { get; }

    /// <summary>A new network name, with nothing of this machine's in it, and a new passphrase.</summary>
    public static (string Ssid, string Passphrase) NewCredentials() =>
        ($"DIRECT-{Letters(2)}-ep{Letters(6)}", Letters(20));

    public string Format() => $"{Ssid}\n{Passphrase}\n{Ip}";

    /// <summary>The offer in <paramref name="text"/>, or null when any part of it is not exactly as sent here.</summary>
    public static DirectOffer? Parse(string text)
    {
        var parts = text.Split('\n');
        return parts.Length == 3 && SsidShape().IsMatch(parts[0]) && PassphraseShape().IsMatch(parts[1]) && IsPrivateIPv4(parts[2])
            ? new DirectOffer(parts[0], parts[1], parts[2])
            : null;
    }

    private static string Letters(int length) => RandomNumberGenerator.GetString(Alphabet, length);

    private static bool IsPrivateIPv4(string text)
    {
        if (!DottedQuad().IsMatch(text))
        {
            return false;
        }

        var bytes = new byte[4];
        var parts = text.Split('.');
        for (var i = 0; i < bytes.Length; i++)
        {
            if (!byte.TryParse(parts[i], out bytes[i]))
            {
                return false;
            }
        }

        return bytes is [10, ..] or [192, 168, ..] || (bytes[0] == 172 && (bytes[1] & 0xF0) == 16);
    }

    [GeneratedRegex(@"^DIRECT-[A-Za-z0-9]{2}-ep[A-Za-z0-9]{0,20}\z")]
    private static partial Regex SsidShape();

    [GeneratedRegex(@"^[A-Za-z0-9]{8,63}\z")]
    private static partial Regex PassphraseShape();

    [GeneratedRegex(@"^(?:(?:0|[1-9][0-9]{0,2})\.){3}(?:0|[1-9][0-9]{0,2})\z")]
    private static partial Regex DottedQuad();
}
