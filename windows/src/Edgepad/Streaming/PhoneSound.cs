using NAudio.Wave;

namespace Edgepad.Streaming;

/// <summary>
/// The phone's sound on the laptop's default output, which it follows by itself. It is made and freed off the caller's
/// thread, and <see cref="Add"/> only copies, so neither the socket's thread nor the window's waits for the device.
/// </summary>
internal sealed class PhoneSound : IDisposable
{
    private readonly JitterBuffer buffer = new();
    private readonly Lock gate = new();
    private WasapiPlayer? player;
    private bool over;

    public PhoneSound() => _ = Task.Run(StartAsync);

    public void Add(byte[] pcm) => buffer.Add(pcm);

    public void Clear() => buffer.Clear();

    public void Dispose()
    {
        WasapiPlayer? made;
        lock (gate)
        {
            over = true;
            (made, player) = (player, null);
        }

        if (made is not null)
        {
            _ = Task.Run(made.Dispose);
        }
    }

    private async Task StartAsync()
    {
        WasapiPlayer? made = null;
        try
        {
            made = await new WasapiPlayerBuilder().WithDefaultDeviceStreamRouting().WithLatency(40).BuildAsync().ConfigureAwait(false);
            made.Init(buffer);
            made.Play();
            lock (gate)
            {
                if (!over)
                {
                    (player, made) = (made, null);
                }
            }
        }
        catch (Exception e)
        {
            // A thread of the pool: a laptop with no output keeps its picture and says why there is no sound.
            Log.Write($"The phone's sound cannot be played: 0x{e.HResult:X8} {e.Message}");
        }

        made?.Dispose();
    }
}
