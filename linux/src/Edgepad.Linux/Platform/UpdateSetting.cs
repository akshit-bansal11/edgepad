using Edgepad.Trust;

namespace Edgepad.Platform;

/// <summary>
/// <c>updates.txt</c>: the "Check for updates daily" switch, <c>enabled=0|1</c>, as on Windows. On when there is no file or
/// it cannot be read: a check only asks GitHub for the newest version number, and an owner who turned it off said so in
/// a file Edgepad wrote. Read once and kept.
/// </summary>
internal sealed class UpdateSetting(string path) : SwitchFile(path, "update", whenUnset: true)
{
    public static UpdateSetting ForCurrentUser() => new(Path.Combine(Xdg.ConfigFolder, "updates.txt"));
}
