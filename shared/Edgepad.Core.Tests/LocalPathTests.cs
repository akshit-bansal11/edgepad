using Edgepad.Macros;
using Xunit;

namespace Edgepad.Tests;

public sealed class LocalPathTests
{
    [Theory]
    [InlineData(@"\\server\share\a.exe")]
    [InlineData("//server/share/a.exe")]
    [InlineData(@"\/server\share")]
    [InlineData(@"/\server\share")]
    [InlineData(@"\??\UNC\server\share")]
    [InlineData(@"\\?\UNC\server\share")]
    [InlineData(@"\\?\C:\a.exe")]
    [InlineData(@"\\.\C:\a.exe")]
    [InlineData("  \\\\server\\share  ")]
    [InlineData("\"\\\\server\\share\"")]
    [InlineData(" \" //server/share \" ")]
    [InlineData(@"C:a.exe")]
    [InlineData("a.exe")]
    [InlineData("https://example.com/")]
    [InlineData("")]
    [InlineData(null)]
    public void OnlyADriveLettersOwnRootPasses(string? path) => Assert.False(LocalPath.Is(path, _ => false));

    [Theory]
    [InlineData(@"C:\a.exe")]
    [InlineData("c:/a.exe")]
    [InlineData(" \"D:\\My apps\\a.exe\" ")]
    public void AnOrdinaryPathPasses(string path) => Assert.True(LocalPath.Is(path, _ => false));

    [Theory]
    [InlineData("code", @"C:\tools\code.cmd")]
    [InlineData("notes.exe", @"C:\apps\notes.exe")]
    [InlineData("missing", null)]
    [InlineData(@"tools\code.cmd", null)]
    public void ABareNameIsFoundWherePressingItWouldLook(string name, string? expected)
    {
        string[] files = [@"C:\tools\code.cmd", @"C:\apps\notes.exe"];

        var found = LocalPath.Find(
            name, files.Contains, [@"C:\tools\"], file => file == "notes.exe" ? "\"C:\\apps\\notes.exe\"" : null, _ => false);

        Assert.Equal(expected, found);
    }

    [Fact]
    public void ABareNameOnTheNetworkIsNotLookedAt()
    {
        List<string> looked = [];

        var found = LocalPath.Find(
            "app",
            path =>
            {
                looked.Add(path);
                return true;
            },
            [@"\\server\share", @"Z:\bin"],
            _ => @"\\server\share\app.exe",
            root => root == @"Z:\");

        Assert.Null(found);
        Assert.Empty(looked);
    }

    [Fact]
    public void AMappedNetworkDriveDoesNotPass()
    {
        Assert.False(LocalPath.Is(@"Z:\a.exe", root => root == @"Z:\"));
        Assert.False(LocalPath.Is("\"Z:/a.exe\"", root => root == @"Z:\"));
    }
}
