using System.Diagnostics.CodeAnalysis;
using System.Globalization;
using System.Text;
using static System.FormattableString;

namespace Edgepad.Transfer;

/// <summary>
/// The relative path of a file inside a folder the other device sends: <c>Top/sub/file.txt</c> in the XFER_BEGIN name. It comes
/// from the other device, so it is untrusted; this is the one place it is made safe. The pairs in protocol/transfer-vectors.txt
/// (<c>WIREPATH</c>) pin it, and the Kotlin and Swift versions read the same file.
/// </summary>
internal static class WirePath
{
    /// <summary>The most segments, the file's own name included.</summary>
    public const int MaxSegments = 16;

    /// <summary>The most UTF-8 bytes of the whole path: the XFER_BEGIN name the wire itself allows.</summary>
    public const int MaxBytes = 247;

    /// <summary>The most files one folder may hold, on the sending and the receiving side alike.</summary>
    public const int MaxFiles = 20_000;

    /// <summary>
    /// The path with every segment made a safe file name (<see cref="SafeFileName.Clean"/>), or null when it is refused: empty, over
    /// <see cref="MaxBytes"/> or <see cref="MaxSegments"/>, a segment that is empty, <c>.</c> or <c>..</c> (so a leading, trailing or
    /// doubled <c>/</c> too), a segment with a colon (a drive letter), a backslash or a control character, or one that is a
    /// Windows device name or nothing once cleaned.
    /// </summary>
    public static string? Clean(string? wire)
    {
        if (string.IsNullOrEmpty(wire) || Encoding.UTF8.GetByteCount(wire) > MaxBytes)
        {
            return null;
        }

        var segments = wire.Split('/');
        if (segments.Length > MaxSegments)
        {
            return null;
        }

        for (var i = 0; i < segments.Length; i++)
        {
            var raw = segments[i];
            if (raw is "" or "." or ".." || raw.Any(c => c is ':' or '\\' || char.IsControl(c)))
            {
                return null;
            }

            if (SafeFileName.Clean(raw) is not { } cleaned)
            {
                return null;
            }

            segments[i] = cleaned;
        }

        return string.Join('/', segments);
    }
}

/// <summary>TEXT 50 XFER_FOLDER, <c>files/bytes/name</c>: what a sender promises about the folder whose files follow.</summary>
/// <param name="Files">The sender's file count. A promise: the receiver enforces its own caps.</param>
/// <param name="Bytes">The sender's byte total.</param>
/// <param name="Name">The top folder's name, already a safe single segment.</param>
internal sealed record FolderAnnouncement(int Files, ulong Bytes, string Name)
{
    /// <summary>The sender's own note that this has gone out, so a folder tried again joins the one the phone already made.</summary>
    public bool Sent { get; set; }

    /// <summary>The payload of the TEXT frame.</summary>
    public string Format() => Invariant($"{Files}/{Bytes}/{Name}");

    /// <summary>False for anything but two plain decimal numbers and one safe folder name without a <c>/</c>.</summary>
    public static bool TryParse(string? value, [NotNullWhen(true)] out FolderAnnouncement? result)
    {
        result = null;
        var parts = value?.Split('/', 3);
        if (parts is not { Length: 3 }
            || !int.TryParse(parts[0], NumberStyles.None, CultureInfo.InvariantCulture, out var files)
            || !ulong.TryParse(parts[1], NumberStyles.None, CultureInfo.InvariantCulture, out var bytes)
            || parts[2].Contains('/')
            || WirePath.Clean(parts[2]) is not { } name)
        {
            return false;
        }

        result = new FolderAnnouncement(files, bytes, name);
        return true;
    }
}
