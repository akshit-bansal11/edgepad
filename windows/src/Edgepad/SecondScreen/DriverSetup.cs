using System.ComponentModel;
using System.Diagnostics;
using System.Text;

namespace Edgepad.SecondScreen;

/// <summary>
/// The one-time setup of Act as display: the signed driver package in the program's folder, installed or removed by
/// driver-setup.ps1 behind one administrator prompt. A release carries no package until the driver is signed.
/// </summary>
internal static class DriverSetup
{
    private const int Restart = 3010;

    // The signer a package must carry: the name in its certificate. Empty while nobody signs the driver, and then setup
    // is never offered and the script refuses. Nothing else may set it.
    private const string Publisher = "";

    private static string Folder => Path.Combine(AppContext.BaseDirectory, "driver");

    public static bool HasPackage => File.Exists(Path.Combine(Folder, "EdgepadDisplay.inf"));

    public static bool CanInstall => Offerable(Publisher, Folder);

    internal static bool Offerable(string publisher, string folder) =>
        publisher.Length > 0 && File.Exists(Path.Combine(folder, "EdgepadDisplay.inf"));

    public static bool Installed
    {
        get
        {
            using var screen = VirtualScreen.Open(out var state);
            return state != DriverState.Missing;
        }
    }

    /// <summary>False when the owner said no or the setup failed; the log says which.</summary>
    public static Task<bool> InstallAsync() => RunAsync("install");

    public static Task<bool> RemoveAsync() => RunAsync("remove");

    // The script is read from this exe and passed whole, so no file a user's program could change is run as administrator.
    internal static string Script(string verb, string source)
    {
        using var resource = typeof(DriverSetup).Assembly.GetManifestResourceStream("Edgepad.SecondScreen.driver-setup.ps1")
            ?? throw new IOException("This build carries no driver setup");
        using var reader = new StreamReader(resource);
        // As base64: no character of a folder's name can end the string it stands in.
        var folder = Convert.ToBase64String(Encoding.UTF8.GetBytes(source));
        return $"$Publisher = '{Publisher}'\n$Verb = '{verb}'\n$Source = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('{folder}'))\n{reader.ReadToEnd()}";
    }

    private static Task<bool> RunAsync(string verb) => Task.Run(async () =>
    {
        try
        {
            var system = Environment.SystemDirectory;
            var encoded = Convert.ToBase64String(Encoding.Unicode.GetBytes(Script(verb, Folder)));
            using var elevated = Process.Start(new ProcessStartInfo(
                Path.Combine(system, "WindowsPowerShell", "v1.0", "powershell.exe"),
                $"-NoProfile -NonInteractive -ExecutionPolicy Bypass -EncodedCommand {encoded}")
            {
                Verb = "runas",
                UseShellExecute = true,
                WindowStyle = ProcessWindowStyle.Hidden,
                WorkingDirectory = system,
            });
            if (elevated is null)
            {
                Log.Write($"The display driver's {verb} did not start");
                return false;
            }

            await elevated.WaitForExitAsync().ConfigureAwait(false);
            Log.Write($"The display driver's {verb} ended with {elevated.ExitCode}");
            return elevated.ExitCode is 0 or Restart;
        }
        catch (Exception e) when (e is Win32Exception or IOException or InvalidOperationException)
        {
            // A no to Windows' prompt comes here too.
            Log.Write($"The display driver's {verb} failed: {e.GetType().Name}");
            return false;
        }
    });
}
