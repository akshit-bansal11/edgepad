using Edgepad.Controls;
using Xunit;

namespace Edgepad.Tests;

public sealed class VlcArtTests
{
    private static readonly DateTime Since = new(2026, 12, 4, 12, 0, 0, DateTimeKind.Local);

    [Fact]
    public void TheNewestPictureAtOrAfterTheMomentWins()
    {
        (string, DateTime)[] files =
        [
            ("old.jpg", Since.AddSeconds(-5)),
            ("a.jpg", Since.AddSeconds(1)),
            ("b.png", Since.AddSeconds(4)),
            ("exact.jpg", Since),
        ];
        Assert.Equal("b.png", VlcArt.Pick(files, Since));
    }

    [Fact]
    public void OlderFilesAndOtherExtensionsAreIgnored()
    {
        (string, DateTime)[] files = [("old.jpg", Since.AddSeconds(-1)), ("new.txt", Since.AddSeconds(3))];
        Assert.Null(VlcArt.Pick(files, Since));
    }

    [Fact]
    public void NothingGivesNull() => Assert.Null(VlcArt.Pick([], Since));

    [Fact]
    public void OnlyVlcIsVlc()
    {
        Assert.True(VlcArt.IsVlc("vlc"));
        Assert.True(VlcArt.IsVlc("VLC"));
        Assert.False(VlcArt.IsVlc("Spotify"));
    }
}
