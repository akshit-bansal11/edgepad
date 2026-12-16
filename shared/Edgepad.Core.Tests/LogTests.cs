using Xunit;

namespace Edgepad.Tests;

/// <summary>The crash line names what was thrown down to the real cause, and never needs the exception's text.</summary>
public sealed class LogTests
{
    [Fact]
    public void ANonExceptionSaysSo()
    {
        Assert.Equal("not an Exception", Log.Describe("a string"));
    }

    [Fact]
    public void AWrapperNamesItsInnerCause()
    {
        var thrown = new TypeInitializationException("Edgepad.Thing", new InvalidOperationException());

        var line = Log.Describe(thrown);

        Assert.StartsWith("System.TypeInitializationException (0x", line, StringComparison.Ordinal);
        Assert.EndsWith(" <- System.InvalidOperationException (0x80131509)", line, StringComparison.Ordinal);
    }

    [Fact]
    public void ADeepChainStopsAtTheCap()
    {
        Exception thrown = new InvalidOperationException();
        for (var i = 0; i < 20; i++)
        {
            thrown = new InvalidOperationException("wrap", thrown);
        }

        Assert.Equal(8, Log.Describe(thrown).Split(" <- ").Length);
    }
}
