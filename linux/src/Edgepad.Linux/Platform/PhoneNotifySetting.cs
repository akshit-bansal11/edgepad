using Edgepad.Trust;

namespace Edgepad.Platform;

/// <summary>
/// <c>phonenotify.txt</c>: the tray's "Show phone notifications" switch. Off when unset: a laptop that was never asked
/// shows nothing from the phone. While it is on, TEXT 9 names phonenotify and sessions take BLOB 9.
/// </summary>
internal sealed class PhoneNotifySetting(string path) : SwitchFile(path, "phone notifications", whenUnset: false)
{
    public static PhoneNotifySetting Shared { get; } = new(Path.Combine(Xdg.ConfigFolder, "phonenotify.txt"));

    /// <summary>Raised after every <see cref="Flip"/>, on the caller's thread.</summary>
    public static event Action? Changed;

    /// <summary>Turns the switch over and tells every session. False means only that it will not survive a restart.</summary>
    public bool Flip()
    {
        var saved = Set(!Enabled);
        Changed?.Invoke();
        return saved;
    }
}
