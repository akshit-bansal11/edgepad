using System.Collections.Concurrent;
using Edgepad.Trust;

namespace Edgepad.Streaming;

/// <summary>
/// The owner's switch "Let phones see this screen" (<c>show-screen.txt</c>, on when unset): off ends a view of the screen
/// and refuses the next. One per settings folder, for the sessions and for the tray. Any thread.
/// </summary>
internal sealed class ScreenSwitch : SwitchFile
{
    private static readonly ConcurrentDictionary<string, ScreenSwitch> Folders = new(StringComparer.OrdinalIgnoreCase);

    private ScreenSwitch(string path)
        : base(path, "screen viewing", whenUnset: true, whenUnreadable: false)
    {
    }

    public static ScreenSwitch In(string directory) =>
        Folders.GetOrAdd(directory, folder => new ScreenSwitch(Path.Combine(folder, "show-screen.txt")));
}
