using System.Text;
using Edgepad.Notify;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// The two notification switches and what the laptop-to-phone side lets through. The Windows listener itself and the
/// phone's card need a desktop and a phone, so they are checked by hand (device test DT2), not here.
/// </summary>
public sealed class NotifyTests : IDisposable
{
    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly List<(string Label, byte[] Data)> sent = [];
    private bool switchOn = true;
    private long time = 1_000_000;

    [Fact]
    public void BothSwitchesAreOffUntilTurnedOn()
    {
        Assert.False(PhoneNotifySetting.In(dir).Enabled);
        Assert.False(LaptopNotifySetting.In(dir).Enabled);
    }

    [Fact]
    public void EachSwitchIsRememberedInItsOwnFile()
    {
        Assert.True(PhoneNotifySetting.In(dir).Set(true));

        Assert.True(PhoneNotifySetting.In(dir).Enabled);
        Assert.False(LaptopNotifySetting.In(dir).Enabled);

        Assert.True(LaptopNotifySetting.In(dir).Set(true));
        Assert.True(PhoneNotifySetting.In(dir).Set(false));

        Assert.False(PhoneNotifySetting.In(dir).Enabled);
        Assert.True(LaptopNotifySetting.In(dir).Enabled);
    }

    [Fact]
    public void NothingIsSentBeforeThePhoneAsks()
    {
        using var monitor = NewMonitor();

        monitor.Deliver("Mail", "Hello", "Body");

        Assert.Empty(sent);
    }

    [Fact]
    public void ANotificationGoesOutEncodedOnceThePhoneAsks()
    {
        using var monitor = NewMonitor();
        monitor.Deliver("Mail", "Hello", "Body");
        Assert.Empty(sent);

        // SET NOTIFY 1 starts the poll; Windows refusing it on a test machine does not matter to Deliver.
        monitor.SetPhone(true);
        monitor.Deliver("Mail", "Hello", "Body");

        var (label, data) = Assert.Single(sent);
        Assert.Equal("1", label);
        Assert.Equal("Mail\nHello\nBody", Encoding.UTF8.GetString(data));
    }

    [Fact]
    public void TheSwitchTurnedOffStopsItAtOnce()
    {
        using var monitor = NewMonitor();
        monitor.SetPhone(true);
        switchOn = false;

        monitor.Deliver("Mail", "Hello", "Body");

        Assert.Empty(sent);
    }

    [Fact]
    public void AnEmptyNotificationAndARepeatAreDropped()
    {
        using var monitor = NewMonitor();
        monitor.SetPhone(true);

        monitor.Deliver("Mail", "", " ");
        monitor.Deliver("Mail", "Hello", "Body");
        time += 1000;
        monitor.Deliver("Mail", "Hello", "Body");

        Assert.Single(sent);
    }

    [Fact]
    public void ThePhoneTurningItOffAndTheSessionEndingStopIt()
    {
        var monitor = NewMonitor();
        monitor.SetPhone(true);
        monitor.SetPhone(false);
        monitor.Deliver("Mail", "One", "Body");

        monitor.SetPhone(true);
        monitor.Dispose();
        monitor.Deliver("Mail", "Two", "Body");

        Assert.Empty(sent);
    }

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    private WindowsNotificationMonitor NewMonitor() => new((label, data) => sent.Add((label, data)), () => switchOn, () => time);
}
