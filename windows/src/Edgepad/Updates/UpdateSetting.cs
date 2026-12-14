using Edgepad.Trust;

namespace Edgepad.Updates;

/// <summary>
/// <c>updates.txt</c>: the tray's "Check for updates daily" switch, <c>enabled=0|1</c>. Unlike the clipboard switch it
/// is on when there is no file, or the file is unreadable: a check only asks GitHub for the newest version number, and
/// the owner who turned it off said so in a file Edgepad wrote. Read once and kept.
/// </summary>
internal sealed class UpdateSetting(string path) : SwitchFile(path, "update", whenUnset: true)
{
    public static UpdateSetting ForCurrentUser(string directory) => new(Path.Combine(directory, "updates.txt"));
}
