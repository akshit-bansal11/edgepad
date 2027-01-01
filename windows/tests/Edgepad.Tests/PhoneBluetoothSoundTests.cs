using Edgepad.Streaming;
using Xunit;

namespace Edgepad.Tests;

public sealed class PhoneBluetoothSoundTests
{
    private static readonly (string Id, string Name)[] Paired = [("a", "Galaxy M52"), ("b", "Pixel"), ("c", "pixel")];

    [Fact]
    public void OnlyOneDeviceWithThePhonesNameIsThePhone()
    {
        Assert.Equal("a", PhoneBluetoothSound.Pick(Paired, "galaxy m52"));
        Assert.Null(PhoneBluetoothSound.Pick(Paired, "Pixel"));
        Assert.Null(PhoneBluetoothSound.Pick(Paired, "Nokia"));
    }

    [Fact]
    public async Task NoPairedPhoneIsSaidAsSuch()
    {
        var ends = new List<BluetoothSoundEnd>();
        using var sound = new PhoneBluetoothSound(() => Task.FromResult<IPlaybackLink?>(null), (_, why) => ends.Add(why));
        await sound.Started;

        Assert.Equal(BluetoothSoundEnd.NotPaired, Assert.Single(ends));
    }

    [Fact]
    public async Task ALinkThatDoesNotOpenFailsAndIsClosed()
    {
        var link = new Link(opens: false);
        var ends = new List<BluetoothSoundEnd>();
        using var sound = new PhoneBluetoothSound(() => Task.FromResult<IPlaybackLink?>(link), (_, why) => ends.Add(why));
        await sound.Started;

        Assert.Equal(BluetoothSoundEnd.Failed, Assert.Single(ends));
        await link.Disposed.WaitAsync(TimeSpan.FromSeconds(5), TestContext.Current.CancellationToken);
    }

    [Fact]
    public async Task TheOtherEndClosingIsSaidOnce()
    {
        var link = new Link(opens: true);
        var ends = new List<BluetoothSoundEnd>();
        using var sound = new PhoneBluetoothSound(() => Task.FromResult<IPlaybackLink?>(link), (_, why) => ends.Add(why));
        await sound.Started;
        Assert.Empty(ends);

        link.Close();
        link.Close();

        Assert.Equal(BluetoothSoundEnd.Closed, Assert.Single(ends));
        await link.Disposed.WaitAsync(TimeSpan.FromSeconds(5), TestContext.Current.CancellationToken);
    }

    [Fact]
    public async Task TurningItOffClosesTheLinkAndSaysNothing()
    {
        var link = new Link(opens: true);
        var ends = new List<BluetoothSoundEnd>();
        var sound = new PhoneBluetoothSound(() => Task.FromResult<IPlaybackLink?>(link), (_, why) => ends.Add(why));
        await sound.Started;

        sound.Dispose();
        link.Close();

        Assert.Empty(ends);
        await link.Disposed.WaitAsync(TimeSpan.FromSeconds(5), TestContext.Current.CancellationToken);
    }

    private sealed class Link(bool opens) : IPlaybackLink
    {
        private readonly TaskCompletionSource disposed = new(TaskCreationOptions.RunContinuationsAsynchronously);
        private Action? closing;

        public Task Disposed => disposed.Task;

        public Task<bool> OpenAsync(Action closed)
        {
            closing = closed;
            return Task.FromResult(opens);
        }

        public void Close() => closing?.Invoke();

        public void Dispose() => disposed.TrySetResult();
    }
}
