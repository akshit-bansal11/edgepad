using Edgepad.Dashboard;
using Edgepad.Macros;

namespace Edgepad.DesktopApp;

/// <summary>
/// What a page command came to: <paramref name="Error"/>, one of <see cref="DesktopError"/>, or null; or a
/// <paramref name="Dialog"/> still to be shown, in which case nothing has been done yet.
/// </summary>
internal readonly record struct DesktopPageAnswer(string? Error = null, Action? Dialog = null);

/// <summary>
/// What the pages need from the system. <paramref name="Post"/> runs on the engine's UI thread. <paramref name="IconPng"/>
/// may fetch a link's site icon only when its second argument says so.
/// </summary>
internal sealed record DesktopPageHost(
    Func<bool, string?> PickFile,
    Func<string, string?> RecordShortcut,
    Func<Macro, bool, Task<byte[]?>> IconPng,
    Func<string, AgentStatus> Status,
    Func<string, Task<AgentStatus>> Connect,
    Func<string, Task<AgentStatus>> Disconnect,
    Func<Task<bool>> EnsureCurrent,
    Func<string, long> LastHeard,
    Func<string, string> Steps,
    Action<string> Copy,
    Action<string> Changed,
    Action Retrust,
    Action<Action> Post);

/// <summary>
/// The engine's side of the pages Macros, Integrations and For developers: answers their commands and builds their two
/// sections. UI thread only. Developer mode itself is the <c>developer</c> switch, set by <c>setSwitch</c>.
/// </summary>
internal sealed class DesktopPages(MacroStore macros, IntegrationSettings settings, DesktopPageHost host)
{
    private readonly Dictionary<string, AgentStatus> statuses = [];
    private readonly HashSet<string> busy = [];
    private IReadOnlyList<Macro>? seenMacros;
    private IReadOnlyList<MacroFolder>? seenFolders;
    private DesktopPicked? picked;
    private DesktopPreview? preview;
    private uint revision;
    private uint picks;
    private uint previews;

    /// <summary>The section <c>macros</c>.</summary>
    public DesktopMacroList Macros
    {
        get
        {
            var current = Revision();
            return new(
                current,
                MacroStore.MaxMacros,
                seenFolders!,
                [.. seenMacros!.Select(m => new DesktopMacro(m.Name, m.Kind, m.Target, m.Arguments, m.Icon, m.Folder))],
                picked,
                preview);
        }
    }

    /// <summary>The section <c>integrations</c>.</summary>
    public DesktopIntegrations Integrations => new(
        settings.Flag(IntegrationSettings.Stats),
        settings.Flag(IntegrationSettings.Developer),
        [.. DevProviders.Of(DevKind.Ai).Select(Agent)]);

    /// <summary>Reads the agents' states again: after a hook, a switch, or a change made elsewhere.</summary>
    public void Refresh() => statuses.Clear();

    /// <summary>Answers a command of these pages; null when it is not one of them.</summary>
    public DesktopPageAnswer? Run(DesktopCommand command)
    {
        switch (command)
        {
            case DesktopCommand.SaveMacros c:
                return Save(c);
            case DesktopCommand.PickMacroTarget:
                return new(Dialog: () => Picked(DesktopPick.Target, host.PickFile(false)));
            case DesktopCommand.PickMacroIcon:
                return new(Dialog: () => Picked(DesktopPick.Icon, host.PickFile(true)));
            case DesktopCommand.RecordShortcut c:
                return new(Dialog: () => Picked(DesktopPick.Shortcut, host.RecordShortcut(c.Current)));
            case DesktopCommand.PreviewMacro c:
                _ = Preview(c.Target, c.Icon, ++previews);
                return default(DesktopPageAnswer);
            case DesktopCommand.SetStats c:
                _ = settings.SetFlag(IntegrationSettings.Stats, c.On);
                host.Changed(IntegrationSettings.Stats);
                return default(DesktopPageAnswer);
            case DesktopCommand.ConnectAgent c:
                return Start(c.Id, host.Connect);
            case DesktopCommand.DisconnectAgent c:
                return Start(c.Id, host.Disconnect);
            case DesktopCommand.RefreshAgents:
                _ = EnsureCurrent();
                return default(DesktopPageAnswer);
            case DesktopCommand.CopyAgentCommands c:
                // The engine's own text: the page names the agent and never what goes on the clipboard.
                if (!IsAgent(c.Id) || Status(c.Id) is not { State: AgentState.ManualSteps, Commands.Length: > 0 } manual)
                {
                    return new DesktopPageAnswer(DesktopError.NotFound);
                }

                host.Copy(manual.Commands);
                return default(DesktopPageAnswer);
            default:
                return null;
        }
    }

    private static bool IsAgent(string id) => DevProviders.Of(DevKind.Ai).Any(provider => provider.Id == id);

    private uint Revision()
    {
        var list = macros.Macros;
        var folders = macros.Folders;
        if (!ReferenceEquals(list, seenMacros) || !ReferenceEquals(folders, seenFolders))
        {
            seenMacros = list;
            seenFolders = folders;
            revision++;
        }

        return revision;
    }

    private DesktopPageAnswer Save(DesktopCommand.SaveMacros command)
    {
        if (command.Revision != Revision())
        {
            return new(DesktopError.Conflict);
        }

        List<Macro> working = [.. command.Items.Select(m => new Macro(m.Name, m.Target, m.Arguments, m.Icon, m.Kind, m.Folder))];
        if (!MacroSave.WithinLimits(working, command.Folders) || MacroStore.WithoutTarget(working) >= 0)
        {
            return new(DesktopError.Invalid);
        }

        if (!macros.TrySave(seenMacros!, working, command.Folders, out var failure))
        {
            return new(DesktopError.Conflict);
        }

        return failure is null ? default : new(DesktopError.Failed);
    }

    private void Picked(DesktopPick what, string? value)
    {
        if (value is not null)
        {
            picked = new(++picks, what, value);
        }
    }

    private async Task Preview(string target, string? icon, uint mine)
    {
        // An address the page names and nobody saved must not make the engine fetch it: it could be one inside the home
        // network. Only a saved macro's site is asked; any other shows what is already kept.
        var saved = macros.Macros.Any(m => m.Kind == MacroKind.Open && m.Target == target && m.Icon == icon);
        byte[]? png = null;
        try
        {
            png = await host.IconPng(new Macro(string.Empty, target, null, icon), saved).ConfigureAwait(false);
        }
        catch (Exception e)
        {
            // The type only: the message can name the file.
            Log.Write($"A macro's picture could not be read: {e.GetType().Name}");
        }

        host.Post(() =>
        {
            if (mine == previews)
            {
                preview = new(target, icon, png is null ? null : Convert.ToBase64String(png));
            }
        });
    }

    private AgentStatus Status(string id)
    {
        if (!statuses.TryGetValue(id, out var status))
        {
            status = statuses[id] = host.Status(id);
        }

        return status;
    }

    private DesktopAgent Agent(DevProvider provider)
    {
        var id = provider.Id;
        var status = Status(id);
        var heard = host.LastHeard(id);
        return new(
            id,
            provider.Name,
            status.State,
            settings.Flag(id),
            busy.Contains(id),
            status.Restart,
            status.State == AgentState.ManualSteps && status.Commands.Length > 0 ? status.Commands.ReplaceLineEndings("\n").Split('\n') : [],
            host.Steps(id),
            heard < 0 ? null : (ulong)heard * 60);
    }

    private DesktopPageAnswer Start(string id, Func<string, Task<AgentStatus>> work)
    {
        if (!IsAgent(id))
        {
            return new(DesktopError.NotFound);
        }

        if (!settings.Flag(IntegrationSettings.Developer))
        {
            return new(DesktopError.Unsupported);
        }

        if (!busy.Add(id))
        {
            return new(DesktopError.Busy);
        }

        _ = Finish(id, work);
        return default;
    }

    private async Task Finish(string id, Func<string, Task<AgentStatus>> work)
    {
        AgentStatus? result = null;
        try
        {
            result = await work(id).ConfigureAwait(false);
        }
        catch (Exception e)
        {
            Log.Write($"{id} could not be connected or disconnected: {e.GetType().Name}");
        }

        host.Post(() =>
        {
            _ = busy.Remove(id);
            statuses[id] = result ?? host.Status(id);
            host.Changed(id);
        });
    }

    private async Task EnsureCurrent()
    {
        var retrust = false;
        try
        {
            retrust = await host.EnsureCurrent().ConfigureAwait(false);
        }
        catch (Exception e)
        {
            Log.Write($"The plugins could not be brought up to date: {e.GetType().Name}");
        }

        host.Post(() =>
        {
            Refresh();
            if (retrust)
            {
                host.Retrust();
            }
        });
    }
}
