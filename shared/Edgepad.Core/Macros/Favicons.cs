using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Text.RegularExpressions;
using Edgepad.Trust;

namespace Edgepad.Macros;

/// <summary>
/// The picture for a macro that opens a web link: the site's own icon, fetched once and kept beside <c>macros.txt</c>
/// as <c>icons/&lt;sha256(host)&gt;.&lt;ext&gt;</c>.
///
/// The only web request a macro ever makes, so it is held tight. The URL is always the owner's own macro, read from
/// this laptop's list: nothing here takes a URL, and nothing the phone sends ever reaches one. Only http and https, the
/// page read to 64 KB, an icon to 256 KB, 5 s per request, at most three redirects, and an icon or redirect on another
/// host only over https and only to a public address. A body is kept only when its first bytes say PNG, ICO, JPEG or
/// GIF; anything else (an SVG, an HTML error page) is refused, and the file is only ever decoded as a picture. A site
/// that gives nothing gets a <c>.miss</c> marker and is not asked again for seven days.
/// </summary>
internal sealed partial class Favicons(string folder, HttpMessageHandler? handler = null, Func<DateTime>? utcNow = null)
{
    public const int MaxPageBytes = 64 * 1024;
    public const int MaxIconBytes = 256 * 1024;
    private const int MaxRedirects = 3;
    private const int MaxCandidates = 3;

    public static readonly TimeSpan Timeout = TimeSpan.FromSeconds(5);
    public static readonly TimeSpan MissBackoff = TimeSpan.FromDays(7);

    private static readonly string[] Extensions = [".png", ".ico", ".jpg", ".gif"];
    private static readonly byte[] PngMagic = [0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A];
    private static readonly byte[] IcoMagic = [0x00, 0x00, 0x01, 0x00];
    private static readonly byte[] JpegMagic = [0xFF, 0xD8, 0xFF];

    private readonly Func<DateTime> now = utcNow ?? (() => DateTime.UtcNow);

    /// <summary>The cache for the list in <paramref name="macrosFile"/>: an <c>icons</c> folder beside it.</summary>
    public static Favicons Beside(string macrosFile) =>
        new(Path.Combine(Path.GetDirectoryName(macrosFile) ?? ".", "icons"));

    /// <summary>
    /// The page a macro's icon comes from: an Open macro with no icon of its own whose target is an absolute http or
    /// https URL. Null for anything else, a <c>file:</c> or <c>javascript:</c> target included.
    /// </summary>
    public static Uri? SiteOf(Macro macro) =>
        macro.Kind == MacroKind.Open
        && string.IsNullOrEmpty(macro.Icon)
        && Uri.TryCreate(macro.Target, UriKind.Absolute, out var site)
        && (site.Scheme == Uri.UriSchemeHttp || site.Scheme == Uri.UriSchemeHttps)
        && site.IdnHost.Length > 0
            ? site
            : null;

    /// <summary>The icon file already fetched for <paramref name="macro"/>'s site, or null. Never makes a request.</summary>
    public string? CachedPath(Macro macro) => SiteOf(macro) is { } site ? Cached(Key(site)) : null;

    /// <summary>
    /// The icon file for <paramref name="macro"/>'s site, fetched when there is none yet and the site has not failed in the
    /// last seven days. Null when it has no site, no icon could be had, or <paramref name="token"/> ended first.
    /// </summary>
    public async Task<string?> EnsureAsync(Macro macro, CancellationToken token)
    {
        if (SiteOf(macro) is not { } site)
        {
            return null;
        }

        var key = Key(site);
        if (Cached(key) is { } hit)
        {
            return hit;
        }

        var miss = Path.Combine(folder, key + ".miss");
        if (File.Exists(miss) && now() - File.GetLastWriteTimeUtc(miss) < MissBackoff)
        {
            return null;
        }

        (byte[] Body, string Extension)? icon;
        try
        {
            icon = await FetchAsync(site, token).ConfigureAwait(false);
        }
        catch (OperationCanceledException) when (token.IsCancellationRequested)
        {
            // The session ended: not the site's fault, so no marker.
            return null;
        }
        catch (Exception e) when (e is HttpRequestException or IOException or OperationCanceledException or UriFormatException)
        {
            Log.Write($"No site icon for {site.IdnHost}: {e.Message}");
            icon = null;
        }

        try
        {
            PrivateStorage.CreateDirectory(folder);
            if (icon is not { } found)
            {
                File.WriteAllBytes(miss, []);
                File.SetLastWriteTimeUtc(miss, now());
                return null;
            }

            var file = Path.Combine(folder, key + found.Extension);
            PrivateStorage.Replace(file, temp => File.WriteAllBytes(temp, found.Body));
            File.Delete(miss);
            return file;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"Site icon for {site.IdnHost} could not be kept: {e.Message}");
            return null;
        }
    }

    /// <summary>
    /// The icon links in <paramref name="html"/>, best first and resolved against <paramref name="page"/>: every
    /// <c>apple-touch-icon</c> (the largest picture a site usually offers), then every <c>icon</c> or <c>shortcut icon</c>.
    /// An SVG is left out, since neither laptop draws one here.
    /// </summary>
    internal static List<Uri> IconLinks(string html, Uri page)
    {
        var touch = new List<Uri>();
        var plain = new List<Uri>();
        foreach (Match tag in LinkTag().Matches(html))
        {
            string? rel = null;
            string? href = null;
            foreach (Match attribute in AttributePattern().Matches(tag.Value))
            {
                var value = WebUtility.HtmlDecode(attribute.Groups["value"].Value.Trim('"', '\'').Trim());
                if (attribute.Groups["name"].Value.Equals("rel", StringComparison.OrdinalIgnoreCase))
                {
                    rel = value;
                }
                else
                {
                    href = value;
                }
            }

            if (rel is null || string.IsNullOrEmpty(href) || !Uri.TryCreate(page, href, out var link)
                || link.AbsolutePath.EndsWith(".svg", StringComparison.OrdinalIgnoreCase))
            {
                continue;
            }

            var tokens = rel.Split(' ', StringSplitOptions.RemoveEmptyEntries);
            if (tokens.Any(token => token.StartsWith("apple-touch-icon", StringComparison.OrdinalIgnoreCase)))
            {
                touch.Add(link);
            }
            else if (tokens.Any(token => token.Equals("icon", StringComparison.OrdinalIgnoreCase)))
            {
                plain.Add(link);
            }
        }

        return [.. touch, .. plain];
    }

    /// <summary>The file extension the first bytes of <paramref name="body"/> say it is, or null when it is not a picture kept here.</summary>
    internal static string? ExtensionFor(ReadOnlySpan<byte> body)
    {
        if (body.StartsWith(PngMagic))
        {
            return ".png";
        }

        if (body.StartsWith(IcoMagic))
        {
            return ".ico";
        }

        if (body.StartsWith(JpegMagic))
        {
            return ".jpg";
        }

        return body.StartsWith("GIF87a"u8) || body.StartsWith("GIF89a"u8) ? ".gif" : null;
    }

    /// <summary>Whether <paramref name="uri"/> may be fetched for <paramref name="site"/>: http(s), and https off the site's own host.</summary>
    internal static bool Allowed(Uri site, Uri uri) =>
        uri.IsAbsoluteUri
        && (uri.Scheme == Uri.UriSchemeHttps
            || (uri.Scheme == Uri.UriSchemeHttp && string.Equals(uri.IdnHost, site.IdnHost, StringComparison.OrdinalIgnoreCase)));

    /// <summary>
    /// The connection itself, checked at the address actually dialled: the macro's own host may be anywhere (the owner
    /// chose it, a home server included), but an icon link or a redirect to another host reaches public addresses
    /// only, so a page cannot point this laptop at its router or a service on loopback. Checking here, not the name,
    /// also holds against a name that resolves to a private address. The macro's own host is resolved once per fetch
    /// (<paramref name="pinned"/>) and only those addresses are exempt, so it cannot be re-pointed mid-fetch.
    /// </summary>
    private static async ValueTask<Stream> ConnectAsync(
        Uri site, Lazy<Task<IPAddress[]>> pinned, DnsEndPoint endPoint, CancellationToken token)
    {
        var own = string.Equals(endPoint.Host, site.IdnHost, StringComparison.OrdinalIgnoreCase);
        var addresses = own
            ? await pinned.Value.WaitAsync(token).ConfigureAwait(false)
            : await Dns.GetHostAddressesAsync(endPoint.Host, token).ConfigureAwait(false);
        var address = addresses.FirstOrDefault(candidate => own || IsPublic(candidate))
            ?? throw new HttpRequestException($"{endPoint.Host} is not a public address");
        var socket = new Socket(address.AddressFamily, SocketType.Stream, ProtocolType.Tcp) { NoDelay = true };
        try
        {
            await socket.ConnectAsync(address, endPoint.Port, token).ConfigureAwait(false);
            return new NetworkStream(socket, ownsSocket: true);
        }
        catch
        {
            socket.Dispose();
            throw;
        }
    }

    /// <summary>
    /// False for loopback, unspecified, private, carrier-grade NAT, link-local, benchmark, IETF and multicast ranges,
    /// IPv6 local ranges, and the IPv6 forms that carry an IPv4 address inside (NAT64, 6to4, Teredo, IPv4-compatible).
    /// </summary>
    internal static bool IsPublic(IPAddress address)
    {
        if (address.IsIPv4MappedToIPv6)
        {
            address = address.MapToIPv4();
        }

        if (IPAddress.IsLoopback(address) || address.Equals(IPAddress.Any) || address.Equals(IPAddress.IPv6Any))
        {
            return false;
        }

        if (address.AddressFamily == AddressFamily.InterNetwork)
        {
            var b = address.GetAddressBytes();
            return b[0] is not (0 or 10) and < 224
                && !(b[0] == 100 && b[1] is >= 64 and < 128)
                && !(b[0] == 169 && b[1] == 254)
                && !(b[0] == 172 && b[1] is >= 16 and < 32)
                && !(b[0] == 192 && b[1] == 168)
                && !(b[0] == 192 && b[1] == 0 && b[2] == 0)
                && !(b[0] == 198 && b[1] is 18 or 19);
        }

        var v6 = address.GetAddressBytes();
        var embedsIpv4 = (v6[0] == 0x00 && v6[1] == 0x64 && v6[2] == 0xFF && v6[3] == 0x9B) // 64:ff9b::/96 and /48
            || (v6[0] == 0x20 && v6[1] == 0x02) // 6to4
            || (v6[0] == 0x20 && v6[1] == 0x01 && v6[2] == 0 && v6[3] == 0) // Teredo
            || v6.AsSpan(0, 12).IndexOfAnyExcept((byte)0) < 0; // IPv4-compatible
        return !(embedsIpv4 || address.IsIPv6LinkLocal || address.IsIPv6SiteLocal || address.IsIPv6Multicast
            || address.IsIPv6UniqueLocal);
    }

    private static string Key(Uri site) => Convert.ToHexStringLower(SHA256.HashData(Encoding.UTF8.GetBytes(site.IdnHost)));

    private string? Cached(string key)
    {
        foreach (var extension in Extensions)
        {
            var file = Path.Combine(folder, key + extension);
            if (File.Exists(file))
            {
                return file;
            }
        }

        return null;
    }

    private async Task<(byte[] Body, string Extension)?> FetchAsync(Uri site, CancellationToken token)
    {
        var pinned = new Lazy<Task<IPAddress[]>>(() => Dns.GetHostAddressesAsync(site.IdnHost, token));
        using var client = handler is null
            ? new HttpClient(new SocketsHttpHandler
            {
                AllowAutoRedirect = false,
                // Straight to the site: through a local proxy the address dialled is not the site's, and is refused.
                UseProxy = false,
                ConnectCallback = (context, ct) => ConnectAsync(site, pinned, context.DnsEndPoint, ct),
            })
            : new HttpClient(handler, disposeHandler: false);

        var (page, at) = await GetAsync(client, site, site, MaxPageBytes, cut: true, token).ConfigureAwait(false);
        List<Uri> candidates = page is null ? [] : IconLinks(Encoding.UTF8.GetString(page), at ?? site);
        candidates.Add(new Uri(at ?? site, "/favicon.ico"));

        foreach (var candidate in candidates.Where(candidate => Allowed(site, candidate)).Distinct().Take(MaxCandidates))
        {
            byte[]? body;
            try
            {
                (body, _) = await GetAsync(client, site, candidate, MaxIconBytes, cut: false, token).ConfigureAwait(false);
            }
            catch (Exception e) when (e is HttpRequestException or IOException or OperationCanceledException && !token.IsCancellationRequested)
            {
                // A dead link, or one that never answers: the next one is tried.
                continue;
            }

            if (body is not null && ExtensionFor(body) is { } extension)
            {
                return (body, extension);
            }
        }

        return null;
    }

    /// <summary>
    /// One GET, following redirects by hand so each hop is held to <see cref="Allowed"/>. The body is read to
    /// <paramref name="max"/> bytes: cut there when <paramref name="cut"/>, else refused when longer. Null for a refusal
    /// or a status that is not a success.
    /// </summary>
    private static async Task<(byte[]? Body, Uri? At)> GetAsync(
        HttpClient client, Uri site, Uri uri, int max, bool cut, CancellationToken token)
    {
        using var deadline = CancellationTokenSource.CreateLinkedTokenSource(token);
        deadline.CancelAfter(Timeout);
        var current = uri;
        for (var hop = 0; hop <= MaxRedirects; hop++)
        {
            if (!Allowed(site, current))
            {
                return (null, null);
            }

            using var response = await client
                .GetAsync(current, HttpCompletionOption.ResponseHeadersRead, deadline.Token)
                .ConfigureAwait(false);
            if ((int)response.StatusCode is >= 300 and < 400 && response.Headers.Location is { } next)
            {
                current = next.IsAbsoluteUri ? next : new Uri(current, next);
                continue;
            }

            if (!response.IsSuccessStatusCode || (!cut && response.Content.Headers.ContentLength > max))
            {
                return (null, null);
            }

            using var stream = await response.Content.ReadAsStreamAsync(deadline.Token).ConfigureAwait(false);
            var buffer = new byte[max + 1];
            var total = 0;
            while (total < buffer.Length)
            {
                var read = await stream.ReadAsync(buffer.AsMemory(total), deadline.Token).ConfigureAwait(false);
                if (read == 0)
                {
                    break;
                }

                total += read;
            }

            if (total > max && !cut)
            {
                return (null, null);
            }

            return (buffer[..Math.Min(total, max)], current);
        }

        return (null, null);
    }

    [GeneratedRegex(@"<link\b[^>]*>", RegexOptions.IgnoreCase | RegexOptions.CultureInvariant)]
    private static partial Regex LinkTag();

    [GeneratedRegex(@"\b(?<name>rel|href)\s*=\s*(?<value>""[^""]*""|'[^']*'|[^\s>]+)", RegexOptions.IgnoreCase | RegexOptions.CultureInvariant)]
    private static partial Regex AttributePattern();
}
