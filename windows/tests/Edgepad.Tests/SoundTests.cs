using Edgepad.Controls;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

/// <summary>Sound both ways without an audio device: what is queued, what plays, and what is muted.</summary>
public sealed class SoundTests : IDisposable
{
    private readonly string marker = Path.Combine(Path.GetTempPath(), "edgepad-tests-" + Guid.NewGuid().ToString("N"), "muted.txt");

    private static byte[] Filled(int length, byte value)
    {
        var bytes = new byte[length];
        Array.Fill(bytes, value);
        return bytes;
    }

    [Fact]
    public void TheBacklogDropsItsOldest()
    {
        var backlog = new AudioBacklog();
        for (var i = 0; i < 30; i++)
        {
            backlog.Add(Filled(Pcm.Piece, (byte)i), () => true);
        }

        var waiting = backlog.Take();

        Assert.Equal(AudioBacklog.Limit / Pcm.Piece, waiting.Length);
        Assert.Equal(10, waiting[0].Record[0]);
        Assert.Equal(29, waiting[^1].Record[0]);
        Assert.Empty(backlog.Take());
    }

    [Fact]
    public void PlayingWaitsForTheTargetAndRefillsAfterRunningDry()
    {
        var buffer = new JitterBuffer();
        var heard = new byte[JitterBuffer.Target];

        buffer.Add(Filled(Pcm.Piece, 1));
        buffer.Read(heard);
        Assert.All(heard, b => Assert.Equal(0, b));
        Assert.Equal(Pcm.Piece, buffer.Queued);

        buffer.Add(Filled(JitterBuffer.Target - Pcm.Piece, 1));
        buffer.Read(heard);
        Assert.All(heard, b => Assert.Equal(1, b));

        // Dry: the next piece alone does not start it again.
        buffer.Read(heard);
        buffer.Add(Filled(Pcm.Piece, 2));
        buffer.Read(heard);
        Assert.All(heard, b => Assert.Equal(0, b));
    }

    [Fact]
    public void TooMuchQueuedDropsToTheTarget()
    {
        var buffer = new JitterBuffer();
        for (var i = 1; i <= 21; i++)
        {
            buffer.Add(Filled(Pcm.Piece, (byte)i));
        }

        Assert.Equal(JitterBuffer.Target, buffer.Queued);
        var heard = new byte[JitterBuffer.Target];
        buffer.Read(heard);
        Assert.Equal(16, heard[0]);
        Assert.Equal(21, heard[^1]);
    }

    [Fact]
    public void TheSpeakersAreQuietOnlyWhileHeld()
    {
        var outputs = new Speakers();
        var quiet = new LaptopQuiet(outputs, marker);

        quiet.Hold();
        quiet.Hold();
        quiet.LetGo();
        Assert.True(outputs.State["a"]);
        Assert.Equal("a", File.ReadAllText(marker));

        quiet.LetGo();
        Assert.False(outputs.State["a"]);
        Assert.False(File.Exists(marker));
    }

    [Fact]
    public void SpeakersMutedBeforeStayMuted()
    {
        var outputs = new Speakers();
        outputs.State["a"] = true;
        var quiet = new LaptopQuiet(outputs, marker);

        quiet.Hold();
        quiet.LetGo();

        Assert.True(outputs.State["a"]);
    }

    [Fact]
    public void AHandsChangeIsLeftAlone()
    {
        var outputs = new Speakers();
        var quiet = new LaptopQuiet(outputs, marker);
        quiet.Hold();

        outputs.ByHand("a", muted: false);
        outputs.ByHand("a", muted: true);
        quiet.Follow();
        quiet.LetGo();

        Assert.True(outputs.State["a"]);
        Assert.False(File.Exists(marker));
    }

    [Fact]
    public void AnotherOutputIsMutedAndTheOldOneRestored()
    {
        var outputs = new Speakers();
        var quiet = new LaptopQuiet(outputs, marker);
        quiet.Hold();

        outputs.Default = "b";
        quiet.Follow();

        Assert.False(outputs.State["a"]);
        Assert.True(outputs.State["b"]);
        quiet.End();
        Assert.False(outputs.State["b"]);
    }

    [Fact]
    public void TheNextStartUndoesWhatACrashLeft()
    {
        var outputs = new Speakers();
        new LaptopQuiet(outputs, marker).Hold();

        new LaptopQuiet(outputs, marker).Recover();

        Assert.False(outputs.State["a"]);
        Assert.False(File.Exists(marker));
    }

    public void Dispose()
    {
        if (Path.GetDirectoryName(marker) is { } folder && Directory.Exists(folder))
        {
            Directory.Delete(folder, recursive: true);
        }
    }

    private sealed class Speakers : IOutputMute
    {
        private Action? unmutedSeen;
        private string? watched;

        public Dictionary<string, bool> State { get; } = new() { ["a"] = false, ["b"] = false };

        public string Default { get; set; } = "a";

        public string? DefaultId() => Default;

        public bool? Muted(string id) => State.TryGetValue(id, out var muted) ? muted : null;

        public bool SetMute(string id, bool muted)
        {
            State[id] = muted;
            return true;
        }

        public IDisposable? WatchUnmute(string id, Action unmuted)
        {
            (watched, unmutedSeen) = (id, unmuted);
            return null;
        }

        public void ByHand(string id, bool muted)
        {
            State[id] = muted;
            if (!muted && id == watched)
            {
                unmutedSeen?.Invoke();
            }
        }
    }
}
