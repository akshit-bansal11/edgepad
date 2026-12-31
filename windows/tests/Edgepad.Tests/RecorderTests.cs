using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class RecorderTests : IDisposable
{
    private static readonly byte[] Key = [0, 0, 0, 1, 0x67, 0x42, 0, 0, 0, 1, 0x68, 0xCE, 0, 0, 0, 1, 0x65, 0x88];
    private static readonly byte[] Delta = [0, 0, 0, 1, 0x41, 0x9A];

    private readonly string folder = Directory.CreateTempSubdirectory("edgepad-recorder").FullName;
    private readonly Fake movie = new();
    private long free = long.MaxValue;
    private long time;

    public void Dispose() => Directory.Delete(folder, recursive: true);

    [Fact]
    public void ItStartsAtAKeyframeAndKeepsEachUnitsTime()
    {
        using var recorder = New();

        Assert.True(recorder.Add(Delta, 320, 240));
        Assert.Equal(RecorderState.Waiting, recorder.State);
        time = 100;
        Assert.True(recorder.Add(Key, 320, 240));
        Assert.Equal(RecorderState.Recording, recorder.State);
        time = 400_100;
        recorder.Add(Delta, 320, 240);
        recorder.Dispose();

        Assert.Equal(RecorderState.Ended, recorder.State);
        Assert.Equal([(0L, 400_000L, true), (400_000L, 333_333L, false)], movie.Written);
        Assert.True(movie.Finished);
        Assert.True(recorder.Kept);
    }

    [Fact]
    public void AChangedSizeEndsItAndKeepsIt()
    {
        using var recorder = New();
        recorder.Add(Key, 320, 240);

        Assert.False(recorder.Add(Key, 240, 320));
        Assert.True(movie.Finished);
        Assert.True(recorder.Kept);
    }

    [Fact]
    public void ANearlyFullDiskEndsIt()
    {
        using var recorder = New();
        recorder.Add(Key, 320, 240);
        free = Recorder.LeastFree - 1;
        time = 20_000_000;

        Assert.False(recorder.Add(Delta, 320, 240));
        Assert.True(movie.Finished);
    }

    [Fact]
    public void AFailedWriteEndsItAndAnEmptyFileIsRemoved()
    {
        var path = Path.Combine(folder, "empty.mp4");
        movie.Fails = true;
        using var recorder = New(path);
        recorder.Add(Key, 320, 240);
        time = 1;

        Assert.False(recorder.Add(Delta, 320, 240));
        Assert.Equal(RecorderState.Ended, recorder.State);
        Assert.False(recorder.Kept);
        Assert.False(File.Exists(path));
    }

    [Fact]
    public void AFileThatCannotBeCompletedIsNotKept()
    {
        var path = Path.Combine(folder, "unfinished.mp4");
        movie.FinishFails = true;
        using var recorder = New(path);
        recorder.Add(Key, 320, 240);
        time = 400_000;
        recorder.Add(Delta, 320, 240);

        recorder.Dispose();

        Assert.False(recorder.Kept);
        Assert.False(File.Exists(path));
    }

    [Fact]
    public void NamesCarryDateAndTimeAndNeverOverwrite()
    {
        var at = new DateTime(2026, 12, 30, 9, 5, 3, DateTimeKind.Local);
        var first = Path.Combine(folder, "Edgepad 2026-12-30 09-05-03.png");

        Assert.Equal(first, SaveNames.Next(folder, ".png", at, _ => false));
        Assert.Equal(Path.Combine(folder, "Edgepad 2026-12-30 09-05-03 (3).png"), SaveNames.Next(folder, ".png", at, path => path == first || path.EndsWith("(2).png", StringComparison.Ordinal)));
    }

    [Fact]
    public void TheSinkWriterMakesAnMp4OfTheEncodersH264()
    {
        using var encoder = H264Encoder.TryCreate(320, 240, 30, 1_000_000, software: true);
        Assert.SkipWhen(encoder is null, "This machine has no Microsoft software H.264 encoder (Media Foundation).");
        var path = Path.Combine(folder, "real.mp4");
        using var recorder = new Recorder(path, (file, width, height, first) => new Mp4Movie(file, width, height, first), () => long.MaxValue, () => time);

        var picture = new byte[320 * 240 * 3 / 2];
        Array.Fill(picture, (byte)128);
        for (var i = 0; i < 30; i++)
        {
            time = i * 333_333L;
            if (encoder!.Encode(picture, time, keyframe: false) is { } unit)
            {
                Assert.True(recorder.Add(unit, 320, 240));
            }
        }

        recorder.Dispose();

        Assert.True(recorder.Kept);
        var bytes = File.ReadAllBytes(path);
        Assert.True(bytes.AsSpan().IndexOf("moov"u8) >= 0, "the file was not completed");
    }

    private Recorder New(string? path = null) =>
        new(path ?? Path.Combine(folder, "fake.mp4"), (file, _, _, _) =>
        {
            File.WriteAllBytes(file, []);
            return movie;
        }, () => free, () => time);

    private sealed class Fake : IMovie
    {
        public List<(long Time, long Duration, bool Key)> Written { get; } = [];

        public bool Finished { get; private set; }

        public bool Fails { get; set; }

        public bool FinishFails { get; set; }

        public void Write(byte[] unit, long time100ns, long duration100ns, bool key)
        {
            if (Fails)
            {
                throw new IOException("full");
            }

            Written.Add((time100ns, duration100ns, key));
        }

        public void Finish()
        {
            if (FinishFails)
            {
                throw new IOException("full");
            }

            Finished = true;
        }
    }
}
