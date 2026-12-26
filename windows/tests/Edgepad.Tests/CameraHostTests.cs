using System.Diagnostics;
using Edgepad.Protocol;
using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

/// <summary>The camera program's restarts and stop, with a system program standing in for it.</summary>
public sealed class CameraHostTests : IDisposable
{
    private readonly DirectoryInfo settings = Directory.CreateTempSubdirectory("edgepad-camera-test");
    private int started;
    private int stopped;

    public void Dispose() => settings.Delete(recursive: true);

    private CameraHost Host(string program, string arguments) => new(
        new CameraPhone(() => null, () => StreamState.Off, () => false, () => Interlocked.Increment(ref stopped)),
        settings.FullName,
        () =>
        {
            Interlocked.Increment(ref started);
            return new ProcessStartInfo(Path.Combine(Environment.SystemDirectory, program), arguments);
        });

    // Ends at once, as a crashing camera program would.
    private CameraHost Crashing() => Host("cmd.exe", "/d /c exit");

    // Runs until its input ends.
    private CameraHost Staying() => Host("findstr.exe", "x");

    private static bool GaveUp(CameraHost host) =>
        SpinWait.SpinUntil(() => host.State == CameraHostState.Failed, TimeSpan.FromSeconds(30));

    [Fact]
    public void AProgramThatKeepsEndingIsStartedThreeMoreTimes()
    {
        using var host = Crashing();
        host.Start();

        Assert.True(GaveUp(host));
        Assert.Equal(4, Volatile.Read(ref started));
    }

    [Fact]
    public void StartingAgainAfterItGaveUpTriesAfresh()
    {
        using var host = Crashing();
        host.Start();
        Assert.True(GaveUp(host));

        host.Start();

        Assert.True(SpinWait.SpinUntil(() => Volatile.Read(ref started) == 8, TimeSpan.FromSeconds(30)));
    }

    [Fact]
    public void SwitchingTheCameraOffStopsThePhoneAtOnceAndStartsNothingAgain()
    {
        using var host = Staying();
        host.Start();

        Assert.True(host.SetEnabled(false));

        Assert.Equal(1, Volatile.Read(ref stopped));
        Assert.Equal(1, Volatile.Read(ref started));
        Assert.Equal(CameraHostState.Idle, host.State);
    }
}
