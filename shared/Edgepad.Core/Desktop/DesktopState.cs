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
    IReadOnlyList<JsonElement> Macros,
    IReadOnlyList<DesktopDevice> Devices,
    DesktopSecurity Security,
    DesktopPairing Pairing,
    DesktopSettings Settings);

internal sealed record DesktopHealth(DesktopHealthStatus Status, string? Message);

internal sealed record DesktopStatusLine(string Text, bool Problem, bool Connected);

/// <summary>Battery, charging and delay are always null: the laptop does not have them.</summary>
internal sealed record DesktopPhone(string Name, DesktopLink Link, int? Battery, bool? Charging, uint? DelayMs);

internal sealed record DesktopAlerts(
    string? NetworkProblem,
    bool Firewall,
    bool BluetoothHint,
    bool RestartAdmin,
    bool CanRestartAdmin,
    bool DriverMissing,
    DesktopUpdate? Update);

internal sealed record DesktopUpdate(string Version, string Label, bool Installing);

internal sealed record DesktopScreen(bool Mirroring, string? Viewer, DesktopMediaStatus Status);

internal sealed record DesktopCamera(
    bool Live,
    DesktopMediaStatus Status,
    DesktopFacing Facing,
    DesktopQuality Quality,
    uint? Recording,
    IReadOnlyList<DesktopCapture> Captures,
    bool LaptopInUse);

internal sealed record DesktopCapture(uint Id, string Name, DesktopCaptureKind Kind, ulong Ago);

internal sealed record DesktopFiles(IReadOnlyList<DesktopTransfer> Transfers, IReadOnlyList<DesktopFinished> History, bool Dragging);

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
    IReadOnlyList<DesktopFailedFile> Failed);

/// <summary><paramref name="Why"/> is a <see cref="Edgepad.Transfer.TransferFailure"/> in camelCase.</summary>
internal sealed record DesktopFailedFile(string Name, string Why);

internal sealed record DesktopFinished(uint Id, string Name, ulong Size, DesktopDirection Direction, ulong Ago, bool Failed);

internal sealed record DesktopDevice(string Id, string Name, string Way, ulong? Ago, bool Connected);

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
    bool LaptopNotifyAvailable);
