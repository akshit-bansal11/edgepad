using Edgepad.Trust;

namespace Edgepad.Notify;

/// <summary>
/// <c>phone-notifications.txt</c>: the tray's Show phone notifications switch, <c>enabled=0|1</c>. Off unless the owner
/// turned it on, because it puts the phone's notifications on this screen. While off this laptop does not name FEATURE
/// phonenotify, so the phone sends none, and any that arrives is dropped unread.
/// </summary>
internal sealed class PhoneNotifySetting(string path) : SwitchFile(path, "phone notifications", whenUnset: false)
{
    public static PhoneNotifySetting In(string directory) => new(Path.Combine(directory, "phone-notifications.txt"));
}
