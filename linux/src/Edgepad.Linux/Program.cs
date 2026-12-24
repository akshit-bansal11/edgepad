using System.Globalization;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Runtime.Versioning;
using Edgepad.Bluetooth;
using Edgepad.Dashboard;
using Edgepad.Hooks;
using Edgepad.Net;
using Edgepad.Platform;
using Edgepad.Trust;
using Edgepad.Ui;

// On Linux only AssemblyDirectory has any meaning here, and leaving it out means libc is never loaded from a
// look-alike dropped beside the app: the system loader's own search finds it.
[assembly: DefaultDllImportSearchPaths(DllImportSearchPath.System32)]

namespace Edgepad;

// The app is Linux only; saying so lets the platform analyzer check the signal and file-lock calls against Linux
// alone. On the class, not the assembly, so the tests can still call the rest from a plain net10.0 project.
[SupportedOSPlatform("linux")]
internal static class Program
{
    /// <summary>This build's version, without the commit hash a release build appends.</summary>
    private static string Version =>
        typeof(Program).Assembly.GetCustomAttribute<AssemblyInformationalVersionAttribute>()?.InformationalVersion.Split('+')[0] ?? "0.0.0";

    private static int Main(string[] args)
    {
        // A hook command of an agent's plugin: answers on stdout and leaves, before the lock, the tray, logging or any UI.
        if (HookClient.IsHook(args))
        {
            return HookClient.RunConsole(args);
        }

        // Before any message or UI, and any thread, so every thread shows the shared strings in the desktop's language.
        if (Language.FromEnvironment(Environment.GetEnvironmentVariable) is { } language)
        {
            CultureInfo.CurrentUICulture = CultureInfo.DefaultThreadCurrentUICulture = new CultureInfo(language);
        }

        PhoneLabel.Unnamed = LinuxStrings.Phone_Unnamed;

        // "edgepad --send FILE...", from the Send to phone desktop entry: hand the files to the running copy and leave.
        if (args is ["--send", .. { Length: > 0 } files])
        {
            if (SendSocket.Send(files))
            {
                return 0;
            }

            Console.Error.WriteLine(LinuxStrings.Cli_NotRunning);
            return 1;
        }

        AppDomain.CurrentDomain.UnhandledException += (_, e) => Log.Unhandled(e.ExceptionObject);

        // One instance per user: a second copy would register a second profile for the same service id.
        PrivateStorage.CreateDirectory(Xdg.CacheFolder);
        var lockPath = Path.Combine(Xdg.CacheFolder, "lock");
        var runningPath = Path.Combine(Xdg.CacheFolder, "running");
        using var single = TakeLock(lockPath) ?? HandleSecondLaunch(lockPath, runningPath);
        if (single is null)
        {
            return 1;
        }

        NameSelf(runningPath);

        Log.Write($"Edgepad {Version} starting");
        CrashRecord.CopyNewAsync();
        var config = Xdg.ConfigFolder;
        var trust = new TrustStore(Path.Combine(config, "trusted-phone.txt"));
        var pin = new PinStore(config);

        // Wi-Fi and USB: off until the owner says yes (network.txt); the pairings and this laptop's id live beside it.
        var networkSettings = NetworkSettings.ForCurrentUser(config);
        // Keys sealed under a wrapping key from the desktop's keyring; with no keyring they stay plain in the private file.
        var paired = new PairedLinks(Path.Combine(config, "paired-links.txt"), protector: new LinuxKeyProtector())
        {
            // A pairing key that cannot be opened: that phone pairs again, and the owner is told once.
            KeyUnreadable = name =>
                Notifier.Send(LinuxStrings.App_Name, Say.Format(LinuxStrings.Notice_PairAgain, name)),
        };
        var identity = LinkIdentity.ForCurrentUser(config);

        // SIGTERM (a logout, systemd, kill) and Ctrl+C end the UI loop, or the wait below when there is no UI,
        // instead of the process, so the server's Dispose runs and releases whatever the phone was holding down.
        using var shell = new Shell(trust, pin, networkSettings, paired, identity, Version);
        using var quit = new ManualResetEventSlim();
        using var terminate = PosixSignalRegistration.Create(PosixSignal.SIGTERM, Stop);
        using var interrupt = PosixSignalRegistration.Create(PosixSignal.SIGINT, Stop);
        var exitCode = 0;

        // The dashboard integrations, every one off until the owner turns it on in Integrations…; made before the first phone can
        // connect, and disposed after the server (its sessions end first), which removes hook.json and the hook socket.
        using var dashboard = new LinuxDashboard(config, Version);
        LinuxDashboard.Shared = dashboard;
        dashboard.Start();
        using (var server = new LinuxServer(trust, pin, shell.AskTrust, identity, shell.SetStatus))
        {
            shell.Attach(server);
            server.Start();

            // Files handed over by "edgepad --send"; the socket is private to this user (see SendSocket).
            using var sendSocket = SendSocket.Listen(file => _ = shell.SendFileAsync(file));

            // Disposed before the server, whose HoldOff and Resume it calls.
            using var away = new SessionWatch(server.HoldOff, server.Resume, LinuxAutoLock.Shared.ScreenLocked);
            try
            {
                // The tray and the dialogs: Avalonia owns this thread until Quit. The Bluetooth service runs on
                // its own threads and keeps serving whatever happens here. Non-zero when the tray could not be set up.
                exitCode = shell.Run();
            }
            catch (Exception e)
            {
                // No display (a session over ssh, no X11 or Wayland), or Avalonia could not start. Still serve:
                // phones already trusted connect, and any other is refused because there is nobody to ask.
                Log.Write($"The tray could not start, so Edgepad runs without one until it is stopped: {e}");
                Console.Error.WriteLine(LinuxStrings.Cli_NoDisplay);
                quit.Wait();
            }

            // Before the server goes: it closes the Wi-Fi and USB links, whose sessions the server's host ends.
            shell.StopNetwork();
        }

        Log.Write($"Edgepad {Version} quitting");
        return exitCode;

        void Stop(PosixSignalContext context)
        {
            context.Cancel = true;
            quit.Set();
            shell.RequestQuit();
        }
    }

    /// <summary>
    /// Another copy holds the lock. The same version only says so (a launcher click that did nothing visible would
    /// otherwise be a mystery) and leaves; a different version asks the old one to quit and takes its place, since a
    /// second copy is how an update gets installed. Null means this copy must exit.
    /// </summary>
    private static FileStream? HandleSecondLaunch(string lockPath, string runningPath)
    {
        (string Version, int Pid)? running = null;
        try
        {
            running = SingleInstance.Parse(File.ReadAllText(runningPath));
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"The running copy's file could not be read: {e.Message}");
        }

        string? exe = null;
        if (running is { } named)
        {
            try
            {
                exe = File.ResolveLinkTarget($"/proc/{named.Pid}/exe", returnFinalTarget: false)?.FullName;
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                Log.Write($"Process {named.Pid} could not be inspected: {e.Message}");
            }
        }

        var same = SingleInstance.SameProgram(exe, Environment.ProcessPath);
        if (SingleInstance.Decide(running, Version, same) == SecondLaunch.TakeOver && running is { } old)
        {
            Log.Write($"Edgepad {Version} replaces {old.Version} (process {old.Pid})");
            if (Native.Libc.Terminate(old.Pid))
            {
                for (var wait = 0; wait < 50; wait++)
                {
                    Thread.Sleep(200);
                    if (TakeLock(lockPath) is { } taken)
                    {
                        return taken;
                    }
                }
            }

            Log.Write($"Edgepad {Version} not started: {old.Version} did not quit");
            Notifier.SendNow(LinuxStrings.Notice_StartFailedTitle, Say.Format(LinuxStrings.Notice_StillRunning, old.Version));
            return null;
        }

        Log.Write($"Edgepad {Version} not started: another copy is running");
        Console.Error.WriteLine($"{LinuxStrings.Notice_RunningTitle}. {LinuxStrings.Notice_RunningBody}");
        Notifier.SendNow(LinuxStrings.Notice_RunningTitle, LinuxStrings.Notice_RunningBody);
        return null;
    }

    /// <summary>Writes this copy's version and process id for a later second launch to read. Losing it only costs the take-over.</summary>
    private static void NameSelf(string runningPath)
    {
        try
        {
            File.WriteAllText(runningPath, SingleInstance.Line(Version, Environment.ProcessId));
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException)
        {
            Log.Write($"This copy's file {runningPath} could not be written: {e.Message}");
        }
    }

    /// <summary>
    /// The lock file, held for the life of the process, or null when another copy holds it. FileShare.None is
    /// the stdlib's flock(LOCK_EX | LOCK_NB) on Linux; the kernel lets go of it when the process dies, so a crash
    /// leaves no stale lock behind, unlike a PID file. (Setting DOTNET_SYSTEM_IO_DISABLEFILELOCKING turns it off.)
    /// </summary>
    private static FileStream? TakeLock(string path)
    {
        try
        {
            return new FileStream(path, FileMode.OpenOrCreate, FileAccess.ReadWrite, FileShare.None);
        }
        catch (IOException)
        {
            return null;
        }
        catch (UnauthorizedAccessException)
        {
            // Not another copy: the file belongs to someone else (an earlier run under sudo). The log is not
            // writable yet, so the reason goes to stderr.
            Console.Error.WriteLine(Say.Format(LinuxStrings.Cli_OwnedByOther, path));
            Environment.Exit(1);
            return null;
        }
    }
}
