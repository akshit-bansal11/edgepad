using System.Globalization;
using System.Security.Cryptography;
using System.Text.RegularExpressions;

namespace Edgepad.Transfer;

/// <summary>
/// TEXT 60 DIRECT_OFFER: the Wi-Fi Direct group a laptop hosts for a big transfer, as
/// <c>ssid\npassphrase\nip\nfrequency</c>, the last line the group's MHz or empty when unknown. The passphrase is a
/// secret: it is never logged or stored, which is why this is no record and has no ToString of its own.
/// </summary>
internal sealed partial class DirectOffer
{
    private const string Alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    private DirectOffer(string ssid, string passphrase, string ip, int frequency)
    {
        Frequency = frequency;
        Ssid = ssid;
        Passphrase = passphrase;
        Ip = ip;
    }

    public string Ssid { get; }

    public string Passphrase { get; }

    /// <summary>The laptop's address in the group.</summary>
    public string Ip { get; }

    /// <summary>The group's frequency in MHz, or 0 when unknown.</summary>
    public int Frequency { get; }

    /// <summary>A new network name, with nothing of this machine's in it, and a new passphrase.</summary>
    public static (string Ssid, string Passphrase) NewCredentials() =>
        ($"DIRECT-{Letters(2)}-ep{Letters(6)}", Letters(20));

    public string Format() => Format(Ssid, Passphrase, Ip, Frequency);

    /// <summary>The payload for these parts, unchecked; a <paramref name="frequency"/> of 0 is an empty line.</summary>
    public static string Format(string ssid, string passphrase, string ip, int frequency) =>
        $"{ssid}\n{passphrase}\n{ip}\n{(frequency > 0 ? frequency.ToString(CultureInfo.InvariantCulture) : "")}";

    /// <summary>The offer in <paramref name="text"/>, or null when any part of it is not exactly as sent here.</summary>
    public static DirectOffer? Parse(string text)
    {
        var parts = text.Split('\n');
        if (parts.Length != 4 || !SsidShape().IsMatch(parts[0]) || !PassphraseShape().IsMatch(parts[1]) || !IsPrivateIPv4(parts[2]))
        {
            return null;
        }

        var frequency = 0;
        return parts[3].Length == 0 || TryFrequency(parts[3], out frequency)
            ? new DirectOffer(parts[0], parts[1], parts[2], frequency)
            : null;
    }

    // A 2.4 or 5 GHz channel's centre.
    private static bool TryFrequency(string text, out int mhz) =>
        int.TryParse(text, NumberStyles.None, CultureInfo.InvariantCulture, out mhz)
        && text[0] != '0'
        && mhz is (>= 2412 and <= 2484) or (>= 5160 and <= 5885);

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
