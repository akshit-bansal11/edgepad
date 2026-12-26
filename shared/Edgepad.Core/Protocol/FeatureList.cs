using System.Text;

namespace Edgepad.Protocol;

/// <summary>
/// The features go out in two frames, TEXT 64 FEATURES_MORE and then TEXT 9, because with everything on they pass
/// <see cref="FrameCodec.MaxTextBytes"/>. The phone's features are both together, so which frame a token is in means nothing.
/// </summary>
internal static class FeatureList
{
    /// <summary>
    /// The pair to send, in this order, for a "/"-joined list: TEXT 64 with the whole tokens that do not fit TEXT 9, sent empty
    /// too so that it replaces the last one, then TEXT 9. The tests hold every token there is to these two frames.
    /// </summary>
    public static Text[] Frames(string joined)
    {
        List<string> first = [];
        List<string> more = [];
        var room = FrameCodec.MaxTextBytes + 1;
        foreach (var token in joined.Split('/', StringSplitOptions.RemoveEmptyEntries))
        {
            // Each token costs itself and a slash; the first has none, which the one spare byte of room covers.
            var cost = Encoding.UTF8.GetByteCount(token) + 1;
            (cost <= room ? first : more).Add(token);
            room -= cost <= room ? cost : 0;
        }

        return [new Text((byte)TextKind.FeaturesMore, string.Join('/', more)), new Text((byte)TextKind.Features, string.Join('/', first))];
    }
}
