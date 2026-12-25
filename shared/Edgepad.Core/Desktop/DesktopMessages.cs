using System.Text.Json;
using System.Text.Json.Serialization;

namespace Edgepad.DesktopApp;

/// <summary>One JSON frame, picked by its field <c>m</c>.</summary>
[JsonPolymorphic(TypeDiscriminatorPropertyName = "m")]
[JsonDerivedType(typeof(HelloMessage), "hello")]
[JsonDerivedType(typeof(StateMessage), "state")]
[JsonDerivedType(typeof(UpdateMessage), "update")]
[JsonDerivedType(typeof(VideoMessage), "video")]
[JsonDerivedType(typeof(StringsMessage), "strings")]
[JsonDerivedType(typeof(ShowMessage), "show")]
[JsonDerivedType(typeof(QuitMessage), "quit")]
[JsonDerivedType(typeof(CommandMessage), "command")]
[JsonDerivedType(typeof(AnswerMessage), "answer")]
internal abstract record DesktopMessage
{
    /// <summary>The version of this contract.</summary>
    public const int Protocol = 1;

    public byte[] Encode() => JsonSerializer.SerializeToUtf8Bytes(this, DesktopJson.Default.DesktopMessage);
}

/// <summary>The first message of each end; the engine's carries the words too.</summary>
internal sealed record HelloMessage(
    [property: JsonPropertyName("protocol")] int ProtocolVersion,
    string Version,
    [property: JsonIgnore(Condition = JsonIgnoreCondition.WhenWritingNull)] bool? Rtl = null,
    [property: JsonIgnore(Condition = JsonIgnoreCondition.WhenWritingNull)] IReadOnlyDictionary<string, string>? Strings = null) : DesktopMessage;

internal sealed record StateMessage(DesktopSnapshot State) : DesktopMessage;

/// <summary>One section of the snapshot, replaced whole. <paramref name="Key"/> is the section's name.</summary>
internal sealed record UpdateMessage(string Key, JsonElement Value) : DesktopMessage;

internal sealed record StringsMessage(bool Rtl, IReadOnlyDictionary<string, string> Strings) : DesktopMessage;

[JsonConverter(typeof(CamelEnum<DesktopVideoState>))]
internal enum DesktopVideoState { Live, Waiting, Locked, Asking, Lost, Off }

/// <summary>
/// Where one of the phone's pictures stands: stream 2 is its screen, 3 its camera. Sides are at most 8192, 0 while unknown;
/// <paramref name="Turn"/> is 0, 90, 180 or 270 degrees clockwise.
/// </summary>
internal sealed record VideoMessage(int Stream, DesktopVideoState State, int Width, int Height, int Turn) : DesktopMessage;

[JsonConverter(typeof(CamelEnum<DesktopPage>))]
internal enum DesktopPage { Home, Files, Devices, Settings, Screen, Camera }

/// <summary>Opens the window, on <paramref name="Page"/> or where it was.</summary>
internal sealed record ShowMessage(DesktopPage? Page) : DesktopMessage;

internal sealed record QuitMessage : DesktopMessage;

internal sealed record CommandMessage(uint Id, DesktopCommand Command) : DesktopMessage;

/// <summary><paramref name="Error"/> is one of the codes in <see cref="DesktopError"/>.</summary>
internal sealed record AnswerMessage(uint Id, bool Ok, string? Error) : DesktopMessage;

internal static class DesktopError
{
    public const string NoPhone = "noPhone";
    public const string EmptyName = "emptyName";
    public const string NotFound = "notFound";
    public const string Busy = "busy";
    public const string Unsupported = "unsupported";
    public const string Invalid = "invalid";
    public const string Failed = "failed";
    public const string NeedsPin = "needsPin";
    public const string NotHeld = "notHeld";
    public const string Conflict = "conflict";
    public const string NeedsNetwork = "needsNetwork";
    public const string OldPhone = "oldPhone";
}

[JsonSourceGenerationOptions(
    PropertyNamingPolicy = JsonKnownNamingPolicy.CamelCase,
    AllowOutOfOrderMetadataProperties = true,
    RespectNullableAnnotations = true,
    RespectRequiredConstructorParameters = true,
    MaxDepth = DesktopJson.Depth)]
[JsonSerializable(typeof(DesktopMessage))]
[JsonSerializable(typeof(DesktopCommand))]
internal sealed partial class DesktopJson : JsonSerializerContext
{
    public const int Depth = 16;
}
