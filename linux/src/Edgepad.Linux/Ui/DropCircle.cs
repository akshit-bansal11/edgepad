using Avalonia;
using Avalonia.Animation;
using Avalonia.Animation.Easings;
using Avalonia.Automation;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Media;
using Avalonia.Media.Transformation;
using Avalonia.Platform.Storage;
using Avalonia.Threading;
using Edgepad.Native;
using Edgepad.Platform;
using Disc = Avalonia.Controls.Shapes.Ellipse;
using GlyphPath = Avalonia.Controls.Shapes.Path;

namespace Edgepad.Ui;

/// <summary>
/// The blue circle at the middle of the left edge that takes files dragged onto it, on an X11 session. Its window is built
/// when <see cref="X11DragWatch"/> sees a file drag and closed when that ends, so nothing is on screen otherwise. It never
/// takes focus. Avalonia's X11 backend is the XDND target (X11DropTarget). UI thread only.
/// </summary>
internal sealed class DropCircle(Action<List<string>> onDrop)
{
    // The Windows circle's sizes: 56 at rest, a third bigger under files, 12 from the edge.
    private const double Size = 56;
    private const double Side = 73;
    private const double EdgeGap = 12;
    private const string Rest = "scale(1)";
    private const string Grown = "scale(1.3)";

    // Icons.Download on Windows: path data and a 1.75 unit pen on a 24 unit grid, drawn at 22.
    private const string DownloadGlyph = "M4 15V19A2 2 0 0 0 6 21H18A2 2 0 0 0 20 19V15ZM12 3V14M7.5 9.5L12 14L16.5 9.5";
    private const double GlyphSize = 22;

    private static readonly Lazy<bool> OfferedOnce = new(() => LinuxForeground.Offered && X11DragWatch.Supported());

    private X11DragWatch? watch;
    private Window? window;
    private string? phone;

    /// <summary>True on an X11 session where drags can be seen; Wayland shows no other app's drag.</summary>
    public static bool Offered => OfferedOnce.Value;

    /// <summary>Watches while <paramref name="name"/> names the phone in use; stops and hides the circle on null.</summary>
    public void Arm(string? name)
    {
        phone = name;
        if (name is null)
        {
            watch?.Dispose();
            watch = null;
            Hide();
        }
        else if (Offered)
        {
            watch ??= X11DragWatch.Start(
                (x, y) => Dispatcher.UIThread.Post(() => Show(new PixelPoint(x, y))),
                () => Dispatcher.UIThread.Post(Hide));
        }
    }

    /// <summary>The top left of a <paramref name="side"/> square at the middle of the work area's left edge, inside it however small it is.</summary>
    internal static PixelPoint Place(PixelRect work, int side, int gap) => new(
        work.X + Math.Clamp(gap, 0, Math.Max(0, work.Width - side)),
        work.Y + Math.Max(0, (work.Height - side) / 2));

    private void Show(PixelPoint pointer)
    {
        // Posted from the watch thread: the phone may have gone meanwhile.
        if (phone is null || window is not null)
        {
            return;
        }

        try
        {
            window = Build(phone);
            if ((window.Screens.ScreenFromPoint(pointer) ?? window.Screens.Primary) is { } screen)
            {
                window.Position = Place(
                    screen.WorkingArea,
                    (int)Math.Round(Side * screen.Scaling),
                    (int)Math.Round(EdgeGap * screen.Scaling));
            }

            window.Show();
        }
        catch (Exception e)
        {
            Log.Write($"The drop circle could not be shown: {e.Message}");
            window = null;
        }
    }

    private void Hide()
    {
        var closing = window;
        window = null;
        closing?.Close();
    }

    private Window Build(string name)
    {
        var look = Look.Current;

        // Only the disc takes drops: the square around it does not.
        var disc = new Disc { Width = Size, Height = Size, Fill = look.Accent };
        var circle = new Panel
        {
            Width = Size,
            Height = Size,
            RenderTransform = TransformOperations.Parse(Rest),
            Children =
            {
                disc,
                // The 24 unit canvas keeps the design's margins and pen; the box scales both together.
                new Viewbox
                {
                    Width = GlyphSize,
                    Height = GlyphSize,
                    IsHitTestVisible = false,
                    Child = new Canvas
                    {
                        Width = 24,
                        Height = 24,
                        Children =
                        {
                            new GlyphPath
                            {
                                Data = Geometry.Parse(DownloadGlyph),
                                Stroke = look.OnAccent,
                                StrokeThickness = 1.75,
                                StrokeLineCap = PenLineCap.Round,
                                StrokeJoin = PenLineJoin.Round,
                            },
                        },
                    },
                },
            },
        };
        if (Motion.Enabled)
        {
            circle.Transitions =
            [
                new TransformOperationsTransition
                {
                    Property = Visual.RenderTransformProperty,
                    Duration = TimeSpan.FromMilliseconds(Motion.Press),
                    Easing = new CubicEaseOut(),
                },
            ];
        }

        AutomationProperties.SetName(disc, Say.Format(LinuxStrings.Drop_SendTo, name));
        DragDrop.SetAllowDrop(disc, true);
        DragDrop.AddDragEnterHandler(disc, (_, e) =>
        {
            Answer(e);
            circle.RenderTransform = TransformOperations.Parse(Grown);
        });
        DragDrop.AddDragOverHandler(disc, (_, e) => Answer(e));
        DragDrop.AddDragLeaveHandler(disc, (_, _) => circle.RenderTransform = TransformOperations.Parse(Rest));
        DragDrop.AddDropHandler(disc, (_, e) => Dropped(e));

        var built = new Window
        {
            Title = LinuxStrings.App_Name,
            Width = Side,
            Height = Side,
            CanResize = false,
            ShowInTaskbar = false,
            ShowActivated = false,
            Topmost = true,
            WindowDecorations = WindowDecorations.None,
            TransparencyLevelHint = [WindowTransparencyLevel.Transparent],
            Background = Brushes.Transparent,
            WindowStartupLocation = WindowStartupLocation.Manual,
            Content = new Panel { Children = { circle } },
        };
        Motion.RevealWindow(built);
        return built;
    }

    // Always a copy, whatever the source suggests: a move would have it delete the files.
    private static void Answer(DragEventArgs e) =>
        e.DragEffects = e.DataTransfer.Contains(DataFormat.File) ? DragDropEffects.Copy : DragDropEffects.None;

    private void Dropped(DragEventArgs e)
    {
        var items = e.DataTransfer.TryGetFiles() ?? [];
        var paths = items.Select(item => item.TryGetLocalPath()).OfType<string>().ToList();
        e.DragEffects = paths.Count > 0 ? DragDropEffects.Copy : DragDropEffects.None;

        // Posted: Avalonia still has to tell the source, from this window, that the drop is done.
        Dispatcher.UIThread.Post(Hide);
        if (paths.Count == 0)
        {
            Log.Write("Nothing dropped on the drop circle was a file on this laptop");
            return;
        }

        onDrop(paths);
    }
}
