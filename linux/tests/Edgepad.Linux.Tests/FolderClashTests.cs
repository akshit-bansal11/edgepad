using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class FolderClashTests
{
    [Fact]
    public void ANameUsedTwiceIsNamed()
    {
        Assert.Equal("work", MacroEditorWindow.Clash(["Work", "", "", "work"]));
        Assert.Null(MacroEditorWindow.Clash(["Work", "Home", "", ""]));
    }
}
