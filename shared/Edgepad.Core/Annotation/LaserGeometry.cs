using System.Numerics;

namespace Edgepad.Annotation;

/// <summary>
/// The laser's pure maths: how visible it is, and the one closed outline its trail is filled with. No window and
/// no clock of its own, so a test drives it and the three overlays share it.
/// </summary>
internal static class LaserGeometry
{
    /// <summary>No pen event for this long and the laser starts to fade: a lost pen-up cannot leave a dot behind.</summary>
    public const long WatchdogMs = 400;

    /// <summary>The fade from fully shown to gone.</summary>
    public const long FadeMs = 150;

    /// <summary>Samples per trail segment after smoothing.</summary>
    internal const int Subdivisions = 4;

    /// <summary>The laser pen's line stays fully shown this long after the finger lifts.</summary>
    public const long PenHoldMs = 600;

    /// <summary>Then it fades to nothing over this long, and is removed.</summary>
    public const long PenFadeMs = 400;

    /// <summary>The glow's radius as a multiple of the dot's radius r.</summary>
    public const float GlowRadiusFactor = 2.5f;

    /// <summary>The trail's head is this many dot radii wide (its tail is 0), colour <see cref="TrailArgb"/>.</summary>
    public const float TrailWidthFactor = 1.2f;

    /// <summary>The soft halo under the trail: this many dot radii wide at <see cref="TrailHaloAlpha"/>.</summary>
    public const float TrailHaloWidthFactor = 2.5f;

    public const float TrailHaloAlpha = 0.35f;

    public const uint TrailArgb = 0xFFFF3A3A;

    /// <summary>The laser pen line's three strokes, in dot radii and ARGB: halo, core, centre. Round caps and joins.</summary>
    public const float PenHaloWidthFactor = 2.6f;

    public const uint PenHaloArgb = 0x73FF2020;
    public const float PenCoreWidthFactor = 0.8f;
    public const uint PenCoreArgb = 0xFFFF3A3A;
    public const float PenCentreWidthFactor = 0.3f;
    public const uint PenCentreArgb = 0xE6FFFFFF;

    /// <summary>One stop of the laser's radial glow: where (0 centre, 1 edge of the radius) and which colour.</summary>
    internal readonly record struct GlowStop(float Offset, uint Argb);

    /// <summary>The glow, identical on every laptop and on the phone (Kotlin and Swift twins carry the same numbers).</summary>
    internal static IReadOnlyList<GlowStop> GlowStops { get; } =
    [
        new(0.00f, 0xFFFFFFFF),
        new(0.09f, 0xFFFFFFFF),
        new(0.13f, 0xFFFFE3E3),
        new(0.24f, 0xFFFF4A4A),
        new(0.34f, 0xC7FF2828),
        new(0.50f, 0x5CFF1E1E),
        new(0.66f, 0x1FFF1414),
        new(0.80f, 0x00FF0000),
        new(1.00f, 0x00FF0000),
    ];

    /// <summary>
    /// The laser pen line's alpha 0..1: 1 while the finger is down (<paramref name="releasedMs"/> null) and for
    /// <see cref="PenHoldMs"/> after it lifts, then linear to 0 over <see cref="PenFadeMs"/>.
    /// </summary>
    public static float PenAlpha(long nowMs, long? releasedMs)
    {
        if (releasedMs is not { } released)
        {
            return 1f;
        }

        var since = nowMs - released;
        if (since <= PenHoldMs)
        {
            return 1f;
        }

        return since >= PenHoldMs + PenFadeMs ? 0f : 1f - ((since - PenHoldMs) / (float)PenFadeMs);
    }

    /// <summary>1 until <see cref="WatchdogMs"/> after the last event, then linearly to 0 over <see cref="FadeMs"/>.</summary>
    public static float Visibility(long nowMs, long lastEventMs)
    {
        var silent = nowMs - lastEventMs;
        if (silent <= WatchdogMs)
        {
            return 1f;
        }

        return silent >= WatchdogMs + FadeMs ? 0f : 1f - ((silent - WatchdogMs) / (float)FadeMs);
    }

    /// <summary>True once nothing shows any more: the stroke may be dropped and the redraw timer stopped.</summary>
    public static bool IsFinished(long nowMs, long lastEventMs) => Visibility(nowMs, lastEventMs) <= 0f;

    /// <summary>The trail's alpha 0..1 at <paramref name="ageMs"/>: 0.9 at the head, 0 at <see cref="Stroke.TrailWindowMs"/>.</summary>
    public static float TrailAlpha(float ageMs) =>
        0.9f * Math.Clamp(1f - (ageMs / Stroke.TrailWindowMs), 0f, 1f);

    /// <summary>
    /// The trail as one closed polygon: the left edge from the tail to the head, then the right edge back. The
    /// half-width is <paramref name="radius"/> at age 0 (the head) and 0 at <see cref="Stroke.TrailWindowMs"/>
    /// (the tail), and the centre line is smoothed through the points with a Catmull-Rom spline. Fewer than two
    /// points have no direction, so no outline. <paramref name="points"/> and <paramref name="ages"/> are oldest first.
    /// </summary>
    public static Vector2[] Outline(IReadOnlyList<Vector2> points, IReadOnlyList<float> ages, float radius)
    {
        if (points.Count < 2 || ages.Count != points.Count)
        {
            return [];
        }

        var centre = new List<Vector2>();
        var age = new List<float>();
        for (var i = 0; i < points.Count - 1; i++)
        {
            var p0 = points[Math.Max(i - 1, 0)];
            var p3 = points[Math.Min(i + 2, points.Count - 1)];
            for (var s = 0; s < Subdivisions; s++)
            {
                var t = s / (float)Subdivisions;
                centre.Add(CatmullRom(p0, points[i], points[i + 1], p3, t));
                age.Add(ages[i] + ((ages[i + 1] - ages[i]) * t));
            }
        }

        centre.Add(points[^1]);
        age.Add(ages[^1]);

        var left = new Vector2[centre.Count];
        var right = new Vector2[centre.Count];
        var normal = new Vector2(0f, 1f);
        for (var i = 0; i < centre.Count; i++)
        {
            var tangent = centre[Math.Min(i + 1, centre.Count - 1)] - centre[Math.Max(i - 1, 0)];
            if (tangent.LengthSquared() > 1e-8f)
            {
                tangent = Vector2.Normalize(tangent);
                normal = new Vector2(-tangent.Y, tangent.X);
            }

            var half = radius * Math.Clamp(1f - (age[i] / Stroke.TrailWindowMs), 0f, 1f);
            left[i] = centre[i] + (normal * half);
            right[i] = centre[i] - (normal * half);
        }

        return [.. left, .. Enumerable.Reverse(right)];
    }

    /// <summary>Uniform Catmull-Rom between <paramref name="p1"/> and <paramref name="p2"/>, <paramref name="t"/> 0..1.</summary>
    private static Vector2 CatmullRom(Vector2 p0, Vector2 p1, Vector2 p2, Vector2 p3, float t)
    {
        var t2 = t * t;
        var t3 = t2 * t;
        return 0.5f * ((2f * p1)
            + ((p2 - p0) * t)
            + (((2f * p0) - (5f * p1) + (4f * p2) - p3) * t2)
            + (((3f * p1) - p0 - (3f * p2) + p3) * t3));
    }
}
