using System.Numerics;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Media;
using Avalonia.Media.Immutable;
using Edgepad.Annotation;
using Edgepad.Native;

namespace Edgepad.Ui;

/// <summary>
/// The layer the strokes are drawn on: borderless, topmost, over the whole primary screen, click-through and never
/// activated, so the owner keeps working under the ink. Avalonia runs on X11 on Linux (XWayland under a Wayland
/// session), so this is an X11 window: Topmost is _NET_WM_STATE_ABOVE (Avalonia's X11Window.SetTopmost sets exactly
/// that atom, so it is not set again here), the transparency is an ARGB visual that needs a compositor, and the
/// click-through is an empty input shape set through <see cref="X11"/>. Built once, hidden, and only ever touched on
/// the UI thread.
/// </summary>
internal sealed class AnnotationOverlay : Window
{
    private readonly Layer layer = new();

    public AnnotationOverlay()
    {
        Title = LinuxStrings.Annotate_OverlayTitle;
        WindowDecorations = WindowDecorations.None;
        WindowStartupLocation = WindowStartupLocation.Manual;
        Topmost = true;
        ShowActivated = false;
        ShowInTaskbar = false;
        CanResize = false;
        Background = Brushes.Transparent;
        TransparencyLevelHint = [WindowTransparencyLevel.Transparent];
        Content = layer;
    }

    /// <summary>
    /// Makes the window click-through and checks it will be see-through, before it is ever shown, so it never once
    /// covers the screen opaque or eats a click. Null when it can be used, else why not.
    /// </summary>
    public string? Prepare()
    {
        var handle = TryGetPlatformHandle();
        return Annotator.Refusal(
            handle?.HandleDescriptor,
            ActualTransparencyLevel == WindowTransparencyLevel.Transparent,
            () => handle is not null && X11.ClickThrough((nuint)handle.Handle));
    }

    /// <summary>
    /// Draws <paramref name="strokes"/> and the <paramref name="laser"/> over <paramref name="bounds"/> (the primary
    /// screen, in physical pixels) and shows the window if it is not up yet. Bounds are set every time, so a
    /// resolution change is followed.
    /// </summary>
    public void Present(IReadOnlyList<Stroke> strokes, LaserFrame? laser, IReadOnlyList<PenLine> pens, PixelRect bounds)
    {
        layer.Paint(strokes, laser, pens, bounds.Size);
        if (Position != bounds.Position)
        {
            Position = bounds.Position;
        }

        // The window's own scaling is the one Avalonia turns these into pixels with.
        Width = bounds.Width / RenderScaling;
        Height = bounds.Height / RenderScaling;
        if (!IsVisible)
        {
            Show();
        }
    }

    /// <summary>Hides the window and lets go of its strokes.</summary>
    public void Withdraw()
    {
        layer.Paint([], null, [], default);
        Hide();
    }

    /// <summary>Draws the strokes in screen pixels, scaled back to the window's units.</summary>
    private sealed class Layer : Control
    {
        // One radial glow from the shared stop table (offset 0 is the centre, as in Avalonia).
        private static readonly RadialGradientBrush LaserGlowBrush = new()
        {
            GradientStops = [.. LaserGeometry.GlowStops.Select(stop => new GradientStop(Argb(stop.Argb), stop.Offset))],
        };

        private IReadOnlyList<Stroke> strokes = [];
        private LaserFrame? laser;
        private IReadOnlyList<PenLine> pens = [];
        private PixelSize screen;

        private static Color Argb(uint argb) =>
            Color.FromArgb((byte)((argb >> 24) & 0xFF), (byte)((argb >> 16) & 0xFF), (byte)((argb >> 8) & 0xFF), (byte)(argb & 0xFF));

        /// <summary>
        /// The laser: one radial glow (white-hot centre, bright red, soft red haze), always red whatever the pen's colour.
        /// The trail is one filled outline, alpha fading from tail to head over a wider, softer halo; it is never stroked as
        /// segments.
        /// </summary>
        private static void DrawLaser(DrawingContext context, LaserFrame frame)
        {
            using var faded = context.PushOpacity(frame.Visibility);
            var dot = new Point(frame.Dot.X, frame.Dot.Y);

            if (frame.Outline.Length >= 3)
            {
                FillTrail(context, frame.HaloOutline, frame, dot, LaserGeometry.TrailHaloAlpha);
                FillTrail(context, frame.Outline, frame, dot, 1f);
            }

            var glow = frame.Radius * LaserGeometry.GlowRadiusFactor;
            context.DrawEllipse(LaserGlowBrush, null, dot, glow, glow);
        }

        private static void FillTrail(DrawingContext context, Vector2[] outline, LaserFrame frame, Point dot, float scale)
        {
            var geometry = new StreamGeometry();
            using (var ctx = geometry.Open())
            {
                ctx.BeginFigure(new Point(outline[0].X, outline[0].Y), true);
                for (var i = 1; i < outline.Length; i++)
                {
                    ctx.LineTo(new Point(outline[i].X, outline[i].Y));
                }

                ctx.EndFigure(true);
            }

            var colour = Argb(LaserGeometry.TrailArgb);
            var fade = new LinearGradientBrush
            {
                StartPoint = new RelativePoint(frame.Tail.X, frame.Tail.Y, RelativeUnit.Absolute),
                EndPoint = new RelativePoint(dot, RelativeUnit.Absolute),
                GradientStops =
                [
                    new GradientStop(Color.FromArgb((byte)Math.Round(frame.TailAlpha * scale), colour.R, colour.G, colour.B), 0),
                    new GradientStop(Color.FromArgb((byte)Math.Round(255f * scale), colour.R, colour.G, colour.B), 1),
                ],
            };
            context.DrawGeometry(fade, null, geometry);
        }

        /// <summary>The laser pen's line: halo, core and centre strokes with round caps and joins, all scaled by the line's alpha.</summary>
        private static void DrawPenLine(DrawingContext context, PenLine line)
        {
            if (line.Points.Length == 0 || line.Alpha <= 0f)
            {
                return;
            }

            using var faded = context.PushOpacity(line.Alpha);
            if (line.Points.Length == 1)
            {
                var at = new Point(line.Points[0].X, line.Points[0].Y);
                var half = line.Radius * LaserGeometry.PenCoreWidthFactor / 2.0;
                context.DrawEllipse(new ImmutableSolidColorBrush(Argb(LaserGeometry.PenCoreArgb)), null, at, half, half);
                return;
            }

            var geometry = new StreamGeometry();
            using (var ctx = geometry.Open())
            {
                ctx.BeginFigure(new Point(line.Points[0].X, line.Points[0].Y), false);
                for (var i = 1; i < line.Points.Length; i++)
                {
                    ctx.LineTo(new Point(line.Points[i].X, line.Points[i].Y));
                }

                ctx.EndFigure(false);
            }

            Stroke3(context, geometry, line.Radius * LaserGeometry.PenHaloWidthFactor, LaserGeometry.PenHaloArgb);
            Stroke3(context, geometry, line.Radius * LaserGeometry.PenCoreWidthFactor, LaserGeometry.PenCoreArgb);
            Stroke3(context, geometry, line.Radius * LaserGeometry.PenCentreWidthFactor, LaserGeometry.PenCentreArgb);
        }

        private static void Stroke3(DrawingContext context, StreamGeometry geometry, double width, uint argb) =>
            context.DrawGeometry(
                null,
                new Pen(new ImmutableSolidColorBrush(Argb(argb)), Math.Max(1.0, width), null, PenLineCap.Round, PenLineJoin.Round),
                geometry);

        public void Paint(IReadOnlyList<Stroke> next, LaserFrame? nextLaser, IReadOnlyList<PenLine> nextPens, PixelSize size)
        {
            strokes = next;
            laser = nextLaser;
            pens = nextPens;
            screen = size;
            InvalidateVisual();
        }

        public override void Render(DrawingContext context)
        {
            var scale = 1 / (TopLevel.GetTopLevel(this)?.RenderScaling ?? 1);
            using (context.PushTransform(Matrix.CreateScale(scale, scale)))
            {
                foreach (var stroke in strokes)
                {
                    SignatureExport.Draw(context, stroke, screen.Width, screen.Height);
                }

                foreach (var line in pens)
                {
                    DrawPenLine(context, line);
                }

                if (laser is { } frame)
                {
                    DrawLaser(context, frame);
                }
            }
        }
    }
}

/// <summary>One laser's picture for one frame, taken under the board's lock: dot, size, fade, and the trail's outline and its halo's.</summary>
internal sealed record LaserFrame(Vector2 Dot, float Radius, float Visibility, Vector2[] Outline, Vector2 Tail, byte TailAlpha, Vector2[] HaloOutline);

/// <summary>One laser pen line for one frame: its points in pixels, the dot radius its widths are multiples of, and how visible it is (1 down to 0).</summary>
internal sealed record PenLine(Vector2[] Points, float Radius, float Alpha);
