using System.Diagnostics;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class DesktopGateTests
{
    [Fact]
    public void TheSessionIsReadWhereWindowsPutsIt()
    {
        var info = DesktopGate.SessionInfo();

        Assert.NotNull(info);
        using var self = Process.GetCurrentProcess();
        Assert.Equal(self.SessionId, BitConverter.ToInt32(info, DesktopGate.SessionIdAt));
    }

    [Fact]
    public void FullRangeLumaIsNotStretched()
    {
        // One 2 by 2 grey of luma 16: black in limited range, dark grey in full.
        byte[] grey = [16, 16, 16, 16, 128, 128];
        var bgra = new byte[2 * 2 * 4];

        Nv12.ToBgra(grey, 2, 2, bgra, 2, 2, ColourMatrix.Of(1, 2, 2));
        Assert.Equal(0, bgra[0]);

        Nv12.ToBgra(grey, 2, 2, bgra, 2, 2, ColourMatrix.Of(1, 1, 2));
        Assert.Equal(16, bgra[0]);
    }
}
