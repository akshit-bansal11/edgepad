using System.Runtime.InteropServices;
using Edgepad.Controls;

namespace Edgepad.Transfer;

/// <summary>
/// Shows the drop circle while a drag is in progress, from one WinEvent hook for the drag start, cancel and complete events
/// (EVENT_OBJECT_DRAGSTART..DRAGCOMPLETE). The hook exists only while armed (a phone connected and the switch on), runs out
/// of context with no timer and no polling, and skips this process. Only an app that raises the events shows the circle;
/// which do is checked on a device (DT1). The data is not readable until it reaches the circle, which then takes files
/// alone. UI thread only.
/// </summary>
internal sealed class DragWatch(Action<IReadOnlyList<string>> onDrop) : IDisposable
{
    private const uint DragStart = 0x8021; // EVENT_OBJECT_DRAGSTART
    private const uint DragComplete = 0x8023; // EVENT_OBJECT_DRAGCOMPLETE; DRAGCANCEL 0x8022 sits between
    private const uint OutOfContext = 0; // WINEVENT_OUTOFCONTEXT
    private const uint SkipOwnProcess = 2; // WINEVENT_SKIPOWNPROCESS

    // The hook's callback is static, so it finds its owner here. One owner per process.
    private static DragWatch? active;

    private readonly DropCircle circle = new(onDrop);
    private nint hook;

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
        hook = WindowsForeground.SetWinEventHook(DragStart, DragComplete, 0, &OnDrag, 0, 0, OutOfContext | SkipOwnProcess);
    }

    public void Dispose()
    {
        Disarm();
        circle.Dispose();
    }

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

    [UnmanagedCallersOnly]
    private static void OnDrag(nint hook, uint eventId, nint window, int objectId, int childId, uint thread, uint time)
    {
        try
        {
            if (active is not { } owner)
            {
                return;
            }

            if (eventId == DragStart)
            {
                owner.circle.DragStarted();
            }
            else
            {
                owner.circle.DragEnded();
            }
        }
        catch (Exception)
        {
            // An exception out of an unmanaged callback ends the process; a circle left up goes after 30 s.
        }
    }
}
