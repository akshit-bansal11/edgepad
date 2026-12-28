using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class ViewBlocksTests
{
    [Fact]
    public void AStopHoldsForThatAddressUntilAllowed()
    {
        var blocks = new ViewBlocks();
        var changes = 0;
        blocks.Changed += () => changes++;

        blocks.Block("AA:BB", "Pixel");

        Assert.True(blocks.Blocked("aa:bb"));
        Assert.False(blocks.Blocked("CC:DD"));
        Assert.Equal(("AA:BB", "Pixel"), Assert.Single(blocks.All));

        blocks.Allow("AA:BB");

        Assert.False(blocks.Blocked("AA:BB"));
        Assert.Empty(blocks.All);
        Assert.Equal(2, changes);
    }
}
