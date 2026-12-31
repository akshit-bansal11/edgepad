using Edgepad.Controls;
using Edgepad.Power;
using Edgepad.Protocol;
using Xunit;
using Node = Edgepad.Controls.DeviceBatteries.Node;

namespace Edgepad.Tests;

public class DeviceBatteriesTests
{
    private const string Keyboard = "keyboard";
    private const string Helios = "helios";
    private const string Mouse = "mouse";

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

    [Theory]
    [InlineData(0, false, false)]
    [InlineData(0, true, false)]
    [InlineData(1, true, false)]
    [InlineData(1, false, true)]
    public void OnlyADeviceThatCanTellItsLevelIsAskedItsName(int fields, bool helios, bool asked) =>
        Assert.Equal(asked, DeviceBatteries.AsksName(fields, helios));

    [Theory]
    [InlineData(null, 93, true, 93)]
    [InlineData(93, 89, true, 89)]
    [InlineData(89, 93, true, 89)]
    [InlineData(89, 98, true, 89)]
    [InlineData(89, 99, true, 99)]
    [InlineData(89, 90, false, 90)]
    public void HeliosLevel(int? kept, int read, bool receiver, int expected) =>
        Assert.Equal(expected, DeviceBatteries.HeliosLevel(kept, read, receiver));

    [Fact]
    public async Task TheHeliosLevelDoesNotGoUpAndDownAcrossReadsAndAReconnectUntilItIsOnTheCable()
    {
        using var fake = new Fake();
        foreach (var (read, shown) in new[] { (93, 93), (89, 89), (93, 89) })
        {
            fake.Add(Helios, DeviceBatteries.HidNode(0xA8A5, 0x2255, 0xFF01, 1, "", true, read));
            await fake.PollAfterTenMinutes();
            Assert.Equal(shown, Assert.Single(fake.Append()).Level);
        }

        fake.Here.Clear();
        Assert.Empty(fake.Append());
        fake.Add(Helios, DeviceBatteries.HidNode(0xA8A5, 0x2255, 0xFF01, 1, "", true, 92));
        await fake.PollAfterTenMinutes();
        Assert.Equal(89, Assert.Single(fake.Append()).Level);

        fake.Add("cable", DeviceBatteries.HidNode(0xA8A4, 0x2255, 0xFF01, 1, "", true, 90));
        await fake.PollAfterTenMinutes();
        Assert.Equal(90, Assert.Single(fake.Append()).Level);
    }

    [Fact]
    public async Task CollectionsAndTheHeliosCableAndReceiverAreOneEntryEach()
    {
        using var fake = new Fake();
        fake.Add("a", DeviceBatteries.HidNode(0xA8A4, 0x2255, 1, 6, "Wireless receiver", false, null));
        fake.Add("b", DeviceBatteries.HidNode(0xA8A5, 0x2255, 0xFF01, 1, "", true, 60));
        fake.Add("c", DeviceBatteries.HidNode(0x1111, 0x2222, 0x0C, 1, "", true, 40));
        fake.Add("d", DeviceBatteries.HidNode(0x1111, 0x2222, 1, 6, "Keys", false, null));
        await fake.Poll();

        var list = fake.Append();

        Assert.Equal(2, list.Count);
        Assert.Contains(list, e => e is { Kind: BatteryKind.Keyboard, Name: "Keys", Level: 40 });
        Assert.Contains(list, e => e is { Kind: BatteryKind.Mouse, Name: "Cosmic Byte Helios", Level: 60 });
    }

    [Fact]
    public async Task InAnHourWithFiveReconnectsAKeyboardIsOpenedOnceAndTheHeliosSixTimes()
    {
        using var fake = new Fake();
        fake.Add(Keyboard, new Node(Keyboard, BatteryKind.Keyboard, "", false, null));
        fake.Add(Helios, new Node(Helios, BatteryKind.Mouse, "Cosmic Byte Helios", true, 50));

        for (var minute = 0; minute < 60; minute++)
        {
            if (minute % 10 == 5 && minute < 50)
            {
                fake.Reconnect();
            }

            await fake.Poll();
            fake.Now += 60_000;
        }

        Assert.Equal(1, fake.Opens(Keyboard));
        Assert.Equal(6, fake.Opens(Helios));
    }

    [Fact]
    public async Task ADeviceThatAppearsIsAskedAfterFiveSecondsAndTheOthersAreNot()
    {
        using var fake = new Fake();
        fake.Add(Helios, Level(Helios, 50));
        await fake.Poll();
        var appeared = fake.Now += 60_000;

        fake.Add(Mouse, Level(Mouse, 30));
        await fake.Poll();

        Assert.Equal(1, fake.Opens(Helios));
        Assert.Equal(1, fake.Opens(Mouse));
        Assert.Equal(appeared + 5_000, fake.Now);
    }

    [Fact]
    public async Task AGoneDeviceLeavesOnTheNextCallWithoutARead()
    {
        using var fake = new Fake();
        fake.Add(Mouse, Level(Mouse, 50));
        await fake.Poll();
        Assert.Single(fake.Append());

        fake.Here.Clear();

        Assert.Empty(fake.Append());
        Assert.Equal(1, fake.Opens(Mouse));
    }

    [Fact]
    public async Task ASilentDeviceKeepsItsLevelForOneReadAndReturnsWhenItAnswers()
    {
        using var fake = new Fake();
        fake.Add(Mouse, Level(Mouse, 50));
        await fake.Poll();

        fake.Add(Mouse, Level(Mouse, null));
        await fake.PollAfterTenMinutes();
        Assert.Equal(50, Assert.Single(fake.Append()).Level);

        await fake.PollAfterTenMinutes();
        Assert.Empty(fake.Append());

        fake.Add(Mouse, Level(Mouse, 40));
        await fake.PollAfterTenMinutes();
        Assert.Equal(40, Assert.Single(fake.Append()).Level);
    }

    [Fact]
    public async Task TwoPhonesNeverReadAtOnceAndOneLeavingKeepsWhatWasRead()
    {
        var release = new TaskCompletionSource<Node?>();
        var opens = 0;
        var now = 0L;
        using var batteries = new DeviceBatteries(
            () => [Mouse],
            (_, _) =>
            {
                Interlocked.Increment(ref opens);
                return release.Task;
            },
            (time, _) =>
            {
                now += (long)time.TotalMilliseconds;
                return Task.CompletedTask;
            },
            () => now,
            _ => { });
        using var first = batteries.Join(() => { });
        var second = batteries.Join(() => { });

        batteries.Append([], new HashSet<string>());
        batteries.Append([], new HashSet<string>());
        second.Dispose();
        release.SetResult(Level(Mouse, 50));
        await batteries.Refreshing;

        List<BatteryEntry> list = [];
        batteries.Append(list, new HashSet<string>());
        Assert.Equal(50, Assert.Single(list).Level);
        Assert.Equal(1, opens);
    }

    [Fact]
    public async Task NothingIsReadOnceTheLastPhoneLeaves()
    {
        var opens = 0;
        using var batteries = new DeviceBatteries(
            () => [Mouse],
            (_, _) =>
            {
                opens++;
                return Task.FromResult<Node?>(null);
            },
            (_, token) => Task.Delay(Timeout.Infinite, token),
            () => 0,
            _ => Assert.Fail("a session closing is not an error"));
        var session = batteries.Join(() => { });

        batteries.Append([], new HashSet<string>());
        session.Dispose();
        await batteries.Refreshing;

        Assert.Equal(0, opens);
    }

    [Fact]
    public async Task ADeviceAlreadyListedIsNotRepeated()
    {
        using var fake = new Fake();
        fake.Add(Mouse, Level(Mouse, 50) with { Address = "AABBCCDDEEFF" });
        await fake.Poll();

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

    private static Node Level(string key, int? level) => new(key, BatteryKind.Mouse, "Mouse", true, level);

    /// <summary>The connected devices, what each answers, and how often each was opened.</summary>
    private sealed class Fake : IDisposable
    {
        private readonly Dictionary<string, Node> answers = [];
        private readonly Dictionary<string, int> opens = [];
        private readonly DeviceBatteries batteries;
        private IDisposable session;

        public Fake()
        {
            batteries = new DeviceBatteries(
                () => new HashSet<string>(Here),
                (id, _) =>
                {
                    opens[id] = Opens(id) + 1;
                    return Task.FromResult<Node?>(answers[id]);
                },
                (time, _) =>
                {
                    Now += (long)time.TotalMilliseconds;
                    return Task.CompletedTask;
                },
                () => Now,
                _ => { });
            session = batteries.Join(() => { });
        }

        public HashSet<string> Here { get; } = [];

        public long Now { get; set; }

        public void Add(string id, Node answer)
        {
            answers[id] = answer;
            Here.Add(id);
        }

        public int Opens(string id) => opens.GetValueOrDefault(id);

        public void Dispose()
        {
            session.Dispose();
            batteries.Dispose();
        }

        public void Reconnect()
        {
            session.Dispose();
            session = batteries.Join(() => { });
        }

        public List<BatteryEntry> Append(params string[] listed)
        {
            List<BatteryEntry> list = [];
            batteries.Append(list, new HashSet<string>(listed));
            return list;
        }

        // A call that may start a read, then its end.
        public async Task Poll()
        {
            Append();
            await batteries.Refreshing;
        }

        public Task PollAfterTenMinutes()
        {
            Now += (long)DeviceBatteries.Every.TotalMilliseconds;
            return Poll();
        }
    }
}
