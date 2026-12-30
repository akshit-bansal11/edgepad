using System.ComponentModel;
using System.Diagnostics;
using System.Security.Cryptography;
using Edgepad.DesktopApp;
using Edgepad.Trust;
using Microsoft.Win32;

namespace Edgepad.Streaming;

/// <summary>How asking to install the camera ended.</summary>
internal enum CameraSetupResult
{
    Done,
    Refused,
    Failed,
}

/// <summary>
/// The camera's files as the exe carries them, and the one step that needs an administrator: putting "Edgepad Camera" into
/// Windows, for every user. Setup does not install it: every copy, installed or portable, asks here.
/// </summary>
internal static class CameraSetup
{
    public const string Host = "edgepad-camera-host.exe";
    private const string Setup = "edgepad-camera-setup.exe";
    private const string Dll = "edgepad_camera.dll";

    // camera/common/src/lib.rs CLSID_TEXT and FILTER_CLSID_TEXT: Windows 11's media source, and the DirectShow filter below it.
    private const string SourceClass = @"SOFTWARE\Classes\CLSID\{7A1F3C52-9D0E-4B8A-A6C4-2F5B8E91D7C3}\InprocServer32";
    private const string FilterClass = @"SOFTWARE\Classes\CLSID\{5C9E1B70-2A4D-4E36-9B8F-0D6A7C14E2A9}\InprocServer32";
    private const int Cancelled = 1223; // ERROR_CANCELLED
    private const int Restart = 3; // setup's "done, restart Windows"

    private static readonly Lock Gate = new();

    /// <summary>
    /// Puts the camera's files on disk, checked, and returns where, with each held so that nothing can change it until the
    /// caller disposes of it.
    /// </summary>
    public static (string Folder, IReadOnlyList<FileStream> Files) Unpack()
    {
        lock (Gate)
        {
            var elevated = Environment.IsPrivilegedProcess;
            var anchor = AppFiles.Anchor(elevated);
            var relative = Path.Combine("Edgepad", "app", Program.Version);
            var files = AppFiles.Prepare(Resource, [Host, Setup, Dll], anchor, relative, elevated);
            AppFiles.Prune(Path.Combine(AppFiles.Root(elevated), "app"), Program.Version);
            return (Path.Combine(anchor, relative), files);
        }
    }

    /// <summary>Whether Windows has an Edgepad Camera, of any build and either kind.</summary>
    public static bool IsPresent()
    {
        try
        {
            using var machine = RegistryKey.OpenBaseKey(RegistryHive.LocalMachine, RegistryView.Registry64);
            using var source = machine.OpenSubKey(SourceClass);
            using var filter = machine.OpenSubKey(FilterClass);
            return source is not null || filter is not null;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or System.Security.SecurityException)
        {
            Log.Write($"The camera's installation could not be read: {e.GetType().Name}");
            return false;
        }
    }

    /// <summary>
    /// Whether Windows has the camera of this build, of the kind this Windows uses. False for none, another build's, or
    /// Windows 10's camera on a laptop since upgraded to Windows 11.
    /// </summary>
    public static bool IsCurrent()
    {
        try
        {
            using var dll = Resource(Dll);
            // The name camera/setup gives the DLL: its content's hash.
            var wanted = $"edgepad_camera-{Convert.ToHexStringLower(SHA256.HashData(dll).AsSpan(0, 8))}.dll";
            using var machine = RegistryKey.OpenBaseKey(RegistryHive.LocalMachine, RegistryView.Registry64);
            // camera/common/src/lib.rs has_virtual_camera.
            using var key = machine.OpenSubKey(OperatingSystem.IsWindowsVersionAtLeast(10, 0, 22000) ? SourceClass : FilterClass);
            return key?.GetValue(null) is string path
                && string.Equals(Path.GetFileName(path), wanted, StringComparison.OrdinalIgnoreCase)
                && File.Exists(path);
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or System.Security.SecurityException)
        {
            Log.Write($"The camera's installation could not be read: {e.GetType().Name}");
            return false;
        }
    }

    /// <summary>
    /// Asks Windows once for administrator rights and installs. A no, or a setup that failed, is
    /// remembered in <paramref name="settings"/>: after it
    /// only <paramref name="byOwner"/>, a click of the owner's, asks again.
    /// </summary>
    public static Task<CameraSetupResult> InstallAsync(string settings, bool byOwner) => Task.Run(async () =>
    {
        var refused = new RefusedSetting(Path.Combine(settings, "camera-setup-refused.txt"));
        if (!byOwner && refused.Enabled)
        {
            return CameraSetupResult.Refused;
        }

        try
        {
            var code = await RunElevatedAsync("install").ConfigureAwait(false);
            var done = code is 0 or Restart;
            refused.Set(!done);
            if (done)
            {
                return CameraSetupResult.Done;
            }

            Log.Write($"The camera's setup ended with {code}");
            return CameraSetupResult.Failed;
        }
        catch (Win32Exception e) when (e.NativeErrorCode == Cancelled)
        {
            refused.Set(true);
            return CameraSetupResult.Refused;
        }
        catch (Exception e) when (e is Win32Exception or IOException or InvalidDataException or InvalidOperationException
            or UnauthorizedAccessException)
        {
            refused.Set(true);
            Log.Write($"The camera could not be installed: {e.GetType().Name}");
            return CameraSetupResult.Failed;
        }
    });

    /// <summary>For the uninstaller: asks Windows for administrator rights and takes the camera away. A no leaves it.</summary>
    public static async Task RemoveAsync()
    {
        try
        {
            var code = await RunElevatedAsync("remove").ConfigureAwait(false);
            Log.Write($"The camera's removal ended with {code}");
        }
        catch (Exception e) when (e is Win32Exception or IOException or InvalidDataException or InvalidOperationException
            or UnauthorizedAccessException)
        {
            Log.Write($"The camera stayed: {e.GetType().Name}");
        }
    }

    // The one way the camera's setup is started as administrator: unpacked, checked and held until it ends.
    private static async Task<int> RunElevatedAsync(string verb)
    {
        var (folder, files) = Unpack();
        try
        {
            var path = AppFiles.RealPath(files[1], Path.Combine(folder, Setup));
            using var setup = Process.Start(new ProcessStartInfo(path, verb)
            {
                UseShellExecute = true,
                Verb = "runas",
                WindowStyle = ProcessWindowStyle.Hidden,
            }) ?? throw new InvalidOperationException("Setup did not start");
            await setup.WaitForExitAsync().ConfigureAwait(false);
            return setup.ExitCode;
        }
        finally
        {
            foreach (var file in files)
            {
                file.Dispose();
            }
        }
    }

    private static Stream Resource(string name) => typeof(CameraSetup).Assembly.GetManifestResourceStream("app/" + name)
        ?? throw new IOException("This build carries no camera");

    private sealed class RefusedSetting(string path) : SwitchFile(path, "camera setup refusal", whenUnset: false);
}
