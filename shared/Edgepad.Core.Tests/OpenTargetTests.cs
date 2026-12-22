using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

public sealed class OpenTargetTests
{
    private static readonly string Root = Path.Combine(Path.GetTempPath(), "Edgepad");

    [Fact]
    public void AFileIsPickedOutAndAFolderIsOpened()
    {
        var file = Path.Combine(Root, "a.pdf");
        Assert.Equal(new OpenTarget(file, true), OpenTarget.Received(Root, file));
        Assert.Equal(new OpenTarget(Path.Combine(Root, "Trip"), false), OpenTarget.Received(Root, Path.Combine(Root, "Trip", "day", "a.jpg")));
    }

    [Fact]
    public void NothingOutsideTheSaveFolderIsOffered()
    {
        Assert.Null(OpenTarget.Received(Root, Root));
        Assert.Null(OpenTarget.Received(Root, Path.Combine(Root, "..", "a.pdf")));
        Assert.Null(OpenTarget.Received(Root, Path.Combine(Path.GetTempPath(), "other", "a.pdf")));
    }
}
