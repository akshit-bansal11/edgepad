using System.Runtime.InteropServices;
using Edgepad.Blob;
using Edgepad.Capture;
using Edgepad.Protocol;

namespace Edgepad.Dispatch;

/// <summary>
/// Where Windows 11's Snipping Tool saves: screenshots autosave to Pictures\Screenshots and recordings to
/// Videos\Screen Recordings, both under the folders Windows itself names (so a Pictures folder OneDrive moved is
/// still found). A shot with autosave off is only on the clipboard, which is read as the fallback through
/// <c>readClipboard</c> (<see cref="WindowsClipboard.Read"/>), so the owner's Share clipboard switch and
/// the sensitive-format flags hold for it as they do for clipboard sharing.
/// </summary>
internal sealed partial class WindowsCaptureFolders(Func<ClipboardContent?> readClipboard, int build) : ICaptureFolders
{
    public IReadOnlyList<CaptureFolder> For(ActionId capture) => capture != ActionId.CaptureRecord
        ? [new(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyPictures), "Screenshots"), Shared: false)]
        : [new(RecordToggles ? GameBarCaptures() : Path.Combine(Videos, "Screen Recordings"), Shared: false)];

    /// <summary>
    /// Windows 11's Win+Shift+R opens the Snipping Tool's recorder, which is stopped in its own window. Windows 10's
    /// Win+Alt+R is the Game Bar's, and stops the recording too.
    /// </summary>
    public bool RecordToggles => !WindowsPlatform.IsWindows11(build);

    private static string Videos => Environment.GetFolderPath(Environment.SpecialFolder.MyVideos);

    // The Game Bar's folder as Windows knows it, which a person may have moved.
    private static string GameBarCaptures()
    {
        var captures = new Guid("EDC0FE71-98D8-4F4A-B920-C8DC133CB165");
        var found = SHGetKnownFolderPath(in captures, 0, 0, out var path);
        try
        {
            return found >= 0 && Marshal.PtrToStringUni(path) is { Length: > 0 } folder ? folder : Path.Combine(Videos, "Captures");
        }
        finally
        {
            Marshal.FreeCoTaskMem(path);
        }
    }

    public long? ClipboardStamp() => GetClipboardSequenceNumber();

    /// <summary>The clipboard's image as a PNG; nothing when it holds text, is switched off, or holds a sensitive copy.</summary>
    public byte[]? ClipboardPng() => readClipboard() is { Kind: BlobKind.ClipImage } image ? image.Data : null;

    /// <summary>Changes whenever the clipboard does; 0 when this session cannot see it.</summary>
    [LibraryImport("user32.dll")]
    private static partial uint GetClipboardSequenceNumber();

    [LibraryImport("shell32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial int SHGetKnownFolderPath(in Guid id, uint flags, nint token, out nint path);
}
