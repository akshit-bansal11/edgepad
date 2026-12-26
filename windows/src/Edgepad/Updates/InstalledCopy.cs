using Microsoft.Win32;

namespace Edgepad.Updates;

/// <summary>
/// Whether this exe is the one Edgepad's setup installed: Edgepad.exe in the folder its uninstall entry records
/// (packaging/windows/edgepad.iss, per user). A file's name alone says nothing.
/// </summary>
internal static class InstalledCopy
{
    // AppId in edgepad.iss, with the suffix Inno Setup adds.
    private const string Entry = @"Software\Microsoft\Windows\CurrentVersion\Uninstall\{C9E1B2A4-6F3D-4E7B-9A51-2D8C0F4A7B16}_is1";

    /// <summary>Whether <paramref name="exe"/> is Edgepad.exe in <paramref name="installFolder"/>. Pure.</summary>
    public static bool Matches(string exe, string? installFolder) =>
        !string.IsNullOrEmpty(installFolder)
        && string.Equals(exe, Path.Combine(installFolder, "Edgepad.exe"), StringComparison.OrdinalIgnoreCase);

    /// <summary>False when there is no entry or it cannot be read: the copy then updates as a portable one.</summary>
    public static bool Is(string exe)
    {
        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(Entry);
            return Matches(exe, key?.GetValue("InstallLocation") as string);
        }
        catch (Exception e) when (e is System.Security.SecurityException or UnauthorizedAccessException or IOException)
        {
            Log.Write($"The install entry could not be read: {e.GetType().Name}");
            return false;
        }
    }
}
