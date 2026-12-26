using System.Text.Json.Serialization;
using Edgepad.Dashboard;
using Edgepad.Macros;

namespace Edgepad.DesktopApp;

/// <summary>One macro as the page shows and sends it.</summary>
internal sealed record DesktopMacro(
    string Name,
    [property: JsonConverter(typeof(CamelEnum<MacroKind>))] MacroKind Kind,
    string Target,
    string? Arguments = null,
    string? Icon = null,
    string? Folder = null);

[JsonConverter(typeof(CamelEnum<DesktopPick>))]
internal enum DesktopPick { Target, Icon, Shortcut }

/// <summary>What the person chose in one of the engine's dialogs. <paramref name="Seq"/> goes up with every choice.</summary>
internal sealed record DesktopPicked(uint Seq, DesktopPick What, string Value);

/// <summary>The picture a macro with this target and icon would have, as base64 PNG, or null when it has none.</summary>
internal sealed record DesktopPreview(string Target, string? Icon, string? Png);

internal sealed record DesktopMacroList(
    uint Revision,
    int Max,
    IReadOnlyList<MacroFolder> Folders,
    IReadOnlyList<DesktopMacro> Items,
    DesktopPicked? Picked = null,
    DesktopPreview? Preview = null)
{
    public static DesktopMacroList Empty => new(0, MacroStore.MaxMacros, [], []);
}

/// <summary>One AI tool. <paramref name="Commands"/> is what the owner has to run by hand, when Edgepad could not.</summary>
internal sealed record DesktopAgent(
    string Id,
    string Name,
    [property: JsonConverter(typeof(CamelEnum<AgentState>))] AgentState State,
    bool Connected,
    bool Busy,
    bool Restart,
    IReadOnlyList<string> Commands,
    string Steps,
    ulong? LastHeard);

internal sealed record DesktopIntegrations(bool Stats, bool Developer, IReadOnlyList<DesktopAgent> Agents);
