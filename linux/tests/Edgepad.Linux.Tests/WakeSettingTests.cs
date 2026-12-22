using Edgepad.Platform;
using Xunit;

namespace Edgepad.Tests;

public sealed class WakeSettingTests
{
    private const string Ethtool = """
        Settings for enp3s0:
            Supported ports: [ TP MII ]
            Speed: 1000Mb/s
            Supports Wake-on: pumbg
            Wake-on: {0}
            Link detected: yes
        """;

    [Theory]
    [InlineData("g", true)]
    [InlineData("pumbg", true)]
    [InlineData("d", false)]
    [InlineData("pumb", false)]
    public void ReadsWakeOnMagicPacketFromEthtool(string wakeOn, bool on) =>
        Assert.Equal(on, WakeSetting.MagicPacketOn(Ethtool.Replace("{0}", wakeOn, StringComparison.Ordinal)));

    [Fact]
    public void UnknownWithoutAWakeOnLine() =>
        Assert.Null(WakeSetting.MagicPacketOn("Settings for wlp2s0:\n\tCannot get wake-on-lan settings: Operation not permitted\n"));

    [Fact]
    public void TheCommandNamesTheAdapter() =>
        Assert.Equal("sudo ethtool -s enp3s0 wol g", WakeSetting.Command("enp3s0"));

    [Fact]
    public void OffWhenUnsetAndRemembersAFlip()
    {
        var path = Path.Combine(Path.GetTempPath(), $"edgepad-wake-{Guid.NewGuid():N}.txt");
        try
        {
            var setting = new WakeSetting(path);
            Assert.False(setting.Enabled);
            Assert.True(setting.Flip());
            Assert.True(new WakeSetting(path).Enabled);
        }
        finally
        {
            File.Delete(path);
        }
    }
}
