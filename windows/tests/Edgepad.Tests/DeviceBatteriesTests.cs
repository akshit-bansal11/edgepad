using Edgepad.Controls;
using Edgepad.Power;
using Edgepad.Protocol;
using Xunit;
using Device = Edgepad.Controls.DeviceBatteries.Device;
using HidNode = Edgepad.Controls.DeviceBatteries.HidNode;

namespace Edgepad.Tests;

public class DeviceBatteriesTests
{
    [Theory]
    [InlineData(0x06, 128u, 0, 255, 50)]
    [InlineData(0x06, 100u, 0, 100, 100)]
    [InlineData(0x06, 0u, 0, 4, 0)]
    [InlineData(0x06, 9u, 0, 4, null)]
    [InlineData(0x85, 73u, 0, 255, 73)]
    [InlineData(0x85, 180u, 0, 255, null)]
    public void ToPercent(int page, uint raw, int min, int max, int? expected) =>
        Assert.Equal(expected, DeviceBatteries.ToPercent((ushort)page, raw, min, max));

    [Theory]
    [InlineData(10, 0xAA, 73, true, 73)]
    [InlineData(10, 0xAB, 73, false, null)]
    [InlineData(10, 0xAA, 101, true, null)]
    [InlineData(9, 0xAA, 0, false, null)]
    public void HeliosReply(int length, int header, int level, bool isReply, int? expected)
    {
        var reply = new byte[length];
        reply[1] = (byte)header;
        reply[2] = 0x30;
        if (length > 9)
        {
            reply[9] = (byte)level;
        }

        Assert.Equal(isReply, DeviceBatteries.TryHeliosReply(reply, out var percent));
        Assert.Equal(expected, percent);
    }

    [Fact]
    public void CollectionsAndTheHeliosCableAndReceiverAreOneEntryEach()
    {
        var found = DeviceBatteries.Group(
        [
            new HidNode("a", 0xA8A4, 0x2255, 1, 6, "Wireless receiver", null),
            new HidNode("b", 0xA8A5, 0x2255, 0xFF01, 1, "", 60),
            new HidNode("c", 0x1111, 0x2222, 0x0C, 1, "", 40),
            new HidNode("d", 0x1111, 0x2222, 1, 6, "Keys", null),
        ]);

        Assert.Equal(2, found.Count);
        Assert.Equal((BatteryKind.Mouse, "Cosmic Byte Helios", (int?)60), (found[0].Kind, found[0].Name, found[0].Level));
        Assert.Equal(["a", "b"], found[0].Ids);
        Assert.Equal((BatteryKind.Keyboard, "Keys", (int?)40), (found[1].Kind, found[1].Name, found[1].Level));
    }

    [Fact]
    public async Task AGoneDeviceLeavesOnTheNextCallWithoutARead()
    {
        using var fake = new Fake();
        await fake.Read();
        Assert.Single(fake.Append());

        fake.Here.Clear();

        Assert.Empty(fake.Append());
        Assert.Equal(1, fake.Scans);
    }

    [Fact]
    public async Task ANewDeviceStartsAReadAtOnce()
    {
        using var fake = new Fake();
        await fake.Read();
        fake.Append();
        Assert.Equal(1, fake.Scans);

        fake.Here.Add("new");
        await fake.Read();

        Assert.Equal(2, fake.Scans);
    }

    [Fact]
    public async Task ASilentDeviceKeepsItsLevelForThreeReadsAndReturnsWhenItAnswers()
    {
        using var fake = new Fake();
        await fake.Read();
        fake.Level = null;

        for (var missed = 1; missed < 3; missed++)
        {
            fake.Now += (long)DeviceBatteries.Every.TotalMilliseconds;
            await fake.Read();
            Assert.Equal(50, Assert.Single(fake.Append()).Level);
        }

        fake.Now += (long)DeviceBatteries.Every.TotalMilliseconds;
        await fake.Read();
        Assert.Empty(fake.Append());

        fake.Level = 40;
        fake.Now += (long)DeviceBatteries.Every.TotalMilliseconds;
        await fake.Read();
        Assert.Equal(40, Assert.Single(fake.Append()).Level);
    }

    [Fact]
    public async Task OnlyOneReadRunsAtATime()
    {
        var release = new TaskCompletionSource<List<Device>>();
        var scans = 0;
        var now = 0L;
        using var batteries = new DeviceBatteries(
            () => ["a"],
            _ =>
            {
                Interlocked.Increment(ref scans);
                return release.Task;
            },
            () => now,
            () => { },
            _ => { });

        batteries.Append([], new HashSet<string>());
        now += (long)DeviceBatteries.Every.TotalMilliseconds;
        batteries.Append([], new HashSet<string>());
        release.SetResult([]);
        await batteries.Refreshing;

        Assert.Equal(1, scans);
    }

    [Fact]
    public async Task ADeviceAlreadyListedIsNotRepeated()
    {
        using var fake = new Fake();
        await fake.Read();

        Assert.Empty(fake.Append("AABBCCDDEEFF"));
    }

    [Theory]
    [InlineData(true, 4u, true)]
    [InlineData(true, 0u, false)]
    [InlineData(false, 4u, false)]
    public void ARequestThatMovedNothingIsNoAnswer(bool completed, uint moved, bool expected) =>
        Assert.Equal(expected, DeviceBatteries.Answered(completed, moved));

    [Fact]
    public async Task AResultThatArrivesTooLateIsReleased()
    {
        var pending = new TaskCompletionSource<int>();
        var released = new TaskCompletionSource<int>();
        using var limit = new CancellationTokenSource();
        var bounded = DeviceBatteries.Bounded(pending.Task, released.SetResult, limit.Token);

        await limit.CancelAsync();
        await Assert.ThrowsAnyAsync<OperationCanceledException>(() => bounded);
        pending.SetResult(7);

        Assert.Equal(7, await released.Task.WaitAsync(TimeSpan.FromSeconds(5), TestContext.Current.CancellationToken));
    }

    [Fact]
    public async Task AReadEndedByTheSessionClosingIsNotLogged()
    {
        var pending = new TaskCompletionSource<List<Device>>();
        List<string> logged = [];
        using var batteries = new DeviceBatteries(() => ["a"], _ => pending.Task, () => 0, () => { }, logged.Add);

        batteries.Append([], new HashSet<string>());
        batteries.Dispose();
        pending.SetCanceled(TestContext.Current.CancellationToken);
        await batteries.Refreshing;

        Assert.Empty(logged);
    }

    /// <summary>One connected device whose answer and whose presence the test sets.</summary>
    private sealed class Fake : IDisposable
    {
        private readonly DeviceBatteries batteries;

        public Fake() => batteries = new DeviceBatteries(
            () => new HashSet<string>(Here),
            _ =>
            {
                Scans++;
                return Task.FromResult<List<Device>>(
                    [new Device("key", ["a"], "AABBCCDDEEFF", BatteryKind.Mouse, "Mouse", Level)]);
            },
            () => Now,
            () => { },
            _ => { });

        public void Dispose() => batteries.Dispose();

        public HashSet<string> Here { get; } = ["a"];

        public int? Level { get; set; } = 50;

        public long Now { get; set; }

        public int Scans { get; private set; }

        public List<BatteryEntry> Append(params string[] listed)
        {
            List<BatteryEntry> entries = [];
            batteries.Append(entries, new HashSet<string>(listed));
            return entries;
        }

        // A call that may start a read, then its end.
        public async Task Read()
        {
            Append();
            await batteries.Refreshing;
        }
    }
}
