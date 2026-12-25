using System.Globalization;
using System.Runtime.InteropServices;
using Edgepad.Dashboard;
using Edgepad.Hooks;
using Edgepad.Net;
using Edgepad.Startup;
using Edgepad.Transfer;
using Edgepad.Trust;
using Edgepad.Ui;
using Edgepad.Updates;

// Every native library this app imports is a Windows system DLL. Searching System32 only means a look-alike
// dropped beside the exe, in Downloads say, is never loaded in its place.
[assembly: System.Runtime.InteropServices.DefaultDllImportSearchPaths(System.Runtime.InteropServices.DllImportSearchPath.System32)]

namespace Edgepad;

/// <summary>
/// The entry point. An agent's hook command and Explorer's context menu are answered and leave at once; otherwise it settles
/// which copy runs (a second launch, an update taking over, a restart as administrator) before the tray starts.
/// </summary>
internal static partial class Program
{
    /// <summary>A newer copy sets this to ask the running one to quit.</summary>
    private const string QuitEventName = @"Local\Edgepad.Quit";

    /// <summary>A second launch sets this to ask the running copy for its window.</summary>
    private const string OpenEventName = @"Local\Edgepad.Open";

    /// <summary>The settings kept for the desktop app: theme, language, keepOnTop, noMirror.</summary>
    internal const string DesktopSettingsFile = "desktop.txt";

    /// <summary>The setting that means the language Windows shows.</summary>
    internal const string SystemLanguage = "system";

    // The languages of SatelliteResourceLanguages in the project.
    private static readonly string[] Languages =
        ["en", "zh-Hans", "es", "hi", "de", "fr", "pt-BR", "ja", "ar", "ru", "ko", "it", "nl", "tr", "pl"];

    private static readonly CultureInfo WindowsCulture = CultureInfo.CurrentUICulture;

    /// <summary>How long a new copy waits for the running one to hand over.</summary>
    private static readonly TimeSpan HandOver = TimeSpan.FromSeconds(10);

    /// <summary>This build's version, without the commit hash a release build appends.</summary>
    public static string Version => Application.ProductVersion.Split('+')[0];

    /// <summary>True once the tray's message loop runs; an exception after that is not a failed start and goes unhandled.</summary>
    private static bool running;

    [STAThread]
    private static int Main(string[] args)
    {
        // A hook command of an agent's plugin: answers on the inherited stdout and leaves, before the mutex, logging or any UI.
        if (HookClient.IsHook(args))
        {
            return HookClient.RunConsole(args);
        }

        // First thing logged, so a start that dies later still leaves the facts a bug report needs (issue #158).
        Log.Write($"Edgepad {Version} launched: {Environment.OSVersion.VersionString}, UI culture {CultureInfo.CurrentUICulture.Name}, {Environment.ProcessPath}");
        try
        {
            return Run(args);
        }
        catch (Exception e) when (!running)
        {
            Log.Write($"Startup failed: {e}");
            ShowStartFailure();
            return 1;
        }
    }

    /// <summary>
    /// One plain MessageBoxW, not <see cref="Ask"/> or TaskDialog: whatever failed to start may be what they need. The
    /// English line always shows; the translated one only when the resources load.
    /// </summary>
    private static void ShowStartFailure()
    {
        var localized = string.Empty;
        try
        {
            localized = Strings.App_StartFailed;
        }
        catch (Exception e)
        {
            Log.Write($"Start-failure text not localized: {e.Message}");
        }

        const uint okWithErrorIcon = 0x10;
        _ = MessageBoxW(0, $"Edgepad could not start.\n\n{localized}\n\n{Log.FilePath}", "Edgepad", okWithErrorIcon);
    }

    [LibraryImport("user32.dll", StringMarshalling = StringMarshalling.Utf16)]
    private static partial int MessageBoxW(nint window, string text, string caption, uint type);

    [LibraryImport("user32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    internal static partial bool AllowSetForegroundWindow(int process);

    /// <summary>
    /// Draws the words in <paramref name="language"/>, one of the fifteen or <see cref="SystemLanguage"/>, from now on; false
    /// for anything else. ponytail: words a window keeps in a static stay as they were until the next start.
    /// </summary>
    internal static bool UseLanguage(string language)
    {
        if (language != SystemLanguage && !Languages.Contains(language))
        {
            return false;
        }

        // Read before the first change of culture, so it stays the one Windows shows.
        var windows = WindowsCulture;
        var culture = language == SystemLanguage ? windows : CultureInfo.GetCultureInfo(language);
        CultureInfo.DefaultThreadCurrentUICulture = culture;
        CultureInfo.CurrentUICulture = culture;

        // Named outright: a culture set inside a posted callback is gone when it returns.
        Strings.Culture = culture;
        CoreStrings.Culture = culture;
        return true;
    }

    /// <summary>The one of <see cref="Languages"/> whose words <paramref name="culture"/> is shown in.</summary>
    internal static string LanguageCode(CultureInfo culture)
    {
        for (var c = culture; c.Name.Length > 0; c = c.Parent)
        {
            if (Languages.Contains(c.Name))
            {
                return c.Name;
            }
        }

        return "en";
    }

    private static int Run(string[] args)
    {
        AppDomain.CurrentDomain.UnhandledException += (_, e) => Log.Unhandled(e.ExceptionObject);

        PhoneLabel.Unnamed = Strings.Phone_Unnamed;

        var launch = SingleInstance.Parse(args);
        if (launch.SendPaths is { Count: > 0 } paths)
        {
            // Explorer's context menu: pass the paths to the running copy and leave; a word only when none answered.
            var sent = SendPipe.Send(paths);
            if (sent != SendPipe.SendResult.Sent)
            {
                SayNotSent(sent);
            }

            return 0;
        }

        // A copy that restarted itself as administrator names the user it was started for. Another account would
        // change what HKCU means, so it refuses.
        if (!SingleInstance.RestartAllowed(launch.RestartSid, SingleInstance.CurrentUserSid()))
        {
            Log.Write($"Edgepad {Version} not started: --restart named a different user");
            return 0;
        }

        // An exception out of a UI event handler goes to the log and the app keeps running, instead of WinForms'
        // Continue/Quit box, which a tray app's owner has no way to make sense of.
        Application.SetUnhandledExceptionMode(UnhandledExceptionMode.CatchException);
        Application.ThreadException += (_, e) => Log.Write($"UI thread: {e.Exception}");
        ApplicationConfiguration.Initialize();

        // One instance per user session: a second copy would advertise a second RFCOMM service. A new copy
        // asks the running one to quit rather than exiting silently, which used to leave an old copy running
        // after an update.
        Mutex single;
        try
        {
            single = new Mutex(initiallyOwned: false, @"Local\Edgepad");
        }
        catch (UnauthorizedAccessException)
        {
            // A copy running as administrator owns the mutex, and an ordinary copy is not allowed to open it,
            // let alone ask that copy to quit.
            Log.Write($"Edgepad {Version} not started: a copy running as administrator holds the lock");
            Ask.Message(
                null,
                Strings.App_RunningAsAdmin,
                "Edgepad",
                MessageBoxIcon.Information);
            return 0;
        }

        using var owned = single;
        var lockFree = Acquire(single);
        var choice = SingleInstance.Decide(lockFree, !lockFree && (SameVersionRunning() || NewerVersionRunning()), restart: launch.RestartSid is not null);
        if (choice == LaunchChoice.Notify)
        {
            // Double-clicking the exe again to "open" it must not quit the copy that is serving a phone.
            // A copy that listens for it opens its window; an older one does not, and the owner is told.
            if (EventWaitHandle.TryOpenExisting(OpenEventName, out var shown))
            {
                using (shown)
                {
                    _ = AllowSetForegroundWindow(-1);
                    shown.Set();
                }

                return 0;
            }

            Log.Write($"Edgepad {Version} not started: this version or a newer one is already running");
            Ask.Message(
                null,
                Strings.App_AlreadyRunning,
                "Edgepad",
                MessageBoxIcon.Information);
            return 0;
        }

        if (choice == LaunchChoice.TakeOver && !TakeOver(single))
        {
            Log.Write($"Edgepad {Version} not started: another copy is running and did not hand over");
            Ask.Message(
                null,
                Strings.App_DidNotHandOver,
                "Edgepad",
                MessageBoxIcon.Information);
            return 0;
        }


        try
        {
            using var quit = new EventWaitHandle(initialState: false, EventResetMode.AutoReset, QuitEventName);

            // Held for as long as this copy runs, so a second launch of this version can tell it is one.
            using var versionMark = new Mutex(initiallyOwned: false, SingleInstance.VersionMutexName(Version));
            Log.Write($"Edgepad {Version} starting");
            CrashRecord.CopyNewAsync();

            // Up to 4.2.0 the files lived in Roaming. Moved before TrayContext builds the stores that read them, and
            // only once this copy holds the lock, so the copy that handed over is no longer writing them.
            UserFolder.Migrate(UserFolder.Legacy, UserFolder.Current, Log.Write);

            // The exe an update replaced stays until Windows restarts, for agent sessions whose hooks still name it.
            if (Environment.ProcessPath is { } self && System.Version.TryParse(Version.Split('-')[0], out var selfVersion))
            {
                _ = WindowsUpdater.CleanReplacedAsync(
                    UpdatePaths.ReplacesArgument(args), Path.Combine(UserFolder.Current, "replaced.txt"), self, selfVersion);
            }

            // Each release is its own file, Edgepad-<version>.exe, so the Run key can still name whichever copy
            // was running when Start with Windows was ticked. Point it at this one: the version last run is the
            // one that starts at sign-in, not the one the setting happened to be switched on from.
            if (RunAtLogin.IsEnabled)
            {
                RunAtLogin.Set(true);
            }

            // Before anything is worded. An unknown or missing value leaves Windows' language.
            _ = UseLanguage(new IntegrationSettings(Path.Combine(UserFolder.Current, DesktopSettingsFile)).Text("language"));

            using var open = new EventWaitHandle(initialState: false, EventResetMode.AutoReset, OpenEventName);

            // No window at sign-in, nor when an update starts its new copy.
            var show = !launch.Background && UpdatePaths.ReplacesArgument(args) is null;

            var tray = new TrayContext(quit, open, show);
            try
            {
                running = true;
                Application.Run(tray);
            }
            finally
            {
                // Shutting down must never stop this copy from letting go of the lock.
                try
                {
                    tray.Dispose();
                }
                catch (Exception e)
                {
                    Log.Write($"Shutdown: {e}");
                }
            }
        }
        finally
        {
            single.ReleaseMutex();
        }

        return 0;
    }

    // Explorer starts one process per selected item: the first to get here says it, the rest leave quietly.
    private static void SayNotSent(SendPipe.SendResult why)
    {
        using var notice = new Mutex(initiallyOwned: false, @"Local\Edgepad.SendNotice");
        if (!Acquire(notice))
        {
            return;
        }

        try
        {
            ApplicationConfiguration.Initialize();
            var text = why == SendPipe.SendResult.Refused ? Strings.SendTo_Elevated : Strings.SendTo_NotRunning;
            Ask.Message(null, text, "Edgepad", MessageBoxIcon.Information);
        }
        finally
        {
            notice.ReleaseMutex();
        }
    }

    /// <summary>True when nothing else holds the single-instance lock, and this copy now does.</summary>
    private static bool Acquire(Mutex single)
    {
        try
        {
            return single.WaitOne(TimeSpan.Zero);
        }
        catch (AbandonedMutexException)
        {
            // The previous owner exited without releasing it; the wait still acquired it.
            return true;
        }
    }

    /// <summary>
    /// True when another Edgepad process is a newer version than this one. An older exe started by mistake (a stale
    /// shortcut, an old download) must not quit the newer copy and take its place, which would also point the Run key
    /// back at it. A process whose version cannot be read, an elevated one for instance, counts as not newer.
    /// </summary>
    private static bool NewerVersionRunning()
    {
        if (!System.Version.TryParse(Version.Split('-')[0], out var own))
        {
            return false;
        }

        using var self = System.Diagnostics.Process.GetCurrentProcess();
        // Each release is its own file, Edgepad-<version>.exe, so another version runs under another process name.
        foreach (var other in System.Diagnostics.Process.GetProcesses())
        {
            using (other)
            {
                try
                {
                    if (other.Id != self.Id
                        && other.ProcessName.StartsWith("Edgepad", StringComparison.OrdinalIgnoreCase)
                        && System.Version.TryParse(other.MainModule?.FileVersionInfo.ProductVersion?.Split('+')[0].Split('-')[0], out var theirs)
                        && theirs > own)
                    {
                        return true;
                    }
                }
                catch (Exception e) when (e is System.ComponentModel.Win32Exception or InvalidOperationException or NotSupportedException)
                {
                    // Not ours to read: not counted.
                }
            }
        }

        return false;
    }

    private static bool SameVersionRunning()
    {
        if (!Mutex.TryOpenExisting(SingleInstance.VersionMutexName(Version), out var mark))
        {
            return false;
        }

        mark.Dispose();
        return true;
    }

    /// <summary>True once this copy holds the single-instance mutex, after asking the running (different) copy to quit.</summary>
    private static bool TakeOver(Mutex single)
    {
        try
        {
            // Copies from before 0.3.0 do not listen for this; they keep the mutex and this copy gives up.
            if (EventWaitHandle.TryOpenExisting(QuitEventName, out var quit))
            {
                using (quit)
                {
                    quit.Set();
                }
            }

            return single.WaitOne(HandOver);
        }
        catch (AbandonedMutexException)
        {
            // The previous owner exited without releasing it; the wait still acquired it.
            return true;
        }
    }
}
