using System.Text.Json;
using System.Text.Json.Serialization;
using System.Text.Unicode;
using Edgepad.Macros;

namespace Edgepad.DesktopApp;

[JsonConverter(typeof(CamelEnum<DesktopFault>))]
internal enum DesktopFault { Webview }

/// <summary>A thing outside the app that the engine opens, from addresses the engine holds.</summary>
[JsonConverter(typeof(CamelEnum<DesktopOpen>))]
internal enum DesktopOpen { Bluetooth, Docs, Discord, Support, Drivers, Log }

[JsonConverter(typeof(CamelEnum<DesktopScenario>))]
internal enum DesktopScenario { Connected, Viewed, Attention, Empty, Disconnected, Loading, Error }

/// <summary>What the app asks of the engine, picked by its field <c>type</c>.</summary>
[JsonPolymorphic(TypeDiscriminatorPropertyName = "type")]
[JsonDerivedType(typeof(SetSwitch), "setSwitch")]
[JsonDerivedType(typeof(SetTheme), "setTheme")]
[JsonDerivedType(typeof(SetLanguage), "setLanguage")]
[JsonDerivedType(typeof(Refresh), "refresh")]
[JsonDerivedType(typeof(Marked), "marked")]
[JsonDerivedType(typeof(Failed), "failed")]
[JsonDerivedType(typeof(Quit), "quit")]
[JsonDerivedType(typeof(CheckUpdates), "checkUpdates")]
[JsonDerivedType(typeof(InstallUpdate), "installUpdate")]
[JsonDerivedType(typeof(UpdateLater), "updateLater")]
[JsonDerivedType(typeof(UpdateSkip), "updateSkip")]
[JsonDerivedType(typeof(RestartAsAdministrator), "restartAsAdministrator")]
[JsonDerivedType(typeof(AllowFirewall), "allowFirewall")]
[JsonDerivedType(typeof(OpenLink), "openLink")]
[JsonDerivedType(typeof(StopViewing), "stopViewing")]
[JsonDerivedType(typeof(SendFiles), "sendFiles")]
[JsonDerivedType(typeof(SendFolder), "sendFolder")]
[JsonDerivedType(typeof(PauseTransfer), "pauseTransfer")]
[JsonDerivedType(typeof(StopTransfer), "stopTransfer")]
[JsonDerivedType(typeof(RetryTransfer), "retryTransfer")]
[JsonDerivedType(typeof(ShowTransfers), "showTransfers")]
[JsonDerivedType(typeof(Reveal), "reveal")]
[JsonDerivedType(typeof(Mirror), "mirror")]
[JsonDerivedType(typeof(CameraLive), "cameraLive")]
[JsonDerivedType(typeof(ShowClipboard), "showClipboard")]
[JsonDerivedType(typeof(ChangeHotkey), "changeHotkey")]
[JsonDerivedType(typeof(ChangeRemote), "changeRemote")]
[JsonDerivedType(typeof(OpenSecurity), "openSecurity")]
[JsonDerivedType(typeof(CloseSecurity), "closeSecurity")]
[JsonDerivedType(typeof(ChoosePin), "choosePin")]
[JsonDerivedType(typeof(SaveSecurity), "saveSecurity")]
[JsonDerivedType(typeof(ForgetDevice), "forgetDevice")]
[JsonDerivedType(typeof(ForgetAll), "forgetAll")]
[JsonDerivedType(typeof(ResetSecurity), "resetSecurity")]
[JsonDerivedType(typeof(OpenPairing), "openPairing")]
[JsonDerivedType(typeof(ClosePairing), "closePairing")]
[JsonDerivedType(typeof(OpenMacros), "openMacros")]
[JsonDerivedType(typeof(OpenIntegrations), "openIntegrations")]
[JsonDerivedType(typeof(OpenDevelopers), "openDevelopers")]
[JsonDerivedType(typeof(CloseVideo), "closeVideo")]
[JsonDerivedType(typeof(VideoKeyframe), "videoKeyframe")]
[JsonDerivedType(typeof(VideoUnsupported), "videoUnsupported")]
[JsonDerivedType(typeof(Retry), "retry")]
[JsonDerivedType(typeof(SetScenario), "setScenario")]
[JsonDerivedType(typeof(SetFacing), "setFacing")]
[JsonDerivedType(typeof(SetQuality), "setQuality")]
[JsonDerivedType(typeof(TakePhoto), "takePhoto")]
[JsonDerivedType(typeof(Record), "record")]
// The pages Macros, Integrations and For developers; DesktopPages answers these.
[JsonDerivedType(typeof(SaveMacros), "saveMacros")]
[JsonDerivedType(typeof(PickMacroTarget), "pickMacroTarget")]
[JsonDerivedType(typeof(PickMacroIcon), "pickMacroIcon")]
[JsonDerivedType(typeof(RecordShortcut), "recordShortcut")]
[JsonDerivedType(typeof(PreviewMacro), "previewMacro")]
[JsonDerivedType(typeof(SetStats), "setStats")]
[JsonDerivedType(typeof(ConnectAgent), "connectAgent")]
[JsonDerivedType(typeof(DisconnectAgent), "disconnectAgent")]
[JsonDerivedType(typeof(RefreshAgents), "refreshAgents")]
[JsonDerivedType(typeof(CopyAgentCommands), "copyAgentCommands")]
internal abstract record DesktopCommand
{
    private const int MaxName = 64;
    private const int MaxLanguage = 35;
    private const int MaxPaths = 100;
    private const int MaxPath = 4096;

    public sealed record SetSwitch(DesktopSwitch Key, bool On) : DesktopCommand;

    public sealed record SetTheme(DesktopTheme Theme) : DesktopCommand;

    public sealed record SetLanguage(string Language) : DesktopCommand;

    public sealed record Refresh : DesktopCommand;

    public sealed record Marked(string? Viewer) : DesktopCommand;

    public sealed record Failed(DesktopFault What) : DesktopCommand;

    public sealed record Quit : DesktopCommand;

    public sealed record CheckUpdates : DesktopCommand;

    public sealed record InstallUpdate : DesktopCommand;

    public sealed record UpdateLater : DesktopCommand;

    public sealed record UpdateSkip : DesktopCommand;

    public sealed record RestartAsAdministrator : DesktopCommand;

    public sealed record AllowFirewall : DesktopCommand;

    public sealed record OpenLink(DesktopOpen What) : DesktopCommand;

    public sealed record StopViewing : DesktopCommand;

    /// <summary>No paths means: ask which files.</summary>
    public sealed record SendFiles(IReadOnlyList<string> Paths) : DesktopCommand;

    public sealed record SendFolder : DesktopCommand;

    public sealed record PauseTransfer(uint Id, bool Paused) : DesktopCommand;

    public sealed record StopTransfer(uint Id) : DesktopCommand;

    public sealed record RetryTransfer : DesktopCommand;

    public sealed record ShowTransfers : DesktopCommand;

    public sealed record Reveal(uint Id) : DesktopCommand;

    public sealed record Mirror(bool On) : DesktopCommand;

    public sealed record CameraLive(bool On, DesktopFacing Facing) : DesktopCommand;

    public sealed record ShowClipboard : DesktopCommand;

    public sealed record ChangeHotkey : DesktopCommand;

    public sealed record ChangeRemote : DesktopCommand;

    public sealed record OpenSecurity : DesktopCommand;

    public sealed record CloseSecurity : DesktopCommand;

    public sealed record ChoosePin : DesktopCommand;

    public sealed record SaveSecurity(int Level) : DesktopCommand;

    public sealed record ForgetDevice(string Id) : DesktopCommand;

    public sealed record ForgetAll : DesktopCommand;

    public sealed record ResetSecurity : DesktopCommand;

    public sealed record OpenPairing : DesktopCommand;

    public sealed record ClosePairing : DesktopCommand;

    public sealed record OpenMacros : DesktopCommand;

    public sealed record OpenIntegrations : DesktopCommand;

    public sealed record OpenDevelopers : DesktopCommand;

    public sealed record CloseVideo(int Stream) : DesktopCommand;

    public sealed record VideoKeyframe(int Stream) : DesktopCommand;

    public sealed record VideoUnsupported : DesktopCommand;

    public sealed record Retry : DesktopCommand;

    public sealed record SetScenario(DesktopScenario Scenario) : DesktopCommand;

    public sealed record SetFacing(DesktopFacing Facing) : DesktopCommand;

    public sealed record SetQuality(DesktopQuality Quality) : DesktopCommand;

    public sealed record TakePhoto : DesktopCommand;

    public sealed record Record(bool On) : DesktopCommand;

    public sealed record SaveMacros(uint Revision, IReadOnlyList<DesktopMacro> Items, IReadOnlyList<MacroFolder> Folders) : DesktopCommand;

    public sealed record PickMacroTarget : DesktopCommand;

    public sealed record PickMacroIcon : DesktopCommand;

    public sealed record RecordShortcut(string Current) : DesktopCommand;

    public sealed record PreviewMacro(string Target, string? Icon = null) : DesktopCommand;

    public sealed record SetStats(bool On) : DesktopCommand;

    public sealed record ConnectAgent(string Id) : DesktopCommand;

    public sealed record DisconnectAgent(string Id) : DesktopCommand;

    public sealed record RefreshAgents : DesktopCommand;

    public sealed record CopyAgentCommands(string Id) : DesktopCommand;

    /// <summary>
    /// Reads one <c>command</c> frame. False with an <paramref name="id"/>: answer it <c>invalid</c>. False without one: the
    /// frame is not a command at all, which ends the connection.
    /// </summary>
    public static bool TryParse(ReadOnlySpan<byte> json, out uint? id, out DesktopCommand? command)
    {
        id = null;
        command = null;
        if (!Utf8.IsValid(json))
        {
            return false;
        }

        try
        {
            using var document = JsonDocument.Parse(json.ToArray(), new JsonDocumentOptions { MaxDepth = DesktopJson.Depth });
            var root = document.RootElement;
            if (root.ValueKind != JsonValueKind.Object
                || !root.TryGetProperty("m", out var m) || !m.ValueEquals("command")
                || !root.TryGetProperty("id", out var number) || !number.TryGetUInt32(out var value))
            {
                return false;
            }

            id = value;
            if (!root.TryGetProperty("command", out var body) || body.ValueKind != JsonValueKind.Object)
            {
                return false;
            }

            var parsed = body.Deserialize(DesktopJson.Default.DesktopCommand);
            command = parsed is not null && Allowed(parsed) ? parsed : null;
            return command is not null;
        }
        // InvalidOperationException: a value of the wrong kind, or an escaped lone surrogate. NotSupportedException: no type.
        catch (Exception e) when (e is JsonException or InvalidOperationException or NotSupportedException)
        {
            return false;
        }
    }

    private static bool Allowed(DesktopCommand command) => command switch
    {
        SetSwitch c => Enum.IsDefined(c.Key),
        SetTheme c => Enum.IsDefined(c.Theme),
        SetLanguage c => c.Language.Length is > 0 and <= MaxLanguage,
        Marked c => c.Viewer is null || c.Viewer.Length <= MaxName,
        Failed c => Enum.IsDefined(c.What),
        OpenLink c => Enum.IsDefined(c.What),
        SendFiles c => c.Paths.Count <= MaxPaths && c.Paths.All(path => path is { Length: > 0 and <= MaxPath }),
        CameraLive c => Enum.IsDefined(c.Facing),
        SaveSecurity c => c.Level is >= 1 and <= 3,
        ForgetDevice c => c.Id.Length is > 0 and <= MaxName,
        CloseVideo c => c.Stream is 2 or 3,
        VideoKeyframe c => c.Stream is 2 or 3,
        SetScenario c => Enum.IsDefined(c.Scenario),
        SetFacing c => Enum.IsDefined(c.Facing),
        SetQuality c => Enum.IsDefined(c.Quality),
        SaveMacros c => c.Items.Count <= MacroStore.MaxMacros && c.Items.All(item => item is not null && Enum.IsDefined(item.Kind))
            && c.Folders.Count <= IMacroRunner.MaxFolders && c.Folders.All(folder => folder is { Name: not null }),
        RecordShortcut c => c.Current.Length <= MaxName,
        PreviewMacro c => c.Target.Length <= MaxPath && c.Icon is not { Length: > MaxPath },
        ConnectAgent c => c.Id.Length is > 0 and <= MaxName,
        DisconnectAgent c => c.Id.Length is > 0 and <= MaxName,
        CopyAgentCommands c => c.Id.Length is > 0 and <= MaxName,
        _ => true,
    };
}
