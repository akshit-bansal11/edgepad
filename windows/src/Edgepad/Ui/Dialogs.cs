using System.Runtime.InteropServices;

namespace Edgepad.Ui;

/// <summary>Closes whatever dialogs are up, each as Cancel would: Windows' own and this app's.</summary>
internal static partial class Dialogs
{
    private const uint WmClose = 0x0010;

    /// <summary>UI thread. Posted, so the dialogs go once the caller has returned to their message loop.</summary>
    public static unsafe void CloseAll()
    {
        foreach (var form in Application.OpenForms.Cast<Form>().Where(form => form.Modal).ToArray())
        {
            form.BeginInvoke(form.Close);
        }

        // Task, file and folder dialogs are Windows' own windows, of its dialog class.
        _ = EnumThreadWindows(GetCurrentThreadId(), &CloseDialog, 0);
    }

    [UnmanagedCallersOnly]
    private static unsafe int CloseDialog(nint window, nint unused)
    {
        var name = stackalloc char[16];
        var length = GetClassNameW(window, name, 16);
        if (new ReadOnlySpan<char>(name, length) is "#32770")
        {
            _ = PostMessageW(window, WmClose, 0, 0);
        }

        return 1;
    }

    [LibraryImport("kernel32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static partial uint GetCurrentThreadId();

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static unsafe partial bool EnumThreadWindows(uint thread, delegate* unmanaged<nint, nint, int> callback, nint lParam);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    private static unsafe partial int GetClassNameW(nint window, char* name, int capacity);

    [LibraryImport("user32.dll")]
    [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool PostMessageW(nint window, uint message, nint wParam, nint lParam);
}
