using System.Text;

namespace Edgepad.Protocol;

/// <summary>
/// TEXT 9 is one frame that replaces the last one, so the features must fit <see cref="FrameCodec.MaxTextBytes"/>. With everything
/// on they do not; whole tokens are then left out, least needed first, never part of one.
/// </summary>
internal static class FeatureList
{
    // Left out first is last here. No phone reads qrpair.
    private static readonly string[] Shed = [Feature.MediaSwitch, Feature.Running, Feature.ScreenPeek, Feature.Hibernate, Feature.QrPair];

    /// <summary>A "/"-joined list as it is when it fits; else the tokens of <see cref="Shed"/> go to its end and it is cut at a whole token.</summary>
    public static string Fit(string joined)
    {
        if (Encoding.UTF8.GetByteCount(joined) <= FrameCodec.MaxTextBytes)
        {
            return joined;
        }

        List<string> kept = [.. joined.Split('/').OrderBy(token => Array.IndexOf(Shed, token))];
        List<string> dropped = [];
        while (Encoding.UTF8.GetByteCount(string.Join('/', kept)) > FrameCodec.MaxTextBytes)
        {
            dropped.Add(kept[^1]);
            kept.RemoveAt(kept.Count - 1);
        }

        Log.Write($"Features: no room in one frame for {string.Join(", ", dropped)}");
        return string.Join('/', kept);
    }
}
