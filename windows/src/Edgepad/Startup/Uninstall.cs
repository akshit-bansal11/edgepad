using Edgepad.Network;
using Edgepad.Streaming;
using Edgepad.Transfer;
using Edgepad.Updates;

namespace Edgepad.Startup;

/// <summary>
/// <c>--uninstall</c>, run by the uninstaller before it deletes the installed exe: takes back what that copy added to
/// Windows. The settings folder stays. This exe is never started as administrator: the camera is removed by its own
/// verified setup and the firewall rule by System32's netsh, each asking only when there is something to remove; a no
/// leaves it and the uninstall goes on.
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
        if (CameraSetup.IsPresent())
        {
            CameraSetup.RemoveAsync().GetAwaiter().GetResult();
        }

        if (Firewall.HasRuleFor(exe))
        {
            Firewall.Remove(exe);
        }
    }
}
