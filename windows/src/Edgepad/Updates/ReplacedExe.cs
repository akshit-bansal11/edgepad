using System.Globalization;

namespace Edgepad.Updates;

/// <summary>
/// The exes updates replaced are kept until Windows has restarted: an agent session opened before an update loaded its hooks
/// with that exe's path, and fails on every message once the file is gone. No session outlives a restart. The last
/// <see cref="Most"/> are remembered, oldest first. Pure.
/// </summary>
internal sealed record ReplacedExe(IReadOnlyList<string> Paths, DateTimeOffset Boot)
{
    public const int Most = 5;

    // The boot time is worked out from the clock and the uptime, so a clock correction moves it a little.
    private static readonly TimeSpan SameBoot = TimeSpan.FromMinutes(1);

    /// <summary>
    /// What to delete now, oldest first, and what to go on remembering. <paramref name="justReplaced"/> is the exe this start
    /// took over from, null when it was not started by an update.
    /// </summary>
    public static (IReadOnlyList<string> Delete, ReplacedExe? Keep) Plan(ReplacedExe? remembered, string? justReplaced, DateTimeOffset boot)
    {
        var restarted = remembered is not null && (boot - remembered.Boot).Duration() > SameBoot;
        if (justReplaced is null)
        {
            return remembered is not null && restarted ? (remembered.Paths, null) : ([], remembered);
        }

        List<string> others = remembered is null
            ? []
            : [.. remembered.Paths.Where(path => !string.Equals(path, justReplaced, StringComparison.OrdinalIgnoreCase))];
        if (restarted)
        {
            return (others, new ReplacedExe([justReplaced], boot));
        }

        var over = Math.Max(0, others.Count + 1 - Most);
        return (others[..over], new ReplacedExe([.. others[over..], justReplaced], boot));
    }

    public string Format() => string.Create(CultureInfo.InvariantCulture, $"{Boot.ToUnixTimeSeconds()}\n{string.Join('\n', Paths)}");

    /// <summary>Reads the boot time and one path a line; the record of one path written before reads the same way.</summary>
    public static ReplacedExe? Parse(string text)
    {
        var parts = text.Split('\n', 2);
        return parts.Length == 2
            && long.TryParse(parts[0], NumberStyles.None, CultureInfo.InvariantCulture, out var seconds)
            && seconds <= 253402300799
            && parts[1].Split('\n', StringSplitOptions.TrimEntries | StringSplitOptions.RemoveEmptyEntries) is { Length: > 0 } paths
                ? new ReplacedExe(paths, DateTimeOffset.FromUnixTimeSeconds(seconds))
                : null;
    }
}
