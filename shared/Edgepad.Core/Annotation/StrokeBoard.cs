using System.Numerics;
using Edgepad.Protocol;

namespace Edgepad.Annotation;

/// <summary>Whether strokes are being taken at all, and from where they may come.</summary>
internal enum BoardMode
{
    Off,

    /// <summary>The overlay is up and every tool draws on it.</summary>
    Annotate,

    /// <summary>Nothing is shown on this laptop and only the pen tool is accepted: a signature is a pen line.</summary>
    Sign,
}

/// <summary>What a stroke draws. Pen and Highlighter keep every point; Line, Arrow, Rectangle and Ellipse keep two.</summary>
internal enum StrokeTool
{
    Pen,
    Highlighter,
    Line,
    Arrow,
    Rectangle,
    Ellipse,

    /// <summary>A dot that follows the finger: it keeps only its latest point, is never stored in the board's strokes, and is gone at pen up.</summary>
    Laser,

    /// <summary>The laser plus a short fading trail: it keeps the points of the last <see cref="Stroke.TrailWindowMs"/> ms, is never stored, and is gone at pen up.</summary>
    LaserTrail,

    /// <summary>Removes every stroke its path touches; never stored itself. Undo brings the strokes back.</summary>
    Eraser,

    /// <summary>A freehand line that glows while the finger is down and fades after it lifts; never stored for undo.</summary>
    LaserPen,
}

/// <summary>A point as the phone sent it: 0 is the left/top edge of the laptop screen, 65535 the right/bottom.</summary>
internal readonly record struct NormPoint(ushort X, ushort Y);

/// <summary>
/// What the next stroke will look like, fixed when its finger goes down so a later change never repaints ink already
/// on the screen. Width and opacity are the phone's own numbers (SET PEN_WIDTH and PEN_OPACITY), kept as sent and
/// turned into pixels and alpha only where a stroke is drawn.
/// </summary>
/// <param name="Rgb">0xRRGGBB, from the palette or from <see cref="TryParseRgb"/>; nothing else can reach it.</param>
/// <param name="Width">1..100, in steps of 0.02% of the screen's height.</param>
/// <param name="Opacity">10..100 percent.</param>
internal readonly record struct PenStyle(int Rgb, int Width, int Opacity)
{
    /// <summary>
    /// 20 steps are 0.4% of the screen's height, the pen's width before the phone could choose, and a round number
    /// to send as the phone's default.
    /// </summary>
    public const int DefaultWidth = 20;

    /// <summary>Below this the width is the 0.1% floor: 1..4 are accepted and all mean 5, so a slider may start at 5.</summary>
    public const int MinWidth = 5;

    public const int MaxWidth = 100;

    public const int DefaultOpacity = 100;
    public const int MinOpacity = 10;
    public const int MaxOpacity = 100;

    /// <summary>The highlighter is this many times as wide as the pen is set to be, which is today's 2% against 0.4%.</summary>
    public const float HighlighterWidths = 5f;

    /// <summary>One width step is 0.02% of the screen's height, written as a divisor so 20 steps are exactly 0.004.</summary>
    private const float WidthStep = 5000f;

    /// <summary>Black, the first palette colour, at the default width and fully opaque.</summary>
    public static PenStyle Default { get; } = new(0x000000, DefaultWidth, DefaultOpacity);

    public static bool IsWidth(int value) => value is >= 1 and <= MaxWidth;

    public static bool IsOpacity(int value) => value is >= MinOpacity and <= MaxOpacity;

    /// <summary>The pen's width as a share of the screen's height, 0.001 to 0.02.</summary>
    public float PenShare => Math.Max(MinWidth, Width) / WidthStep;

    /// <summary>
    /// Exactly six hex digits, either case, and nothing around them: no "#", no sign, no space, no "0x". Parsed by
    /// hand because the number parsers in the framework accept more than that, and this one string is the phone's
    /// to choose.
    /// </summary>
    public static bool TryParseRgb(string? text, out int rgb)
    {
        rgb = 0;
        if (text is not { Length: 6 } || !text.All(char.IsAsciiHexDigit))
        {
            return false;
        }

        rgb = Convert.ToInt32(text, 16);
        return true;
    }
}

/// <summary>
/// One finger-down to finger-up. Freehand tools keep every point; the shape tools keep the down point and the
/// latest one, because a shape is only ever its two corners; the laser keeps only the latest point, the trailing laser its latest few.
/// </summary>
internal sealed class Stroke(StrokeTool tool, PenStyle style)
{
    /// <summary>
    /// The highlighter is translucent so the text under it stays readable: 35% of its colour, times the opacity the
    /// phone set. It is stroked once per path, so an overlapping stretch of one stroke is not darker than the rest.
    /// </summary>
    public const float HighlighterAlpha = 0.35f;

    /// <summary>The arrow head's wings are this many pen widths long.</summary>
    private const float HeadWidths = 4f;

    /// <summary>Radians between the shaft and a wing, a little under 30 degrees.</summary>
    private const float HeadAngle = 0.5f;

    public StrokeTool Tool { get; } = tool;

    public PenStyle Style { get; } = style;

    /// <summary>The colour as 0xRRGGBB, without the alpha <see cref="Alpha"/> gives it.</summary>
    public int Rgb => Style.Rgb;

    /// <summary>The ink's alpha, 0..255: the opacity the phone set, and for the highlighter that of its 35%.</summary>
    public byte Alpha =>
        (byte)Math.Round(255f * (Tool == StrokeTool.Highlighter ? HighlighterAlpha : 1f) * Style.Opacity / 100f);

    public List<NormPoint> Points { get; } = [];

    /// <summary>How long a point stays in the trailing laser's trail, in milliseconds.</summary>
    public const int TrailWindowMs = 250;

    /// <summary>The glow's radius as a multiple of the dot's.</summary>
    public const float LaserGlow = 1.8f;

    /// <summary>When each of <see cref="Points"/> arrived (laser strokes only), same order and length.</summary>
    public List<long> PointMs { get; } = [];

    /// <summary>When the last PEN event of this stroke arrived; the laser's watchdog runs from it.</summary>
    public long LastEventMs { get; private set; }

    /// <summary>Either laser: sized from the pen width, never stored.</summary>
    public bool IsLaser => Tool is StrokeTool.Laser or StrokeTool.LaserTrail;

    /// <summary>The laser dot's radius in pixels: 0.05% of the screen's height per width step (10, 15, 20 are 0.5, 0.75, 1.0%), at least 2.</summary>
    public float LaserRadiusPx(int height) => Math.Max(2f, Style.Width * 0.0005f * height);

    private bool IsShape => Tool is StrokeTool.Line or StrokeTool.Arrow or StrokeTool.Rectangle or StrokeTool.Ellipse;

    /// <summary>When the laser pen's finger lifted, on the board's clock; null while it is down and for every other tool.</summary>
    public long? ReleasedMs { get; internal set; }

    /// <summary>
    /// The line this stroke's ink follows, for the eraser's hit test: the points, closed into the box's outline for a
    /// rectangle or ellipse (an ellipse is hit on its box, ponytail: close enough for an eraser's reach).
    /// </summary>
    private List<NormPoint> HitLine()
    {
        if (Tool is StrokeTool.Rectangle or StrokeTool.Ellipse && Points.Count >= 2)
        {
            var (a, b) = (Points[0], Points[1]);
            return [a, new NormPoint(b.X, a.Y), b, new NormPoint(a.X, b.Y), a];
        }

        return Points;
    }

    /// <summary>True when the eraser's segment <paramref name="from"/> to <paramref name="to"/> comes within <paramref name="reach"/> (0..65535 units) of this stroke's line.</summary>
    internal bool Touches(NormPoint from, NormPoint to, float reach)
    {
        var line = HitLine();
        if (line.Count == 0)
        {
            return false;
        }

        if (line.Count == 1)
        {
            return SegmentDistance(from, to, line[0], line[0]) <= reach;
        }

        for (var i = 0; i < line.Count - 1; i++)
        {
            if (SegmentDistance(from, to, line[i], line[i + 1]) <= reach)
            {
                return true;
            }
        }

        return false;
    }

    private static float SegmentDistance(NormPoint a, NormPoint b, NormPoint c, NormPoint d)
    {
        var (p, q, r, s) = (ToVector(a), ToVector(b), ToVector(c), ToVector(d));
        return Crosses(p, q, r, s)
            ? 0f
            : MathF.Min(
                MathF.Min(PointToSegment(p, r, s), PointToSegment(q, r, s)),
                MathF.Min(PointToSegment(r, p, q), PointToSegment(s, p, q)));
    }

    private static Vector2 ToVector(NormPoint p) => new(p.X, p.Y);

    private static float PointToSegment(Vector2 p, Vector2 a, Vector2 b)
    {
        var ab = b - a;
        var length = ab.LengthSquared();
        var t = length < 1e-9f ? 0f : Math.Clamp(Vector2.Dot(p - a, ab) / length, 0f, 1f);
        return Vector2.Distance(p, a + (ab * t));
    }

    private static bool Crosses(Vector2 p, Vector2 q, Vector2 r, Vector2 s)
    {
        var d1 = Cross(q - p, r - p);
        var d2 = Cross(q - p, s - p);
        var d3 = Cross(s - r, p - r);
        var d4 = Cross(s - r, q - r);
        return d1 * d2 < 0f && d3 * d4 < 0f;
    }

    private static float Cross(Vector2 a, Vector2 b) => (a.X * b.Y) - (a.Y * b.X);

    /// <summary>The width as a share of the screen's height, so a stroke looks alike on any display; at least one pixel.</summary>
    public float WidthPx(int height) =>
        Math.Max(1f, Style.PenShare * (Tool == StrokeTool.Highlighter ? PenStyle.HighlighterWidths : 1f) * height);

    /// <summary>The points in pixels of a <paramref name="width"/> by <paramref name="height"/> screen.</summary>
    public Vector2[] Path(int width, int height) =>
        [.. Points.Select(p => new Vector2(p.X / 65535f * (width - 1), p.Y / 65535f * (height - 1)))];

    /// <summary>
    /// The outer ends of an arrow head, which meet the tip at the shaft's end. Empty for anything but an arrow,
    /// and for an arrow with no length yet, which has no direction to point in.
    /// </summary>
    public Vector2[] ArrowWings(int width, int height)
    {
        var path = Path(width, height);
        if (Tool != StrokeTool.Arrow || path.Length < 2 || path[1] == path[0])
        {
            return [];
        }

        var back = Vector2.Normalize(path[0] - path[1]) * (HeadWidths * WidthPx(height));
        return [path[1] + Rotate(back, HeadAngle), path[1] + Rotate(back, -HeadAngle)];
    }

    /// <summary>The box the ink fills, half the stroke's width beyond every point; null before any point.</summary>
    public (Vector2 Min, Vector2 Max)? Ink(int width, int height)
    {
        var points = Path(width, height).Concat(ArrowWings(width, height)).ToArray();
        if (points.Length == 0)
        {
            return null;
        }

        var half = new Vector2(WidthPx(height) / 2f);
        return (points.Aggregate(Vector2.Min) - half, points.Aggregate(Vector2.Max) + half);
    }

    /// <summary>A shape keeps two points: the down point, then wherever the finger is now.</summary>
    internal void Extend(NormPoint point, long nowMs = 0)
    {
        if (IsLaser)
        {
            LastEventMs = nowMs;
        }

        if (Tool == StrokeTool.Laser)
        {
            Points.Clear();
            PointMs.Clear();
            Points.Add(point);
            PointMs.Add(nowMs);
        }
        else if (Tool == StrokeTool.LaserTrail)
        {
            Points.Add(point);
            PointMs.Add(nowMs);
            TrimTrail(nowMs);
        }
        else if (IsShape && Points.Count > 1)
        {
            Points[1] = point;
        }
        else
        {
            Points.Add(point);
        }
    }

    /// <summary>Drops the trail's points older than <see cref="TrailWindowMs"/>, always keeping the newest (the dot).</summary>
    internal void TrimTrail(long nowMs)
    {
        if (Tool != StrokeTool.LaserTrail)
        {
            return;
        }

        var drop = 0;
        while (drop < Points.Count - 1 && nowMs - PointMs[drop] > TrailWindowMs)
        {
            drop++;
        }

        Points.RemoveRange(0, drop);
        PointMs.RemoveRange(0, drop);
    }

    /// <summary>
    /// The trail as pixels with each point's age in ms, oldest first, trimmed to the window. Empty when the finger
    /// has rested for the whole window: only the dot is left then.
    /// </summary>
    public (Vector2[] Points, float[] Ages) Trail(int width, int height, long nowMs)
    {
        TrimTrail(nowMs);
        if (Tool != StrokeTool.LaserTrail || Points.Count < 2)
        {
            return ([], []);
        }

        return (Path(width, height), [.. PointMs.Select(t => (float)(nowMs - t))]);
    }

    private static Vector2 Rotate(Vector2 v, float radians)
    {
        var (sin, cos) = MathF.SinCos(radians);
        return new Vector2((v.X * cos) - (v.Y * sin), (v.X * sin) + (v.Y * cos));
    }
}

/// <summary>
/// The strokes of one annotate or sign session, and the rules for which PEN frame may change them. Pure: no
/// window and no drawing, so the overlay and the signature export both read it and a test can drive it.
/// </summary>
internal sealed class StrokeBoard
{
    /// <summary>
    /// A held finger sends a point every few milliseconds and nothing else bounds a stroke, so one is capped
    /// rather than left to grow until the process does.
    /// </summary>
    internal const int MaxPointsPerStroke = 20_000;

    /// <summary>
    /// The whole board's ceiling. The per-stroke cap alone bounds nothing: every PEN down starts a new stroke,
    /// so a stream of them would grow the board, and every redraw, without end. Past it new ink is dropped
    /// until Undo or Clear makes room, rather than old ink being thrown away unasked.
    /// </summary>
    internal const int MaxPointsPerBoard = 200_000;

    /// <summary>The eraser reaches this far (0..65535 units, about 1% of the screen) either side of its path.</summary>
    internal const float EraseReach = 650f;

    private readonly List<Stroke> strokes = [];
    private readonly List<Stroke> fading = [];

    // What Undo takes back, newest last: a stroke that was added (Removed null), or the strokes an eraser pass removed.
    private readonly List<(Stroke? Added, List<(int Index, Stroke Stroke)>? Removed)> history = [];
    private readonly Func<long> nowMs;

    // The points held in strokes, so the board ceiling is checked without walking every stroke per frame.
    private int committedPoints;

    /// <param name="clock">Milliseconds, monotonic; tests pass a fake. Defaults to <see cref="Environment.TickCount64"/>.</param>
    public StrokeBoard(Func<long>? clock = null) => nowMs = clock ?? (() => Environment.TickCount64);

    public BoardMode Mode { get; private set; }

    /// <summary>Now on the board's clock, for the overlay's redraws.</summary>
    public long NowMs => nowMs();

    /// <summary>True while a laser still shows anything: the overlay's redraw timer runs exactly this long.</summary>
    public bool LaserVisible(long now) =>
        (Active is { IsLaser: true } laser && !LaserGeometry.IsFinished(now, laser.LastEventMs))
        || Active is { Tool: StrokeTool.LaserPen }
        || fading.Count > 0;

    public StrokeTool Tool { get; private set; } = StrokeTool.Pen;

    /// <summary>The colour, width and opacity the next stroke takes. They outlive <see cref="Begin"/>, as the colour always did, and end with the board.</summary>
    public PenStyle Style { get; private set; } = PenStyle.Default;

    /// <summary>The strokes whose finger has lifted, oldest first.</summary>
    public IReadOnlyList<Stroke> Strokes => strokes;

    /// <summary>The laser pen lines whose finger has lifted and that are still fading, oldest first; see <see cref="Prune"/>.</summary>
    public IReadOnlyList<Stroke> Fading => fading;

    /// <summary>Drops the laser pen lines that have faded out by <paramref name="now"/>. The overlay calls it on each redraw.</summary>
    public void Prune(long now) =>
        fading.RemoveAll(s => s.ReleasedMs is { } at && now - at >= LaserGeometry.PenHoldMs + LaserGeometry.PenFadeMs);

    /// <summary>The stroke under the finger now: drawn by the overlay, but not yet undoable or exportable.</summary>
    public Stroke? Active { get; private set; }

    /// <summary>Starts a session from nothing, so the last session's strokes never leak into this one.</summary>
    public void Begin(BoardMode mode)
    {
        strokes.Clear();
        fading.Clear();
        history.Clear();
        erasing = [];
        committedPoints = 0;
        Active = null;
        Mode = mode;
        Tool = StrokeTool.Pen;
    }

    /// <summary>Ends the session and throws its strokes away.</summary>
    public void End() => Begin(BoardMode.Off);

    /// <summary>
    /// One of the begin, end, undo, clear and tool actions. False means dropped: an action this board does not take, or
    /// one the mode refuses. SIGN_SAVE is not one of these; the laptop's annotator exports the signature itself.
    /// </summary>
    public bool Apply(ActionId id)
    {
        switch (id)
        {
            case ActionId.AnnotateBegin:
                Begin(BoardMode.Annotate);
                return true;
            case ActionId.SignBegin:
                Begin(BoardMode.Sign);
                return true;
            case ActionId.AnnotateEnd:
                // Ends a signature too: the phone has one way out of either surface.
                End();
                return true;
            case ActionId.AnnotateUndo:
                return Undo();
            case ActionId.AnnotateClear:
                return Clear();
            case ActionId.ToolPen:
                return SetTool(StrokeTool.Pen);
            case ActionId.ToolHighlighter:
                return SetTool(StrokeTool.Highlighter);
            case ActionId.ToolLine:
                return SetTool(StrokeTool.Line);
            case ActionId.ToolArrow:
                return SetTool(StrokeTool.Arrow);
            case ActionId.ToolRectangle:
                return SetTool(StrokeTool.Rectangle);
            case ActionId.ToolEllipse:
                return SetTool(StrokeTool.Ellipse);
            case ActionId.ToolLaser:
                return SetTool(StrokeTool.Laser);
            case ActionId.ToolLaserTrail:
                return SetTool(StrokeTool.LaserTrail);
            case ActionId.ToolEraser:
                return SetTool(StrokeTool.Eraser);
            case ActionId.ToolLaserPen:
                return SetTool(StrokeTool.LaserPen);
            default:
                return false;
        }
    }

    /// <summary>False when the tool is not allowed in this mode, so the caller counts the frame as dropped.</summary>
    public bool SetTool(StrokeTool tool)
    {
        if (Mode == BoardMode.Off || (Mode == BoardMode.Sign && tool != StrokeTool.Pen))
        {
            return false;
        }

        Tool = tool;
        return true;
    }

    /// <summary>False when <paramref name="index"/> is not in the palette.</summary>
    public bool SetColour(int index)
    {
        if (Palette.Colour(index) is not { } rgb)
        {
            return false;
        }

        Style = Style with { Rgb = rgb };
        return true;
    }

    /// <summary>Any 0xRRGGBB: the caller has already checked it came from <see cref="PenStyle.TryParseRgb"/>.</summary>
    public bool SetRgb(int rgb)
    {
        if (rgb is < 0 or > 0xFFFFFF)
        {
            return false;
        }

        Style = Style with { Rgb = rgb };
        return true;
    }

    /// <summary>False, and nothing changes, unless <paramref name="width"/> is 1..100.</summary>
    public bool SetWidth(int width)
    {
        if (!PenStyle.IsWidth(width))
        {
            return false;
        }

        Style = Style with { Width = width };
        return true;
    }

    /// <summary>False, and nothing changes, unless <paramref name="opacity"/> is 10..100.</summary>
    public bool SetOpacity(int opacity)
    {
        if (!PenStyle.IsOpacity(opacity))
        {
            return false;
        }

        Style = Style with { Opacity = opacity };
        return true;
    }

    /// <summary>Takes back the last finished stroke, or puts back what the last eraser pass removed. False when there is nothing or no session.</summary>
    public bool Undo()
    {
        if (Mode == BoardMode.Off || history.Count == 0)
        {
            return false;
        }

        var (added, removed) = history[^1];
        history.RemoveAt(history.Count - 1);
        if (removed is not null)
        {
            // Last removed first, so each insert lands where the stroke stood when it went.
            foreach (var (index, stroke) in Enumerable.Reverse(removed))
            {
                strokes.Insert(Math.Min(index, strokes.Count), stroke);
                committedPoints += stroke.Points.Count;
            }
        }
        else if (added is not null && strokes.Remove(added))
        {
            committedPoints -= added.Points.Count;
        }

        return true;
    }

    /// <summary>Empties the board, a stroke in progress included. False outside a session.</summary>
    public bool Clear()
    {
        if (Mode == BoardMode.Off)
        {
            return false;
        }

        history.Clear();
        erasing = [];
        fading.Clear();
        strokes.Clear();
        committedPoints = 0;
        Active = null;
        return true;
    }

    /// <summary>
    /// One PEN frame. False means dropped: no session, a state that is not up/down/move (a newer phone may add
    /// states), or a move or up with no finger down. An up commits the stroke, and a down while one is still
    /// open commits that one first, because the up that would have ended it was lost.
    /// </summary>
    public bool Pen(ushort x, ushort y, byte state)
    {
        if (Mode == BoardMode.Off)
        {
            return false;
        }

        var point = new NormPoint(x, y);
        switch (state)
        {
            case 1:
                Commit();
                if (committedPoints >= MaxPointsPerBoard)
                {
                    return false;
                }

                Active = new Stroke(Tool, Style);
                if (Active.IsLaser)
                {
                    Active.Extend(point, nowMs());
                }
                else
                {
                    Active.Points.Add(point);
                }

                if (Tool == StrokeTool.Eraser)
                {
                    Erase(point, point);
                }

                return true;
            case 2 when Active is not null:
                if (Active.Points.Count >= MaxPointsPerStroke
                    || committedPoints + Active.Points.Count >= MaxPointsPerBoard)
                {
                    return false;
                }

                var previous = Active.Points.Count > 0 ? Active.Points[^1] : point;
                Active.Extend(point, nowMs());
                if (Active.Tool == StrokeTool.Eraser)
                {
                    Erase(previous, point);
                }

                return true;
            case 0 when Active is not null:
                var last = Active.Points.Count > 0 ? Active.Points[^1] : point;
                Active.Extend(point, nowMs());
                if (Active.Tool == StrokeTool.Eraser)
                {
                    Erase(last, point);
                }

                Commit();
                return true;
            default:
                return false;
        }
    }

    // What the eraser has taken since its finger went down; one Undo puts all of it back.
    private List<(int Index, Stroke Stroke)> erasing = [];

    private void Erase(NormPoint from, NormPoint to)
    {
        for (var i = strokes.Count - 1; i >= 0; i--)
        {
            if (strokes[i].Touches(from, to, EraseReach))
            {
                erasing.Add((i, strokes[i]));
                committedPoints -= strokes[i].Points.Count;
                strokes.RemoveAt(i);
            }
        }
    }

    // Erased ink lives on only for Undo: past a board's worth of it, the oldest steps are forgotten.
    private void ForgetOldErasures()
    {
        var held = history.Sum(step => step.Removed?.Sum(gone => gone.Stroke.Points.Count) ?? 0);
        while (held > MaxPointsPerBoard)
        {
            held -= history[0].Removed?.Sum(gone => gone.Stroke.Points.Count) ?? 0;
            history.RemoveAt(0);
        }
    }

    /// <summary>How many steps Undo still holds.</summary>
    internal int UndoSteps => history.Count;

    private void Commit()
    {
        if (Active is { Tool: StrokeTool.Eraser })
        {
            if (erasing.Count > 0)
            {
                history.Add((null, erasing));
                ForgetOldErasures();
            }

            erasing = [];
            Active = null;
        }
        else if (Active is { Tool: StrokeTool.LaserPen } pen)
        {
            // Kept only to fade; never undoable and never exported.
            pen.ReleasedMs = nowMs();
            fading.Add(pen);
            Active = null;
        }
        else if (Active is { IsLaser: true })
        {
            Active = null;
        }
        else if (Active is not null)
        {
            strokes.Add(Active);
            history.Add((Active, null));
            committedPoints += Active.Points.Count;
            Active = null;
        }
    }
}
