using System.Net;
using Edgepad.Net;
using Edgepad.Wake;
using Xunit;

namespace Edgepad.Tests;

public sealed class LocalMacTests
{
    private static readonly byte[] WifiMac = [0x3C, 0x22, 0xFB, 0x0A, 0x1B, 0x2C];
    private static readonly byte[] EthernetMac = [0x00, 0x1A, 0x2B, 0x3C, 0x4D, 0x5E];
    private static readonly byte[] NoMac = [0, 0, 0, 0, 0, 0];
    private static readonly byte[] Empty = [];
    private static readonly byte[] EightBytes = [1, 2, 3, 4, 5, 6, 7, 8];

    private static readonly Adapter[] Adapters =
    [
        new(NoMac, [IPAddress.Loopback, IPAddress.IPv6Loopback], Loopback: true),
        new(NoMac, [IPAddress.Parse("10.8.0.2")], Loopback: false),
        new(EthernetMac, [IPAddress.Parse("192.168.42.129")], Loopback: false),
        new(WifiMac, [IPAddress.Parse("192.168.1.10"), IPAddress.Parse("fe80::1%7")], Loopback: false),
    ];

    [Theory]
    [InlineData("192.168.1.10", "3c22fb0a1b2c")]
    [InlineData("::ffff:192.168.1.10", "3c22fb0a1b2c")]
    [InlineData("fe80::1%3", "3c22fb0a1b2c")]
    [InlineData("192.168.42.129", "001a2b3c4d5e")]
    public void PicksTheAdapterThatOwnsTheLinksLocalAddress(string local, string mac) =>
        Assert.Equal(mac, LocalMac.Pick(Adapters, IPAddress.Parse(local)));

    [Theory]
    [InlineData("192.168.1.11")]
    [InlineData("127.0.0.1")]
    [InlineData("::1")]
    [InlineData("10.8.0.2")]
    public void NullWhenNoAdapterWithHardwareOwnsIt(string local) =>
        Assert.Null(LocalMac.Pick(Adapters, IPAddress.Parse(local)));

    [Fact]
    public void FormatsSixBytesAsTwelveLowercaseHexDigits() =>
        Assert.Equal("3c22fb0a1b2c", LocalMac.Format(WifiMac));

    [Fact]
    public void FormatRefusesAnAllZeroOrWrongLengthAddress()
    {
        Assert.Null(LocalMac.Format(NoMac));
        Assert.Null(LocalMac.Format(Empty));
        Assert.Null(LocalMac.Format(EightBytes));
    }

    [Theory]
    [InlineData(true)]
    [InlineData(false)]
    public void NeverAnnouncedOverBluetooth(bool wakeOn) =>
        Assert.Null(LocalMac.Announce(new BluetoothLink(), wakeOn));

    private sealed class BluetoothLink : IPhoneLink
    {
        public string Address => "AA:BB:CC:DD:EE:FF";

        public string Label => "Phone";

        public LinkKind Kind => LinkKind.Bluetooth;

        public Stream Input => Stream.Null;

        public Stream Output => Stream.Null;

        public void Close()
        {
        }

        public void Release()
        {
        }
    }
}
