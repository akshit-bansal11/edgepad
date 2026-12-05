using Edgepad.Macros;
using Xunit;

namespace Edgepad.Tests;

public sealed class CommandLineTests
{
    [Theory]
    [InlineData("pwsh", "pwsh", "")]
    [InlineData("  pwsh  ", "pwsh", "")]
    [InlineData("pwsh -NoExit -Command Get-Date", "pwsh", "-NoExit -Command Get-Date")]
    [InlineData("notepad C:\\x.txt", "notepad", "C:\\x.txt")]
    [InlineData("\"C:\\Program Files\\App\\app.exe\" --flag", "C:\\Program Files\\App\\app.exe", "--flag")]
    [InlineData("\"C:\\Program Files\\App\\app.exe\"", "C:\\Program Files\\App\\app.exe", "")]
    [InlineData("ms-settings:", "ms-settings:", "")]
    [InlineData("https://example.com/a b", "https://example.com/a", "b")]
    [InlineData("mailto:me@example.com", "mailto:me@example.com", "")]
    [InlineData("C:\\Windows", "C:\\Windows", "")]
    [InlineData("calc a:b", "calc", "a:b")]
    public void ALineSplitsIntoProgramAndArguments(string line, string file, string arguments)
    {
        Assert.Equal((file, arguments), CommandLine.Split(line, _ => false));
    }

    [Fact]
    public void AWholeLineThatIsAnExistingPathIsNotSplit()
    {
        Assert.Equal(("C:\\Program Files\\x y.txt", string.Empty), CommandLine.Split("C:\\Program Files\\x y.txt", path => path == "C:\\Program Files\\x y.txt"));
    }
}
