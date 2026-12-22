using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

public sealed class FolderOpenerTests
{
    [Fact]
    public void TheWholePathIsOneQuotedArgument()
    {
        Assert.Equal("/select,\"C:\\a b\\c, d.pdf\"", FolderOpener.Arguments(new OpenTarget("C:\\a b\\c, d.pdf", true)));
        Assert.Equal("\"C:\\a b\\Trip & co\"", FolderOpener.Arguments(new OpenTarget("C:\\a b\\Trip & co", false)));
    }
}
