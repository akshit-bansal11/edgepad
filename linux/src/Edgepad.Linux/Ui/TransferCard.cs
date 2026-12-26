using System.Globalization;
using Avalonia;
using Avalonia.Automation;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Media.Imaging;
using Avalonia.Platform;
using Avalonia.Styling;
using Avalonia.Threading;
using Edgepad.Platform;
using Edgepad.Transfer;
using GlyphPath = Avalonia.Controls.Shapes.Path;

namespace Edgepad.Ui;

/// <summary>
/// What the transfer card says about a <see cref="TransferView"/>: pure, so the window only draws it. The words are the Mac
/// panel's ("Sending to Pixel", "file · 2 of 5 · 4.2 MB/s", "Not received: it arrived damaged").
/// </summary>
internal static class TransferCardText
{
    /// <summary>The sentence the screen reader hears while it runs: "Receiving holiday.mp4 from Pixel".</summary>
    public static string Read(TransferView view, string phone) =>
        Say.Format(view.Sending ? LinuxStrings.Xfer_ReadSending : LinuxStrings.Xfer_ReadReceiving, Say.MiddleTruncate(view.Name), phone);

    /// <summary>The line a finished batch leaves: "Not received: why" for the last failure, else what arrived.</summary>
    public static string Result(TransferView view) =>
        view.Failed.Count > 0
            ? Say.Format(view.Sending ? LinuxStrings.Xfer_NotSent : LinuxStrings.Xfer_NotReceived, Reason(view.Failed[^1].Why, view.Sending))
            : Say.Format(view.Sending ? LinuxStrings.Send_Sent : LinuxStrings.Balloon_FileReceived, Say.MiddleTruncate(view.Name));

    /// <summary>The card's first line: the file in hand, and the same one, or the folder or "N files", once it is over.</summary>
    public static string Name(TransferView view)
    {
        if (view.Phase == TransferPhase.Running)
        {
            return Say.MiddleTruncate(view.Name);
        }

        // Part of the batch arrived, so the reason under this line is about one file: name it, not the batch.
        if (view.Failed.Count > 0 && view.Done > 0)
        {
            return Say.MiddleTruncate(view.Failed[^1].Name);
        }

        if (view.Folder.Length > 0)
        {
            return Say.MiddleTruncate(view.Folder);
        }

        var total = view.Done + view.Failed.Count;
        if (total > 1)
        {
            return Say.Format(LinuxStrings.Xfer_Files, total.ToString("N0", CultureInfo.CurrentCulture));
        }

        return Say.MiddleTruncate(view.Done == 0 && view.Failed.Count == 1 ? view.Failed[0].Name : view.Name);
    }

    /// <summary>
    /// The card's other line: the word, "2 of 5" when there are several, the figures once there are any, or "Paused" and
    /// the figures; or what became of it. <paramref name="speed"/> is dropped first where the line does not fit.
    /// </summary>
    public static string Status(TransferView view, bool speed = true)
    {
        if (view.Phase != TransferPhase.Running)
        {
            return view.Failed.Count > 0 ? Result(view) : view.Sending ? LinuxStrings.Xfer_Sent : LinuxStrings.Xfer_Received;
        }

        var known = view is { Sent: > 0, Size: > 0 };
        if (view.Paused && known)
        {
            return Say.Format(LinuxStrings.Xfer_BytesPaused, ByteSize.Format((ulong)view.Sent), ByteSize.Format((ulong)view.Size));
        }

        // Receiving has no total, so its running index stands in.
        var total = Math.Max(view.Total, view.Index);
        var word = total > 1
            ? Say.Format(
                view.Sending ? LinuxStrings.Xfer_SendingAt : LinuxStrings.Xfer_ReceivingAt,
                view.Index.ToString("N0", CultureInfo.CurrentCulture),
                total.ToString("N0", CultureInfo.CurrentCulture))
            : view.Sending ? LinuxStrings.Xfer_Sending : LinuxStrings.Xfer_Receiving;
        if (!known)
        {
            return word;
        }

        var sent = ByteSize.Format((ulong)view.Sent);
        var size = ByteSize.Format((ulong)view.Size);
        var figures = speed && view.BytesPerSecond > 0
            ? Say.Format(LinuxStrings.Xfer_BytesSpeed, sent, size, ByteSize.Format((ulong)view.BytesPerSecond))
            : Say.Format(LinuxStrings.Xfer_Bytes, sent, size);
        return $"{word} \u00B7 {figures}";
    }

    /// <summary>A card the owner closed comes back when its batch ends with a failure, so the reason is read.</summary>
    public static bool ShowsAfterClose(TransferView view) => view.Phase == TransferPhase.Finished && view.Failed.Count > 0;

    public static string Reason(TransferFailure why, bool sending) => why switch
    {
        TransferFailure.Refused => sending ? LinuxStrings.Xfer_ReasonRejectedPhone : LinuxStrings.Xfer_ReasonRejectedHere,
        TransferFailure.Damaged => LinuxStrings.Xfer_ReasonDamaged,
        TransferFailure.WriteFailed => LinuxStrings.Xfer_ReasonWrite,
        TransferFailure.Busy => LinuxStrings.Xfer_ReasonBusy,
        TransferFailure.TimedOut => LinuxStrings.Xfer_ReasonTimedOut,
        TransferFailure.LinkLost => LinuxStrings.Xfer_ReasonLost,
        TransferFailure.Unreadable => LinuxStrings.Xfer_ReasonUnreadable,
        TransferFailure.Cancelled or TransferFailure.Stopped => LinuxStrings.Xfer_ReasonCancelled,
        _ => LinuxStrings.Xfer_ReasonNotSent,
    };

    /// <summary>Share moved, 0 to 1, of the batch when it is one; a finished batch with no failure is full.</summary>
    public static double Fraction(TransferView view)
    {
        if (view.Phase == TransferPhase.Finished && view.Failed.Count == 0)
        {
            return 1;
        }

        return view.Percent / 100.0;
    }
}

/// <summary>
/// The card for a file moving to or from the phone, as on the Mac: small, borderless, always on top, bottom-right of the
/// primary screen's work area, never takes focus. The name, a 4 px bar, the status with Pause or Resume and Stop or Open folder beside it, and Close. Close
/// only hides it, the transfer goes on, and the tray's Transfers row brings it back. A failure says why and stays until
/// Close or the next transfer. UI thread only; the feed's changes are posted here.
/// </summary>
internal sealed class TransferCard
{
    private const double Width = 380;
    private const double Margin = 16;

    private const string PauseGlyph =
        "M7.5 5H9.5A1 1 0 0 1 10.5 6V18A1 1 0 0 1 9.5 19H7.5A1 1 0 0 1 6.5 18V6A1 1 0 0 1 7.5 5Z"
        + "M14.5 5H16.5A1 1 0 0 1 17.5 6V18A1 1 0 0 1 16.5 19H14.5A1 1 0 0 1 13.5 18V6A1 1 0 0 1 14.5 5Z";
    private const string PlayGlyph = "M8 5.5V18.5L19 12Z";
    private const string StopGlyph = "M8 6H16A2 2 0 0 1 18 8V16A2 2 0 0 1 16 18H8A2 2 0 0 1 6 16V8A2 2 0 0 1 8 6Z";
    private const string CloseGlyph = "M6 6L18 18M18 6L6 18";

    private static readonly TimeSpan LingerDone = TimeSpan.FromSeconds(3);

    // Longer when there is something to press.
    private static readonly TimeSpan LingerWithOpen = TimeSpan.FromSeconds(8);

    /// <summary>False once a window could not be shown, so the arrival notification speaks instead.</summary>
    internal static volatile bool CanShow = true;

    private readonly TransferFeed feed;
    private readonly Func<string> phoneName;
    private readonly Func<bool, bool> pause;
    private readonly Func<bool, bool> resume;
    private readonly Action<bool> stop;

    private TransferView view = TransferView.Idle;
    private string phone = "";

    // The owner pressed Close: the card stays away until the batch is over or the tray asks for it.
    private bool dismissed;

    // The owner pressed Stop in this batch.
    private bool stoppedHere;
    private DispatcherTimer? lingering;
    private Window? window;
    private TextBlock? title;
    private TextBlock? detail;
    private Grid? bar;
    private Border? fill;
    private Button? pauseButton;
    private Button? stopButton;
    private Button? openButton;

    public TransferCard(TransferFeed feed, Func<string> phoneName, Func<bool, bool> pause, Func<bool, bool> resume, Action<bool> stop)
    {
        this.feed = feed;
        this.phoneName = phoneName;
        this.pause = pause;
        this.resume = resume;
        this.stop = stop;
        feed.Changed += next => Dispatcher.UIThread.Post(() => Apply(next));
    }

    /// <summary>The tray's Transfers row.</summary>
    public void ShowAgain()
    {
        dismissed = false;
        Apply(feed.View);
    }

    private void Apply(TransferView next)
    {
        var starts = view.Phase != TransferPhase.Running && next.Phase == TransferPhase.Running;
        view = next;
        lingering?.Stop();
        if (next.Phase == TransferPhase.Idle)
        {
            dismissed = false;
            Hide();
            return;
        }

        if (phoneName() is { Length: > 0 } name)
        {
            phone = name;
        }

        var on = TransferNotifySetting.Shared.Enabled;
        if (starts)
        {
            stoppedHere = false;

            // With the switch off a batch starts closed; the tray's Transfers row still brings it up.
            dismissed = !TransferNotice.Shows(next, on, stoppedHere);
        }

        if (next.Phase == TransferPhase.Finished && !TransferNotice.Shows(next, on, stoppedHere))
        {
            stoppedHere = false;
            dismissed = false;
            Hide();
            if (feed.View.Phase == TransferPhase.Finished)
            {
                feed.Dismiss();
            }

            return;
        }

        if (dismissed && TransferCardText.ShowsAfterClose(next))
        {
            dismissed = false;
        }

        if (dismissed)
        {
            // Closed by the owner and now over with nothing to report: the batch is let go.
            if (next.Phase == TransferPhase.Finished)
            {
                feed.Dismiss();
            }

            return;
        }

        if (!Show())
        {
            return;
        }

        Render();
        if (next.Phase == TransferPhase.Finished && next.Failed.Count == 0)
        {
            StartLinger(openButton is { IsVisible: true } ? LingerWithOpen : LingerDone);
        }
    }

    private void StartLinger(TimeSpan after)
    {
        lingering = new DispatcherTimer { Interval = after };
        lingering.Tick += (_, _) =>
        {
            lingering?.Stop();
            feed.Dismiss();
        };
        lingering.Start();
    }

    private void Render()
    {
        if (title is null || detail is null || fill is null || bar is null || pauseButton is null || stopButton is null)
        {
            return;
        }

        var finished = view.Phase == TransferPhase.Finished;
        var failed = finished && view.Failed.Count > 0;
        var opens = finished && !view.Sending && view.Done > 0 && LinuxTransfers.Target() is not null;
        title.Text = TransferCardText.Name(view);
        detail.Text = TransferCardText.Status(view) + (opens ? " \u00B7" : "");
        if (!finished)
        {
            // The speed goes first where the line would not fit.
            detail.Measure(Size.Infinity);
            if (detail.DesiredSize.Width > Width - 56)
            {
                detail.Text = TransferCardText.Status(view, speed: false);
            }
        }

        // The reader hears the whole sentence, the file and what became of it.
        AutomationProperties.SetName(
            title,
            failed ? $"{TransferCardText.Name(view)}. {TransferCardText.Result(view)}"
                : finished ? TransferCardText.Result(view)
                : $"{TransferCardText.Read(view, phone)}. {TransferCardText.Status(view)}");
        if (openButton is not null)
        {
            openButton.IsVisible = opens;
        }

        bar.IsVisible = !finished;

        // The phone's hold is the phone's to lift.
        pauseButton.IsVisible = !finished && (!view.Paused || view.HeldHere);
        stopButton.IsVisible = !finished;
        fill.Background = failed ? Look.Current.Danger : Look.Current.Accent;
        var share = Math.Clamp(TransferCardText.Fraction(view), 0, 1);
        bar.ColumnDefinitions[0].Width = new GridLength(share, GridUnitType.Star);
        bar.ColumnDefinitions[1].Width = new GridLength(1 - share, GridUnitType.Star);

        var label = view.Paused ? LinuxStrings.Xfer_Resume : LinuxStrings.Xfer_Pause;
        pauseButton.Content = Glyph(view.Paused ? PlayGlyph : PauseGlyph, Look.Current.Ink);
        AutomationProperties.SetName(pauseButton, label);
        ToolTip.SetTip(pauseButton, label);
    }

    private bool Show()
    {
        if (window is not null)
        {
            return true;
        }

        try
        {
            window = Build();
            // The card is as tall as what it says, so it is placed again whenever that changes.
            window.SizeChanged += (sender, _) => Place((Window)sender!);
            window.Show();
            Place(window);
            return true;
        }
        catch (Exception e)
        {
            // No window to show (no display server answering, say): the arrival notification takes over.
            Log.Write($"The transfer card could not be shown: {e.Message}");
            CanShow = false;
            window = null;
            return false;
        }
    }

    private void Hide()
    {
        var closing = window;
        window = null;
        title = null;
        detail = null;
        bar = null;
        fill = null;
        pauseButton = null;
        stopButton = null;
        openButton = null;
        closing?.Close();
    }

    private static void Place(Window card)
    {
        if (card.Screens.Primary is not { } screen)
        {
            return;
        }

        var area = screen.WorkingArea;
        card.Position = new PixelPoint(
            area.Right - (int)Math.Round((Width + Margin) * screen.Scaling),
            area.Bottom - (int)Math.Round((card.ClientSize.Height + Margin) * screen.Scaling));
    }

    private Window Build()
    {
        var look = Look.Current;
        title = look.Text("", 13, FontWeight.SemiBold);
        title.TextWrapping = TextWrapping.Wrap;
        title.MaxLines = 2;
        title.TextTrimming = TextTrimming.CharacterEllipsis;
        detail = look.Text("", 11, dim: true);
        detail.TextWrapping = TextWrapping.Wrap;
        detail.VerticalAlignment = VerticalAlignment.Center;
        detail.Margin = new Thickness(0, 0, 4, 0);

        pauseButton = IconButton(look, LinuxStrings.Xfer_Pause, Glyph(PauseGlyph, look.Ink), () =>
        {
            var sending = view.Sending;
            _ = view.Paused ? resume(sending) : pause(sending);
        });
        stopButton = IconButton(look, LinuxStrings.Xfer_Stop, Glyph(StopGlyph, look.Danger), () =>
        {
            stoppedHere = true;
            stop(view.Sending);
        });
        var close = IconButton(look, LinuxStrings.Common_Close, Glyph(CloseGlyph, look.Dim), CloseTapped);

        fill = new Border { Background = look.Accent, CornerRadius = new CornerRadius(2) };
        bar = new Grid
        {
            Height = 4,
            Margin = new Thickness(0),
            ColumnDefinitions = [new ColumnDefinition(0, GridUnitType.Star), new ColumnDefinition(1, GridUnitType.Star)],
        };
        bar.Children.Add(new Border { Background = look.Line, CornerRadius = new CornerRadius(2) });
        bar.Children.Add(fill);
        Grid.SetColumnSpan(bar.Children[0], 2);

        openButton = Link(look, OpenFolder);
        openButton.Content = LinuxStrings.Xfer_OpenFolder;
        openButton.IsVisible = false;

        // A link that does not fit beside the status goes under it.
        var line = new WrapPanel { Children = { detail, openButton } };
        var buttons = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 2, Margin = new Thickness(0, 8, 8, 0), VerticalAlignment = VerticalAlignment.Top, Children = { pauseButton, stopButton, close } };
        title.Margin = new Thickness(0, 14, 8, 0);

        // The status and the bar run under the buttons, the bar to the close button's edge.
        var under = new StackPanel { Margin = new Thickness(0, 2, 8, 14), Spacing = 4, Children = { line, bar } };
        var grid = new Grid
        {
            ColumnDefinitions = [new ColumnDefinition(GridLength.Auto), new ColumnDefinition(1, GridUnitType.Star), new ColumnDefinition(GridLength.Auto)],
            RowDefinitions = [new RowDefinition(GridLength.Auto), new RowDefinition(GridLength.Auto)],
        };
        if (Mark() is { } mark)
        {
            mark.Margin = new Thickness(14, 14, 10, 0);
            grid.Children.Add(mark);
        }

        Grid.SetColumn(title, 1);
        Grid.SetColumn(buttons, 2);
        Grid.SetRow(under, 1);
        Grid.SetColumn(under, 1);
        Grid.SetColumnSpan(under, 2);
        grid.Children.Add(title);
        grid.Children.Add(buttons);
        grid.Children.Add(under);

        var card = new Window
        {
            FlowDirection = Look.Direction,
            Width = Width,
            SizeToContent = SizeToContent.Height,
            CanResize = false,
            ShowInTaskbar = false,
            ShowActivated = false,
            Topmost = true,
            WindowDecorations = WindowDecorations.None,
            TransparencyLevelHint = [WindowTransparencyLevel.Transparent],
            Background = Brushes.Transparent,
            FontFamily = Look.Lato,
            WindowStartupLocation = WindowStartupLocation.Manual,
            Title = LinuxStrings.App_Name,
            Content = new Border
            {
                Background = look.Card,
                BorderBrush = look.Line,
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(12),
                Child = grid,
            },
        };
        Motion.RevealWindow(card);
        return card;
    }

    // xdg-open cannot pick a file out, so a file's folder is opened.
    private static void OpenFolder()
    {
        if (LinuxTransfers.Target() is { } target
            && (target.Select ? System.IO.Path.GetDirectoryName(target.Path) : target.Path) is { } folder)
        {
            Tray.OpenWithDesktop(folder, LinuxStrings.Xfer_OpenFolder);
        }
    }

    private void CloseTapped()
    {
        dismissed = true;
        lingering?.Stop();
        Hide();
        if (view.Phase == TransferPhase.Finished)
        {
            feed.Dismiss();
        }
    }

    private static Image? Mark()
    {
        try
        {
            var dark = Application.Current?.ActualThemeVariant == ThemeVariant.Dark;
            using var stream = AssetLoader.Open(new Uri($"avares://Edgepad.Linux/Assets/{(dark ? "edgepad-64-dark" : "edgepad-64")}.png"));
            var image = new Image { Source = new Bitmap(stream), Width = 18, Height = 18, VerticalAlignment = VerticalAlignment.Top };
            return image;
        }
        catch (Exception e)
        {
            Log.Write($"The transfer card's mark could not be loaded: {e.Message}");
            return null;
        }
    }

    // Line icons on the set's 24 unit grid: the box scales the drawing and its pen together.
    private static Viewbox Glyph(string data, IBrush brush) => new()
    {
        Width = 18,
        Height = 18,
        Child = new Canvas
        {
            Width = 24,
            Height = 24,
            Children =
            {
                new GlyphPath
                {
                    Data = Geometry.Parse(data),
                    Stroke = brush,
                    StrokeThickness = 1.75,
                    StrokeLineCap = PenLineCap.Round,
                    StrokeJoin = PenLineJoin.Round,
                },
            },
        },
    };

    private static Button Link(Look look, Action click)
    {
        var button = new Button
        {
            Padding = new Thickness(0),
            MinHeight = 24,
            Background = Brushes.Transparent,
            BorderThickness = new Thickness(0),
            Foreground = look.Accent,
            FontSize = 12,
            FontWeight = FontWeight.SemiBold,
            VerticalContentAlignment = VerticalAlignment.Center,
        };
        button.Click += (_, _) => click();
        return button;
    }

    private static Button IconButton(Look look, string label, Control glyph, Action click)
    {
        var button = new Button
        {
            Content = glyph,
            Width = 28,
            Height = 28,
            Padding = new Thickness(0),
            CornerRadius = new CornerRadius(8),
            Background = Brushes.Transparent,
            BorderThickness = new Thickness(0),
            HorizontalContentAlignment = HorizontalAlignment.Center,
            VerticalContentAlignment = VerticalAlignment.Center,
            Foreground = look.Ink,
        };
        AutomationProperties.SetName(button, label);
        ToolTip.SetTip(button, label);
        button.Click += (_, _) => click();
        button.GotFocus += (_, e) =>
        {
            if (e.NavigationMethod is NavigationMethod.Tab or NavigationMethod.Directional)
            {
                button.BorderBrush = look.Accent;
                button.BorderThickness = new Thickness(2);
            }
        };
        button.LostFocus += (_, _) => button.BorderThickness = new Thickness(0);
        button.PointerEntered += (_, _) => button.Opacity = 0.7;
        button.PointerExited += (_, _) => button.Opacity = 1;
        return button;
    }
}
