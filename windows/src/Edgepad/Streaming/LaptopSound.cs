using Edgepad.Controls;
using NAudio.CoreAudioApi;
using NAudio.Wave;

namespace Edgepad.Streaming;

/// <summary>
/// What the default output is playing, captured by WASAPI loopback in the wire's format while it lives, with the
/// speakers held quiet. It gives nothing while nothing plays. A change of default output, or a capture that stopped by
/// itself, sets <see cref="Stale"/>, and the owner calls <see cref="Restart"/>. One thread owns it.
/// </summary>
internal sealed class LaptopSound : IDisposable
{
    private readonly LaptopQuiet quiet = LaptopQuiet.Shared;
    private readonly Action<byte[]> send;
    private MMDeviceEnumerator? devices;
    private MMDeviceNotificationClient? changes;
    private MMDevice? device;
    private WasapiRecorder? recorder;
    private bool held;
    private volatile bool stale;

    private LaptopSound(Action<byte[]> send) => this.send = send;

    public bool Stale => stale;

    /// <summary>Null when this laptop's output cannot be captured. <paramref name="send"/> runs on the capture's thread.</summary>
    public static LaptopSound? TryStart(Action<byte[]> send)
    {
        var sound = new LaptopSound(send);
        if (sound.Watch() && sound.Open())
        {
            sound.quiet.Hold();
            sound.held = true;
            return sound;
        }

        sound.Dispose();
        return null;
    }

    public bool Restart()
    {
        Close();
        quiet.Follow();
        return Open();
    }

    public void Dispose()
    {
        try
        {
            Close();
            changes?.Dispose();
            devices?.Dispose();
        }
        finally
        {
            if (held)
            {
                held = false;
                quiet.LetGo();
            }
        }
    }

    private bool Watch()
    {
        try
        {
            devices = new MMDeviceEnumerator();
            var client = devices.CreateNotificationClient(useSynchronizationContext: false);
            client.DefaultDeviceChanged += (_, e) =>
            {
                if (e.Flow == DataFlow.Render && e.Role == Role.Multimedia)
                {
                    stale = true;
                }
            };
            changes = client;
            return true;
        }
        catch (Exception e)
        {
            Log.Write($"The laptop's sound cannot be captured: 0x{e.HResult:X8} {e.Message}");
            return false;
        }
    }

    private bool Open()
    {
        stale = false;
        try
        {
            device = devices!.GetDefaultAudioEndpoint(DataFlow.Render, Role.Multimedia);
            recorder = new WasapiRecorderBuilder()
                .WithDevice(device)
                .WithLoopbackCapture()
                .WithPollingSync()
                .WithFormat(Pcm.Format)
                .WithBufferLength(20)
                .Build();
            recorder.DataAvailable += (buffer, flags, _, _) =>
            {
                if ((flags & AudioClientBufferFlags.Silent) != 0)
                {
                    return;
                }

                for (var at = 0; at < buffer.Length; at += Pcm.Piece)
                {
                    send(buffer.Slice(at, Math.Min(Pcm.Piece, buffer.Length - at)).ToArray());
                }
            };
            recorder.RecordingStopped += (_, _) => stale = true;
            recorder.StartRecording();
            return true;
        }
        catch (Exception e)
        {
            // Drivers report a refusal as whatever exception matches the HRESULT.
            Log.Write($"The laptop's sound cannot be captured: 0x{e.HResult:X8} {e.Message}");
            Close();
            return false;
        }
    }

    private void Close()
    {
        try
        {
            recorder?.StopRecording();
            recorder?.Dispose();
            device?.Dispose();
        }
        catch (Exception e)
        {
            // An output that was unplugged fails these.
            Log.Write($"The sound capture did not stop cleanly: 0x{e.HResult:X8} {e.Message}");
        }

        (recorder, device) = (null, null);
    }
}
