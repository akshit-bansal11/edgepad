using System.Runtime.InteropServices;
using NAudio.CoreAudioApi;

namespace Edgepad.Controls;

/// <summary>
/// The default speakers or microphone. The device is looked up on every call, so plugging in a headset
/// is followed without a restart. A missing device returns false rather than throwing: a laptop with no
/// microphone must not drop the phone's connection.
/// </summary>
internal sealed class AudioEndpoint(DataFlow flow) : IDisposable, IOutputMute
{
    // Created on first use, so constructing one touches no COM (tests construct them freely).
    private MMDeviceEnumerator? devices;

    public bool SetLevel(int percent) => With(volume => volume.MasterVolumeLevelScalar = percent / 100f);

    public bool ToggleMute() => With(volume => volume.Mute = !volume.Mute);

    /// <summary>The current level and mute, or null when there is no such device.</summary>
    public (int Percent, bool Muted)? Read()
    {
        (int, bool)? state = null;
        With(volume => state = (ToPercent(volume.MasterVolumeLevelScalar), volume.Mute));
        return state;
    }

    /// <summary>
    /// Reports every change to the device — from the phone, the keyboard's volume keys, anything — until the
    /// returned handle is disposed. With no such device it reports nothing until one appears. Null only when
    /// Windows cannot report device changes.
    /// </summary>
    // Follows the default device: watching only the one that was default when the phone connected left the dial on the
    // speakers' level after headphones took over (owner, 2026-12-16: the laptop at 38, the dial stuck at 50).
    public IDisposable? Watch(Action<int, bool> onChange)
    {
        try
        {
            var enumerator = devices ??= new MMDeviceEnumerator();
            var gate = new object();
            var closed = false;
            MMDevice? device = null;
            AudioEndpointVolume? volume = null;
            void Handler(AudioVolumeNotificationData data) => onChange(ToPercent(data.MasterVolume), data.Muted);

            void Unhook()
            {
                if (volume is not null)
                {
                    volume.OnVolumeNotification -= Handler;
                }

                device?.Dispose();
                (device, volume) = (null, null);
            }

            // Returns the new device's level, to report once the lock is let go. Null when there is no such device now.
            (int, bool)? Hook()
            {
                Unhook();
                try
                {
                    device = enumerator.GetDefaultAudioEndpoint(flow, Role.Multimedia);
                    volume = device.AudioEndpointVolume;
                    volume.OnVolumeNotification += Handler;
                    return (ToPercent(volume.MasterVolumeLevelScalar), volume.Mute);
                }
                catch (COMException)
                {
                    Unhook();
                    return null;
                }
            }

            // Raised on the audio worker thread, which holds a lock while it calls: the switch runs off it.
            var client = enumerator.CreateNotificationClient(useSynchronizationContext: false);
            client.DefaultDeviceChanged += (_, e) =>
            {
                if (e.Flow != flow || e.Role != Role.Multimedia)
                {
                    return;
                }

                _ = Task.Run(() =>
                {
                    (int Percent, bool Muted)? level;
                    lock (gate)
                    {
                        if (closed)
                        {
                            return;
                        }

                        level = Hook();
                    }

                    if (level is { } now)
                    {
                        onChange(now.Percent, now.Muted);
                    }
                });
            };

            // Subscribed first, so no device now (a laptop with no microphone) still follows a headset plugged in later.
            lock (gate)
            {
                _ = Hook();
            }

            return new Subscription(() =>
            {
                client.Dispose();
                lock (gate)
                {
                    closed = true;
                    Unhook();
                }
            });
        }
        catch (COMException)
        {
            return null;
        }
    }

    // IOutputMute. Each call makes and frees its own COM objects: none is kept while no sound is sent.
    public string? DefaultId()
    {
        try
        {
            using var enumerator = new MMDeviceEnumerator();
            using var device = enumerator.GetDefaultAudioEndpoint(flow, Role.Multimedia);
            return device.ID;
        }
        catch (COMException)
        {
            return null;
        }
    }

    public bool? Muted(string id)
    {
        try
        {
            using var enumerator = new MMDeviceEnumerator();
            using var device = enumerator.GetDevice(id);
            return device.AudioEndpointVolume.Mute;
        }
        catch (COMException)
        {
            return null;
        }
    }

    public bool SetMute(string id, bool muted)
    {
        try
        {
            using var enumerator = new MMDeviceEnumerator();
            using var device = enumerator.GetDevice(id);
            device.AudioEndpointVolume.Mute = muted;
            return true;
        }
        catch (COMException)
        {
            return false;
        }
    }

    public IDisposable? WatchUnmute(string id, Action unmuted)
    {
        try
        {
            var enumerator = new MMDeviceEnumerator();
            var device = enumerator.GetDevice(id);
            var volume = device.AudioEndpointVolume;
            void Handler(AudioVolumeNotificationData data)
            {
                if (!data.Muted)
                {
                    unmuted();
                }
            }

            volume.OnVolumeNotification += Handler;
            return new Subscription(() =>
            {
                volume.OnVolumeNotification -= Handler;
                device.Dispose();
                enumerator.Dispose();
            });
        }
        catch (COMException)
        {
            return null;
        }
    }

    private bool With(Action<AudioEndpointVolume> change)
    {
        try
        {
            devices ??= new MMDeviceEnumerator();
            using var device = devices.GetDefaultAudioEndpoint(flow, Role.Multimedia);
            change(device.AudioEndpointVolume);
            return true;
        }
        catch (COMException)
        {
            return false;
        }
    }

    private static int ToPercent(float scalar) => (int)Math.Round(Math.Clamp(scalar, 0f, 1f) * 100);

    public void Dispose() => devices?.Dispose();
}
