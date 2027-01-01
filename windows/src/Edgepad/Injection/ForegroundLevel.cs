using System.Runtime.InteropServices;

namespace Edgepad.Injection;

/// <summary>
/// Whether the window in front belongs to a process of a higher integrity level than Edgepad's, such as an elevated Task
/// Manager. Windows then discards Edgepad's input (UIPI) while SendInput still says it took it, so this is the only way to
/// know. A process is looked at only when the window in front changed: this is asked for every batch of input. A level
/// that cannot be read is not higher. Safe from any thread.
/// </summary>
/// <param name="front">The window in front and its process; 0 for none.</param>
/// <param name="level">A process's integrity level, or null when it cannot be read.</param>
internal sealed partial class ForegroundLevel(Func<(nint Window, uint Process)> front, Func<uint, int?> level)
{
    private const uint QueryLimitedInformation = 0x1000;
    private const uint TokenQuery = 0x0008;
    private const int TokenIntegrityLevel = 25;

    // The label and the longest SID it can point to.
    private const int LabelBytes = 128;

    private readonly Lock gate = new();
    private readonly Func<uint, int?> lookup = level;
    private readonly int? own = level((uint)Environment.ProcessId);
    private (nint Window, uint Process) seen;
    private bool higher;

    public static ForegroundLevel Shared { get; } = new(Front, Read);

    public bool Higher()
    {
        var now = front();
        lock (gate)
        {
            if (now != seen)
            {
                seen = now;

                // False whenever either level is unknown.
                higher = now.Window != 0 && lookup(now.Process) > own;
            }

            return higher;
        }
    }

    private static (nint Window, uint Process) Front()
    {
        var window = NativeMethods.GetForegroundWindow();
        if (window == 0)
        {
            return default;
        }

        _ = NativeMethods.GetWindowThreadProcessId(window, out var process);
        return (window, process);
    }

    internal static int? Read(uint process)
    {
        var handle = OpenProcess(QueryLimitedInformation, false, process);
        if (handle == 0)
        {
            return null;
        }

        nint token = 0;
        var label = Marshal.AllocHGlobal(LabelBytes);
        try
        {
            if (!OpenProcessToken(handle, TokenQuery, out token) || !GetTokenInformation(token, TokenIntegrityLevel, label, LabelBytes, out _))
            {
                return null;
            }

            // The label starts with a pointer to its SID, whose last sub-authority is the level. A SID is a revision byte,
            // the count of sub-authorities, six bytes of authority and then the sub-authorities.
            var sid = Marshal.ReadIntPtr(label);
            return Marshal.ReadInt32(sid, 8 + (4 * (Marshal.ReadByte(sid, 1) - 1)));
        }
        finally
        {
            Marshal.FreeHGlobal(label);
            if (token != 0)
            {
                _ = CloseHandle(token);
            }

            _ = CloseHandle(handle);
        }
    }

    [LibraryImport("kernel32.dll")]
    private static partial nint OpenProcess(uint access, [MarshalAs(UnmanagedType.Bool)] bool inherit, uint processId);

    [LibraryImport("kernel32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool CloseHandle(nint handle);

    [LibraryImport("advapi32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool OpenProcessToken(nint process, uint access, out nint token);

    [LibraryImport("advapi32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool GetTokenInformation(nint token, int kind, nint information, int length, out int needed);
}
