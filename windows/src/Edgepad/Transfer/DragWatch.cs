using System.Runtime.InteropServices;
using Edgepad.Controls;

namespace Edgepad.Transfer;

/// <summary>
/// Shows the drop circle while a drag is in progress, from one WinEvent hook for windows being shown (EVENT_OBJECT_SHOW).
/// Explorer, Chrome and Spotify raise none of the drag events (EVENT_OBJECT_DRAGSTART..DRAGCOMPLETE), seen on a device, but
/// each shows the window that draws the dragged picture, of class <c>SysDragImage</c> or <c>DragVisualWindow</c>. The hook
/// exists only while armed (a phone connected and the switch on), runs out of context with no timer and no polling, and
/// skips this process. No event says reliably that a drag ended, so the circle's own clock sees to that
/// (<see cref="DropEnd"/>). The data is not readable until it reaches the circle, which then takes files alone, so a drag
/// of text or a link can show it too. UI thread only.
/// </summary>
internal sealed partial class DragWatch(Action<IReadOnlyList<string>> onDrop) : IDisposable
{
    private const uint ObjectShow = 0x8002; // EVENT_OBJECT_SHOW
    private const uint OutOfContext = 0; // WINEVENT_OUTOFCONTEXT
    private const uint SkipOwnProcess = 2; // WINEVENT_SKIPOWNPROCESS
    private const int ClassRoom = 32;

    // The hook's callback is static, so it finds its owner here. One owner per process.
    private static DragWatch? active;

    private readonly DropCircle circle = new(onDrop);
    private nint hook;
    private bool logged;

    /// <summary>Watches while <paramref name="phone"/> names the phone in use; stops and hides the circle on null.</summary>
    public unsafe void Arm(string? phone)
    {
        if (phone is null)
        {
            Disarm();
            return;
        }

        circle.ShowsPhone(phone);
        if (hook != 0)
        {
            return;
        }

        active = this;
        hook = WindowsForeground.SetWinEventHook(ObjectShow, ObjectShow, 0, &OnShow, 0, 0, OutOfContext | SkipOwnProcess);
    }

    public void Dispose()
    {
        Disarm();
        circle.Dispose();
    }

    /// <summary>Whether a window of this class is the picture a drag carries.</summary>
    internal static bool IsDragImage(ReadOnlySpan<char> className) =>
        className.SequenceEqual("SysDragImage") || className.SequenceEqual("DragVisualWindow");

    private void Disarm()
    {
        if (hook != 0)
        {
            _ = WindowsForeground.UnhookWinEvent(hook);
            hook = 0;
            active = null;
        }

        circle.DragEnded();
    }

    // Every window shown anywhere comes here, so the cheap checks go first and nothing is allocated.
    [UnmanagedCallersOnly]
    private static unsafe void OnShow(nint hook, uint eventId, nint window, int objectId, int childId, uint thread, uint time)
    {
        try
        {
            if (objectId != 0 || active is not { } owner || !DropCircle.ButtonDown())
            {
                return;
            }

            var buffer = stackalloc char[ClassRoom];
            var name = new ReadOnlySpan<char>(buffer, GetClassNameW(window, buffer, ClassRoom));
            if (IsDragImage(name) && owner.circle.DragStarted() && !owner.logged)
            {
                // The class alone, for a device test: never a window's title or a file's name.
                owner.logged = true;
                Log.Write($"Drop circle shown for a drag: {name}");
            }
        }
        catch (Exception)
        {
            // An exception out of an unmanaged callback ends the process.
        }
    }

    [LibraryImport("user32.dll")]
    private static unsafe partial int GetClassNameW(nint window, char* name, int max);
}
