using System.Text;
using Edgepad.Protocol;

namespace Edgepad.Foreground;

/// <summary>
/// The body of <see cref="Edgepad.Protocol.TextKind.OpenApps"/>: one "token TAB name" line per app, the apps open now first and
/// then the apps already added as macros, deduplicated by token and capped. A token is exactly what
/// <see cref="Edgepad.Protocol.TextKind.ForegroundApp"/> reports, so the phone can key a profile by it. Pure, so a test needs no desktop.
/// The body goes out as one or more TEXT frames of whole lines, each within <see cref="FrameCodec.MaxTextBytes"/>, see <see cref="Chunks"/>.
/// </summary>
internal static class OpenApps
{
    public const int MaxLines = 40;

    /// <summary>Apps with no token (<see cref="ForegroundApp.None"/>) are skipped; a name has no tab or line break, as <see cref="ForegroundApp.Clean"/> sees to.</summary>
    public static string Build(IEnumerable<ForegroundApp> open, IEnumerable<ForegroundApp> macros)
    {
        var seen = new HashSet<string>(StringComparer.Ordinal);
        StringBuilder body = new();
        foreach (var app in open.Concat(macros))
        {
            if (app.Token.Length == 0 || seen.Count == MaxLines || !seen.Add(app.Token))
            {
                continue;
            }

            _ = body.Append(body.Length == 0 ? "" : "\n").Append(app.Token).Append('\t').Append(app.Name);
        }

        return body.ToString();
    }

    /// <summary>
    /// Splits a body into the TEXT payloads that carry it: whole lines joined by LF, each within <see cref="FrameCodec.MaxTextBytes"/>
    /// bytes of UTF-8. A line too long alone loses the end of its name, never its token. An empty body is one empty chunk.
    /// </summary>
    public static IReadOnlyList<string> Chunks(string body)
    {
        List<string> chunks = [];
        StringBuilder chunk = new();
        var bytes = 0;
        foreach (var line in body.Split('\n', StringSplitOptions.RemoveEmptyEntries).Select(Fit))
        {
            var size = Encoding.UTF8.GetByteCount(line);
            if (bytes > 0 && bytes + 1 + size > FrameCodec.MaxTextBytes)
            {
                chunks.Add(chunk.ToString());
                _ = chunk.Clear();
                bytes = 0;
            }

            if (bytes > 0)
            {
                _ = chunk.Append('\n');
                bytes++;
            }

            _ = chunk.Append(line);
            bytes += size;
        }

        if (bytes > 0 || chunks.Count == 0)
        {
            chunks.Add(chunk.ToString());
        }

        return chunks;
    }

    private static string Fit(string line)
    {
        if (Encoding.UTF8.GetByteCount(line) <= FrameCodec.MaxTextBytes)
        {
            return line;
        }

        var head = line[..(line.IndexOf('\t') + 1)];
        return head + FrameCodec.Truncate(line[head.Length..], FrameCodec.MaxTextBytes - Encoding.UTF8.GetByteCount(head));
    }
}
