using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

/// <summary>Which card and which way, with stand-ins: CI has no graphics card, so neither way is run here.</summary>
public sealed class ScreenPathTests
{
    [Fact]
    public void TheCardThatDrivesTheMonitorIsChosen()
    {
        IReadOnlyList<IReadOnlyList<nint>> cards = [[11, 12], [], [21]];

        Assert.Equal(2, GraphicsCard.Driving(cards, 21));
        Assert.Equal(0, GraphicsCard.Driving(cards, 12));
        Assert.Equal(-1, GraphicsCard.Driving(cards, 99));
    }

    [Fact]
    public void TheCardsWayIsUsedWhenItStarts()
    {
        var card = new Fake(120);
        using var path = FallbackPath.Start(() => card, () => throw new InvalidOperationException("not asked"));

        Assert.True(path!.OnCard);
        Assert.Equal(120, path.MaxFps);
    }

    [Fact]
    public void ACardThatDoesNotStartLeavesTheProcessor()
    {
        using var missing = FallbackPath.Start(() => null, () => new Fake(30));
        using var failing = FallbackPath.Start(() => throw new InvalidOperationException("no device"), () => new Fake(30));

        Assert.False(missing!.OnCard);
        Assert.False(failing!.OnCard);
        Assert.Equal(30, failing.MaxFps);
        Assert.Null(FallbackPath.Start(() => null, () => null));
    }

    [Fact]
    public void ACardThatFailsInTheMiddleIsFreedAndTheViewGoesOn()
    {
        var card = new Fake(120);
        var plain = new Fake(30);
        using var path = FallbackPath.Start(() => card, () => plain);

        card.Broken = true;
        Assert.Null(path!.Encode(0, keyframe: false));

        Assert.True(card.Disposed);
        Assert.False(path.OnCard);
        Assert.Equal(30, path.MaxFps);
        Assert.NotNull(path.Encode(1, keyframe: true));
    }

    [Fact]
    public void ACardWithNoEncoderFallsBackAndAProcessorWithNoneSaysSo()
    {
        var card = new Fake(120) { NoEncoder = true };
        using var path = FallbackPath.Start(() => card, () => new Fake(30) { NoEncoder = true });

        Assert.True(path!.Open(1280, 720, 120, 6_000_000));
        Assert.True(card.Disposed);
        Assert.False(path.Open(1280, 720, 30, 6_000_000));
    }

    [Fact]
    public void AStartThatNeverCameBackKeepsTheCardOffUntilAVersionChanges()
    {
        var file = Path.Combine(Path.GetTempPath(), $"edgepad-{Guid.NewGuid():N}.mark");
        var now = 0L;
        GraphicsTrial Trial(string versions) => new(file, () => versions, () => now);

        // The app ends inside the path: nothing takes the mark away.
        Assert.True(Trial("1").Begin(out _));
        using (var after = FallbackPath.Start(() => new Fake(120), () => new Fake(30), Trial("1")))
        {
            Assert.False(after!.OnCard);
        }

        Assert.True(File.Exists(file));

        // Another version tries again, and a few seconds of pictures take the mark away.
        using (var path = FallbackPath.Start(() => new Fake(120), () => new Fake(30), Trial("2")))
        {
            Assert.True(path!.OnCard);
            path.Encode(0, keyframe: true);
            now = 4999;
            path.Poll();
            Assert.True(File.Exists(file));
            now = 5000;
            path.Poll();
            Assert.False(File.Exists(file));
        }

        // An end in order takes it away at once.
        using (FallbackPath.Start(() => new Fake(120), () => new Fake(30), Trial("2")))
        {
            Assert.True(File.Exists(file));
        }

        Assert.False(File.Exists(file));
    }

    [Fact]
    public void ThePhonesPictureKeepsOffACardThatNeverCameBack()
    {
        var file = Path.Combine(Path.GetTempPath(), $"edgepad-{Guid.NewGuid():N}.mark");
        GraphicsTrial Trial() => new(file, () => "1", () => 0);
        Assert.True(Trial().Begin(out _));

        var asked = false;
        using var chain = new ViewChain(
            () =>
            {
                asked = true;
                return null;
            },
            () => null,
            () => { },
            Trial());

        Assert.Throws<NotSupportedException>(() => chain.Show([0, 0, 1, 0x65], 0));
        Assert.False(asked);
        File.Delete(file);
    }

    private sealed class Fake(int maxFps) : IPicturePath
    {
        public bool Broken { get; set; }

        public bool NoEncoder { get; init; }

        public bool Disposed { get; private set; }

        public int MaxFps => maxFps;

        public bool Ready => true;

        public (int W, int H) Source => (1280, 720);

        public double ConvertMs => 0;

        public bool Poll() => true;

        public bool Take() => true;

        public bool Open(int width, int height, int fps, int bitrate) => !NoEncoder;

        public byte[]? Encode(long time100ns, bool keyframe) => Broken ? throw new InvalidOperationException("device removed") : [1];

        public byte[]? Collect() => null;

        public void SetBitrate(int bitsPerSecond)
        {
        }

        public void Dispose() => Disposed = true;
    }
}
