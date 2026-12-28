using Edgepad.Macros;
using Xunit;

namespace Edgepad.Tests;

public sealed class NearNameTests
{
    [Theory]
    [InlineData("Visual Studio", "stodio", true)]
    [InlineData("Visual Studio", "studo", true)]
    [InlineData("Visual Studio", "stuudio", true)]
    [InlineData("Visual Studio", "stxdxo", false)]
    [InlineData("Mail", "mx", false)]
    public void OneWrongMissingOrExtraLetterIsNear(string name, string query, bool near) =>
        Assert.Equal(near, NearName.Holds(name, query));
}
