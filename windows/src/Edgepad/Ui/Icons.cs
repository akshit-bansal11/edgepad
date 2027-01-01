using System.Drawing.Drawing2D;
using System.Globalization;

namespace Edgepad.Ui;

/// <summary>
/// The design's line icons: the chosen set's path data on a 24-unit grid, stroked rather than filled, many of them
/// from Lucide (see Lucide-LICENSE.txt). Kept as the SVG strings themselves rather than hand-translated
/// into GDI+ calls, so an icon can be checked against its source by eye and a new one pasted in whole.
/// </summary>
internal static class Icons
{
    public const string Smartphone = "M9 2.5H15A2.5 2.5 0 0 1 17.5 5V19A2.5 2.5 0 0 1 15 21.5H9A2.5 2.5 0 0 1 6.5 19V5A2.5 2.5 0 0 1 9 2.5Z"
        + "M11 18.5H13";
    public const string Power = "M17.7 6.5A8.5 8.5 0 1 1 6.3 6.5M12 2.5V11.5";
    public const string Macro = "M21 5H3M10 12H3M10 19H3M15 12a1 1 0 0 1 1.52 -.86l5 3a1 1 0 0 1 0 1.72l-5 3a1 1 0 0 1 -1.52 -.86Z";
    public const string FileText = "M7 3H14L19 8V19A2 2 0 0 1 17 21H7A2 2 0 0 1 5 19V5A2 2 0 0 1 7 3ZM14 3V8H19";
    public const string Docs = "M6 3H14L19 8V19A2 2 0 0 1 17 21H6A2 2 0 0 1 4 19V5A2 2 0 0 1 6 3ZM14 3V8H19M8 13H15M8 17H13";
    public const string Unlink = "m18.84 12.25 1.72 -1.71h-.02a5.004 5.004 0 0 0 -.12 -7.07 5.006 5.006 0 0 0 -6.95 0l-1.72 1.71"
        + "M5.17 11.75l-1.71 1.71a5.004 5.004 0 0 0 .12 7.07 5.006 5.006 0 0 0 6.95 0l1.71 -1.71M8 2v3M2 8h3M16 19v3M19 16h3";
    public const string Check = "M4.5 12.5L9.5 17.5L19.5 7";
    public const string ChevronRight = "M9 5.5L15.5 12L9 18.5";
    public const string ChevronLeft = "M15 5.5L8.5 12L15 18.5";
    public const string ChevronDown = "M6 9l6 6 6 -6";
    public const string Settings = "M9.27 5.23L10.02 2.71Q12 1.6 13.98 2.71L14.73 5.23A7.3 7.3 0 0 1 16.5 6.25L19.06 5.64Q21 6.8 21.04 9.07"
        + "L19.23 10.98A7.3 7.3 0 0 1 19.23 13.02L21.04 14.93Q21 17.2 19.06 18.36L16.5 17.75A7.3 7.3 0 0 1 14.73 18.77L13.98 21.29"
        + "Q12 22.4 10.02 21.29L9.27 18.77A7.3 7.3 0 0 1 7.5 17.75L4.94 18.36Q3 17.2 2.96 14.93L4.77 13.02A7.3 7.3 0 0 1 4.77 10.98"
        + "L2.96 9.07Q3 6.8 4.94 5.64L7.5 6.25A7.3 7.3 0 0 1 9.27 5.23ZM9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z";
    // Edgepad icon library, keyboard (see Lucide-LICENSE.txt). Its square keys are round dots of the line's width.
    public const string Keyboard = "M2 7Q2 4 5 4L19 4Q22 4 22 7L22 17Q22 20 19 20L5 20Q2 20 2 17Z"
        + "M5.625 8.625h0.01M9.375 8.625h0.01M13.125 8.625h0.01M16.875 8.625h0.01"
        + "M7.125 12.375h0.01M10.875 12.375h0.01M14.625 12.375h0.01M18.375 12.375h0.01M9.75 16.125H14.25";
    public const string Plug = "M12 22v -5M9 8V2M15 8V2M18 8v5a4 4 0 0 1 -4 4h -4a4 4 0 0 1 -4 -4V8z";
    public const string Stats = "M7.5 5H16.5A2.5 2.5 0 0 1 19 7.5V16.5A2.5 2.5 0 0 1 16.5 19H7.5A2.5 2.5 0 0 1 5 16.5V7.5A2.5 2.5 0 0 1 7.5 5Z"
        + "M9 2V5M15 2V5M9 19V22M15 19V22M2 9H5M2 15H5M19 9H22M19 15H22M10 9H14A1 1 0 0 1 15 10V14A1 1 0 0 1 14 15H10A1 1 0 0 1 9 14V10"
        + "A1 1 0 0 1 10 9Z";
    public const string Code = "M4.5 4H19.5A2.5 2.5 0 0 1 22 6.5V17.5A2.5 2.5 0 0 1 19.5 20H4.5A2.5 2.5 0 0 1 2 17.5V6.5A2.5 2.5 0 0 1 4.5 4Z"
        + "M8.5 9L5.5 12L8.5 15M15.5 9L18.5 12L15.5 15M13 8.5L11 15.5";
    public const string Close = "M6 6L18 18M18 6L6 18";
    public const string Camera = "M5 9.5a7 7 0 1 0 14 0a7 7 0 1 0 -14 0ZM12 16.5V20M7 21H17M9.5 9.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0Z";

    public const string Eye = "M2.062 12.348a1 1 0 0 1 0 -.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1 -19.876 0"
        + "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0";
    // Edgepad icon library, wifi (see Lucide-LICENSE.txt). The dot is a small circle whose stroke fills it.
    public const string Wifi = "M5 12Q12 5.5 19 12M2 8.5Q12 -0.5 22 8.5M8.5 15.5Q12 12.5 15.5 15.5"
        + "M11.2 19a0.8 0.8 0 1 0 1.6 0a0.8 0.8 0 1 0 -1.6 0Z";
    public const string Shield = "M20 13c0 5 -3.5 7.5 -7.66 8.95a1 1 0 0 1 -.67 -.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1 -1"
        + "c2 0 4.5 -1.2 6.24 -2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z";
    public const string Download = "M4 15V19A2 2 0 0 0 6 21H18A2 2 0 0 0 20 19V15ZM12 3V14M7.5 9.5L12 14L16.5 9.5";
    public const string Send = "M21 3L3 9.5L9.3 12.2L16.2 7.8ZM21 3L16.2 7.8L11.8 14.7L14.5 21Z";
    // Edgepad icon library, qr-code (see Lucide-LICENSE.txt). Three filled squares: an inset square and a dot each.
    public const string QrCode = "M7.4 7.4H9.6V9.6H7.4ZM8.5 8.5h0.01M14.4 7.4H16.6V9.6H14.4ZM15.5 8.5h0.01"
        + "M7.4 14.4H9.6V16.6H7.4ZM8.5 15.5h0.01M14.4 14.4H14.6V14.6H14.4ZM16.4 16.4H16.6V16.6H16.4Z"
        + "M2.5 7.5V4.5Q2.5 2.5 4.5 2.5H7.5M16.5 2.5H19.5Q21.5 2.5 21.5 4.5V7.5"
        + "M21.5 16.5V19.5Q21.5 21.5 19.5 21.5H16.5M7.5 21.5H4.5Q2.5 21.5 2.5 19.5V16.5";
    public const string Refresh = "M19.5 12A7.5 7.5 0 1 1 17.3 6.7L19.5 9M19.5 4V9H14.5";
    public const string ChevronBack = "M15 5.5L8.5 12L15 18.5";
    public const string PhoneHome = "M5 12a7 7 0 1 0 14 0a7 7 0 1 0 -14 0Z";
    public const string PhoneRecents = "M7 5H17A2 2 0 0 1 19 7V17A2 2 0 0 1 17 19H7A2 2 0 0 1 5 17V7A2 2 0 0 1 7 5Z";
    public const string PhoneVolume = "M5 3H12A2 2 0 0 1 14 5V19A2 2 0 0 1 12 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3ZM17 9Q19 12 17 15M20 7Q23.5 12 20 17";
    public const string Shutter = "M4 8H7L9 5H15L17 8H20V19H4ZM9 13a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z";
    // Edgepad icon library, record (see Lucide-LICENSE.txt). Rings inside rings make the dot solid with strokes alone.
    // Lucide switch-camera (see Lucide-LICENSE.txt).
    public const string SwitchCamera = "M11 19H4a2 2 0 0 1 -2 -2V7a2 2 0 0 1 2 -2h5M13 5h7a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-5"
        + "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0ZM18 22l-3 -3l3 -3M6 2l3 3l-3 3";
    public const string RecordDot = "M2.75 12a9.25 9.25 0 1 0 18.5 0a9.25 9.25 0 1 0 -18.5 0Z"
        + "M9.125 12a2.875 2.875 0 1 0 5.75 0a2.875 2.875 0 1 0 -5.75 0Z"
        + "M10.5 12a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0ZM11.6 12a0.4 0.4 0 1 0 0.8 0a0.4 0.4 0 1 0 -0.8 0Z";
    public const string StopSquare = "M7 7H17V17H7Z";
    public const string Expand = "M4 9V4H9M15 4H20V9M20 15V20H15M9 20H4V15";
    public const string Shrink = "M9 4V9H4M20 9H15V4M15 20V15H20M4 15H9V20";
    public const string Volume = "M11 5L6.5 8.5H3V15.5H6.5L11 19ZM15.5 9A4.5 4.5 0 0 1 15.5 15M18.5 6A9 9 0 0 1 18.5 18";
    public const string VolumeOff = "M11 5L6.5 8.5H3V15.5H6.5L11 19ZM16 9.5L21 14.5M21 9.5L16 14.5";
    public const string Sun = "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0ZM12 2V4M12 20V22M4.9 4.9L6.3 6.3M17.7 17.7L19.1 19.1M2 12H4M20 12H22"
        + "M4.9 19.1L6.3 17.7M17.7 6.3L19.1 4.9";
    public const string Microphone = "M12 3A3 3 0 0 1 15 6V11A3 3 0 0 1 12 14A3 3 0 0 1 9 11V6A3 3 0 0 1 12 3Z"
        + "M5.5 11A6.5 6.5 0 0 0 18.5 11M12 17.5V21";
    public const string Grip = "M9 5h.01M9 12h.01M9 19h.01M15 5h.01M15 12h.01M15 19h.01";
    public const string Plus = "M5 12h14M12 5v14";
    // Edgepad icon library, folder-open (see Lucide-LICENSE.txt).
    public const string FolderOpen = "M2.5 20V5.75Q2.5 4 4.25 4H7.25Q9 4 10.12 5.344L10.38 5.656Q11.5 7 13.25 7H17.25Q19 7 19 8.75V11"
        + "M3.75 20Q2.5 20 2.925 18.824L5.325 12.176Q5.75 11 7 11H19.75Q21 11 20.605 12.186L18.395 18.814Q18 20 16.75 20Z";
    public const string Clipboard = "M18.8 8.8A4 4 0 1 0 13.2 3.2L4.8 11.8A6 6 0 1 0 13.3 20.2L21.6 11.7M16 6L7.6 14.6"
        + "A2 2 0 0 0 10.4 17.4L18.8 8.8";
    public const string Bell = "M6 16V10.5A6 6 0 0 1 18 10.5V16L19.5 18H4.5ZM10 21H14";
    public const string PhoneNotification = "M6.5 2.5H12.5A2.5 2.5 0 0 1 15 5V19A2.5 2.5 0 0 1 12.5 21.5H6.5A2.5 2.5 0 0 1 4 19V5"
        + "A2.5 2.5 0 0 1 6.5 2.5ZM8.5 18.5H10.5M18 7C20 9 20 13 18 15M20.5 4.5C23.5 8 23.5 14 20.5 17.5";
    public const string MessageCircle = "M7.9 20A9 9 0 1 0 4 16.1L2 22Z";
    public const string Mail = "M4.5 5H19.5A2.5 2.5 0 0 1 22 7.5V16.5A2.5 2.5 0 0 1 19.5 19H4.5A2.5 2.5 0 0 1 2 16.5V7.5A2.5 2.5 0 0 1 4.5 5Z"
        + "M3 7.5L12 13L21 7.5";
    public const string Trash = "M6 7L7 19A2 2 0 0 0 9 21H15A2 2 0 0 0 17 19L18 7ZM10 11V17M14 11V17M4 7H20M9 7V4H15V7";
    public const string Play = "M8 5.5V18.5L19 12Z";
    public const string Pause = "M7.5 5H9.5A1 1 0 0 1 10.5 6V18A1 1 0 0 1 9.5 19H7.5A1 1 0 0 1 6.5 18V6A1 1 0 0 1 7.5 5Z"
        + "M14.5 5H16.5A1 1 0 0 1 17.5 6V18A1 1 0 0 1 16.5 19H14.5A1 1 0 0 1 13.5 18V6A1 1 0 0 1 14.5 5Z";
    public const string Stop = "M8 6H16A2 2 0 0 1 18 8V16A2 2 0 0 1 16 18H8A2 2 0 0 1 6 16V8A2 2 0 0 1 8 6Z";

    /// <summary>The grid every path above is drawn on.</summary>
    private const float Grid = 24f;

    /// <summary>Parsed once each: the tray repaints its header thirty times a second while the ripple runs.</summary>
    private static readonly Dictionary<string, GraphicsPath> Parsed = [];

    /// <summary>
    /// Strokes <paramref name="icon"/> into <paramref name="box"/>. The stroke is given in grid units, as Lucide
    /// gives it, so a 16 px icon gets a line as much thinner than a 24 px one as the design's does.
    /// </summary>
    public static void Draw(Graphics graphics, string icon, RectangleF box, Color colour, float stroke = 1.75f)
    {
        if (!Parsed.TryGetValue(icon, out var path))
        {
            path = Parse(icon);
            Parsed[icon] = path;
        }

        var scale = Math.Min(box.Width, box.Height) / Grid;
        using var placed = (GraphicsPath)path.Clone();
        using (var matrix = new Matrix(scale, 0, 0, scale, box.X, box.Y))
        {
            placed.Transform(matrix);
        }

        using var pen = new Pen(colour, stroke * scale)
        {
            StartCap = LineCap.Round,
            EndCap = LineCap.Round,
            LineJoin = LineJoin.Round,
        };

        var smoothing = graphics.SmoothingMode;
        graphics.SmoothingMode = SmoothingMode.AntiAlias;
        graphics.DrawPath(pen, placed);
        graphics.SmoothingMode = smoothing;
    }

    /// <summary>
    /// SVG path data as a GraphicsPath: the move, line, horizontal, vertical, cubic, arc and close commands in
    /// both their absolute and relative forms, and the quadratic, which is every command these icons use.
    /// </summary>
    internal static GraphicsPath Parse(string data)
    {
        var path = new GraphicsPath();
        var reader = new PathReader(data);
        var current = PointF.Empty;
        var start = PointF.Empty;
        var command = 'M';

        while (reader.More())
        {
            if (reader.Command() is { } next)
            {
                command = next;
            }

            var relative = char.IsLower(command);
            var origin = relative ? current : PointF.Empty;
            switch (char.ToUpperInvariant(command))
            {
                case 'M':
                    path.StartFigure();
                    current = start = Offset(origin, reader.Number(), reader.Number());

                    // Pairs after a move are lines, in the same absolute or relative sense.
                    command = relative ? 'l' : 'L';
                    break;
                case 'L':
                    current = Line(path, current, Offset(origin, reader.Number(), reader.Number()));
                    break;
                case 'H':
                    current = Line(path, current, new PointF(reader.Number() + origin.X, current.Y));
                    break;
                case 'V':
                    current = Line(path, current, new PointF(current.X, reader.Number() + origin.Y));
                    break;
                case 'C':
                    var first = Offset(origin, reader.Number(), reader.Number());
                    var second = Offset(origin, reader.Number(), reader.Number());
                    var end = Offset(origin, reader.Number(), reader.Number());
                    path.AddBezier(current, first, second, end);
                    current = end;
                    break;
                case 'Q':
                    // A quadratic is the cubic whose handles sit two thirds of the way to its one control point.
                    var control = Offset(origin, reader.Number(), reader.Number());
                    var tip = Offset(origin, reader.Number(), reader.Number());
                    path.AddBezier(current, TwoThirds(current, control), TwoThirds(tip, control), tip);
                    current = tip;
                    break;
                case 'A':
                    var radius = reader.Number();
                    _ = reader.Number(); // The second radius: every Lucide arc is circular. See Arc.
                    _ = reader.Number(); // The rotation, which a circle does not have.
                    var large = reader.Number() != 0;
                    var clockwise = reader.Number() != 0;
                    var to = Offset(origin, reader.Number(), reader.Number());
                    Arc(path, current, to, radius, large, clockwise);
                    current = to;
                    break;
                case 'Z':
                    path.CloseFigure();
                    current = start;
                    break;
                default:
                    throw new FormatException($"Unsupported path command '{command}' in an icon");
            }
        }

        return path;
    }

    private static PointF Offset(PointF origin, float x, float y) => new(origin.X + x, origin.Y + y);

    private static PointF TwoThirds(PointF end, PointF control) =>
        new(end.X + ((control.X - end.X) * 2 / 3), end.Y + ((control.Y - end.Y) * 2 / 3));

    private static PointF Line(GraphicsPath path, PointF from, PointF to)
    {
        path.AddLine(from, to);
        return to;
    }

    /// <summary>
    /// An SVG arc as GDI+ draws one: SVG names the two ends and lets the flags pick the circle, GDI+ wants the
    /// circle and two angles. This is the spec's endpoint-to-centre conversion (SVG 1.1, appendix F.6.5) with
    /// the rotation and the second radius taken out.
    /// </summary>
    // ponytail: circles only, which is every arc Lucide draws. An elliptical or rotated arc would need the full
    // conversion and a Bézier approximation, since GDI+'s AddArc measures its angles differently on an ellipse.
    private static void Arc(GraphicsPath path, PointF from, PointF to, float radius, bool large, bool clockwise)
    {
        if (from == to)
        {
            return;
        }

        var r = (double)Math.Abs(radius);
        var halfX = (from.X - to.X) / 2.0;
        var halfY = (from.Y - to.Y) / 2.0;
        var squared = (halfX * halfX) + (halfY * halfY);
        if (r == 0)
        {
            path.AddLine(from, to);
            return;
        }

        // A radius too small to span the two ends is scaled up until it just does, as the spec requires.
        r = Math.Max(r, Math.Sqrt(squared));

        var reach = Math.Sqrt(Math.Max(0, ((r * r) - squared) / squared)) * (large == clockwise ? -1 : 1);
        var centreX = (reach * halfY) + ((from.X + to.X) / 2.0);
        var centreY = (-reach * halfX) + ((from.Y + to.Y) / 2.0);

        var begin = Math.Atan2(from.Y - centreY, from.X - centreX);
        var sweep = Math.Atan2(to.Y - centreY, to.X - centreX) - begin;
        if (clockwise && sweep < 0)
        {
            sweep += 2 * Math.PI;
        }
        else if (!clockwise && sweep > 0)
        {
            sweep -= 2 * Math.PI;
        }

        // GDI+ and SVG agree that angles grow clockwise on a y-down screen, so the angles carry over as they are.
        path.AddArc(
            (float)(centreX - r),
            (float)(centreY - r),
            (float)(r * 2),
            (float)(r * 2),
            (float)(begin * 180 / Math.PI),
            (float)(sweep * 180 / Math.PI));
    }

    /// <summary>Reads SVG path data a token at a time, where "1-14" is two numbers and ".7.7" is too.</summary>
    private sealed class PathReader(string data)
    {
        private int at;

        public bool More()
        {
            Skip();
            return at < data.Length;
        }

        /// <summary>The command letter here, or null when the data carries on with the last one's numbers.</summary>
        public char? Command()
        {
            Skip();
            return at < data.Length && char.IsLetter(data[at]) ? data[at++] : null;
        }

        public float Number()
        {
            Skip();
            var begin = at;
            if (at < data.Length && data[at] is '-' or '+')
            {
                at++;
            }

            var dot = false;
            while (at < data.Length && (char.IsDigit(data[at]) || (data[at] == '.' && !dot)))
            {
                dot |= data[at] == '.';
                at++;
            }

            if (at == begin)
            {
                throw new FormatException($"Expected a number at {begin} in an icon");
            }

            return float.Parse(data.AsSpan(begin, at - begin), NumberStyles.Float, CultureInfo.InvariantCulture);
        }

        private void Skip()
        {
            while (at < data.Length && (char.IsWhiteSpace(data[at]) || data[at] == ','))
            {
                at++;
            }
        }
    }
}
