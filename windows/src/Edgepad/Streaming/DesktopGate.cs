using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Text;

namespace Edgepad.Streaming;

/// <summary>Asks Windows, now, what <see cref="DesktopLock"/> judges. Any thread.</summary>
internal static partial class DesktopGate
{
    private const uint DesktopReadSwitch = 0x0101; // DESKTOP_READOBJECTS, DESKTOP_SWITCHDESKTOP
    private const int UserObjectName = 2; // UOI_NAME
    private const int CurrentSession = -1; // WTS_CURRENT_SESSION
    private const int SessionInfoEx = 25; // WTSSessionInfoEx
    private const uint GetSaverRunning = 0x0072; // SPI_GETSCREENSAVERRUNNING
    private const uint GetSaverSecure = 0x0076; // SPI_GETSCREENSAVESECURE

    // WTSINFOEXW: Level, then level 1 on an 8 byte boundary: SessionId, SessionState, SessionFlags.
    internal const int SessionIdAt = 8;
    private const int StateAt = 12;
    private const int FlagsAt = 16;

    private static long promptAskedAt = long.MinValue / 2;
    private static volatile bool prompted;

    public static LockState Now()
    {
        var info = SessionInfo();
        return DesktopLock.Judge(
            info is null ? null : BitConverter.ToInt32(info, StateAt),
            info is null ? null : BitConverter.ToInt32(info, FlagsAt),
            OnDefaultDesktop(),
            SecureSaver(),
            PromptUp);
    }

    /// <summary>The first fields of this session's WTSINFOEXW, or null when Windows does not answer.</summary>
    internal static byte[]? SessionInfo()
    {
        if (!WTSQuerySessionInformationW(0, CurrentSession, SessionInfoEx, out var buffer, out var length))
        {
            return null;
        }

        try
        {
            if (length < FlagsAt + sizeof(int) || Marshal.ReadInt32(buffer) != 1)
            {
                return null;
            }

            var info = new byte[FlagsAt + sizeof(int)];
            Marshal.Copy(buffer, info, 0, info.Length);
            return info;
        }
        finally
        {
            WTSFreeMemory(buffer);
        }
    }

    // UAC's and the sign-in screen's desktops cannot be opened from here: the input desktop must be the user's own.
    private static bool OnDefaultDesktop()
    {
        var desktop = OpenInputDesktop(0, false, DesktopReadSwitch);
        if (desktop == 0)
        {
            return false;
        }

        var name = new byte[64];
        var read = GetUserObjectInformationW(desktop, UserObjectName, name, name.Length, out var needed);
        _ = CloseDesktop(desktop);
        return read && Encoding.Unicode.GetString(name, 0, Math.Clamp(needed, 0, name.Length)).TrimEnd('\0') == "Default";
    }

    private static bool SecureSaver() =>
        !SystemParametersInfoW(GetSaverRunning, 0, out var running, 0)
        || (running != 0 && (!SystemParametersInfoW(GetSaverSecure, 0, out var secure, 0) || secure != 0));

    // consent.exe is the permission prompt, and runs in the session it asks in.
    // ponytail: listing processes on every picture and every mouse move is too dear, so the answer is kept 100 ms; a
    // process-start watch would replace it if that gap matters.
    private static bool PromptUp()
    {
        var now = Environment.TickCount64;
        if (now - promptAskedAt < 100)
        {
            return prompted;
        }

        promptAskedAt = now;
        return prompted = Prompting();
    }

    private static bool Prompting()
    {
        using var self = Process.GetCurrentProcess();
        var found = false;
        foreach (var process in Process.GetProcessesByName("consent"))
        {
            using (process)
            {
                found |= process.SessionId == self.SessionId;
            }
        }

        return found;
    }

    [LibraryImport("wtsapi32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool WTSQuerySessionInformationW(nint server, int session, int infoClass, out nint buffer, out int length);

    [LibraryImport("wtsapi32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial void WTSFreeMemory(nint memory);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool SystemParametersInfoW(uint action, uint parameter, out int value, uint update);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial nint OpenInputDesktop(uint flags, [MarshalAs(UnmanagedType.Bool)] bool inherit, uint access);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool GetUserObjectInformationW(nint handle, int index, [Out] byte[] information, int length, out int needed);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool CloseDesktop(nint desktop);
}
