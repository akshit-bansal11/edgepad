using System.Text;
using Edgepad.Blob;
using Edgepad.Dispatch;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The clipboard fallback for a shot with autosave off goes through the same read as clipboard sharing.</summary>
public sealed class WindowsCaptureFoldersTests
{
    [Fact]
    public void ASwitchedOffOrSensitiveClipboardGivesNothing()
    {
        // WindowsClipboard.Read answers null for both.
        Assert.Null(new WindowsCaptureFolders(() => null, 22631).ClipboardPng());
    }

    [Fact]
    public void TextOnTheClipboardIsNoShot()
    {
        var text = new ClipboardContent(BlobKind.ClipText, Encoding.UTF8.GetBytes("hello"));

        Assert.Null(new WindowsCaptureFolders(() => text, 22631).ClipboardPng());
    }

    [Fact]
    public void AnImageOnTheClipboardIsTheShot()
    {
        byte[] png = [0x89, 0x50, 0x4E, 0x47];

        Assert.Equal(png, new WindowsCaptureFolders(() => new ClipboardContent(BlobKind.ClipImage, png), 19045).ClipboardPng());
    }

    [Theory]
    [InlineData(19045, true, "Captures")]
    [InlineData(22631, false, "Screen Recordings")]
    public void ARecordingIsLookedForWhereThatWindowsPutsIt(int build, bool toggles, string folder)
    {
        var folders = new WindowsCaptureFolders(() => null, build);

        Assert.Equal(toggles, folders.RecordToggles);
        Assert.EndsWith(folder, Assert.Single(folders.For(ActionId.CaptureRecord)).Path, StringComparison.OrdinalIgnoreCase);
    }
}
