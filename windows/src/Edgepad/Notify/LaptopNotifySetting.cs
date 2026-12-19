using Edgepad.Trust;

namespace Edgepad.Notify;

/// <summary>
/// <c>laptop-notifications.txt</c>: the tray's Send laptop notifications to phone switch, <c>enabled=0|1</c>. Off unless
/// the owner turned it on, because it lets notification text leave the laptop. Even on, nothing is read until the
/// connected phone has sent SET NOTIFY 1 (<see cref="WindowsNotificationMonitor"/>).
/// </summary>
internal sealed class LaptopNotifySetting(string path) : SwitchFile(path, "laptop notifications", whenUnset: false)
{
    public static LaptopNotifySetting In(string directory) => new(Path.Combine(directory, "laptop-notifications.txt"));
}
