using System.ComponentModel;
using System.Diagnostics;
using System.Net.NetworkInformation;
using System.Text;
using Edgepad.Trust;

namespace Edgepad.Power;

/// <summary>
/// <c>wake.txt</c>: the tray's "Let your phone wake this laptop from sleep" switch, <c>enabled=0|1</c>. Off when unset: it
/// shares this laptop's hardware address with the phone. While it is on, TEXT 9 names wake and a network link sends TEXT 51.
/// </summary>
internal sealed class WakeSetting(string path) : SwitchFile(path, "wake", whenUnset: false)
{
    public static WakeSetting In(string directory) => new(Path.Combine(directory, "wake.txt"));
}

/// <summary>
/// Turns Wake on Magic Packet on for this laptop's wired and Wi-Fi adapters, behind Windows' own elevation prompt, and
/// back to what it was. What each adapter had before goes in <c>wake-before.txt</c> in the settings folder, written by the
/// elevated script only when no such file is there yet, so ticking twice never records Enabled as the old value. Unticking
/// restores it and deletes the file. Removing the exe while ticked leaves the adapters as they are (there is no installer).
/// </summary>
internal static class WakeAdapters
{
    // ERROR_CANCELLED: the owner said no to the elevation prompt.
    private const int Declined = 1223;

    // PowerShell ends a single-quoted string at any of these, and reads each one doubled as itself.
    private static readonly char[] Quotes = ['\'', '\u2018', '\u2019', '\u201A', '\u201B'];

    /// <summary>A PowerShell single-quoted literal of <paramref name="text"/>: nothing in it is expanded or run.</summary>
    public static string Quote(string text)
    {
        var quoted = new StringBuilder("'");
        foreach (var c in text)
        {
            quoted.Append(c);
            if (Quotes.Contains(c))
            {
                quoted.Append(c);
            }
        }

        return quoted.Append('\'').ToString();
    }

    /// <summary>
    /// The script that turns wake on for <paramref name="names"/>, saving each adapter's old value and whether Windows had
    /// its wake armed to <paramref name="saved"/>. An adapter is matched by its exact name, never as a wildcard. Exit 0 when
    /// at least one adapter took it.
    /// </summary>
    public static string EnableScript(IReadOnlyList<string> names, string saved) =>
        $$"""
        $saved = {{Quote(saved)}}
        $names = @({{string.Join(", ", names.Select(Quote))}})
        $armed = @(powercfg /devicequery wake_armed)
        $lines = @()
        foreach ($name in $names) {
            $pm = Get-NetAdapterPowerManagement -ErrorAction SilentlyContinue | Where-Object Name -eq $name
            if (-not $pm -or $pm.WakeOnMagicPacket -notin 'Enabled', 'Disabled') { continue }
            $wasArmed = [int]($armed -contains $pm.InterfaceDescription)
            $before = $pm.WakeOnMagicPacket
            try { $pm | Set-NetAdapterPowerManagement -WakeOnMagicPacket Enabled -ErrorAction Stop } catch { continue }
            powercfg /deviceenablewake $pm.InterfaceDescription | Out-Null
            $lines += "$name`t$before`t$wasArmed"
        }
        if ($lines.Count -eq 0) { exit 1 }
        if (-not (Test-Path -LiteralPath $saved)) { Set-Content -LiteralPath $saved -Value $lines -Encoding UTF8 }
        exit 0
        """;

    /// <summary>The script that puts back what <paramref name="saved"/> holds, then deletes it. Nothing saved is nothing to do.</summary>
    public static string RestoreScript(string saved) =>
        $$"""
        $saved = {{Quote(saved)}}
        if (-not (Test-Path -LiteralPath $saved)) { exit 0 }
        foreach ($line in Get-Content -LiteralPath $saved) {
            $f = $line -split "`t"
            if ($f.Count -ne 3) { continue }
            $pm = Get-NetAdapterPowerManagement -ErrorAction SilentlyContinue | Where-Object Name -eq $f[0]
            if (-not $pm) { continue }
            if ($f[1] -in 'Enabled', 'Disabled') { $pm | Set-NetAdapterPowerManagement -WakeOnMagicPacket $f[1] -ErrorAction SilentlyContinue }
            if ($f[2] -eq '0') { powercfg /devicedisablewake $pm.InterfaceDescription | Out-Null }
        }
        Remove-Item -LiteralPath $saved
        exit 0
        """;

    /// <summary>Where what the adapters had before is kept.</summary>
    public static string SavedIn(string folder) => Path.Combine(folder, "wake-before.txt");

    /// <summary>
    /// Asks Windows to turn wake on or off, off the UI thread, and tells <paramref name="done"/> on the UI thread: true when
    /// it was done, false when it failed, null when the owner declined the prompt. Call it on the UI thread.
    /// </summary>
    public static void Apply(bool on, string folder, Action<bool?> done)
    {
        var saved = SavedIn(folder);
        var script = on ? EnableScript(Names(), saved) : RestoreScript(saved);
        _ = Task.Run(() => RunElevated(script)).ContinueWith(task => done(task.Result), TaskScheduler.FromCurrentSynchronizationContext());
    }

    // The wired and Wi-Fi adapters that have hardware; the script skips any that cannot wake the laptop.
    private static string[] Names() =>
        [.. NetworkInterface.GetAllNetworkInterfaces()
            .Where(n => n.NetworkInterfaceType is NetworkInterfaceType.Ethernet or NetworkInterfaceType.Wireless80211
                && n.GetPhysicalAddress().GetAddressBytes().Any(b => b != 0))
            .Select(n => n.Name)];

    /// <summary>
    /// System32's Windows PowerShell, never one found on the path, with no profile (it would run elevated too) and the
    /// script as an encoded command, so no shell quoting stands between the script and PowerShell.
    /// </summary>
    internal static bool? RunElevated(string script)
    {
        try
        {
            var powershell = Path.Combine(Environment.SystemDirectory, "WindowsPowerShell", "v1.0", "powershell.exe");
            var encoded = Convert.ToBase64String(Encoding.Unicode.GetBytes(script));
            var start = new ProcessStartInfo(powershell, $"-NoProfile -NonInteractive -ExecutionPolicy Bypass -EncodedCommand {encoded}")
            {
                Verb = "runas",
                UseShellExecute = true,
                WindowStyle = ProcessWindowStyle.Hidden,
                WorkingDirectory = Environment.SystemDirectory,
            };
            using var elevated = Process.Start(start);
            if (elevated is null)
            {
                Log.Write("The wake setting was not changed: Windows started nothing");
                return false;
            }

            elevated.WaitForExit();
            Log.Write(elevated.ExitCode == 0
                ? "The network adapters' wake setting was changed"
                : $"The network adapters' wake setting could not be changed: exit code {elevated.ExitCode}");
            return elevated.ExitCode == 0;
        }
        catch (Win32Exception e) when (e.NativeErrorCode == Declined)
        {
            Log.Write("The wake setting was not changed: the owner declined the Windows prompt");
            return null;
        }
        catch (Exception e)
        {
            // Top-level boundary of a fire-and-forget task: an escaped exception here would be lost silently.
            Log.Write($"The wake setting could not be changed: {e.Message}");
            return false;
        }
    }
}
