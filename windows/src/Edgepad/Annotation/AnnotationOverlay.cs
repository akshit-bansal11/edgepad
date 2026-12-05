using System.ComponentModel;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Numerics;
using Edgepad.Injection;

namespace Edgepad.Annotation;

/// <summary>
/// The layer the strokes are drawn on: borderless, topmost, over the whole primary monitor, click-through and
/// never activated, so the owner keeps working under the ink. It is a per-pixel-alpha layered window drawn with
/// UpdateLayeredWindow, because WinForms' Opacity and TransparencyKey are all-or-nothing per window or per
/// colour and cannot show the highlighter's partial alpha over what is underneath.
/// </summary>
internal sealed class AnnotationOverlay : Form
{
    private const int WsExTransparent = 0x00000020;
    private const int WsExToolWindow = 0x00000080;
    private const int WsExLayered = 0x00080000;
    private const int WsExNoActivate = 0x08000000;

    private Canvas? canvas;

    public AnnotationOverlay()
    {
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.Manual;
        ShowInTaskbar = false;
        TopMost = true;

        // The layer is sized in pixels from the screen's own bounds; WinForms scaling would only fight that.
        AutoScaleMode = AutoScaleMode.None;
    }

    /// <summary>
    /// WS_EX_LAYERED for the per-pixel alpha, and the level readout's three for the rest: WS_EX_TRANSPARENT lets
    /// every click reach the window underneath, WS_EX_NOACTIVATE keeps focus where it was, and WS_EX_TOOLWINDOW
    /// keeps the layer out of Alt-Tab and the taskbar.
    /// </summary>
    protected override CreateParams CreateParams
    {
        get
        {
            var parameters = base.CreateParams;
            parameters.ExStyle |= WsExLayered | WsExTransparent | WsExNoActivate | WsExToolWindow;
            return parameters;
        }
    }

    /// <summary>The other half of not stealing focus: WinForms shows this with SW_SHOWNOACTIVATE.</summary>
    protected override bool ShowWithoutActivation => true;

    /// <summary>Repaints the whole layer with <paramref name="strokes"/> and the laser, and shows it if it is not up yet.</summary>
    public void Present(IReadOnlyList<Stroke> strokes, LaserFrame? laser, IReadOnlyList<PenLine> pens, Rectangle screen)
    {
        if (canvas is null || canvas.Size != screen.Size)
        {
            canvas?.Dispose();
            canvas = null;
            canvas = new Canvas(screen.Size);
        }

        canvas.Draw(strokes, laser, pens);
        canvas.Push(Handle, screen.Location);
        if (!Visible)
        {
            // Pushed first, so the layer appears with its ink rather than as one empty frame.
            Bounds = screen;
            Show();
        }
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            canvas?.Dispose();
            canvas = null;
        }

        base.Dispose(disposing);
    }

    /// <summary>
    /// A screen-sized DIB section held for the life of the layer, with a GDI+ bitmap over the same memory. Each
    /// repaint draws straight into the pixels UpdateLayeredWindow reads, so a stroke costs a clear and a redraw
    /// rather than a fresh 8 MB (33 MB at 4K) bitmap per point.
    /// </summary>
    private sealed class Canvas : IDisposable
    {
        private const uint DibRgbColours = 0;
        private const byte AcSrcOver = 0;
        private const byte AcSrcAlpha = 1;
        private const uint UlwAlpha = 2;

        private readonly nint dc;
        private readonly nint dib;
        private readonly nint previous;
        private readonly Bitmap bitmap;

        public Canvas(Size size)
        {
            Size = size;
            dc = NativeMethods.CreateCompatibleDC(0);
            if (dc == 0)
            {
                throw new InvalidOperationException("CreateCompatibleDC failed");
            }

            // A negative height is a top-down DIB: row 0 is the top, as GDI+ expects of the memory it is handed.
            var header = new BitmapInfoHeader(size.Width, -size.Height);
            dib = NativeMethods.CreateDIBSection(dc, in header, DibRgbColours, out var bits, 0, 0);
            if (dib == 0)
            {
                _ = NativeMethods.DeleteDC(dc);
                throw new InvalidOperationException($"CreateDIBSection failed for {size.Width}x{size.Height}");
            }

            previous = NativeMethods.SelectObject(dc, dib);

            // Premultiplied, which is what UpdateLayeredWindow's per-pixel alpha takes, so GDI+ writes it as is.
            bitmap = new Bitmap(size.Width, size.Height, size.Width * 4, PixelFormat.Format32bppPArgb, bits);
        }

        public Size Size { get; }

        public void Draw(IReadOnlyList<Stroke> strokes, LaserFrame? laser, IReadOnlyList<PenLine> pens)
        {
            using var g = Graphics.FromImage(bitmap);
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.Clear(Color.Transparent);
            foreach (var stroke in strokes)
            {
                if (!stroke.IsLaser)
                {
                    SignatureExport.Draw(g, stroke, Size.Width, Size.Height);
                }
            }

            foreach (var line in pens)
            {
                DrawPenLine(g, line);
            }

            if (laser is not null)
            {
                DrawLaser(g, laser);
            }
        }

        /// <summary>
        /// The laser pen's line: a wide faint halo, a red core and a white-ish centre, round caps and joins, all scaled by
        /// the line's alpha, which is what fades it after the finger lifts.
        /// </summary>
        private static void DrawPenLine(Graphics g, PenLine line)
        {
            if (line.Points.Length == 0 || line.Alpha <= 0f)
            {
                return;
            }

            var points = new PointF[line.Points.Length];
            for (var i = 0; i < points.Length; i++)
            {
                points[i] = new PointF(line.Points[i].X, line.Points[i].Y);
            }

            Stroke3(g, points, line.Radius * LaserGeometry.PenHaloWidthFactor, LaserGeometry.PenHaloArgb, line.Alpha);
            Stroke3(g, points, line.Radius * LaserGeometry.PenCoreWidthFactor, LaserGeometry.PenCoreArgb, line.Alpha);
            Stroke3(g, points, line.Radius * LaserGeometry.PenCentreWidthFactor, LaserGeometry.PenCentreArgb, line.Alpha);
        }

        private static void Stroke3(Graphics g, PointF[] points, float width, uint argb, float alpha)
        {
            using var pen = new System.Drawing.Pen(Faded(argb, alpha), Math.Max(1f, width))
            {
                StartCap = LineCap.Round,
                EndCap = LineCap.Round,
                LineJoin = LineJoin.Round,
            };
            if (points.Length == 1)
            {
                // A tap: a round dot of the same width.
                using var brush = new SolidBrush(pen.Color);
                g.FillEllipse(brush, points[0].X - (pen.Width / 2f), points[0].Y - (pen.Width / 2f), pen.Width, pen.Width);
                return;
            }

            g.DrawLines(pen, points);
        }

        /// <summary>
        /// A laser: one radial glow (white-hot centre, bright red, soft red haze: the shared stop table), always red
        /// whatever the pen's colour. The trail is one filled outline with a tail-to-head alpha gradient over a wider, softer
        /// halo, never stroked as segments, so no seams show. Every alpha is scaled by the frame's visibility, which is how
        /// a lost pen-up fades out.
        /// </summary>
        private static void DrawLaser(Graphics g, LaserFrame frame)
        {
            var point = new PointF(frame.Dot.X, frame.Dot.Y);

            // A tail on the dot has no direction for the gradient to run along.
            if (frame.Outline.Length >= 3 && (frame.Dot - frame.Tail).LengthSquared() >= 1f)
            {
                FillTrail(g, frame.HaloOutline, frame, point, (byte)Math.Round(255f * LaserGeometry.TrailHaloAlpha));
                FillTrail(g, frame.Outline, frame, point, 255);
            }

            var glow = frame.Radius * LaserGeometry.GlowRadiusFactor;
            using var disc = new GraphicsPath();
            disc.AddEllipse(point.X - glow, point.Y - glow, glow * 2f, glow * 2f);

            // A path gradient runs from 0 at the edge to 1 at the centre, the table the other way round.
            var stops = LaserGeometry.GlowStops;
            var blend = new ColorBlend(stops.Count);
            for (var i = 0; i < stops.Count; i++)
            {
                var stop = stops[stops.Count - 1 - i];
                blend.Positions[i] = 1f - stop.Offset;
                blend.Colors[i] = Faded(stop.Argb, frame.Visibility);
            }

            using var brush = new PathGradientBrush(disc) { CenterPoint = point, InterpolationColors = blend };
            g.FillPath(brush, disc);
        }

        private static void FillTrail(Graphics g, Vector2[] outline, LaserFrame frame, PointF head, byte headAlpha)
        {
            var polygon = new PointF[outline.Length];
            for (var i = 0; i < polygon.Length; i++)
            {
                polygon[i] = new PointF(outline[i].X, outline[i].Y);
            }

            var tailAlpha = (byte)Math.Round(headAlpha * (frame.TailAlpha / 255f));
            using var fade = new LinearGradientBrush(
                new PointF(frame.Tail.X, frame.Tail.Y),
                head,
                FadedAlpha(LaserGeometry.TrailArgb, tailAlpha, frame.Visibility),
                FadedAlpha(LaserGeometry.TrailArgb, headAlpha, frame.Visibility));
            g.FillPolygon(fade, polygon, FillMode.Winding);
        }

        /// <summary>The colour's own alpha times <paramref name="scale"/>.</summary>
        private static Color Faded(uint argb, float scale) =>
            Color.FromArgb((int)Math.Round(((argb >> 24) & 0xFF) * scale), (int)((argb >> 16) & 0xFF), (int)((argb >> 8) & 0xFF), (int)(argb & 0xFF));

        /// <summary>The colour's red, green and blue with <paramref name="alpha"/> times <paramref name="scale"/>.</summary>
        private static Color FadedAlpha(uint argb, int alpha, float scale) =>
            Color.FromArgb((int)Math.Round(alpha * scale), (int)((argb >> 16) & 0xFF), (int)((argb >> 8) & 0xFF), (int)(argb & 0xFF));

        public void Push(nint window, Point at)
        {
            var position = new NativePoint(at.X, at.Y);
            var size = new NativeSize(Size.Width, Size.Height);
            var origin = new NativePoint(0, 0);
            var blend = new BlendFunction(AcSrcOver, 255, AcSrcAlpha);
            if (!NativeMethods.UpdateLayeredWindow(window, 0, in position, in size, dc, in origin, 0, in blend, UlwAlpha))
            {
                throw new Win32Exception();
            }
        }

        public void Dispose()
        {
            bitmap.Dispose();
            _ = NativeMethods.SelectObject(dc, previous);
            _ = NativeMethods.DeleteObject(dib);
            _ = NativeMethods.DeleteDC(dc);
        }
    }
}

/// <summary>One laser's picture for one frame, taken under the board's lock: dot, size, fade, and the trail's outline.</summary>
internal sealed record LaserFrame(Vector2 Dot, float Radius, float Visibility, Vector2[] Outline, Vector2 Tail, byte TailAlpha, Vector2[] HaloOutline)
{
    /// <summary>The laser's picture at <paramref name="now"/>, or null once it has faded out or has no point.</summary>
    public static LaserFrame? Of(Stroke stroke, long now, int width, int height)
    {
        var visibility = LaserGeometry.Visibility(now, stroke.LastEventMs);
        if (visibility <= 0f)
        {
            return null;
        }

        var path = stroke.Path(width, height);
        if (path.Length == 0)
        {
            return null;
        }

        var radius = stroke.LaserRadiusPx(height);
        var (points, ages) = stroke.Trail(width, height, now);
        // Outline takes the half-width; the factors are widths.
        var outline = LaserGeometry.Outline(points, ages, radius * LaserGeometry.TrailWidthFactor / 2f);
        var halo = LaserGeometry.Outline(points, ages, radius * LaserGeometry.TrailHaloWidthFactor / 2f);

        // From nothing at the oldest point to the full colour at the dot.
        var tail = (byte)Math.Round(255f * Math.Clamp(1f - ((ages.Length > 0 ? ages[0] : 0f) / Stroke.TrailWindowMs), 0f, 1f));
        return new LaserFrame(path[^1], radius, visibility, outline, points.Length > 0 ? points[0] : path[^1], tail, halo);
    }
}

/// <summary>One laser pen line for one frame: its points in pixels, the dot radius its widths are multiples of, and how visible it is (1 down to 0).</summary>
internal sealed record PenLine(Vector2[] Points, float Radius, float Alpha)
{
    /// <summary>The line of <paramref name="stroke"/> at <paramref name="now"/> on the board's clock; null once it has faded out.</summary>
    public static PenLine? Of(Stroke stroke, long now, int width, int height)
    {
        var alpha = LaserGeometry.PenAlpha(now, stroke.ReleasedMs);
        return alpha <= 0f ? null : new PenLine(stroke.Path(width, height), stroke.LaserRadiusPx(height), alpha);
    }
}
