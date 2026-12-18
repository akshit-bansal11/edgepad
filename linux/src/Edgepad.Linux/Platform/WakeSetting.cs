using Edgepad.Trust;

namespace Edgepad.Platform;

/// <summary>
/// <c>wake.txt</c>: the tray's "Let your phone wake this laptop from sleep" switch. Off when unset: it shares this laptop's
/// hardware address with the phone. While it is on, TEXT 9 names wake and a network link sends TEXT 51. It changes nothing
/// on the laptop: whether the wired adapter wakes on a magic packet is the owner's to set, with the command shown.
/// </summary>
internal sealed class WakeSetting(string path) : SwitchFile(path, "wake", whenUnset: false)
{
    public static WakeSetting Shared { get; } = new(Path.Combine(Xdg.ConfigFolder, "wake.txt"));

    /// <summary>Turns the switch over. False means only that it will not survive a restart.</summary>
    public bool Flip() => Set(!Enabled);

    /// <summary>
    /// What <c>ethtool</c> says of wake on magic packet: true when its <c>Wake-on:</c> line holds <c>g</c>, false when it
    /// does not, null with no such line (not permitted, not supported, or no ethtool).
    /// </summary>
    public static bool? MagicPacketOn(string ethtoolOutput)
    {
        foreach (var line in ethtoolOutput.Split('\n'))
        {
            var trimmed = line.Trim();
            if (trimmed.StartsWith("Wake-on:", StringComparison.Ordinal))
            {
                return trimmed["Wake-on:".Length..].Contains('g', StringComparison.Ordinal);
            }
        }

        return null;
    }

    /// <summary>The command the owner runs to turn it on, shown and never run by Edgepad.</summary>
    public static string Command(string adapter) => $"sudo ethtool -s {adapter} wol g";
}
