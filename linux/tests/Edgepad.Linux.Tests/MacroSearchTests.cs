using Edgepad.Ui;
using Xunit;

namespace Edgepad.Tests;

public sealed class MacroSearchTests
{
    [Fact]
    public void NearNamesShowOnlyWhenNoNameHoldsTheQuery()
    {
        string[] names = ["Studio", "Studo", "Mail"];

        Assert.Equal([1], MacroEditorWindow.Matches(names, "studo"));
        Assert.Equal([0, 1], MacroEditorWindow.Matches(names, "stud1o"));
        Assert.Equal([0, 1, 2], MacroEditorWindow.Matches(names, ""));
    }
}
