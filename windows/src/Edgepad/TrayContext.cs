using System.ComponentModel;
using System.Diagnostics;
using System.Runtime.InteropServices;
using Edgepad.Blob;
using Edgepad.Bluetooth;
using Edgepad.Controls;
using Edgepad.Dashboard;
using Edgepad.Dispatch;
using Edgepad.Gamepad;
using Edgepad.Injection;
using Edgepad.Macros;
using Edgepad.Net;
using Edgepad.Network;
using Edgepad.Notify;
using Edgepad.Power;
using Edgepad.Startup;
using Edgepad.Transfer;
using Edgepad.Trust;
using Edgepad.Ui;
using Edgepad.Updates;
using Microsoft.Win32;
using NAudio.CoreAudioApi;

namespace Edgepad;

/// <summary>
/// The engine: the servers, the sessions, the settings and the windows that stay its own. The tray icon and the window are
/// the desktop app's, which it runs and serves (TrayContext.Desktop.cs).
/// </summary>
internal sealed partial class TrayContext : ApplicationContext
{
    // The documentation site. The phone's Settings › Help offers the same link, so the
    // two halves point at one page rather than each explaining itself.
    private const string DocumentationUrl = "https://getedgepad.com/docs";
    private const string DiscordUrl = "https://discord.gg/3TmAEYzX5";
    private const string SupportEmail = "support@getedgepad.com";

    // ViGEmBus is a separate install the owner makes; this is where it is downloaded from.
    private const string DriverUrl = "https://github.com/nefarius/ViGEmBus/releases/latest";

    // A connection that drops within this long of launch is not worth a word: the app has only just started.
    private const long SettleMs = 8000;

    // How long a receive batch stays open after its last file.
    private const int ReceiveLingerMs = 2000;
    private const int HiddenLingerMs = 5000;

    /// <summary>
    /// How long the question about a new phone waits for the owner. No answer is a no: a laptop left alone must
    /// not end up trusting whichever paired phone happened to try it. The phone waits longer than this for its
    /// HELLO_ACK, so it hears the refusal rather than giving up first.
    /// </summary>
    private static readonly TimeSpan TrustPromptTimeout = TimeSpan.FromSeconds(60);

    /// <summary>
    /// How long after a Forget every connection is refused. It outlasts the phone's own automatic retries, so
    /// the trust question can only come back from someone deliberately choosing this laptop on the phone.
    /// </summary>
    private static readonly TimeSpan QuietAfterForget = TimeSpan.FromSeconds(30);

    // Drop circle, on by default: armed only while a phone is connected (M9).
    private readonly DropCircleSetting dropCircleSetting;
    private readonly SwitchFile sendMenuSetting;
    private readonly DragWatch dragWatch;

    // True while input is refused: a window that outranks this copy.
    private bool inputBlocked;

    // Notifications, one switch each way, both off by default.
    private readonly PhoneNotifySetting phoneNotifySetting;
    private readonly TransferNotifySetting transferNotifySetting;
    private readonly LaptopNotifySetting laptopNotifySetting;
    private readonly PhoneToast phoneToast;

    // In memory only, and only while Share clipboard is on. UI thread only.
    private readonly ClipboardHistory history = new();
    private ClipboardPanel? clipPanel;

    // Registered only while Share clipboard is on, so the key is not swallowed while the panel cannot open. UI thread only.
    private ClipboardHotkey? hotkey;

    // "Pair with a QR code", off by default (5.4.2): while off, Pair a phone is gone and the laptop refuses QR pairings.
    private readonly QrSetting qrSetting;

    // "Let your phone wake this laptop from sleep", off by default: ticking asks Windows (UAC) to turn on the adapters' wake.
    private readonly WakeSetting wakeSetting;

    // Remote access, through the owner's own relay: off until an address is typed.
    private readonly RelaySetting relaySetting;
    private readonly RelayHost relay;
    // "Second phone joins as player 2", off by default.
    private readonly GuestSetting guestSetting;
    private readonly SendPipe? sendPipe;

    // The phone's name as the card last read it, for the title once the session is gone.
    private string lastPhone = string.Empty;

    // Sending and receiving files both report to one feed; the toast shows it. Built in the constructor, on the UI thread.
    private readonly TransferFeed feed = new();
    private readonly SendQueue queue;
    private readonly TransferToast toast;

    // A receive batch stays open until 2 s after its last file or, while a file is open, until 2 s past the receiver's idle
    // drop, which reports a stalled file first. The timer runs only while a batch is open. UI thread only.
    private readonly System.Windows.Forms.Timer receiveEnd = new() { Interval = ReceiveLingerMs };

    // Arrivals and failures the toast is not showing are counted and told once, when they stop coming. UI thread.
    private readonly System.Windows.Forms.Timer hiddenEnd = new();
    private int hiddenReceived;
    private int hiddenFailed;
    private string hiddenName = string.Empty;
    private string hiddenFailedName = string.Empty;
    private bool receiving;
    private bool disposed;
    private string? receivingName;

    // Receive progress from the session thread: the update not yet shown, which a newer one for the same file overwrites, so
    // the UI thread gets one post per update it shows, not one per chunk. An arrival or a failure closes it. Under receiveGate.
    private readonly Lock receiveGate = new();
    private ReceiveTick? openTick;
    private readonly System.Windows.Forms.Timer updateTimer = new() { Interval = (int)UpdateCheck.Every.TotalMilliseconds };
    private readonly SynchronizationContext ui;

    private readonly TrustStore trust = TrustStore.ForCurrentUser();
    private readonly PinStore pin = PinStore.ForCurrentUser();
    private readonly AudioEndpoint speakers = new(DataFlow.Render);
    private readonly AudioEndpoint microphone = new(DataFlow.Capture);
    private readonly BrightnessControl brightness = new();
    private readonly MediaSessions media = new();
    private readonly DisplayModes display = new();
    private readonly MacroStore macros = MacroStore.ForCurrentUser(new ShellLauncher(), new WindowsMacroWindows());
    private readonly LevelOverlay overlay;
    private readonly SessionHost host;

    // The dashboard integrations, all off until the owner turns one on; the window is not modal, one at a time. UI thread only.
    private readonly WindowsIntegrations integrations;
    private IntegrationsWindow? integrationsWindow;
    private DevelopersWindow? developersWindow;
    private readonly RfcommServer server;
    private readonly PairedLinks pairedLinks = PairedLinks.ForCurrentUser(new DpapiKeyProtector());
    private readonly NetworkSettings networkSettings;
    private readonly FirewallMemory firewallMemory;
    private readonly NetworkServer network;
    private readonly ClipboardSetting clipboardSetting;
    private readonly ClipboardHotkeySetting hotkeySetting;
    private readonly UpdateSetting updateSetting;
    private readonly UpdateChoice updateChoice;

    // The release the app offers, whether it says so, and whether an install is under way. UI thread only.
    private Version? offered;
    private bool updateReady;
    private bool installing;
    private bool quitting;
    private CancellationTokenSource? installDeadline;
    private readonly WindowsClipboard clipboard;

    // What is wrong with the Wi-Fi and USB listener, if anything (NetworkStatus). Only the UI thread touches it.
    private string? networkTrouble;

    // True once the firewall step did not go in during this run: its row is shown until a later step does. UI thread only.
    private bool firewallRefused;

    // True from the question being put until the firewall step is over: nothing may listen before the rule exists, or
    // Windows' own alert appears as well. Only the UI thread touches it.
    private bool allowingNetwork;

    private readonly TrayStatusMemory statusMemory = new();
    private readonly long startedAt = Environment.TickCount64;
    private bool wasConnected;
    private bool announcedDriver;

    // What the header says now, so the quiet period's line can be taken down when it ends.
    private LaptopStatus? shownNow;

    // Until when a phone dropping is the owner's own doing (a Forget, the Security window), so it is not announced.
    private long ownHangUpUntil;

    // The engine's own notices, as cards: it has no tray icon to hang a balloon on.
    private readonly PhoneToast notices;

    // What the app's Install row says, and whether Windows is being asked to change the wake setting. UI thread only.
    private string updateLabel = "";
    private bool wakeApplying;

    // True while the app's security page holds the phones off. UI thread only.
    private bool securing;

    protected override void Dispose(bool disposing)
    {
        // WinForms disposes when the message loop ends and Program.Main disposes again; the second pass must not run.
        if (disposed)
        {
            return;
        }

        disposed = true;
        if (disposing)
        {
            // First, so that nothing is asked of an engine that is going.
            StopDesktop();
            notices.Dispose();
            SystemEvents.PowerModeChanged -= OnPowerModeChanged;
            VirtualPad.DriverMissing -= OnDriverMissing;
            Session.InputBlocked -= OnInputBlocked;
            hotkey?.Dispose();
            clipPanel?.Dispose();
            history.Clear();
            dragWatch.Dispose();
            sendPipe?.Dispose();
            integrationsWindow?.Dispose();
            developersWindow?.Dispose();
            updateTimer.Dispose();
            receiveEnd.Dispose();
            hiddenEnd.Dispose();
            toast.Dispose();
            phoneToast.Dispose();
            server.Dispose();
            network.Dispose();
            relay.Dispose();

            // After both servers, so no connection arrives once the sessions are ended.
            host.Dispose();

            // After the sessions, which give their dashboards back first; closes the hook pipe and deletes hook.json.
            integrations.Dispose();
            clipboard.Dispose();
            media.Dispose();
            brightness.Dispose();
            speakers.Dispose();
            microphone.Dispose();
            display.Dispose();
            overlay.Dispose();
        }

        base.Dispose(disposing);
    }

    /// <summary>One receive progress update on its way to the UI thread. Held and Size change only under receiveGate.</summary>
    private sealed class ReceiveTick(string name)
    {
        public string Name { get; } = name;

        public ulong Held { get; set; }

        public ulong Size { get; set; }
    }
}
