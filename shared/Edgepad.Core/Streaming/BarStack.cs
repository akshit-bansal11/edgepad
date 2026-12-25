using System.Drawing;

namespace Edgepad.Streaming;

/// <summary>Where the "connected from away" bars go: centred at the bottom of the work area, the first lowest.</summary>
internal static class BarStack
{
    public static Rectangle[] Place(Rectangle work, IReadOnlyList<Size> bars, int gap)
    {
        var placed = new Rectangle[bars.Count];
        var bottom = work.Bottom - gap;
        for (var i = 0; i < bars.Count; i++)
        {
            var size = bars[i];
            bottom -= size.Height;

            // A bar wider or a stack taller than the screen keeps its start and its Stop on it.
            var left = Math.Max(work.Left, work.Left + ((work.Width - size.Width) / 2));
            placed[i] = new Rectangle(new Point(left, Math.Max(work.Top, bottom)), size);
            bottom -= gap;
        }

        return placed;
    }
}
