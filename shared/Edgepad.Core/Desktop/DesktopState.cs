using System.Text.Json;
using System.Text.Json.Serialization;

namespace Edgepad.DesktopApp;

/// <summary>An enum as a camelCase string on the wire; numbers are refused.</summary>
internal sealed class CamelEnum<T>() : JsonStringEnumConverter<T>(JsonNamingPolicy.CamelCase, allowIntegerValues: false)
    where T : struct, Enum;

[JsonConverter(typeof(CamelEnum<DesktopHealthStatus>))]
internal enum DesktopHealthStatus { Loading, Ready, Error }

[JsonConverter(typeof(CamelEnum<DesktopLink>))]
internal enum DesktopLink { Bluetooth, Network }

/// <summary>Where the phone's picture, screen or camera, stands. <c>Asking</c>: the phone waits for its person to allow it.</summary>
[JsonConverter(typeof(CamelEnum<DesktopMediaStatus>))]
internal enum DesktopMediaStatus { Off, Asking, Starting, Live, Denied, Locked, Error }

[JsonConverter(typeof(CamelEnum<DesktopFacing>))]
internal enum DesktopFacing { Front, Back }

[JsonConverter(typeof(CamelEnum<DesktopQuality>))]
internal enum DesktopQuality { Low, Full, Ultra }

[JsonConverter(typeof(CamelEnum<DesktopCaptureKind>))]
internal enum DesktopCaptureKind { Photo, Video }

[JsonConverter(typeof(CamelEnum<DesktopDirection>))]
internal enum DesktopDirection { Send, Receive }

[JsonConverter(typeof(CamelEnum<DesktopTheme>))]
internal enum DesktopTheme { System, Light, Dark }

/// <summary>The keys of <c>settings.switches</c> and of <c>setSwitch</c>.</summary>
[JsonConverter(typeof(CamelEnum<DesktopSwitch>))]
internal enum DesktopSwitch
{
    StartWithWindows,
    DropCircle,
    ContextMenu,
    WifiUsb,
    ShareClipboard,
    PhoneNotifications,
    TransferNotices,
    LaptopNotifications,
    SecondPlayer,
    Wake,
    QrPairing,
    AutoUpdate,
    Developer,
    KeepOnTop,
    MirrorCamera,
    LaptopCamera,
}

/// <summary>The contract's limits, applied as a section is made, so that none can be written past them.</summary>
internal static class DesktopLimit
{
    public const int Name = 64;

    /// <summary>At most <paramref name="max"/> UTF-16 units, never half of a character that takes two.</summary>
    public static string Cut(string text, int max) =>
        text.Length <= max ? text : text[..(char.IsHighSurrogate(text[max - 1]) ? max - 1 : max)];

    public static IReadOnlyList<T> Cap<T>(IReadOnlyList<T> items, int max) => items.Count <= max ? items : [.. items.Take(max)];
}

/// <summary>Everything the app shows. Each property is one section, sent whole.</summary>
internal sealed record DesktopSnapshot(
    DesktopHealth Health,
    DesktopStatusLine Status,
    DesktopPhone? Phone,
    DesktopAlerts Alerts,
    DesktopScreen Screen,
    DesktopCamera Camera,
    DesktopFiles Files,
    DesktopMacroList Macros,
    IReadOnlyList<DesktopDevice> Devices,
    DesktopSecurity Security,
    DesktopPairing Pairing,
    DesktopSettings Settings)
{
    public IReadOnlyList<DesktopDevice> Devices { get; } = DesktopLimit.Cap(Devices, 100);

    public DesktopIntegrations Integrations { get; init; } = new(false, false, []);

    /// <summary>What the app gets when the state cannot be read: nothing but the error.</summary>
    public static DesktopSnapshot Unreadable(string version) => new(
        new DesktopHealth(DesktopHealthStatus.Error, "error.engine"),
        new DesktopStatusLine("", true, false),
        null,
        new DesktopAlerts(null, false, false, false, false, false, null),
        new DesktopScreen(false, null, DesktopMediaStatus.Off),
        new DesktopCamera(false, DesktopMediaStatus.Off, DesktopFacing.Back, DesktopQuality.Full, null, [], null),
        new DesktopFiles([], [], false),
        DesktopMacroList.Empty,
        [],
        new DesktopSecurity(1, false, false, false),
        new DesktopPairing(false, false, [], null),
        new DesktopSettings(
            new Dictionary<string, bool>(), DesktopTheme.System, "system", false, version, "", false, false, false));
}

internal sealed record DesktopHealth(DesktopHealthStatus Status, string? Message);

internal sealed record DesktopStatusLine(string Text, bool Problem, bool Connected)
{
    public string Text { get; } = DesktopLimit.Cut(Text, 200);
}

/// <summary>Battery, charging and delay are always null: the laptop does not have them.</summary>
internal sealed record DesktopPhone(string Name, DesktopLink Link, int? Battery, bool? Charging, uint? DelayMs)
{
    public string Name { get; } = DesktopLimit.Cut(Name, DesktopLimit.Name);
}

internal sealed record DesktopAlerts(
    string? NetworkProblem,
    bool Firewall,
    bool BluetoothHint,
    bool RestartAdmin,
    bool CanRestartAdmin,
    bool DriverMissing,
    DesktopUpdate? Update);

internal sealed record DesktopUpdate(string Version, string Label, bool Installing)
{
    public string Version { get; } = DesktopLimit.Cut(Version, 20);

    public string Label { get; } = DesktopLimit.Cut(Label, 80);
}

internal sealed record DesktopScreen(bool Mirroring, string? Viewer, DesktopMediaStatus Status)
{
    public string? Viewer { get; } = Viewer is null ? null : DesktopLimit.Cut(Viewer, DesktopLimit.Name);
}

internal sealed record DesktopCamera(
    bool Live,
    DesktopMediaStatus Status,
    DesktopFacing Facing,
    DesktopQuality Quality,
    uint? Recording,
    IReadOnlyList<DesktopCapture> Captures,
    string? LaptopUser)
{
    /// <summary>The phone showing this laptop's camera, or null.</summary>
    public string? LaptopUser { get; } = LaptopUser is null ? null : DesktopLimit.Cut(LaptopUser, DesktopLimit.Name);
}

internal sealed record DesktopCapture(uint Id, string Name, DesktopCaptureKind Kind, ulong Ago);

internal sealed record DesktopFiles(IReadOnlyList<DesktopTransfer> Transfers, IReadOnlyList<DesktopFinished> History, bool Dragging)
{
    public IReadOnlyList<DesktopTransfer> Transfers { get; } = DesktopLimit.Cap(Transfers, 1);

    public IReadOnlyList<DesktopFinished> History { get; } = DesktopLimit.Cap(History, RecentFiles.Max);
}

internal sealed record DesktopTransfer(
    uint Id,
    string Name,
    ulong Size,
    ulong Done,
    DesktopDirection Direction,
    bool Paused,
    int Index,
    int Total,
    int Percent,
    long BytesPerSecond,
    bool Finished,
    bool Cancelling,
    bool CanRetry,
    IReadOnlyList<DesktopFailedFile> Failed)
{
    public int Percent { get; } = Math.Clamp(Percent, 0, 100);

    public IReadOnlyList<DesktopFailedFile> Failed { get; } = DesktopLimit.Cap(Failed, 100);
}

/// <summary><paramref name="Why"/> is a <see cref="Edgepad.Transfer.TransferFailure"/> in camelCase.</summary>
internal sealed record DesktopFailedFile(string Name, string Why);

internal sealed record DesktopFinished(uint Id, string Name, ulong Size, DesktopDirection Direction, ulong Ago, bool Failed);

internal sealed record DesktopDevice(string Id, string Name, string Way, ulong? Ago, bool Connected)
{
    public string Name { get; } = DesktopLimit.Cut(Name, DesktopLimit.Name);
}

internal sealed record DesktopSecurity(int Level, bool PinSet, bool PinStaged, bool Open);

internal sealed record DesktopPairing(bool QrAllowed, bool Listening, IReadOnlyList<string> Qr, uint? ExpiresIn);

internal sealed record DesktopSettings(
    IReadOnlyDictionary<string, bool> Switches,
    DesktopTheme Theme,
    string Language,
    bool FirewallOpen,
    string Version,
    string Hotkey,
    bool RemoteAccess,
    bool LaptopNotifyAvailable,
    bool HotkeyTaken);
