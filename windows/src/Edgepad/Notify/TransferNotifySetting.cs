using Edgepad.Trust;

namespace Edgepad.Notify;

/// <summary>
/// <c>transfer-notifications.txt</c>: the tray's Show file transfer notifications switch, <c>enabled=0|1</c>. On unless the
/// owner turned it off. While off, a transfer's card shows only for a failure (<see cref="Transfer.TransferNotice"/>).
/// </summary>
internal sealed class TransferNotifySetting(string path) : SwitchFile(path, "transfer notifications", whenUnset: true)
{
    public static TransferNotifySetting In(string directory) => new(Path.Combine(directory, "transfer-notifications.txt"));
}
