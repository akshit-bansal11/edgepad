using System.Net;
using Edgepad.Net;
using Xunit;

namespace Edgepad.Tests;

public sealed class LocalNetworkTests
{
    private static readonly IPAddress[] Up = [IPAddress.Parse("192.168.1.20"), IPAddress.Parse("10.0.0.5")];

    [Fact]
    public void AnAddressOnAnUpInterfaceIsHeld() => Assert.True(LocalNetwork.Holds(Up, IPAddress.Parse("10.0.0.5")));

    [Fact]
    public void AnAddressOnNoUpInterfaceIsNot() => Assert.False(LocalNetwork.Holds(Up, IPAddress.Parse("192.168.1.99")));

    [Fact]
    public void AnIPv4MappedAddressIsHeldAsItsIPv4Four() => Assert.True(LocalNetwork.Holds(Up, IPAddress.Parse("::ffff:192.168.1.20")));
}
