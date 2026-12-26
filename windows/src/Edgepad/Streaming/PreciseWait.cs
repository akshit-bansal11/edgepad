using System.Runtime.InteropServices;

namespace Edgepad.Streaming;

/// <summary>
/// A wait of a few milliseconds that lasts that long: a high-resolution waitable timer, so the system's timer is never
/// raised. Where Windows has none (before 1803) it is a plain sleep, up to a timer tick longer. One thread at a time.
/// </summary>
internal sealed partial class PreciseWait : IDisposable
{
    private const uint HighResolution = 0x00000002; // CREATE_WAITABLE_TIMER_HIGH_RESOLUTION
    private const uint AllAccess = 0x001F0003; // TIMER_ALL_ACCESS
    private const uint Forever = 0xFFFFFFFF;

    private readonly nint timer = CreateWaitableTimerExW(0, 0, HighResolution, AllAccess);

    public void Sleep(int milliseconds)
    {
        // Negative: from now, in 100 ns.
        var due = -milliseconds * TimeSpan.TicksPerMillisecond;
        if (timer != 0 && SetWaitableTimer(timer, in due, 0, 0, 0, false))
        {
            _ = WaitForSingleObject(timer, Forever);
            return;
        }

        Thread.Sleep(milliseconds);
    }

    public void Dispose()
    {
        if (timer != 0)
        {
            _ = CloseHandle(timer);
        }
    }

    [LibraryImport("kernel32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial nint CreateWaitableTimerExW(nint attributes, nint name, uint flags, uint access);

    [LibraryImport("kernel32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool SetWaitableTimer(nint timer, in long due, int period, nint routine, nint argument, [MarshalAs(UnmanagedType.Bool)] bool resume);

    [LibraryImport("kernel32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial uint WaitForSingleObject(nint handle, uint milliseconds);

    [LibraryImport("kernel32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool CloseHandle(nint handle);
}
