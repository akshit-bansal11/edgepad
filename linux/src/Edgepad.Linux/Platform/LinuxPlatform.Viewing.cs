using System.Drawing;
using Edgepad.Native;

namespace Edgepad.Platform;

/// <summary>Touch on the screen a phone is viewing: POINT moves the X pointer inside the captured screen.</summary>
internal sealed partial class LinuxPlatform
{
    private readonly Lock pointing = new();
    private Rectangle? viewed;
    private nint pointer;

    /// <summary>The bounds of the screen the phone is watching now, set by the streamer once frames go out.</summary>
    public void View(Rectangle screen)
    {
        lock (pointing)
        {
            viewed = screen;
            if (pointer == 0)
            {
                pointer = X11Windows.Connect();
            }
        }
    }

    /// <summary>A view ended or was blocked: touch lands nowhere, and no button stays down.</summary>
    public void EndView()
    {
        lock (pointing)
        {
            if (viewed is null && pointer == 0)
            {
                return;
            }

            viewed = null;
            if (pointer != 0)
            {
                X11.CloseDisplay(pointer);
                pointer = 0;
            }
        }

        Volatile.Read(ref input)?.ReleaseButtons();
    }

    public bool PointAt(ushort x, ushort y)
    {
        lock (pointing)
        {
            if (viewed is not { } screen || pointer == 0)
            {
                return false;
            }

            var at = Pixel(screen, x, y);
            X11.WarpPointer(pointer, at.X, at.Y);
            return true;
        }
    }

    /// <summary>The pixel 0..65535 across <paramref name="screen"/> names.</summary>
    internal static Point Pixel(Rectangle screen, ushort x, ushort y) => new(
        screen.Left + (int)((long)x * (screen.Width - 1) / ushort.MaxValue),
        screen.Top + (int)((long)y * (screen.Height - 1) / ushort.MaxValue));
}
