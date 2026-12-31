using System.Globalization;
using Edgepad.Capture;
using Edgepad.Streaming;

namespace Edgepad.Platform;

/// <summary>
/// One still picture of the screen for the phone's screen peek, from a screenshot tool that writes a file and asks for no
/// dialog: <c>grim</c> (wlroots Wayland compositors) or ImageMagick's <c>import</c> (X11). Neither works on GNOME or KDE
/// Wayland, whose portal asks the person every time, so there the feature is not offered. UNKNOWN: whether either tool is
/// present on a given desktop (HW: verify on device).
/// </summary>
internal static class LinuxScreenPeek
{
    private static readonly TimeSpan Timeout = TimeSpan.FromSeconds(10);
    private static readonly Lazy<string?> Found = new(Probe);

    /// <summary>Whether a tool that can take the picture was found; looked for once.</summary>
    public static bool Available => Found.Value is not null;

    /// <summary>
    /// The tool's arguments for writing the primary <paramref name="screen"/> alone as a JPEG (long side at most 1280,
    /// quality 70) to <paramref name="file"/>: Annotate's ink is drawn against that screen, so a picture of the whole
    /// desktop would not line up with it on a laptop with a second monitor.
    /// </summary>
    internal static IReadOnlyList<string> Arguments(string tool, string file, (int X, int Y, int Width, int Height) screen)
    {
        var quality = ScreenPeekSize.JpegQuality.ToString(CultureInfo.InvariantCulture);
        var at = string.Create(CultureInfo.InvariantCulture, $"{screen.X},{screen.Y}");
        var size = string.Create(CultureInfo.InvariantCulture, $"{screen.Width}x{screen.Height}");
        if (tool == "grim")
        {
            // grim scales by a factor; the long side is brought under the limit by the same rule as everywhere.
            var (width, _) = ScreenPeekSize.Fit(screen.Width, screen.Height);
            var scale = Math.Min(1.0, width / (double)Math.Max(1, screen.Width));
            return ["-g", $"{at} {size}", "-t", "jpeg", "-q", quality, "-s", scale.ToString("0.####", CultureInfo.InvariantCulture), file];
        }

        // The ">" shrinks only, and the arguments never pass through a shell.
        var side = ScreenPeekSize.MaxLongSide.ToString(CultureInfo.InvariantCulture);
        var offset = string.Create(CultureInfo.InvariantCulture, $"{size}+{screen.X}+{screen.Y}");
        return ["-window", "root", "-crop", offset, "-resize", $"{side}x{side}>", "-quality", quality, file];
    }

    /// <summary>
    /// The JPEG of the primary <paramref name="screen"/>: empty while the screen is locked (asked before the picture and
    /// again after it) and when the tool failed. Blocking: never on the session's reader.
    /// </summary>
    public static byte[] Capture((int X, int Y, int Width, int Height) screen, Func<bool>? locked = null)
    {
        using var state = locked is null ? new ScreenLock() : null;
        locked ??= state!.Locked;
        return StillGate.Take(() => !locked(), () => Grab(screen));
    }

    /// <summary>
    /// The session's runtime folder, which only its owner can read; null when the session names none, and then no
    /// picture is taken: a folder others can read is no fallback.
    /// </summary>
    internal static string? PrivateFolder(string? runtime) =>
        !string.IsNullOrEmpty(runtime) && Path.IsPathRooted(runtime) && Directory.Exists(runtime) ? runtime : null;

    private static byte[]? Grab((int X, int Y, int Width, int Height) screen)
    {
        if (Found.Value is not { } tool || PrivateFolder(Environment.GetEnvironmentVariable("XDG_RUNTIME_DIR")) is not { } folder)
        {
            return null;
        }

        var file = Path.Combine(folder, $"edgepad-peek-{Guid.NewGuid():N}.jpg");
        try
        {
            var result = Proc.Run(tool, Arguments(tool, file, screen), Timeout);
            return result is { ExitCode: 0 } && File.Exists(file) ? File.ReadAllBytes(file) : null;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"Screen peek failed: {e.Message}");
            return null;
        }
        finally
        {
            try
            {
                File.Delete(file);
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                // A temp file left behind is the system's to clean.
            }
        }
    }

    // On Wayland only grim can see the screen (import would take a black XWayland root), and GNOME and KDE refuse it,
    // having no wlr-screencopy; on X11 only import is tried.
    private static string? Probe() =>
        !string.IsNullOrEmpty(Environment.GetEnvironmentVariable("WAYLAND_DISPLAY"))
            ? (Desktop.Detect(Environment.GetEnvironmentVariable("XDG_CURRENT_DESKTOP")) == DesktopEnvironment.Unknown
               && Proc.Run("grim", ["-h"]) is not null ? "grim" : null)
            : (Proc.Run("import", ["-version"]) is { ExitCode: 0 } ? "import" : null);
}
