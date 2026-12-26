using Edgepad.Trust;

namespace Edgepad.Net;

/// <summary>"Second phone joins as player 2", off by default: off, a second phone takes over from the first as before.</summary>
internal sealed class GuestSetting(string path) : SwitchFile(path, "second player", whenUnset: false)
{
    public static GuestSetting In(string directory) => new(Path.Combine(directory, "guest.txt"));
}
