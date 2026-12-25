using System.Drawing;
using Avalonia;
using Avalonia.Automation;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Threading;
using Edgepad.Native;
using Edgepad.Streaming;

namespace Edgepad.Ui;

/// <summary>
/// Says who is watching this screen, with Stop. Topmost at the top of the primary screen, shown without taking the
/// keyboard, and reachable by it from the taskbar. Closing it is Stop: it never goes while the picture is still sent.
/// The window lives on the UI thread; every member may be called from the sending thread.
/// </summary>
internal sealed class ViewingBar(string phone, Action onStop)
{
    private const int Edge = 12;
    private Window? window;
    private bool dismissed;
    private nuint id;
    private nint display;
    private Rectangle? shownOn;

    // Where Stop is inside the window, in pixels; written by the UI thread, read by the sending one.
    private volatile object? stopAt;

    /// <summary>Puts the bar up; faults or never completes where there is no UI.</summary>
    public Task Show() => Dispatcher.UIThread.InvokeAsync(Open).GetTask();

    private void Open()
    {
        if (dismissed)
        {
            return;
        }

        var look = Look.Current;
        var watching = Say.Format(LinuxStrings.Viewing_Now, phone);
        var text = look.Text(watching, 14);
        text.VerticalAlignment = VerticalAlignment.Center;
        var stop = look.Button(LinuxStrings.Viewing_Stop, primary: true);
        stop.Click += (_, _) => onStop();
        var made = new Window
        {
            FlowDirection = Look.Direction,
            Title = watching,
            SizeToContent = SizeToContent.WidthAndHeight,
            CanResize = false,
            Topmost = true,
            ShowActivated = false,
            Background = look.Card,
            FontFamily = Look.Lato,
            WindowStartupLocation = WindowStartupLocation.Manual,
            Content = new StackPanel
            {
                Orientation = Orientation.Horizontal,
                Spacing = 16,
                Margin = new Thickness(16, Edge, Edge, Edge),
                Children = { text, stop },
            },
        };
        AutomationProperties.SetName(made, watching);
        made.Closing += (_, e) =>
        {
            if (!dismissed && CloseIsStop(e.CloseReason))
            {
                e.Cancel = true;
                onStop();
            }
        };
        made.SizeChanged += (_, _) => Move();
        made.LayoutUpdated += (_, _) =>
        {
            // Both corners: a right-to-left window mirrors them.
            if (stop.TranslatePoint(default, made) is { } a && stop.TranslatePoint(new Avalonia.Point(stop.Bounds.Width, stop.Bounds.Height), made) is { } b)
            {
                var scale = made.RenderScaling;
                stopAt = Rectangle.FromLTRB(
                    (int)(Math.Min(a.X, b.X) * scale), (int)(Math.Min(a.Y, b.Y) * scale), (int)(Math.Max(a.X, b.X) * scale), (int)(Math.Max(a.Y, b.Y) * scale));
            }
        };
        window = made;
        made.Show();
        if (made.TryGetPlatformHandle() is { HandleDescriptor: "XID" } handle)
        {
            Volatile.Write(ref id, (nuint)handle.Handle);
        }
    }

    /// <summary>A close by the owner is Stop; the desktop logging out or the app quitting is let through.</summary>
    internal static bool CloseIsStop(WindowCloseReason reason) =>
        reason is not (WindowCloseReason.ApplicationShutdown or WindowCloseReason.OSShutdown);

    /// <summary>Moves the bar to the screen now being shown.</summary>
    public void Place(Rectangle screen) => Post(() =>
    {
        shownOn = screen;
        Move();
    });

    /// <summary>Puts the bar back above other topmost windows, without taking the keyboard.</summary>
    public void Raise() => Post(() =>
    {
        if (window is { } up && !dismissed)
        {
            up.Topmost = false;
            up.Topmost = true;

            // Every second, as the raise is: a window manager that was not ready the first time hears it again.
            if (Volatile.Read(ref id) is var bar && bar != 0)
            {
                _ = X11Windows.Stick(bar);
            }
        }
    });

    /// <summary>What the X server says of the bar. A question it will not answer counts against it. One thread only.</summary>
    public BarState Probe(Rectangle screen)
    {
        if (display == 0)
        {
            display = X11Windows.Connect();
        }

        var bar = Volatile.Read(ref id);
        return display == 0 || bar == 0 || stopAt is not Rectangle stop
            ? default
            : X11.Probe(display, bar, screen, stop, Annotator.OverlayWindow);
    }

    /// <summary>Takes the bar down because the viewing ended; from the sending thread, after its last probe.</summary>
    public void Dismiss()
    {
        if (display != 0)
        {
            X11.CloseDisplay(display);
            display = 0;
        }

        Post(() =>
        {
            dismissed = true;
            window?.Close();
        });
    }

    private void Move()
    {
        if (window is { } up && shownOn is { } screen)
        {
            var width = (int)(up.Bounds.Width * up.RenderScaling);
            up.Position = new PixelPoint(screen.Left + ((screen.Width - width) / 2), screen.Top + (Edge * 3));
        }
    }

    private static void Post(Action work)
    {
        try
        {
            Dispatcher.UIThread.Post(work);
        }
        catch (InvalidOperationException)
        {
            // The UI loop has gone, so Edgepad is quitting, and the window goes with the process.
        }
    }
}
