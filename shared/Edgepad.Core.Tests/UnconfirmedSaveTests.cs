using System.Security.Cryptography;
using Edgepad.Net;
using Edgepad.Protocol;
using Edgepad.Transfer;
using Xunit;

namespace Edgepad.Tests;

/// <summary>A file sent again after its SAVED was lost with the link is not saved a second time, and only then.</summary>
public sealed class UnconfirmedSaveTests : IDisposable
{
    private readonly string dir = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"));
    private readonly UnconfirmedSaves saves = new();
    private readonly List<string> arrived = [];
    private DateTimeOffset clockAt = DateTimeOffset.UtcNow;

    private string Destination => Path.Combine(dir, "Downloads");

    public void Dispose()
    {
        if (Directory.Exists(dir))
        {
            Directory.Delete(dir, recursive: true);
        }
    }

    [Fact]
    public void ARetryAfterALostSavedKeepsOneCopy()
    {
        var path = Source(RandomNumberGenerator.GetBytes(3000));
        Send(path, loseSaved: true);

        var code = Send(path);

        Assert.Equal(XferCode.Saved, code);
        Assert.Equal(["a.bin"], Names());
        Assert.Equal(2, arrived.Count);
    }

    [Fact]
    public void ASavedFileDeletedSinceIsReceivedAgain()
    {
        var data = RandomNumberGenerator.GetBytes(3000);
        var path = Source(data);
        Send(path, loseSaved: true);
        File.Delete(Saved("a.bin"));

        var code = Send(path);

        Assert.Equal(XferCode.Saved, code);
        Assert.Equal(data, File.ReadAllBytes(Saved("a.bin")));
    }

    [Fact]
    public void ASavedFileMovedSinceIsReceivedAgain()
    {
        var data = RandomNumberGenerator.GetBytes(3000);
        var path = Source(data);
        Send(path, loseSaved: true);
        File.Move(Saved("a.bin"), Saved("kept.bin"));

        Send(path);

        Assert.Equal(data, File.ReadAllBytes(Saved("a.bin")));
        Assert.Equal(data, File.ReadAllBytes(Saved("kept.bin")));
    }

    [Fact]
    public void ASavedFileChangedSinceIsLeftAloneAndTheFileReceivedBesideIt()
    {
        var data = RandomNumberGenerator.GetBytes(3000);
        var path = Source(data);
        Send(path, loseSaved: true);
        File.WriteAllBytes(Saved("a.bin"), new byte[5]);

        Send(path);

        Assert.Equal(new byte[5], File.ReadAllBytes(Saved("a.bin")));
        Assert.Equal(data, File.ReadAllBytes(Saved("a (1).bin")));
    }

    // Changed with the length and the time as they were: only the digest at END can tell.
    [Fact]
    public void ADifferentFileOfTheSameNameAndSizeIsReceivedWhole()
    {
        var first = RandomNumberGenerator.GetBytes(3000);
        var second = RandomNumberGenerator.GetBytes(3000);
        Send(Source(first), loseSaved: true);

        var code = Send(Source(second));

        Assert.Equal(XferCode.Saved, code);
        Assert.Equal(first, File.ReadAllBytes(Saved("a.bin")));
        Assert.Equal(second, File.ReadAllBytes(Saved("a (1).bin")));
    }

    [Fact]
    public void ASecondSendAfterAConfirmedSaveMakesASecondCopy()
    {
        var path = Source(RandomNumberGenerator.GetBytes(3000));
        Send(path, heardLater: true);

        Send(path);

        Assert.Equal(["a (1).bin", "a.bin"], Names());
    }

    [Fact]
    public void WhatArrivesRightAfterSavedConfirmsNothing()
    {
        var path = Source(RandomNumberGenerator.GetBytes(3000));
        using var receiver = Receiver("phone", _ => { });
        Deliver(receiver, path);
        receiver.Heard();

        Send(path);

        Assert.Equal(["a.bin"], Names());
    }

    [Fact]
    public void AnotherPeerSendingTheSameFileGetsItsOwnCopy()
    {
        var path = Source(RandomNumberGenerator.GetBytes(3000));
        Send(path, loseSaved: true);

        Send(path, peer: "tablet");

        Assert.Equal(["a (1).bin", "a.bin"], Names());
    }

    [Fact]
    public void ASaveOlderThanTheExpiryIsForgotten()
    {
        var path = Source(RandomNumberGenerator.GetBytes(3000));
        Send(path, loseSaved: true);
        clockAt += UnconfirmedSaves.Expiry + TimeSpan.FromSeconds(1);

        Send(path);

        Assert.Equal(["a (1).bin", "a.bin"], Names());
    }

    private string Saved(string name) => Path.Combine(Destination, name);

    private string[] Names() => [.. Directory.GetFiles(Destination).Select(f => Path.GetFileName(f)).Order(StringComparer.Ordinal)];

    private string Source(byte[] data)
    {
        var path = Path.Combine(dir, Guid.NewGuid().ToString("N"), "a.bin");
        Directory.CreateDirectory(Path.GetDirectoryName(path)!);
        File.WriteAllBytes(path, data);
        return path;
    }

    private TransferReceiver Receiver(string peer, Action<XferStatus> reply) =>
        new(Destination, Path.Combine(dir, "partial", peer), reply, arrived.Add, now: () => clockAt, peer: peer, unconfirmed: saves);

    // BEGIN, one chunk and END straight into the receiver, as a sender would put them.
    private static void Deliver(TransferReceiver receiver, string path)
    {
        var data = File.ReadAllBytes(path);
        receiver.Take(new XferBegin(1, (ulong)data.Length, "a.bin"));
        receiver.Take(new XferChunk(1, 0, data));
        receiver.Take(new XferEnd(1, SHA256.HashData(data)));
    }

    // One link: a receiver and a sender of its own. `loseSaved` ends the link in place of delivering SAVED.
    private XferCode Send(string path, bool loseSaved = false, bool heardLater = false, string peer = "phone")
    {
        using var ended = new CancellationTokenSource();
        TransferSender? sender = null;
        using var receiver = Receiver(peer, status =>
        {
            if (loseSaved && status.Status == (byte)XferCode.Saved)
            {
                ended.Cancel();
            }
            else
            {
                sender!.Take(status);
            }
        });
        sender = new TransferSender(f => receiver.Deliver(f), LinkKind.Network, () => 0, ended.Token, TimeSpan.FromSeconds(5), pause: _ => true);
        var code = sender.Send(path, 1);
        if (heardLater)
        {
            clockAt += UnconfirmedSaves.Grace;
            receiver.Heard();
        }

        return code;
    }
}
