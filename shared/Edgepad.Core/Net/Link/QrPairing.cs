using System.Buffers.Text;
using System.Globalization;
using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using Edgepad.Trust;

namespace Edgepad.Net;

/// <summary>
/// The one-time secret behind the QR code the "Pair a phone" window shows: 16 random bytes, good for two minutes and
/// for one pairing. A phone that scanned the code proves it with <see cref="LinkCrypto.QrPhoneProof"/> inside a QR
/// pairing (<see cref="LinkWire.ModeQrPair"/>); <see cref="TakeIf"/> checks a proof against the secret and hands it out,
/// forgetting it, only when the proof is right, so a code is never good twice. A wrong proof leaves the code showing:
/// the secret is 128 bits, so a guess spends nothing a guesser could use, and spending the code on one would let any
/// device on the network close the owner's window with a single bad proof. Wrong proofs still count against the
/// pairing lock. At most one secret lives at a time: showing a new code kills the old one. Every copy handed out is
/// the caller's to zero.
/// </summary>
internal sealed class QrPairing(Func<DateTimeOffset>? now = null)
{
    public const int SecretLength = 16;

    public static readonly TimeSpan Lifetime = TimeSpan.FromMinutes(2);

    private readonly Func<DateTimeOffset> clock = now ?? (() => DateTimeOffset.UtcNow);
    private readonly Lock gate = new();
    private byte[]? secret;
    private DateTimeOffset expires;
    private bool allowed;

    /// <summary>
    /// A phone spent the showing code with a right proof: the phone's name when it paired, null when the pairing did
    /// not finish after that. Raised on the link's thread, outside any lock; the window closes on it.
    /// </summary>
    public event Action<string?>? Spent;

    /// <summary>
    /// The owner's "Pair with a QR code" switch (<see cref="QrSetting"/>), off until set. While off no code counts as
    /// showing and none is taken, so every QR pairing is refused whatever a window shows; turning it off kills the code.
    /// </summary>
    public bool Allowed
    {
        get
        {
            lock (gate)
            {
                return allowed;
            }
        }

        set
        {
            lock (gate)
            {
                allowed = value;
                if (!value)
                {
                    ClearLocked();
                }
            }
        }
    }

    /// <summary>True while QR pairing is allowed and a code is showing that has neither run out nor been used.</summary>
    public bool Showing
    {
        get
        {
            lock (gate)
            {
                ExpireLocked();
                return allowed && secret is not null;
            }
        }
    }

    /// <summary>A new secret, replacing any before it; the copy returned goes into the QR text, then is zeroed.</summary>
    public byte[] Issue()
    {
        lock (gate)
        {
            ClearLocked();
            secret = RandomNumberGenerator.GetBytes(SecretLength);
            expires = clock() + Lifetime;
            return (byte[])secret.Clone();
        }
    }

    /// <summary>The window closed: the code on it is dead.</summary>
    public void Withdraw()
    {
        lock (gate)
        {
            ClearLocked();
        }
    }

    /// <summary>
    /// The secret, for the laptop's proof back, and gone from here, when <paramref name="proves"/> passes on it. Null
    /// when no code is showing, it ran out, or the proof is wrong; <paramref name="showing"/> tells the first two from
    /// the last. The check runs under the lock, on the stored secret, so a right proof and a new code cannot cross.
    /// The caller zeroes what it gets.
    /// </summary>
    public byte[]? TakeIf(Func<byte[], bool> proves, out bool showing)
    {
        lock (gate)
        {
            ExpireLocked();
            // QR pairing switched off: whatever code there was is dead, and nothing is taken.
            if (!allowed)
            {
                ClearLocked();
                showing = false;
                return null;
            }

            showing = secret is not null;
            if (secret is null || !proves(secret))
            {
                return null;
            }

            var taken = secret;
            secret = null;
            return taken;
        }
    }

    /// <summary>Tells the window how the code it showed was spent (<see cref="Spent"/>).</summary>
    public void Report(string? pairedName) => Spent?.Invoke(pairedName);

    private void ExpireLocked()
    {
        if (secret is not null && clock() >= expires)
        {
            ClearLocked();
        }
    }

    private void ClearLocked()
    {
        if (secret is not null)
        {
            CryptographicOperations.ZeroMemory(secret);
            secret = null;
        }
    }
}

/// <summary>
/// <c>qr-pairing.txt</c>: the "Pair with a QR code" switch, <c>enabled=0|1</c>. Off when there is no file or it cannot
/// be read, so a fresh install and one upgraded from 5.4.0 both start with it off: a QR code pairs whoever scans it
/// first, with no question on the laptop. Read once and kept.
/// </summary>
internal sealed class QrSetting(string path)
{
    private const string Off = "enabled=0";
    private const string On = "enabled=1";

    private volatile bool enabled = Load(path);

    public bool Enabled => enabled;

    public static QrSetting In(string directory) => new(Path.Combine(directory, "qr-pairing.txt"));

    /// <summary>Takes effect at once whatever the disk says; false, logged, means the next launch will not remember it.</summary>
    public bool Set(bool on)
    {
        enabled = on;
        try
        {
            PrivateStorage.Replace(path, temp => File.WriteAllText(temp, (on ? On : Off) + "\n"));
            return true;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The QR pairing setting could not be saved to {path}: {e.Message}");
            return false;
        }
    }

    private static bool Load(string file)
    {
        try
        {
            return File.ReadAllText(file).Trim() == On;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            return false;
        }
    }
}

/// <summary>
/// What a pairing QR code says: <c>edgepad://pair?v=1&amp;i=&lt;id&gt;&amp;s=&lt;secret&gt;&amp;p=&lt;port&gt;&amp;h=&lt;hosts&gt;&amp;n=&lt;name&gt;</c>.
/// <c>i</c> is the laptop's 16-byte link id and <c>s</c> the 16-byte one-time secret, both base64url without padding;
/// <c>p</c> the link port in decimal; <c>h</c> one to eight IP literals, comma-joined, no zone; <c>n</c> the laptop's
/// name, UTF-8 in base64url, optional. A reader ignores keys it does not know and refuses a repeated key, any other
/// version, or a field out of shape. Pinned by protocol/qr-vectors.txt; the Kotlin and Swift ports read and write the same.
/// </summary>
internal sealed record QrText(byte[] LaptopId, byte[] Secret, int Port, IReadOnlyList<IPAddress> Hosts, string Name)
{
    public const string Prefix = "edgepad://pair?";
    public const int MaxHosts = 8;

    public string Write()
    {
        var hosts = string.Join(',', Hosts.Take(MaxHosts).Select(h => new IPAddress(h.GetAddressBytes()).ToString()));
        var name = LinkWire.NameField(Name).AsSpan(1);
        return string.Create(
            CultureInfo.InvariantCulture,
            $"{Prefix}v=1&i={Base64Url.EncodeToString(LaptopId)}&s={Base64Url.EncodeToString(Secret)}&p={Port}&h={hosts}&n={Base64Url.EncodeToString(name)}");
    }

    /// <summary>The fields of <paramref name="text"/>, or null when it is not a pairing code this version reads.</summary>
    public static QrText? TryRead(string text)
    {
        if (!text.StartsWith(Prefix, StringComparison.Ordinal))
        {
            return null;
        }

        var fields = new Dictionary<string, string>(StringComparer.Ordinal);
        foreach (var part in text[Prefix.Length..].Split('&'))
        {
            var equals = part.IndexOf('=', StringComparison.Ordinal);
            if (equals <= 0 || !fields.TryAdd(part[..equals], part[(equals + 1)..]))
            {
                return null;
            }
        }

        if (fields.GetValueOrDefault("v") != "1"
            || Bytes(fields.GetValueOrDefault("i")) is not { Length: LinkWire.IdLength } id
            || Bytes(fields.GetValueOrDefault("s")) is not { Length: QrPairing.SecretLength } secret
            || PortOf(fields.GetValueOrDefault("p")) is not { } port
            || HostsOf(fields.GetValueOrDefault("h")) is not { } hosts)
        {
            return null;
        }

        var name = "";
        if (fields.TryGetValue("n", out var n))
        {
            if (Bytes(n) is not { Length: <= LinkWire.MaxNameBytes } utf8)
            {
                return null;
            }

            name = Encoding.UTF8.GetString(utf8);
        }

        return new QrText(id, secret, port, hosts, name);
    }

    private static byte[]? Bytes(string? field)
    {
        if (field is null || !field.All(c => char.IsAsciiLetterOrDigit(c) || c is '-' or '_'))
        {
            return null;
        }

        try
        {
            return Base64Url.DecodeFromChars(field);
        }
        catch (FormatException)
        {
            return null;
        }
    }

    private static int? PortOf(string? field) =>
        field is { Length: >= 1 and <= 5 } && field.All(char.IsAsciiDigit) && int.Parse(field, CultureInfo.InvariantCulture) is var port and >= 1 and <= 65535
            ? port
            : null;

    private static List<IPAddress>? HostsOf(string? field)
    {
        if (string.IsNullOrEmpty(field))
        {
            return null;
        }

        var parts = field.Split(',');
        if (parts.Length > MaxHosts)
        {
            return null;
        }

        var hosts = new List<IPAddress>();
        foreach (var part in parts)
        {
            if (Literal(part) is not { } address)
            {
                return null;
            }

            hosts.Add(address);
        }

        return hosts;
    }

    /// <summary>A dotted-quad IPv4 or an IPv6 literal, nothing a resolver would look up and no zone.</summary>
    private static IPAddress? Literal(string text)
    {
        if (text.Contains(':', StringComparison.Ordinal))
        {
            return text.Length <= 39 && text.All(c => char.IsAsciiHexDigit(c) || c == ':')
                && IPAddress.TryParse(text, out var v6) && v6.AddressFamily == AddressFamily.InterNetworkV6
                ? v6
                : null;
        }

        var octets = text.Split('.');
        if (octets.Length != 4 || !octets.All(o => o is { Length: >= 1 and <= 3 } && o.All(char.IsAsciiDigit) && int.Parse(o, CultureInfo.InvariantCulture) <= 255))
        {
            return null;
        }

        return IPAddress.Parse(text);
    }
}
