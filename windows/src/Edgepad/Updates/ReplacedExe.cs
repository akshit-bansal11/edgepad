using System.Globalization;

namespace Edgepad.Updates;

/// <summary>
/// The exe an update replaced is kept until Windows has restarted: an agent session opened before the update loaded its hooks
/// with that exe's path, and fails on every message once the file is gone. No session outlives a restart. Only ever the one
/// just replaced is kept. Pure.
/// </summary>
internal sealed record ReplacedExe(string Path, DateTimeOffset Boot)
{
    // The boot time is worked out from the clock and the uptime, so a clock correction moves it a little.
    private static readonly TimeSpan SameBoot = TimeSpan.FromMinutes(1);

    /// <summary>
    /// What to delete now and what to go on remembering. <paramref name="justReplaced"/> is the exe this start took over from,
    /// null when it was not started by an update.
    /// </summary>
    public static (string? Delete, ReplacedExe? Keep) Plan(ReplacedExe? remembered, string? justReplaced, DateTimeOffset boot)
    {
        if (justReplaced is not null)
        {
            var older = remembered is not null && !string.Equals(remembered.Path, justReplaced, StringComparison.OrdinalIgnoreCase)
                ? remembered.Path
                : null;
            return (older, new ReplacedExe(justReplaced, boot));
        }

        return remembered is not null && (boot - remembered.Boot).Duration() > SameBoot
            ? (remembered.Path, null)
            : (null, remembered);
    }

    public string Format() => string.Create(CultureInfo.InvariantCulture, $"{Boot.ToUnixTimeSeconds()}\n{Path}");

    public static ReplacedExe? Parse(string text)
    {
        var parts = text.Split('\n', 2);
        return parts.Length == 2
            && long.TryParse(parts[0], NumberStyles.None, CultureInfo.InvariantCulture, out var seconds)
            && seconds <= 253402300799
            && parts[1].Trim() is { Length: > 0 } path
                ? new ReplacedExe(path, DateTimeOffset.FromUnixTimeSeconds(seconds))
                : null;
    }
}
