using System.Globalization;
using System.Text.RegularExpressions;

namespace Edgepad.Net;

/// <summary>
/// The owner's relay as typed: <c>https://host[:port]/key</c>, at most 200 ASCII bytes, the key 32 to 128 characters
/// of <c>A-Z a-z 0-9 _ -</c>. The key makes the whole address a secret, so it is never logged or put in an error.
/// A class, not a record, so nothing prints its parts by accident.
/// </summary>
internal sealed partial class RelayAddress
{
    public const int MaxLength = 200;

    private RelayAddress(string text, string authority, string host, int port, string key)
    {
        Text = text;
        Authority = authority;
        Host = host;
        Port = port;
        Key = key;
    }

    public string Text { get; }

    /// <summary><c>host[:port]</c> as typed, for the Host header.</summary>
    public string Authority { get; }

    /// <summary>The name to connect to and to check the certificate against; an IPv6 address without its brackets.</summary>
    public string Host { get; }

    public int Port { get; }

    public string Key { get; }

    /// <summary>Null for anything else than the form above.</summary>
    public static RelayAddress? Parse(string? text)
    {
        if (text is null || text.Length > MaxLength || Form().Match(text) is not { Success: true } match)
        {
            return null;
        }

        var port = match.Groups["port"] is { Success: true } named ? int.Parse(named.Value, CultureInfo.InvariantCulture) : 443;
        return port is < 1 or > 65535
            ? null
            : new RelayAddress(text, match.Groups["authority"].Value, match.Groups["host"].Value.Trim('[', ']'), port, match.Groups["key"].Value);
    }

    // \z, not $: a line break at the end would otherwise pass.
    [GeneratedRegex(@"^https://(?<authority>(?<host>[A-Za-z0-9.-]+|\[[0-9A-Fa-f:]+\])(:(?<port>[0-9]{1,5}))?)/(?<key>[A-Za-z0-9_-]{32,128})\z", RegexOptions.ExplicitCapture)]
    private static partial Regex Form();
}
