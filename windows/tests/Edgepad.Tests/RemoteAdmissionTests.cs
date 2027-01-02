using System.Reflection;
using System.Reflection.Emit;
using Edgepad.Bluetooth;
using Edgepad.Dispatch;
using Edgepad.Net;
using Edgepad.Trust;
using Xunit;

namespace Edgepad.Tests;

public sealed class RemoteAdmissionTests : IDisposable
{
    private const string PhoneAddress = "link:a0a1a2a3a4a5a6a7a8a9aaabacadaeaf";

    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-remoteadmit-" + Guid.NewGuid().ToString("N"));
    private readonly TrustStore trust;

    public RemoteAdmissionTests() => trust = new TrustStore(Path.Combine(dir, "trusted-phone.txt"));

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Fact]
    public void UntrustedRemotePhoneIsRefused()
    {
        var refusal = SessionHost.RemoteRefusal(isRemote: true, PhoneAddress, trust);

        Assert.NotNull(refusal);
        Assert.Contains("only a trusted phone may connect from away", refusal, StringComparison.Ordinal);
    }

    [Fact]
    public void PlayerTwoOnlyRemotePhoneIsRefused()
    {
        Assert.True(trust.Grant(PhoneAddress, playerTwoOnly: true));

        var refusal = SessionHost.RemoteRefusal(isRemote: true, PhoneAddress, trust);

        Assert.NotNull(refusal);
        Assert.Contains("only a trusted phone may connect from away", refusal, StringComparison.Ordinal);
    }

    [Fact]
    public void TrustedFullControlRemotePhoneAndUntrustedLanAreAllowed()
    {
        Assert.Null(SessionHost.RemoteRefusal(isRemote: false, PhoneAddress, trust));

        Assert.True(trust.Grant(PhoneAddress));
        Assert.Null(SessionHost.RemoteRefusal(isRemote: true, PhoneAddress, trust));
    }

    [Theory]
    [InlineData(true, false, true, false)]
    [InlineData(true, true, false, false)]
    [InlineData(true, true, true, true)]
    [InlineData(true, false, false, true)]
    [InlineData(false, true, true, false)]
    [InlineData(false, false, false, false)]
    public void BulkAndMediaAttachRequiresMatchingRemoteFlag(bool isPrimary, bool liveRemote, bool socketRemote, bool expected) =>
        Assert.Equal(expected, SessionHost.CanAttach(isPrimary, liveRemote, socketRemote));

    [Theory]
    [InlineData(false, false, nameof(LinkKind.Network), false, PhoneAddress, true)]
    [InlineData(true, false, nameof(LinkKind.Network), false, PhoneAddress, false)]
    [InlineData(false, true, nameof(LinkKind.Network), false, PhoneAddress, false)]
    [InlineData(false, false, nameof(LinkKind.Bluetooth), false, PhoneAddress, false)]
    [InlineData(false, false, nameof(LinkKind.Network), true, PhoneAddress, false)]
    [InlineData(false, false, nameof(LinkKind.Network), false, "AA:BB:CC:DD:EE:FF", false)]
    [InlineData(false, false, nameof(LinkKind.Network), false, "link:not-hex", false)]
    public void RemoteJoinRequiresLiveProvedHomeNetworkSession(
        bool guest, bool remote, string linkKind, bool playerTwoOnly, string address, bool expected) =>
        Assert.Equal(expected, Session.CanUseRemoteJoin(guest, remote, Enum.Parse<LinkKind>(linkKind), playerTwoOnly, address));

    [Fact]
    public void ProductionServerAddressStaysUnsetAndMetadataGatesSwitch()
    {
        Assert.Null(RemoteConfig.Server);
        Assert.False(RemoteConfig.IsEnabled(typeof(RemoteAdmissionTests).Assembly));

        var enabled = AssemblyBuilder.DefineDynamicAssembly(new AssemblyName("EdgepadRemoteOnTest"), AssemblyBuilderAccess.Run);
        var ctor = typeof(AssemblyMetadataAttribute).GetConstructor([typeof(string), typeof(string)])!;
        enabled.SetCustomAttribute(new CustomAttributeBuilder(ctor, ["Remote", "1"]));
        Assert.True(RemoteConfig.IsEnabled(enabled));

        var off = AssemblyBuilder.DefineDynamicAssembly(new AssemblyName("EdgepadRemoteOffTest"), AssemblyBuilderAccess.Run);
        off.SetCustomAttribute(new CustomAttributeBuilder(ctor, ["Remote", "0"]));
        Assert.False(RemoteConfig.IsEnabled(off));
    }
}
