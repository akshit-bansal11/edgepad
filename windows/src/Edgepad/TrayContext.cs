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
using Edgepad.SecondScreen;
using Edgepad.Startup;
using Edgepad.Streaming;
using Edgepad.Transfer;
using Edgepad.Trust;
using Edgepad.Ui;
using Edgepad.Updates;
using Microsoft.Win32;
using NAudio.CoreAudioApi;

namespace Edgepad;

/// <summary>The whole UI: a tray icon whose menu shows connection status and the few settings there are.</summary>
internal sealed partial class TrayContext : ApplicationContext
{
    // NotifyIcon.Text is capped by the shell; stay under the oldest limit.
    private const int MaxTooltipLength = 63;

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

    // An ampersand marks the row's access key (Windows menu convention); each letter is used once.
    private readonly MenuRow startWithWindows = new(Strings.Menu_StartWithWindows, Icons.Power) { CheckOnClick = true, Switch = true };

    // Drop circle, on by default: armed only while a phone is connected (M9).
    private readonly MenuRow dropCircleRow = new(Strings.Menu_DropCircle, Icons.Download) { CheckOnClick = true, Switch = true };
    private readonly DropCircleSetting dropCircleSetting;
    private readonly MenuRow sendMenuRow = new(Strings.Menu_SendToPhoneMenu, Icons.Send) { CheckOnClick = true, Switch = true };
    private readonly SwitchFile sendMenuSetting;
    private readonly DragWatch dragWatch;

    private readonly MenuRow macrosRow = new(Strings.Menu_Macros, Icons.Macro);
    private readonly MenuRow securityRow = new(Strings.Menu_Security, Icons.Smartphone);
    private readonly MenuRow integrationsRow = new(Strings.Menu_Stats, Icons.Stats);
    private readonly MenuRow developerRow = new(Strings.Menu_DeveloperMode, Icons.Code) { CheckOnClick = true, Switch = true };
    private readonly MenuRow developerIntegrationsRow = new(Strings.Menu_ForDevelopers, Icons.Code);
    private readonly MenuRow networkRow = new(Strings.Menu_Network, Icons.Wifi) { CheckOnClick = true, Switch = true };
    private readonly MenuRow networkProblem = new(Strings.Network_Title, Icons.Wifi) { Danger = true, Available = false };
    private readonly MenuRow firewallRow = new(Strings.Menu_Firewall, Icons.Shield) { Available = false };

    // Up in the menu only while input was refused (a window that outranks this copy); the rest of the time it is in Settings.
    private readonly MenuRow restartAdminRow = new(Strings.Menu_RestartAdmin, Icons.Shield)
    {
        Available = false,
        ToolTipText = Strings.Menu_RestartAdminTip,
    };

    private readonly MenuRow restartAdminSettingsRow = new(Strings.Menu_RestartAdmin, Icons.Shield)
    {
        Available = !Environment.IsPrivilegedProcess,
        ToolTipText = Strings.Menu_RestartAdminTip,
    };

    private readonly MenuSeparator restartSeparator = new() { Available = !Environment.IsPrivilegedProcess };
    private bool inputBlocked;

    private readonly MenuRow bluetoothRow = new(Strings.Menu_BluetoothSettings, Icons.Smartphone) { Available = false };
    private readonly MenuRow clipboardRow = new(Strings.Menu_ShareClipboard, Icons.Clipboard)
    {
        CheckOnClick = true,
        Switch = true,
        ToolTipText = Strings.Menu_ShareClipboardTip,
    };

    // Notifications, one switch each way, both off by default. The laptop's row is shown only where Windows lets this exe read them.
    private readonly MenuRow phoneNotifyRow = new(Strings.Menu_ShowPhoneNotifications, Icons.PhoneNotification) { CheckOnClick = true, Switch = true };
    // Under its row while the phone's own switch is off; the row above is never shut for it.
    private readonly MenuRow phoneNotifyHintRow = new(CoreStrings.Hint_PhoneNotify, "") { Enabled = false, Available = false };
    private readonly MenuRow laptopNotifyHintRow = new(CoreStrings.Hint_LaptopNotify, "") { Enabled = false, Available = false };
    private readonly MenuRow laptopNotifyRow = new(Strings.Menu_SendLaptopNotifications, Icons.Bell) { CheckOnClick = true, Switch = true, Available = false };
    private readonly PhoneNotifySetting phoneNotifySetting;
    private readonly MenuRow transferNotifyRow = new(Strings.Menu_ShowTransferNotifications, Icons.Bell) { CheckOnClick = true, Switch = true };
    private readonly TransferNotifySetting transferNotifySetting;
    private readonly LaptopNotifySetting laptopNotifySetting;
    private readonly PhoneToast phoneToast;

    private readonly MenuRow clipHistoryRow = new(Strings.Menu_ClipboardHistory, Icons.Clipboard) { ToolTipText = Strings.Menu_ClipboardHistoryTip };
    private readonly MenuRow hotkeyRow = new(Strings.Macro_KindShortcut, Icons.Keyboard);

    // In memory only, and only while Share clipboard is on. UI thread only.
    private readonly ClipboardHistory history = new();
    private ClipboardPanel? clipPanel;

    // Registered only while Share clipboard is on, so the key is not swallowed while the panel cannot open. UI thread only.
    private ClipboardHotkey? hotkey;

    // Files or a folder, one level down: Windows has no one picker for both.
    private readonly MenuRow sendRow = new(Strings.Menu_Send, Icons.Send);
    private readonly TrayMenu sendTrayMenu = new(withHeader: false);
    private readonly MenuRow sendFilesRow = new(Strings.Menu_SendFiles, Icons.FileText);
    private readonly MenuRow sendFolderRow = new(Strings.Menu_SendFolder, Icons.FolderOpen);

    private readonly MenuRow showScreenRow = new(Strings.Tray_ShowScreen, Icons.Eye);
    private readonly MenuRow showCameraRow = new(Strings.Tray_ShowCamera, Icons.Camera);
    private readonly MenuRow driverRow = new(Strings.Menu_Driver, Icons.Plug) { Available = false };

    // The two cameras, one level down.
    private readonly MenuRow camerasGroup = new(Strings.Menu_Group_Cameras, Icons.Camera);
    private readonly TrayMenu camerasMenu = new(withHeader: false);
    private readonly MenuRow phoneCameraRow = new(Strings.Menu_PhoneCamera, Icons.Camera) { CheckOnClick = true, Switch = true };
    private readonly MenuRow laptopCameraRow = new(Strings.Camera_Allow, Icons.Camera) { CheckOnClick = true, Switch = true };
    private readonly MenuRow screenAllowRow = new(Strings.Screen_Allow, Icons.Eye) { CheckOnClick = true, Switch = true };
    private readonly MenuRow cameraSetupRow = new(Strings.Menu_CameraSetup, Icons.Download) { Available = false };
    private readonly MenuRow displayGroup = new(Strings.Menu_Group_Display, Icons.Expand) { Available = false };
    private readonly TrayMenu displayMenu = new(withHeader: false);
    private readonly MenuRow displaySetupRow = new(Strings.Menu_DisplaySetUp, Icons.Download);
    private readonly MenuRow displayRemoveRow = new(Strings.Menu_DisplayRemove, Icons.Close);
    private readonly CameraHost phoneCamera;

    // A QR code a phone pairs by; dimmed while the listener is down or QR pairing is off.
    private readonly MenuRow pairPhoneRow = new(Strings.Pair_Title, Icons.Smartphone);

    // "Pair with a QR code", off by default (5.4.2): while off, Pair a phone is gone and the laptop refuses QR pairings.
    private readonly MenuRow qrPairRow = new(Strings.Menu_QrPairing, Icons.QrCode) { CheckOnClick = true, Switch = true };
    private readonly QrSetting qrSetting;

    // "Let your phone wake this laptop from sleep", off by default: ticking asks Windows (UAC) to turn on the adapters' wake.
    private readonly MenuRow wakeRow = new(Strings.Menu_Wake, Icons.Power) { CheckOnClick = true, Switch = true };
    private readonly WakeSetting wakeSetting;

    // Not offered: the relay it needs does not exist. False hides the row and never starts the relay, whatever address
    // a test build left in the settings.
    private static bool RelayOffered => false;

    // Direct remote access: shown and constructed only when the build flag is on and a server address is configured.
    private static bool RemoteOffered => RemoteConfig.Enabled && RemoteConfig.Server is not null;

    // Remote access: the relay row stays hidden until M10 removes it; direct remote access uses RemoteForm.
    private readonly MenuRow remoteRow = new(Strings.Menu_Remote, Icons.Wifi) { Available = RelayOffered || RemoteOffered };
    private readonly RelaySetting relaySetting;
    private readonly RelayHost relay;
    private readonly CngDeviceKey? remoteKey;
    private readonly RemoteHost? remote;
    private readonly RemoteStore? remoteStore;
    private bool remoteOpen;
    private RemoteForm? remoteForm;
    // "Second phone joins as player 2", off by default.
    private readonly MenuRow guestRow = new(Strings.Menu_SecondPlayer, Icons.Smartphone) { CheckOnClick = true, Switch = true };
    private readonly GuestSetting guestSetting;
    private readonly SendPipe? sendPipe;

    // Brings the transfer card back after Close; in the menu only while a batch runs.
    private readonly MenuRow transfersRow = new(Strings.Menu_Transfers, Icons.Send) { Available = false };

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
    private readonly MenuRow checkUpdates = new(Strings.Menu_CheckUpdates, Icons.Download) { CheckOnClick = true, Switch = true };
    private readonly MenuRow openLog = new(Strings.Menu_OpenLog, Icons.FileText);
    private readonly TrayMenu settingsMenu = new(withHeader: false);

    // The groups one level down (owner-approved structure, 2026-11-22); each reuses the Settings submenu mechanism.
    private readonly TrayMenu clipboardMenu = new(withHeader: false);
    private readonly TrayMenu notificationsMenu = new(withHeader: false);
    private readonly TrayMenu connectionsMenu = new(withHeader: false);
    private readonly TrayMenu integrationsMenu = new(withHeader: false);
    private readonly MenuRow clipboardGroup = new(Strings.Menu_Group_Clipboard, Icons.Clipboard);
    private readonly MenuRow notificationsGroup = new(Strings.Menu_Group_Notifications, Icons.Bell);
    private readonly MenuRow connectionsGroup = new(Strings.Menu_Group_Connections, Icons.Wifi);
    private readonly MenuRow integrationsGroup = new(Strings.Menu_Group_Integrations, Icons.Plug);
    private readonly MenuRow documentationRow = new(Strings.Menu_Documentation, Icons.Docs);
    private readonly MenuRow discordRow = new(Strings.Menu_Discord, Icons.MessageCircle);
    private readonly MenuRow supportRow = new(Strings.Menu_Support, Icons.Mail);
    private readonly MenuRow settingsRow = new(Strings.Menu_Settings, Icons.Settings);
    private readonly MenuRow update = new(Strings.Menu_Update, Icons.Download) { Available = false };
    private readonly MenuRow installRow = new(Strings.Menu_UpdateInstall, Icons.Download) { Available = false };
    private readonly MenuRow laterRow = new(Strings.Menu_UpdateLater, Icons.Download) { Available = false };
    private readonly MenuRow skipRow = new(Strings.Menu_UpdateSkip, Icons.Download) { Available = false };
    private readonly TrayMenu updateMenu = new(withHeader: false);
    private readonly System.Windows.Forms.Timer updateTimer = new() { Interval = (int)UpdateCheck.Every.TotalMilliseconds };
    private readonly TrayMenu menu = new();
    private readonly NotifyIcon icon;
    private readonly SynchronizationContext ui;
    private Icon? themed;

    // The tray icon with its "connected" dot, and the handle GetHicon made for it, which nothing else frees.
    private Icon? dotted;
    private nint dottedHandle;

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

    // The release the update rows offer, whether the tray icon carries the update dot, and whether an install is under way. UI thread only.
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

    // The menu stays clickable under the Security window, and a second one would lift the hold while the first was
    // still open. All of this runs on the UI thread, so a plain bool is enough.
    private bool securing;
    private SecurityWindow? securityWindow;

    protected override void ExitThreadCore()
    {
        icon.Visible = false;
        base.ExitThreadCore();
    }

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
            // The process may be gone before a view's thread undoes its own mute.
            LaptopQuiet.Shared.End();

            // First: the phone camera asks the sessions, which end further down.
            LiveViews.Shared.Changed -= OnViews;
            LaptopCamera.In(pin.Folder).Changed -= OnViews;
            phoneCamera.Dispose();
            notices.Dispose();
            SystemEvents.UserPreferenceChanged -= OnPreferenceChanged;
            SystemEvents.PowerModeChanged -= OnPowerModeChanged;
            VirtualPad.DriverMissing -= OnDriverMissing;
            Session.InputBlocked -= OnInputBlocked;
            hotkey?.Dispose();
            clipPanel?.Dispose();
            history.Clear();
            clipHistoryRow.Dispose();
            hotkeyRow.Dispose();
            icon.Dispose();
            themed?.Dispose();
            dotted?.Dispose();
            if (dottedHandle != 0)
            {
                Theme.DestroyIcon(dottedHandle);
            }

            menu.Dispose();
            startWithWindows.Dispose();
            dropCircleRow.Dispose();
            sendMenuRow.Dispose();
            dragWatch.Dispose();
            sendRow.Dispose();
            sendTrayMenu.Dispose();
            sendFilesRow.Dispose();
            sendFolderRow.Dispose();
            showScreenRow.Dispose();
            showCameraRow.Dispose();
            driverRow.Dispose();
            camerasGroup.Dispose();
            camerasMenu.Dispose();
            phoneCameraRow.Dispose();
            laptopCameraRow.Dispose();
            screenAllowRow.Dispose();
            cameraSetupRow.Dispose();
            displayGroup.Dispose();
            displayMenu.Dispose();
            displaySetupRow.Dispose();
            displayRemoveRow.Dispose();
            pairPhoneRow.Dispose();
            qrPairRow.Dispose();
            wakeRow.Dispose();
            remoteRow.Dispose();
            guestRow.Dispose();
            transfersRow.Dispose();
            sendPipe?.Dispose();
            macrosRow.Dispose();
            securityRow.Dispose();
            integrationsWindow?.Dispose();
            developersWindow?.Dispose();
            integrationsRow.Dispose();
            developerRow.Dispose();
            developerIntegrationsRow.Dispose();
            networkRow.Dispose();
            networkProblem.Dispose();
            firewallRow.Dispose();
            restartAdminRow.Dispose();
            restartAdminSettingsRow.Dispose();
            restartSeparator.Dispose();
            bluetoothRow.Dispose();
            clipboardRow.Dispose();
            phoneNotifyRow.Dispose();
            transferNotifyRow.Dispose();
            laptopNotifyRow.Dispose();
            phoneNotifyHintRow.Dispose();
            laptopNotifyHintRow.Dispose();
            checkUpdates.Dispose();
            openLog.Dispose();
            update.Dispose();
            installRow.Dispose();
            laterRow.Dispose();
            skipRow.Dispose();
            updateTimer.Dispose();
            receiveEnd.Dispose();
            hiddenEnd.Dispose();
            toast.Dispose();
            phoneToast.Dispose();
            server.Dispose();
            network.Dispose();
            relay.Dispose();
            remote?.Dispose();
            remoteKey?.Dispose();
            remoteForm?.Dispose();

            // After both servers, so no connection arrives once the sessions are ended.
            host.Dispose();
            SecondScreenHost.Shared.Dispose();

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
