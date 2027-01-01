using Windows.Devices.Enumeration;
using Windows.Media.Audio;

namespace Edgepad.Streaming;

/// <summary>Why the phone's sound is not, or no longer, coming over Bluetooth.</summary>
internal enum BluetoothSoundEnd { NotPaired, Failed, Closed }

/// <summary>One phone this laptop can be the Bluetooth speaker of.</summary>
internal interface IPlaybackLink : IDisposable
{
    /// <summary>False when it did not open. <paramref name="closed"/> runs when the phone or Windows closes it later.</summary>
    Task<bool> OpenAsync(Action closed);
}

/// <summary>
/// The sound of a phone too old to send it itself (Android 9): this laptop plays it as the phone's Bluetooth speaker,
/// from the moment this is made until it is disposed. <paramref name="tell"/> runs, off the caller's thread, when there
/// is no sound after all.
/// </summary>
internal sealed class PhoneBluetoothSound : IDisposable
{
    private readonly Func<Task<IPlaybackLink?>> find;
    private readonly Action<PhoneBluetoothSound, BluetoothSoundEnd> tell;
    private readonly Lock gate = new();
    private IPlaybackLink? link;
    private bool over;

    public PhoneBluetoothSound(Func<Task<IPlaybackLink?>> find, Action<PhoneBluetoothSound, BluetoothSoundEnd> tell)
    {
        (this.find, this.tell) = (find, tell);
        Started = Task.Run(StartAsync);
    }

    /// <summary>Done once it is open, or has said why not.</summary>
    public Task Started { get; }

    /// <summary>The phone paired with this laptop under the name <paramref name="phone"/>.</summary>
    public static PhoneBluetoothSound For(string phone, Action<PhoneBluetoothSound, BluetoothSoundEnd> tell) =>
        new(() => WindowsPlaybackLink.FindAsync(phone), tell);

    /// <summary>The one paired device with the phone's name; null with none, and with two: never a guess.</summary>
    public static string? Pick(IEnumerable<(string Id, string Name)> paired, string phone)
    {
        var named = paired.Where(device => string.Equals(device.Name.Trim(), phone.Trim(), StringComparison.OrdinalIgnoreCase))
            .Select(device => device.Id)
            .Take(2)
            .ToList();
        return named.Count == 1 ? named[0] : null;
    }

    public void Dispose()
    {
        IPlaybackLink? ending;
        lock (gate)
        {
            over = true;
            (ending, link) = (link, null);
        }

        if (ending is not null)
        {
            _ = Task.Run(ending.Dispose);
        }
    }

    private async Task StartAsync()
    {
        try
        {
            var found = await find().ConfigureAwait(false);
            if (found is null)
            {
                End(BluetoothSoundEnd.NotPaired);
                return;
            }

            lock (gate)
            {
                if (over)
                {
                    found.Dispose();
                    return;
                }

                // Kept before it opens, so that a view ending meanwhile closes it.
                link = found;
            }

            if (!await found.OpenAsync(() => End(BluetoothSoundEnd.Closed)).ConfigureAwait(false))
            {
                End(BluetoothSoundEnd.Failed);
            }
        }
        catch (Exception e)
        {
            // A thread of the pool: the picture stays, and the person is told there is no sound.
            Log.Write($"The phone's sound cannot come over Bluetooth: 0x{e.HResult:X8} {e.Message}");
            End(BluetoothSoundEnd.Failed);
        }
    }

    // Said once, and never after it was turned off here.
    private void End(BluetoothSoundEnd why)
    {
        lock (gate)
        {
            if (over)
            {
                return;
            }
        }

        Dispose();
        tell(this, why);
    }
}

/// <summary>Windows' own <see cref="AudioPlaybackConnection"/>, from Windows 10 2004.</summary>
internal sealed class WindowsPlaybackLink(AudioPlaybackConnection connection) : IPlaybackLink
{
    public static async Task<IPlaybackLink?> FindAsync(string phone)
    {
        var paired = await DeviceInformation.FindAllAsync(AudioPlaybackConnection.GetDeviceSelector()).AsTask().ConfigureAwait(false);
        return PhoneBluetoothSound.Pick(paired.Select(device => (device.Id, device.Name)), phone) is { } id
            && AudioPlaybackConnection.TryCreateFromId(id) is { } made
                ? new WindowsPlaybackLink(made)
                : null;
    }

    public async Task<bool> OpenAsync(Action closed)
    {
        await connection.StartAsync().AsTask().ConfigureAwait(false);
        var result = await connection.OpenAsync().AsTask().ConfigureAwait(false);
        if (result.Status != AudioPlaybackConnectionOpenResultStatus.Success)
        {
            Log.Write($"Windows did not open the phone's sound: {result.Status}");
            return false;
        }

        connection.StateChanged += (sender, _) =>
        {
            if (sender.State == AudioPlaybackConnectionState.Closed)
            {
                closed();
            }
        };
        return true;
    }

    public void Dispose() => connection.Dispose();
}
