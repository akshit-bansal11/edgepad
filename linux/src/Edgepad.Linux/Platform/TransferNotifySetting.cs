using Edgepad.Trust;

namespace Edgepad.Platform;

/// <summary>
/// <c>transfernotify.txt</c>: the tray's "Show file transfer notifications" switch. On when unset. While off, a transfer's card
/// and notification show only for a failure (<see cref="Transfer.TransferNotice"/>).
/// </summary>
internal sealed class TransferNotifySetting(string path) : SwitchFile(path, "transfer notifications", whenUnset: true)
{
    public static TransferNotifySetting Shared { get; } = new(Path.Combine(Xdg.ConfigFolder, "transfernotify.txt"));
}
