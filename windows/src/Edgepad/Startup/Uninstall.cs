using Edgepad.Dashboard;
using Edgepad.Network;
using Edgepad.Power;
using Edgepad.Protocol;
using Edgepad.SecondScreen;
using Edgepad.Streaming;
using Edgepad.Transfer;
using Edgepad.Trust;
using Edgepad.Updates;

namespace Edgepad.Startup;

/// <summary>
/// <c>--uninstall</c>, run by the uninstaller before it deletes the installed exe: takes back what that copy added to
/// Windows. The settings folder stays. This exe is never started as administrator: the camera is removed by its own
/// verified setup, the display driver by System32's PowerShell and the firewall rule by its netsh, each asking only when there is something to remove; a no
/// leaves it and the uninstall goes on.
/// </summary>
internal static class Uninstall
{
    public const string Option = "--uninstall";

    /// <summary>How long disconnecting the AI programs may hold the uninstall up, all of them together.</summary>
    private static readonly TimeSpan HooksLimit = TimeSpan.FromSeconds(60);

    // The two without a CLI first: they only edit a file, so a CLI that hangs cannot keep them connected.
    private static readonly string[] Agents = [AgentToken.Gemini, AgentToken.OpenCode, AgentToken.Claude, AgentToken.Codex];

    public static void Run()
    {
        // A portable copy given this option keeps everything.
        if (Environment.ProcessPath is not { } exe || !InstalledCopy.Is(exe))
        {
            return;
        }

        DisconnectAgents(exe);
        RunAtLogin.RemoveFor(exe);
        ShellMenu.RemoveFor(exe);
        if (CameraSetup.IsPresent())
        {
            CameraSetup.RemoveAsync().GetAwaiter().GetResult();
        }

        if (DriverSetup.Installed)
        {
            _ = DriverSetup.RemoveAsync().GetAwaiter().GetResult();
        }

        TakeRule(Firewall.HasRuleFor(exe), () => Firewall.Remove(exe), FirewallMemory.ForCurrentUser(UserFolder.Current));
        TakeWake(UserFolder.Current, script => _ = WakeAdapters.RunElevated(script));
    }

    /// <summary>Puts the network adapters' wake back, behind Windows' prompt, when the wake switch had changed them.</summary>
    internal static void TakeWake(string folder, Action<string> run)
    {
        var saved = WakeAdapters.SavedIn(folder);
        if (File.Exists(saved))
        {
            run(WakeAdapters.RestoreScript(saved));
        }
    }

    /// <summary>
    /// Removes this copy's firewall rule and forgets that it was asked for, or a reinstall to the same path would never
    /// ask again. With no rule of this copy's, the memory stays: it may be another copy's, or the owner's no.
    /// </summary>
    internal static void TakeRule(bool ours, Action remove, FirewallMemory memory)
    {
        if (ours)
        {
            remove();
            memory.Forget();
        }
    }

    /// <summary>
    /// Disconnects each AI program whose hooks were written for <paramref name="exe"/>. A failure or a program that hangs
    /// is logged and left: the uninstall goes on after <paramref name="limit"/>.
    /// </summary>
    internal static void DisconnectAgents(
        IntegrationSettings settings, string exe, Func<string, CancellationToken, Task> disconnect, TimeSpan limit)
    {
        using var deadline = new CancellationTokenSource(limit);
        var all = Task.Run(async () =>
        {
            foreach (var agent in Agents)
            {
                if (!string.Equals(settings.Text(IntegrationSettings.PluginAppKey(agent)), exe, StringComparison.OrdinalIgnoreCase))
                {
                    continue;
                }

                try
                {
                    await disconnect(agent, deadline.Token).ConfigureAwait(false);
                }
                catch (Exception e)
                {
                    // Top-level boundary: nothing here may stop the uninstall or the next program.
                    Log.Write($"The {agent} hooks stayed: {e.GetType().Name}");
                }
            }
        });

        // A little past the limit, so that a CLI cancelled at it is killed before this process ends.
        if (!all.Wait(limit + TimeSpan.FromSeconds(5)))
        {
            Log.Write("Disconnecting the AI programs took too long; the uninstall goes on");
        }
    }

    private static void DisconnectAgents(string exe)
    {
        try
        {
            var settings = new IntegrationSettings(Path.Combine(UserFolder.Current, IntegrationSettings.FileName));
            var bundle = new ResourcePluginSource(typeof(Uninstall).Assembly);
            var home = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
            var plugins = new PluginInstaller(bundle, settings, PluginInstaller.DefaultRoot(), Program.Version);
            var hooks = new HookConfigInstaller(bundle, settings, home, Program.Version, exe);
            DisconnectAgents(
                settings,
                exe,
                (agent, ct) => agent is AgentToken.Gemini or AgentToken.OpenCode
                    ? Task.Run(() => hooks.Disconnect(agent), ct)
                    : plugins.DisconnectAsync(agent, ct),
                HooksLimit);
        }
        catch (Exception e)
        {
            // Top-level boundary: the uninstall goes on.
            Log.Write($"The AI programs' hooks stayed: {e.GetType().Name}");
        }
    }
}
