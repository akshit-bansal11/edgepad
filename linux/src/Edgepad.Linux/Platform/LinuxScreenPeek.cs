using System.Globalization;
using Edgepad.Capture;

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

    /// <summary>The tool's arguments for writing the JPEG (long side at most 1280, quality 70) to <paramref name="file"/>.</summary>
    internal static IReadOnlyList<string> Arguments(string tool, string file, int screenWidth, int screenHeight)
    {
        if (tool == "grim")
        {
            // grim scales by a factor; the long side is brought under the limit by the same rule as everywhere.
            var (width, _) = ScreenPeekSize.Fit(screenWidth, screenHeight);
            var scale = Math.Min(1.0, width / (double)Math.Max(1, screenWidth));
            return ["-t", "jpeg", "-q", ScreenPeekSize.JpegQuality.ToString(CultureInfo.InvariantCulture), "-s", scale.ToString("0.####", CultureInfo.InvariantCulture), file];
        }

        // The ">" shrinks only, and the arguments never pass through a shell.
        var side = ScreenPeekSize.MaxLongSide.ToString(CultureInfo.InvariantCulture);
        return ["-window", "root", "-resize", $"{side}x{side}>", "-quality", ScreenPeekSize.JpegQuality.ToString(CultureInfo.InvariantCulture), file];
    }

    /// <summary>The JPEG, or null when the tool failed. Blocking: never on the session's reader.</summary>
    public static byte[]? Capture(int screenWidth, int screenHeight)
    {
        if (Found.Value is not { } tool)
        {
            return null;
        }

        var file = Path.Combine(Path.GetTempPath(), $"edgepad-peek-{Guid.NewGuid():N}.jpg");
        try
        {
            var result = Proc.Run(tool, Arguments(tool, file, screenWidth, screenHeight), Timeout);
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

    // On Wayland only grim can see the screen (import would take a black XWayland root); on X11 only import is tried.
    private static string? Probe() =>
        !string.IsNullOrEmpty(Environment.GetEnvironmentVariable("WAYLAND_DISPLAY"))
            ? (Proc.Run("grim", ["-h"]) is not null ? "grim" : null)
            : (Proc.Run("import", ["-version"]) is { ExitCode: 0 } ? "import" : null);
}
