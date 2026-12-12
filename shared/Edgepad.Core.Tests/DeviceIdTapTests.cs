using Edgepad.Net;
using Edgepad.Protocol;
using Xunit;

namespace Edgepad.Tests;

public sealed class DeviceIdTapTests
{
    private const string Device = "0123456789abcdef0123456789abcdef";

    private readonly List<string> taken = [];

    private static void Send(Stream to, Frame frame)
    {
        var bytes = new byte[FrameCodec.MaxFrameLength];
        to.Write(bytes, 0, FrameCodec.Encode(frame, bytes));
    }

    private static Text DeviceId(string value) => new((byte)TextKind.DeviceId, value);

    private (Stream Phone, DeviceIdTap Tap, FrameStream Laptop) Open()
    {
        var (phone, laptop) = Duplex.Create();
        var tap = new DeviceIdTap(laptop, taken.Add);
        return (phone, tap, new FrameStream(tap, tap));
    }

    [Fact]
    public void TheFirstDeviceIdAfterHelloAckIsTakenAndNeverReachesTheSession()
    {
        var (phone, tap, laptop) = Open();
        laptop.Send(new HelloAck(ProtocolConstants.Version));
        Send(phone, DeviceId(Device));
        Send(phone, DeviceId("ffffffffffffffffffffffffffffffff"));
        Send(phone, new Ping(7));

        Assert.Equal(new Ping(7), laptop.ReadFrame());
        Assert.Equal([Device], taken);
        Assert.Equal(1, tap.Dropped);
    }

    [Fact]
    public void ADeviceIdBeforeHelloAckIsDropped()
    {
        var (phone, tap, laptop) = Open();
        Send(phone, DeviceId(Device));
        Send(phone, new Text((byte)TextKind.Type, "kept"));

        Assert.Equal(new Text((byte)TextKind.Type, "kept"), laptop.ReadFrame());
        Assert.Empty(taken);
        Assert.Equal(1, tap.Dropped);
    }

    [Fact]
    public void OnATransferSocketADeviceIdPassesThroughForTheHostToRefuse()
    {
        var (phone, tap, laptop) = Open();
        Send(phone, new BulkHello(ProtocolConstants.Version));
        Assert.Equal(new BulkHello(ProtocolConstants.Version), laptop.ReadFrame());
        laptop.Send(new HelloAck(ProtocolConstants.Version));
        Send(phone, DeviceId(Device));

        Assert.Equal(DeviceId(Device), laptop.ReadFrame());
        Assert.False(Handshake.IsLegalOnBulk(DeviceId(Device)));
        Assert.Empty(taken);
        Assert.Equal(0, tap.Dropped);
    }

    [Theory]
    [InlineData("0123456789ABCDEF0123456789ABCDEF")]
    [InlineData("0123456789abcdef")]
    [InlineData("0123456789abcdef0123456789abcdeé")]
    [InlineData("")]
    public void AMalformedDeviceIdIsDroppedAndTheNextGoodOneStillCounts(string malformed)
    {
        var (phone, tap, laptop) = Open();
        laptop.Send(new HelloAck(ProtocolConstants.Version));
        Send(phone, DeviceId(malformed));
        Send(phone, DeviceId(Device));
        Send(phone, new Ping(1));

        Assert.Equal(new Ping(1), laptop.ReadFrame());
        Assert.Equal([Device], taken);
        Assert.Equal(1, tap.Dropped);
    }
}
