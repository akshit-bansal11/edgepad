using System.Globalization;
using System.Reflection;
using System.Runtime.InteropServices;
using Edgepad.Startup;
using Edgepad.Trust;
using Edgepad.Ui;
using Microsoft.Win32;

namespace Edgepad.Transfer;

/// <summary>
/// "Send to phone with Edgepad" in Explorer's context menu for files and folders: two per-user verbs under
/// <c>HKCU\Software\Classes</c>, so no admin rights. Each starts <c>Edgepad.exe --send "path"</c>, one process for each
/// selected item; <see cref="SendGather"/> puts them back together. It replaces the Send to shortcut of earlier versions.
/// </summary>
internal static class ShellMenu
{
    /// <summary>The owner's switch for the item, on unless they turned it off.</summary>
    public static SwitchFile SettingIn(string directory) => new Setting(Path.Combine(directory, "send-menu.txt"));

    private sealed class Setting(string path) : SwitchFile(path, "send menu", whenUnset: true);

    private const string ShortcutName = "Edgepad.lnk";
    private static readonly string[] Keys = [@"Software\Classes\*\shell\Edgepad", @"Software\Classes\Directory\shell\Edgepad"];

    /// <summary>The verb's command line. A file name cannot hold a quote, so <c>%1</c> in quotes stays one argument.</summary>
    internal static string Command(string exe) => $"\"{exe}\" {SingleInstance.SendOption} \"%1\"";

    /// <summary>Whether a Send to shortcut is the one Edgepad made: it starts an Edgepad exe with the send option alone.</summary>
    internal static bool IsOurShortcut(string? target, string? arguments) =>
        arguments == SingleInstance.SendOption
        && Path.GetFileName(target) is { } name
        && name.StartsWith("Edgepad", StringComparison.OrdinalIgnoreCase)
        && name.EndsWith(".exe", StringComparison.OrdinalIgnoreCase);

    /// <summary>Takes the two verbs away, and the old shortcut: what the owner's switch does before the exe is deleted.</summary>
    /// <returns>False when Windows refused.</returns>
    public static bool Remove()
    {
        try
        {
            foreach (var path in Keys)
            {
                Registry.CurrentUser.DeleteSubKeyTree(path, throwOnMissingSubKey: false);
            }
        }
        catch (Exception e) when (e is System.Security.SecurityException or UnauthorizedAccessException or IOException)
        {
            Log.Write($"Context menu item not removed: {e.Message}");
            return false;
        }

        RemoveShortcut();
        return true;
    }

    /// <summary>Takes away only the verbs that start <paramref name="exe"/>: another copy's stay.</summary>
    public static void RemoveFor(string exe)
    {
        try
        {
            foreach (var path in Keys)
            {
                bool ours;
                using (var command = Registry.CurrentUser.OpenSubKey(path + @"\command"))
                {
                    ours = string.Equals(command?.GetValue(null) as string, Command(exe), StringComparison.OrdinalIgnoreCase);
                }

                if (ours)
                {
                    Registry.CurrentUser.DeleteSubKeyTree(path, throwOnMissingSubKey: false);
                }
            }
        }
        catch (Exception e) when (e is System.Security.SecurityException or UnauthorizedAccessException or IOException)
        {
            Log.Write($"Context menu item not removed: {e.Message}");
        }
    }

    /// <summary>Writes the two verbs, or repoints them when an update moved the exe, and takes the old shortcut away.</summary>
    public static void Ensure()
    {
        if (Environment.ProcessPath is not { } exe)
        {
            return;
        }

        try
        {
            foreach (var path in Keys)
            {
                using var verb = Registry.CurrentUser.CreateSubKey(path);
                verb.SetValue("MUIVerb", Strings.Shell_SendToPhone);
                verb.SetValue("Icon", $"\"{exe}\",0");
                verb.SetValue("MultiSelectModel", "Player");
                using var command = verb.CreateSubKey("command");
                command.SetValue(null, Command(exe));
            }
        }
        catch (Exception e) when (e is System.Security.SecurityException or UnauthorizedAccessException or IOException)
        {
            // The shortcut stays: it is the only way in until the menu item can be written.
            Log.Write($"Context menu item not written: {e.Message}");
            return;
        }

        RemoveShortcut();
    }

    private static void RemoveShortcut()
    {
        object? shell = null;
        object? link = null;
        try
        {
            var file = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.SendTo), ShortcutName);
            if (!File.Exists(file) || Type.GetTypeFromProgID("WScript.Shell") is not { } type)
            {
                return;
            }

            // CreateShortcut on a file that exists reads it.
            shell = Activator.CreateInstance(type);
            link = type.InvokeMember("CreateShortcut", BindingFlags.InvokeMethod, null, shell, [file], CultureInfo.InvariantCulture);
            if (link is null)
            {
                return;
            }

            var linkType = link.GetType();
            var target = linkType.InvokeMember("TargetPath", BindingFlags.GetProperty, null, link, null, CultureInfo.InvariantCulture) as string;
            var arguments = linkType.InvokeMember("Arguments", BindingFlags.GetProperty, null, link, null, CultureInfo.InvariantCulture) as string;
            if (IsOurShortcut(target, arguments))
            {
                File.Delete(file);
            }
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or TargetInvocationException or COMException
            or MissingMemberException or InvalidCastException or NotSupportedException)
        {
            Log.Write($"Old Send to shortcut not removed: {e.Message}");
        }
        finally
        {
            foreach (var com in new[] { link, shell })
            {
                if (com is not null && Marshal.IsComObject(com))
                {
                    _ = Marshal.ReleaseComObject(com);
                }
            }
        }
    }
}
