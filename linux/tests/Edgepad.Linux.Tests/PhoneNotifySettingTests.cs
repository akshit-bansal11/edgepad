using Edgepad.Platform;
using Xunit;

namespace Edgepad.Tests;

public sealed class PhoneNotifySettingTests
{
    [Fact]
    public void ANeverWrittenSettingIsOff()
    {
        var path = Path.Combine(Path.GetTempPath(), $"edgepad-{Guid.NewGuid():N}", "phonenotify.txt");
        Assert.False(new PhoneNotifySetting(path).Enabled);
    }

    [Fact]
    public void FlipIsRememberedAndTold()
    {
        var folder = Path.Combine(Path.GetTempPath(), $"edgepad-{Guid.NewGuid():N}");
        var path = Path.Combine(folder, "phonenotify.txt");
        var told = 0;
        void Count() => told++;
        PhoneNotifySetting.Changed += Count;
        try
        {
            var setting = new PhoneNotifySetting(path);
            Assert.True(setting.Flip());
            Assert.True(setting.Enabled);
            Assert.True(new PhoneNotifySetting(path).Enabled);
            Assert.True(setting.Flip());
            Assert.False(new PhoneNotifySetting(path).Enabled);
            Assert.Equal(2, told);
        }
        finally
        {
            PhoneNotifySetting.Changed -= Count;
            Directory.Delete(folder, recursive: true);
        }
    }
}
