using System.Security.Cryptography;
using Edgepad.Net;
using Xunit;

namespace Edgepad.Tests;

/// <summary>
/// The C# face of native/shim, two peers in one process. native.yml builds the library and sets EDGEPAD_RTC_TESTS;
/// there a missing library fails these. Elsewhere they are skipped.
/// </summary>
public sealed class RtcTests
{
    private static readonly TimeSpan Patience = TimeSpan.FromSeconds(30);
    private static readonly byte[] Three = [1, 2, 3];

    private static void NeedsTheLibrary() =>
        Assert.SkipUnless(Environment.GetEnvironmentVariable("EDGEPAD_RTC_TESTS") == "1", "The native library is not built here");

    [Fact]
    public async Task BytesCrossBothWaysAndDisposingEndsAWaitingRead()
    {
        NeedsTheLibrary();
        var token = TestContext.Current.CancellationToken;
        using var phone = new RtcPeer();
        using var laptop = new RtcPeer();
        using var sent = phone.Open("main");
        laptop.Answers(phone);
        using var got = laptop.AcceptChannel(Patience);
        Assert.NotNull(got);
        Assert.Equal("main", got.Label);
        Assert.True(sent.WaitOpen(Patience));

        // Under the 8 MiB a channel holds unread, so a slow reader cannot close it.
        var data = RandomNumberGenerator.GetBytes(5 * 1024 * 1024);
        foreach (var (from, to) in new[] { (sent, got), (got, sent) })
        {
            var writing = Task.Run(() => from.Write(data, 0, data.Length), token);
            to.ReadTimeout = (int)Patience.TotalMilliseconds;
            var back = new byte[data.Length];
            to.ReadExactly(back);
            await writing;
            Assert.Equal(data, back);
        }

        got.ReadTimeout = Timeout.Infinite;
        var waiting = Task.Run(() => Reads(got), token);
        await Task.Delay(200, token);
        got.Dispose();

        Assert.Same(waiting, await Task.WhenAny(waiting, Task.Delay(TimeSpan.FromSeconds(5), token)));
    }

    [Fact]
    public void AnUnorderedChannelDeliversAndABadPeerThrows()
    {
        NeedsTheLibrary();
        using var phone = new RtcPeer();
        using var laptop = new RtcPeer();
        using var sent = phone.Open("video", 200);
        laptop.Answers(phone);
        using var got = laptop.AcceptChannel(Patience);
        Assert.NotNull(got);
        Assert.True(sent.WaitOpen(Patience));

        sent.Write(Three, 0, Three.Length);
        got.ReadTimeout = (int)Patience.TotalMilliseconds;
        var back = new byte[3];
        got.ReadExactly(back);

        Assert.Equal(Three, back);
        Assert.Throws<IOException>(() => new RtcPeer("turn:example.com:3478"));
        var gone = new RtcPeer();
        gone.Dispose();
        Assert.Throws<IOException>(() => gone.Open("main"));
    }

    // 0 bytes once the channel closed, or the exception a disposed channel gives: either ends the wait.
    private static void Reads(RtcChannel channel)
    {
        try
        {
            _ = channel.ReadByte();
        }
        catch (ObjectDisposedException)
        {
        }
    }
}

internal static class RtcExchange
{
    /// <summary>Offer, answer and accept, as the two apps pass them through the server.</summary>
    public static void Answers(this RtcPeer laptop, RtcPeer phone)
    {
        var patience = TimeSpan.FromSeconds(30);
        phone.AcceptAnswer(laptop.Answer(phone.Offer(patience), patience));
    }
}
