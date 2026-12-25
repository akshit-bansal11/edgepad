namespace Edgepad.Protocol;

/// <summary>A stream of the phone a laptop can ask for.</summary>
internal enum StreamKind
{
    Screen,
    Camera,
}

/// <summary>Where such a stream stands, as TEXT 66 says it; the desktop contract uses the same words.</summary>
internal enum StreamState
{
    Off,
    Asking,
    Starting,
    Live,
    Denied,
    Locked,
    Error,
}

/// <summary>TEXT 65 and 66. protocol/stream-vectors.txt holds the payloads both halves are tested on.</summary>
internal static class StreamMessages
{
    private const int MaxLength = 32;

    /// <summary>The TEXT 65 payload; <paramref name="front"/> matters to a camera start alone.</summary>
    public static string Ask(StreamKind kind, bool start, bool front = false) =>
        (kind, start) switch
        {
            (StreamKind.Camera, true) => front ? "camera/start/front" : "camera/start/back",
            (StreamKind.Camera, false) => "camera/stop",
            (_, true) => "screen/start",
            _ => "screen/stop",
        };

    /// <summary>A TEXT 66 payload, or false for one this build does not know, which is then ignored.</summary>
    public static bool TryParseState(string text, out StreamKind kind, out StreamState state)
    {
        kind = default;
        state = default;
        if (text.Length > MaxLength)
        {
            return false;
        }

        foreach (var k in Enum.GetValues<StreamKind>())
        {
            foreach (var s in Enum.GetValues<StreamState>())
            {
                if (string.Equals(text, $"{Token(k.ToString())}/{Token(s.ToString())}", StringComparison.Ordinal))
                {
                    (kind, state) = (k, s);
                    return true;
                }
            }
        }

        return false;
    }

    private static string Token(string name) => name.ToLowerInvariant();
}
