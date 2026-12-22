using System.Runtime.InteropServices;
using System.Text;
using Edgepad.Platform;

namespace Edgepad.Native;

/// <summary>
/// Sees a file drag start in any app: an XDND source takes the XdndSelection, and XFixes reports the new owner. One display
/// connection and one thread that sleeps on its descriptor, as <see cref="X11ActiveWatch"/>; the pointer is polled only
/// while the circle is up. It exists only while a phone is connected and the drop circle is on.
/// <para>
/// The source is asked for text/uri-list itself, not TARGETS: Qt's drag source (KDE) answers no TARGETS, and a browser's
/// link names text/uri-list there as well. Qt also refuses a request whose time is not its last move's, so a refusal falls
/// back on the XdndTypeList it leaves on the owner window. No answer shows nothing.
/// </para>
/// </summary>
internal sealed partial class X11DragWatch : IDisposable
{
    private const string Xlib = "libX11.so.6";
    private const string Xfixes = "libXfixes.so.3";
    private const string Libc = "libc.so.6";

    // From X11/X.h: SelectionNotify, and Button1Mask | Button2Mask | Button3Mask (4 and 5 are the wheel).
    private const int SelectionNotify = 31;
    private const uint ButtonsMask = 0x700;

    // From X11/extensions/xfixeswire.h: SetSelectionOwner, SelectionWindowDestroy and SelectionClientClose notify masks.
    private const nuint OwnerChanges = 7;

    // XFixesSelectionNotifyEvent on LP64, from Xfixes.h: type 0, serial 8, send_event 16, display 24, window 32, subtype 40,
    // owner 48, selection 56, timestamp 64, selection_timestamp 72.
    private const int OwnerOffset = 48;
    private const int ClaimTimeOffset = 72;

    // XSelectionEvent on LP64, from Xlib.h: requestor 32, selection 40, target 48, property 56, time 64.
    private const int PropertyOffset = 56;
    private const int TimeOffset = 64;

    private const int EventSize = 192;
    private const short PollIn = 1;
    private const int StopCheckMs = 1000;
    private const int PointerMs = 100;

    private readonly nint display;
    private readonly int ownerEvent;
    private readonly nuint window;
    private readonly nuint selection;
    private readonly nuint uriList;
    private readonly nuint typeList;
    private readonly nuint answer;
    private readonly Action<int, int> show;
    private readonly Action hide;
    private readonly DropDrag drag = new();

    private nuint owner;
    private nuint claimTime;
    private bool told;
    private volatile bool stopped;

    private X11DragWatch(nint display, int ownerEvent, Action<int, int> show, Action hide)
    {
        this.display = display;
        this.ownerEvent = ownerEvent;
        this.show = show;
        this.hide = hide;

        // Never mapped: it only receives the events and the answers.
        window = XCreateSimpleWindow(display, XDefaultRootWindow(display), -1, -1, 1, 1, 0, 0, 0);
        selection = XInternAtom(display, "XdndSelection", 0);
        uriList = XInternAtom(display, "text/uri-list", 0);
        typeList = XInternAtom(display, "XdndTypeList", 0);
        answer = XInternAtom(display, "EDGEPAD_DRAG", 0);
    }

    /// <summary>Whether a watch can run here: a display that opens, with libXfixes and the XFIXES extension. Logs why not.</summary>
    public static bool Supported()
    {
        try
        {
            var display = X11Windows.Connect();
            if (display == 0)
            {
                return false;
            }

            var has = XFixesQueryExtension(display, out _, out _) != 0;
            _ = XCloseDisplay(display);
            if (!has)
            {
                Log.Write("The drop circle is not offered: the X server has no XFIXES extension");
            }

            return has;
        }
        catch (Exception e) when (e is DllNotFoundException or EntryPointNotFoundException)
        {
            Log.Write($"The drop circle is not offered: {e.Message}");
            return false;
        }
    }

    /// <summary>
    /// Null when no display opens. <paramref name="show"/> gets the pointer's place on the screen when files are being
    /// dragged, <paramref name="hide"/> follows when that is over. Both run on the watch thread.
    /// </summary>
    public static X11DragWatch? Start(Action<int, int> show, Action hide)
    {
        var display = X11Windows.Connect();
        if (display == 0)
        {
            return null;
        }

        if (XFixesQueryExtension(display, out var eventBase, out _) == 0)
        {
            _ = XCloseDisplay(display);
            return null;
        }

        // XFixesSelectionNotify is the extension's first event.
        var watch = new X11DragWatch(display, eventBase, show, hide);
        new Thread(watch.Run) { IsBackground = true, Name = "edgepad-x11-drag" }.Start();
        return watch;
    }

    /// <summary>Asks the thread to stop. It closes the connection itself, within a second, so this never blocks.</summary>
    public void Dispose() => stopped = true;

    private void Run()
    {
        try
        {
            XFixesSelectSelectionInput(display, window, selection, OwnerChanges);
            var poll = new PollFd(XConnectionNumber(display), PollIn, 0);
            var message = new byte[EventSize];
            while (!stopped)
            {
                // Before the queue is emptied: the pointer's round trip can queue an event the descriptor no longer shows.
                if (drag.Shown)
                {
                    drag.Tick(Held(X11.Pointer(display).Mask), Environment.TickCount64);
                }

                while (XPending(display) > 0)
                {
                    _ = XNextEvent(display, message);
                    Handle(message);
                }

                if (told && !drag.Shown)
                {
                    told = false;
                    hide();
                }

                _ = Poll(ref poll, 1, drag.Shown ? PointerMs : StopCheckMs);
            }
        }
        catch (Exception e)
        {
            // Unhandled on this thread it would take the whole app with it.
            Log.Write($"The drop circle stopped watching for drags: {e.GetType().Name}: {e.Message}");
        }
        finally
        {
            if (told)
            {
                hide();
            }

            _ = XCloseDisplay(display);
        }
    }

    private void Handle(byte[] message)
    {
        var type = BitConverter.ToInt32(message, 0);
        if (type == ownerEvent)
        {
            owner = MemoryMarshal.Read<nuint>(message.AsSpan(OwnerOffset));
            claimTime = MemoryMarshal.Read<nuint>(message.AsSpan(ClaimTimeOffset));
            drag.Claimed(owner != 0, Held(X11.Pointer(display).Mask));
            if (drag.Phase == DragPhase.Asked)
            {
                _ = XDeleteProperty(display, window, answer);
                _ = XConvertSelection(display, selection, uriList, answer, window, claimTime);
            }
        }
        else if (type == SelectionNotify && BitConverter.ToUInt64(message, TimeOffset) == claimTime)
        {
            var files = BitConverter.ToUInt64(message, PropertyOffset) != 0 ? AnswerHasFiles() : OwnerNamesFiles();
            var (x, y, mask) = X11.Pointer(display);
            drag.Answered(files, Held(mask), Environment.TickCount64);
            if (drag.Shown && !told && !stopped)
            {
                told = true;
                show(x, y);
            }
        }
    }

    /// <summary>The list's first 4 KB are enough. One too long for a property comes as INCR (format 32), which only a file manager's is.</summary>
    private bool AnswerHasFiles()
    {
        var list = X11Windows.Property(display, window, answer, 8);
        return list.Length > 0
            ? UriList.HasLocalFile(Encoding.UTF8.GetString(list))
            : X11Windows.Property(display, window, answer, 32).Length > 0;
    }

    // The owner's window may be gone by now: that reads as an empty list (X11Windows installs a handler that returns).
    private bool OwnerNamesFiles() => X11Windows.Longs(display, owner, typeList).Contains(uriList);

    private static bool Held(uint mask) => (mask & ButtonsMask) != 0;

    [StructLayout(LayoutKind.Sequential)]
    private struct PollFd(int fd, short events, short revents)
    {
        public int Fd = fd;
        public short Events = events;
        public short Revents = revents;
    }

    [LibraryImport(Libc, EntryPoint = "poll")]
    private static partial int Poll(ref PollFd fds, nuint count, int timeout);

    [LibraryImport(Xfixes)]
    private static partial int XFixesQueryExtension(nint display, out int eventBase, out int errorBase);

    [LibraryImport(Xfixes)]
    private static partial void XFixesSelectSelectionInput(nint display, nuint window, nuint selection, nuint mask);

    [LibraryImport(Xlib)]
    private static partial int XCloseDisplay(nint display);

    [LibraryImport(Xlib)]
    private static partial nuint XDefaultRootWindow(nint display);

    [LibraryImport(Xlib)]
    private static partial nuint XCreateSimpleWindow(
        nint display, nuint parent, int x, int y, uint width, uint height, uint borderWidth, nuint border, nuint background);

    [LibraryImport(Xlib, StringMarshalling = StringMarshalling.Utf8)]
    private static partial nuint XInternAtom(nint display, string name, int onlyIfExists);

    [LibraryImport(Xlib)]
    private static partial int XConvertSelection(
        nint display, nuint selection, nuint target, nuint property, nuint requestor, nuint time);

    [LibraryImport(Xlib)]
    private static partial int XDeleteProperty(nint display, nuint window, nuint property);

    [LibraryImport(Xlib)]
    private static partial int XConnectionNumber(nint display);

    [LibraryImport(Xlib)]
    private static partial int XPending(nint display);

    [LibraryImport(Xlib)]
    private static partial int XNextEvent(nint display, [Out] byte[] message);
}
