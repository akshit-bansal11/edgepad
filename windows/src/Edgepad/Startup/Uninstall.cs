using System.ComponentModel;
using System.Diagnostics;
using Edgepad.DesktopApp;
using Edgepad.Network;
using Edgepad.Streaming;
using Edgepad.Transfer;
using Edgepad.Updates;

namespace Edgepad.Startup;

/// <summary>
/// <c>--uninstall</c>, run by the uninstaller before it deletes the installed exe: takes back what that copy added to
/// Windows. The settings folder stays. The camera and the firewall rule need an administrator, asked for once and only
/// when there is something to remove; a no leaves them and the uninstall goes on.
/// </summary>
internal static class Uninstall
{
    public const string Option = "--uninstall";

    public static void Run()
    {
        // A portable copy given this option keeps everything.
        if (Environment.ProcessPath is not { } exe || !InstalledCopy.Is(exe))
        {
            return;
        }

        RunAtLogin.RemoveFor(exe);
        ShellMenu.RemoveFor(exe);
        RemoveElevated(exe);
    }

    /// <summary>What <c>cmd</c> is started with to run both removals behind one prompt, or null with nothing to remove.</summary>
    internal static string? CmdArguments(string? cameraSetup, string? firewallExe)
    {
        var commands = new List<string>(2);
        if (cameraSetup is not null)
        {
            commands.Add($"\"{Firewall.Quotable(cameraSetup)}\" remove");
        }

        if (firewallExe is not null)
        {
            var netsh = Path.Combine(Environment.SystemDirectory, "netsh.exe");
            commands.Add($"\"{netsh}\" {Firewall.DeleteArguments(firewallExe)}");
        }

        // The switches are those of Firewall.CmdArguments.
        return commands.Count == 0 ? null : $"/d /v:off /s /c \"{string.Join(" & ", commands)}\"";
    }

    private static void RemoveElevated(string exe)
    {
        IReadOnlyList<FileStream> held = [];
        try
        {
            string? setup = null;
            if (CameraSetup.IsPresent())
            {
                try
                {
                    (var folder, held) = CameraSetup.Unpack();
                    setup = AppFiles.RealPath(held[1], Path.Combine(folder, CameraSetup.Setup));
                }
                catch (Exception e) when (e is IOException or InvalidDataException or UnauthorizedAccessException)
                {
                    Log.Write($"The camera's setup could not be unpacked: {e.GetType().Name}");
                }
            }

            if (CmdArguments(setup, Firewall.HasRuleFor(exe) ? exe : null) is not { } arguments)
            {
                return;
            }

            using var elevated = Process.Start(new ProcessStartInfo(Path.Combine(Environment.SystemDirectory, "cmd.exe"), arguments)
            {
                Verb = "runas",
                UseShellExecute = true,
                WindowStyle = ProcessWindowStyle.Hidden,
                WorkingDirectory = Environment.SystemDirectory,
            });
            elevated?.WaitForExit();
            Log.Write($"Uninstall: the administrator step ended with {elevated?.ExitCode}");
        }
        catch (Exception e) when (e is Win32Exception or ArgumentException or InvalidOperationException)
        {
            // A declined prompt ends here.
            Log.Write($"Uninstall: the camera and the firewall rule stayed: {e.Message}");
        }
        finally
        {
            foreach (var file in held)
            {
                file.Dispose();
            }
        }
    }
}
