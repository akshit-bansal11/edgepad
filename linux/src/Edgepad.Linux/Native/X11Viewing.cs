using System.Drawing;
using System.Runtime.InteropServices;
using Edgepad.Streaming;

namespace Edgepad.Native;

/// <summary>A child of the root window, bottom to top in the server's order.</summary>
internal readonly record struct StackedWindow(nuint Id, bool Viewable, Rectangle Box);

/// <summary>What the screen view asks of the X server: whether its bar is in front of the owner, and pointer moves.</summary>
internal static partial class X11
{
    private const int Viewable = 2; // IsViewable, X11/X.h
    private const int InputOutput = 1;
    private const long AllDesktops = 0xFFFFFFFF;

    public static BarState Probe(nint display, nuint window, Rectangle screen, Rectangle stop, nuint overlay)
    {
        if (XGetWindowAttributes(display, window, out var bar) == 0)
        {
            return default;
        }

        var root = XDefaultRootWindow(display);
        _ = XTranslateCoordinates(display, window, root, bar.Width / 2, bar.Height / 2, out var x, out var y, out _);
        var iconic = X11Windows.Longs(display, window, XInternAtom(display, "_NET_WM_STATE", 0))
            .Contains(XInternAtom(display, "_NET_WM_STATE_HIDDEN", 0));

        // A window manager that publishes no current desktop has only one.
        var current = X11Windows.Longs(display, root, XInternAtom(display, "_NET_CURRENT_DESKTOP", 0));
        var own = X11Windows.Longs(display, window, XInternAtom(display, "_NET_WM_DESKTOP", 0));
        var elsewhere = current is [var shown, ..]
            && !(own is [var its, ..] && (its == shown || (long)(ulong)its == AllDesktops));
        _ = XTranslateCoordinates(display, window, root, 0, 0, out var left, out var top, out _);
        var exempt = overlay == 0 ? 0 : TopLevel(display, root, overlay);
        var clear = bar.MapState == Viewable
            && !Covered(
                Stack(display, root),
                TopLevel(display, root, window),
                new Rectangle(left, top, bar.Width, bar.Height),
                new Rectangle(left + stop.X, top + stop.Y, stop.Width, stop.Height),
                exempt);
        return new BarState(true, clear, iconic, elsewhere, screen.Contains(x, y));
    }

    /// <summary>
    /// Whether one window above the bar's hides what the bar is for: any part of <paramref name="stop"/>, or more than half
    /// of <paramref name="box"/>, as a screen locker or a focused full-screen window does (KWin and Xfwm stack that over a
    /// window kept above). Edgepad's own see-through annotation layer does not count. True too when the bar is not in the
    /// stack at all.
    /// </summary>
    internal static bool Covered(IReadOnlyList<StackedWindow> stack, nuint bar, Rectangle box, Rectangle stop, nuint exempt)
    {
        var at = 0;
        while (at < stack.Count && stack[at].Id != bar)
        {
            at++;
        }

        return at == stack.Count || stack.Skip(at + 1).Any(w => w.Viewable && w.Id != exempt
            && (w.Box.IntersectsWith(stop) || Area(Rectangle.Intersect(w.Box, box)) * 2 > Area(box)));

        static long Area(Rectangle r) => (long)r.Width * r.Height;
    }

    /// <summary>Puts the pointer at this pixel of the whole X screen.</summary>
    public static void WarpPointer(nint display, int x, int y)
    {
        _ = XWarpPointer(display, 0, XDefaultRootWindow(display), 0, 0, 0, 0, x, y);

        // A click sent through uinput must not reach the server before the move.
        _ = XSync(display, 0);
    }

    private static List<StackedWindow> Stack(nint display, nuint root)
    {
        List<StackedWindow> stack = [];
        if (XQueryTree(display, root, out _, out _, out var children, out var count) == 0)
        {
            return stack;
        }

        try
        {
            for (var i = 0; i < count; i++)
            {
                var id = (nuint)Marshal.ReadIntPtr(children, i * IntPtr.Size);
                if (XGetWindowAttributes(display, id, out var w) != 0)
                {
                    stack.Add(new StackedWindow(id, w.MapState == Viewable && w.Class == InputOutput, new Rectangle(w.X, w.Y, w.Width, w.Height)));
                }
            }
        }
        finally
        {
            if (children != 0)
            {
                _ = XFree(children);
            }
        }

        return stack;
    }

    // A window manager puts the window inside a frame of its own; the frame is what the root stacks.
    private static nuint TopLevel(nint display, nuint root, nuint window)
    {
        while (XQueryTree(display, window, out _, out var parent, out var children, out _) != 0)
        {
            if (children != 0)
            {
                _ = XFree(children);
            }

            if (parent == root || parent == 0)
            {
                break;
            }

            window = parent;
        }

        return window;
    }

    // XWindowAttributes (X11/Xlib.h) on a 64-bit target: only the fields read, at their offsets, of 136 bytes.
    [StructLayout(LayoutKind.Explicit, Size = 136)]
    private struct WindowAttributes
    {
        [FieldOffset(0)]
        public int X;

        [FieldOffset(4)]
        public int Y;

        [FieldOffset(8)]
        public int Width;

        [FieldOffset(12)]
        public int Height;

        [FieldOffset(40)]
        public int Class;

        [FieldOffset(92)]
        public int MapState;
    }

    [LibraryImport(Xlib)]
    private static partial int XGetWindowAttributes(nint display, nuint window, out WindowAttributes attributes);

    [LibraryImport(Xlib)]
    private static partial int XTranslateCoordinates(
        nint display, nuint source, nuint destination, int x, int y, out int destinationX, out int destinationY, out nuint child);

    [LibraryImport(Xlib)]
    private static partial int XWarpPointer(
        nint display, nuint source, nuint destination, int sourceX, int sourceY, uint sourceWidth, uint sourceHeight, int x, int y);

    [LibraryImport(Xlib)]
    private static partial int XSync(nint display, int discard);

    [LibraryImport(Xlib, StringMarshalling = StringMarshalling.Utf8)]
    private static partial nuint XInternAtom(nint display, string name, int onlyIfExists);
}
