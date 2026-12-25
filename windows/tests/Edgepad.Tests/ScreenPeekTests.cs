using System.Drawing;
using Edgepad.Annotation;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class ScreenPeekTests
{
    [Theory]
    [InlineData((int)LockState.Locked)]
    [InlineData((int)LockState.Asking)]
    public void AStillOfAScreenThatMayNotBeSeenIsEmpty(int state) =>
        Assert.Empty(ScreenPeek.Capture(new Rectangle(0, 0, 64, 64), () => (LockState)state));
}
