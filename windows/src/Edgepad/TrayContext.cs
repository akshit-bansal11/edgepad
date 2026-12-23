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
    private readonly MenuRow sendMenuRow = new(Strings.Menu_SendToPhoneMenu, Icons.FileText) { CheckOnClick = true, Switch = true };
    private readonly SwitchFile sendMenuSetting;
    private readonly DragWatch dragWatch;

    private readonly MenuRow macrosRow = new(Strings.Menu_Macros, Icons.Macro);
    private readonly MenuRow securityRow = new(Strings.Menu_Security, Icons.Smartphone);
    private readonly MenuRow integrationsRow = new(Strings.Menu_Stats, Icons.ChartColumn);
    private readonly MenuRow developerRow = new(Strings.Menu_DeveloperMode, Icons.Terminal) { CheckOnClick = true, Switch = true };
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
    private readonly MenuRow phoneNotifyRow = new(Strings.Menu_ShowPhoneNotifications, Icons.Bell) { CheckOnClick = true, Switch = true };
    private readonly MenuRow laptopNotifyRow = new(Strings.Menu_SendLaptopNotifications, Icons.Bell) { CheckOnClick = true, Switch = true, Available = false };
    private readonly PhoneNotifySetting phoneNotifySetting;
    private readonly LaptopNotifySetting laptopNotifySetting;
    private readonly PhoneToast phoneToast;

    private readonly MenuRow clipHistoryRow = new(Strings.Menu_ClipboardHistory, Icons.Clipboard) { ToolTipText = Strings.Menu_ClipboardHistoryTip };
    private readonly MenuRow hotkeyRow = new(Strings.Macro_KindShortcut, Icons.Sliders);

    // In memory only, and only while Share clipboard is on. UI thread only.
    private readonly ClipboardHistory history = new();
    private ClipboardPanel? clipPanel;

    // Registered only while Share clipboard is on, so the key is not swallowed while the panel cannot open. UI thread only.
    private ClipboardHotkey? hotkey;

    private readonly MenuRow sendFileRow = new(Strings.Menu_SendFile, Icons.Download);

    // Shown only while the Wi-Fi and USB listener is up: a QR code a phone pairs by.
    private readonly MenuRow pairPhoneRow = new(Strings.Pair_Title, Icons.Smartphone) { Available = false };

    // "Pair with a QR code", off by default (5.4.2): while off, Pair a phone is gone and the laptop refuses QR pairings.
    private readonly MenuRow qrPairRow = new(Strings.Menu_QrPairing, Icons.Smartphone) { CheckOnClick = true, Switch = true };
    private readonly QrSetting qrSetting;

    // "Let your phone wake this laptop from sleep", off by default: ticking asks Windows (UAC) to turn on the adapters' wake.
    private readonly MenuRow wakeRow = new(Strings.Menu_Wake, Icons.Power) { CheckOnClick = true, Switch = true };
    private readonly WakeSetting wakeSetting;
    private readonly SendPipe? sendPipe;

    // Brings the transfer card back after Close; in the menu only while a batch runs.
    private readonly MenuRow transfersRow = new(Strings.Menu_Transfers, Icons.FileText) { Available = false };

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
    private readonly MenuRow documentationRow = new(Strings.Menu_Documentation, Icons.BookOpen);
    private readonly MenuRow discordRow = new(Strings.Menu_Discord, Icons.MessageCircle);
    private readonly MenuRow supportRow = new(Strings.Menu_Support, Icons.Mail);
    private readonly MenuRow settingsRow = new(Strings.Menu_Settings, Icons.Sliders);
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

    // What clicking the balloon on screen does. UI thread only.
    private Action? balloonAction;

    // The menu stays clickable under the Security window, and a second one would lift the hold while the first was
    // still open. All of this runs on the UI thread, so a plain bool is enough.
    private bool securing;
    private SecurityWindow? securityWindow;

    public TrayContext(EventWaitHandle quit)
    {
        // First, because the menu's Opening handler below reads it.
        networkSettings = NetworkSettings.ForCurrentUser(pin.Folder);
        firewallMemory = FirewallMemory.ForCurrentUser(pin.Folder);
        clipboardSetting = ClipboardSetting.ForCurrentUser(pin.Folder);
        hotkeySetting = ClipboardHotkeySetting.ForCurrentUser(pin.Folder);
        phoneNotifySetting = PhoneNotifySetting.In(pin.Folder);
        laptopNotifySetting = LaptopNotifySetting.In(pin.Folder);
        dropCircleSetting = DropCircleSetting.In(pin.Folder);
        sendMenuSetting = ShellMenu.SettingIn(pin.Folder);
        wakeSetting = WakeSetting.In(pin.Folder);
        dragWatch = new DragWatch(SendDropped);
        updateSetting = UpdateSetting.ForCurrentUser(pin.Folder);
        updateChoice = new UpdateChoice(Path.Combine(pin.Folder, "update-choice.txt"));

        // Made here, before the menu rows below capture it; its events and Start() wait for the UI thread further down.
        integrations = new WindowsIntegrations(pin.Folder, Program.Version);

        // An install from before the first-run question asked about the clipboard had it on without a file. It keeps
        // what it had, written down so it is a stored value from now on; only an install that never answered asks.
        if (networkSettings.HasChoice && !clipboardSetting.HasChoice)
        {
            clipboardSetting.Set(true);
        }

        // Click, not CheckedChanged: the menu sets Checked from the registry each time it opens, and that must
        // read the key without writing it back — least of all deleting it after a failed read.
        startWithWindows.Click += (_, _) => SaveStartWithWindows(startWithWindows.Checked);
        dropCircleRow.Click += (_, _) => SaveDropCircle(dropCircleRow.Checked);
        sendMenuRow.Click += (_, _) => SaveSendMenu(sendMenuRow.Checked);
        sendFileRow.Click += (_, _) => PickAndSendFile();
        transfersRow.Click += (_, _) => RevealTransfers();
        macrosRow.Click += (_, _) => MacroEditor.Show(macros);
        securityRow.Click += (_, _) => ShowSecurity();
        integrationsRow.Click += (_, _) => ShowIntegrations();
        developerRow.Click += (_, _) => integrations.SetDeveloper(developerRow.Checked);
        developerIntegrationsRow.Click += (_, _) => ShowDevelopers();
        networkRow.Click += (_, _) => ToggleNetwork(networkRow.Checked);
        firewallRow.Click += (_, _) => AllowFirewall(ReportFirewall);
        restartAdminRow.Click += (_, _) => RestartAsAdministrator();
        restartAdminSettingsRow.Click += (_, _) => RestartAsAdministrator();
        clipboardRow.Click += (_, _) => SaveClipboard(clipboardRow.Checked);
        clipHistoryRow.Click += (_, _) => ShowClipboardPanel(paste: false);
        phoneNotifyRow.Click += (_, _) => SaveSwitch(phoneNotifySetting, phoneNotifyRow.Checked);
        laptopNotifyRow.Click += (_, _) => _ = SaveLaptopNotifyAsync(laptopNotifyRow.Checked);
        hotkeyRow.Click += (_, _) => ShowHotkeyWindow();
        checkUpdates.Click += (_, _) => SaveCheckUpdates(checkUpdates.Checked);
        documentationRow.Click += (_, _) => Open(DocumentationUrl, Strings.What_Documentation);
        discordRow.Click += (_, _) => Open(DiscordUrl, Strings.What_Discord);
        supportRow.Click += (_, _) => Open("mailto:" + SupportEmail, Strings.What_Support);
        installRow.Click += (_, _) => _ = InstallUpdateAsync();
        laterRow.Click += (_, _) =>
        {
            updateChoice.Later(DateTimeOffset.UtcNow);
            HideUpdateRows();
        };
        skipRow.Click += (_, _) =>
        {
            if (offered is { } version)
            {
                updateChoice.Skip(version);
            }

            HideUpdateRows();
        };
        bluetoothRow.Click += (_, _) => Open("ms-settings:bluetooth", Strings.What_Bluetooth);
        networkProblem.Click += (_, _) => OpenLog();
        openLog.Click += (_, _) => OpenLog();
        VirtualPad.DriverMissing += OnDriverMissing;
        Session.InputBlocked += OnInputBlocked;

        // The rows set once and left alone live one level down, so the menu itself is the things used every day.
        // Three groups: the switches, the update rows, the links; then, only when it can be used, the elevation row.
        settingsMenu.Items.Add(startWithWindows);
        settingsMenu.Items.Add(dropCircleRow);
        settingsMenu.Items.Add(sendMenuRow);
        settingsMenu.Items.Add(new MenuSeparator());
        settingsMenu.Items.Add(checkUpdates);
        settingsMenu.Items.Add(Row(Strings.Menu_CheckUpdatesNow, Icons.Refresh, () => _ = CheckNowAsync()));
        settingsMenu.Items.Add(new MenuSeparator());
        settingsMenu.Items.Add(openLog);
        settingsMenu.Items.Add(documentationRow);
        settingsMenu.Items.Add(discordRow);
        settingsMenu.Items.Add(supportRow);
        settingsMenu.Items.Add(restartSeparator);
        settingsMenu.Items.Add(restartAdminSettingsRow);
        settingsRow.DropDown = settingsMenu;
        settingsMenu.Opening += (_, _) => settingsMenu.Restyle();

        clipboardMenu.Items.Add(clipboardRow);
        clipboardMenu.Items.Add(clipHistoryRow);
        clipboardMenu.Items.Add(hotkeyRow);
        clipboardGroup.DropDown = clipboardMenu;
        clipboardMenu.Opening += (_, _) => clipboardMenu.Restyle();

        notificationsMenu.Items.Add(phoneNotifyRow);
        notificationsMenu.Items.Add(laptopNotifyRow);
        notificationsGroup.DropDown = notificationsMenu;
        notificationsMenu.Opening += (_, _) => notificationsMenu.Restyle();

        connectionsMenu.Items.Add(networkRow);
        connectionsMenu.Items.Add(securityRow);
        connectionsMenu.Items.Add(qrPairRow);
        connectionsMenu.Items.Add(wakeRow);
        connectionsGroup.DropDown = connectionsMenu;
        connectionsMenu.Opening += (_, _) => connectionsMenu.Restyle();

        integrationsMenu.Items.Add(integrationsRow);
        integrationsMenu.Items.Add(developerRow);
        integrationsMenu.Items.Add(developerIntegrationsRow);
        integrationsGroup.DropDown = integrationsMenu;
        integrationsMenu.Opening += (_, _) => integrationsMenu.Restyle();

        // The header is the menu's own. Under it, in the order the plan fixes: the update, then whatever is wrong or
        // needs doing (rows that stay hidden while all is well), then the switches, the windows, the help, and Quit.
        menu.Items.Add(transfersRow);
        updateMenu.Items.Add(installRow);
        updateMenu.Items.Add(laterRow);
        updateMenu.Items.Add(skipRow);
        updateMenu.Opening += (_, _) => updateMenu.Restyle();

        menu.Items.Add(update);
        menu.Items.Add(bluetoothRow);
        menu.Items.Add(networkProblem);
        menu.Items.Add(firewallRow);
        menu.Items.Add(restartAdminRow);
        menu.Items.Add(new MenuSeparator());
        menu.Items.Add(sendFileRow);
        menu.Items.Add(pairPhoneRow);
        menu.Items.Add(macrosRow);
        menu.Items.Add(clipboardGroup);
        menu.Items.Add(notificationsGroup);
        menu.Items.Add(new MenuSeparator());
        menu.Items.Add(connectionsGroup);
        menu.Items.Add(integrationsGroup);
        menu.Items.Add(settingsRow);
        menu.Items.Add(new MenuSeparator());
        menu.Items.Add(Row(Strings.Menu_Quit, Icons.Close, QuitFromMenu));

        // Read the settings each time the menu opens, so it never shows a stale state.
        menu.Opening += (_, _) =>
        {
            startWithWindows.Checked = RunAtLogin.IsEnabled;
            dropCircleRow.Checked = dropCircleSetting.Enabled;
            sendMenuRow.Checked = sendMenuSetting.Enabled;
            wakeRow.Checked = wakeSetting.Enabled;
            transfersRow.Available = toast?.CanReveal == true;
            developerRow.Checked = integrations.Settings.Flag(IntegrationSettings.Developer);
            securityRow.Hint = SecurityWindow.LevelName(pin.Level);
            RefreshAdminRows();
            RefreshNetworkRows();
            bluetoothRow.Available = trust.TrustedPhones.Count == 0;
            RefreshClipboardRows();
            RefreshNotifyRows();
            checkUpdates.Checked = updateSetting.Enabled;
            openLog.Enabled = File.Exists(Log.FilePath);
            macrosRow.Hint = Strings.Menu_MacrosCount.Fill(macros.Macros.Count, MacroStore.MaxMacros);
            menu.Restyle();
        };

        // The exe's own icon (ApplicationIcon in the project), so the tray shows the Edgepad mark.
        var mark = ExeIcon();
        icon = new NotifyIcon { Icon = mark ?? SystemIcons.Application, Text = "Edgepad", ContextMenuStrip = menu, Visible = true };
        icon.BalloonTipClicked += (_, _) =>
        {
            var act = balloonAction;
            balloonAction = null;
            act?.Invoke();
        };

        // A right-click opens the menu through ContextMenuStrip. A left click opens the same one: the tray app
        // has no window for it to show instead, and one menu for both keeps a single keyboard-reachable path.
        icon.MouseUp += (_, e) =>
        {
            if (e.Button == MouseButtons.Left)
            {
                ShowMenu();
            }
        };

        // Creating the menu installed the WinForms context on this thread; status updates arrive from
        // Bluetooth threads and are marshalled back here.
        ui = SynchronizationContext.Current ?? new WindowsFormsSynchronizationContext();

        // A pairing key this account cannot open: that phone pairs again, and the owner is told once.
        pairedLinks.KeyUnreadable = name =>
            ui.Post(_ => Balloon(Strings.Balloon_PairAgain.Fill(name), ToolTipIcon.Warning), null);
        SetHotkey(clipboardSetting.Enabled);

        // The taskbar's tile, light or dark, now and whenever Windows' theme changes (that arrives as General).
        ApplyTrayIcon();
        SystemEvents.UserPreferenceChanged += OnPreferenceChanged;

        // Built here and nowhere else: the overlay captures this thread's synchronisation context, and the
        // frames that ask it to show something arrive on a Bluetooth thread that has none of its own.
        overlay = new LevelOverlay();
        var identity = LinkIdentity.ForCurrentUser(pin.Folder);

        // Here for the same reason: its window, and every clipboard call after it, belong to this thread.
        clipboard = new WindowsClipboard(ui, () => clipboardSetting.Enabled);
        clipboard.Watch(OnLaptopCopy);
        clipboard.PhoneTextWritten += text => ui.Post(_ => history.Record(text, ClipSide.Phone), null);

        // Opens only what the saved switches ask for: nothing at all for an owner who never turned one on. A connected plugin
        // that an update or a moved Node.js left behind is re-stamped off this thread (no program runs while both agents are off).
        integrations.Trusted += () => ui.Post(_ => ReloadIntegrations(), null);
        integrations.DeveloperChanged += () => ui.Post(_ => OnDeveloperChanged(), null);
        integrations.Start();
        if (integrations.Settings.Flag(IntegrationSettings.Claude) || integrations.Settings.Flag(IntegrationSettings.Codex))
        {
            EnsureIntegrationsCurrent();
        }

        // Here, for the same reason as the clipboard: its card belongs to this thread.
        phoneToast = new PhoneToast();
        host = new SessionHost(
            SetStatus,
            trust,
            pin,
            AskTrust,
            speakers,
            microphone,
            brightness,
            media,
            display,
            macros,
            new WindowsForeground(ui),
            overlay,
            identity,
            clipboard,
            () => clipboardSetting.Enabled,
            AnnounceMacro,
            ui,
            OnSessionEnded,
            onFileArrived: path => PostReceiveEnd(() => OnReceived(path)),
            onFileProgress: PostReceiveProgress,
            onFileFailed: (name, code) => PostReceiveEnd(() => OnReceiveFailed(name, code)),
            integrations: integrations,
            onTransferPaused: OnTransferPaused,
            notify: new NotifyHooks(() => phoneNotifySetting.Enabled, phoneToast.Show, () => laptopNotifySetting.Enabled && WindowsNotificationMonitor.Offered),
            wakeOn: () => wakeSetting.Enabled,
            onFolder: folder => PostReceiveEnd(() => OnFolderAnnounced(folder)));
        AskNotificationAccessAtStart();

        // A paused batch held between files would wait out its cap when the phone is gone; ending it is what the session ending does.
        host.ConnectedEnded += () => PostToUi(() =>
        {
            // A folder promised on that link has no files coming.
            promised = null;
            EndPausedBatch();
        });

        // Handlers run under the queue's lock: they only post to the toast, and never call back into the queue.
        toast = new TransferToast
        {
            OnPause = PauseTransfer,
            OnResume = ResumeTransfer,
            OnStop = StopTransfer,
            OnRetry = Retry,
            OnClose = () => feed.Dismiss(),
            PhoneName = PhoneLabel,
            Target = sending => sending ? sentFrom : receivedAt,
        };
        feed.Changed += toast.Show;
        receiveEnd.Tick += (_, _) => EndReceiveBatch();
        hiddenEnd.Tick += (_, _) => TellHidden();
        queue = new SendQueue(
            (path, _, ct) => host.SendFile(path, sent => feed.Bytes(sent), cancel: ct),
            feed,
            path => File.Exists(path) ? new FileInfo(path).Length : null,
            () => host.PauseTransfer(sending: true),
            () => host.ResumeTransfer(sending: true),
            sendItem: (item, _, ct) => SendOneItem(item, ct));
        if (sendMenuSetting.Enabled)
        {
            ShellMenu.Ensure();
        }
        else
        {
            ShellMenu.Remove();
        }

        sendPipe = new SendPipe((paths, skipped, over) => ui.Post(_ => SendFiles(paths, skipped, over), null));
        server = new RfcommServer(SetStatus, host);
        _ = StartServerAsync();

        // Starts once the owner has said yes (network.txt); only a phone that proves itself is handed to the host.
        network = new NetworkServer(
            identity,
            pairedLinks,
            trust,
            new PairingPrompt(ui, AnnouncePairing),
            host.Accept,
            name => SetStatus(LaptopStatus.Paired(name)),
            () => host.IsRefusing);
        pairPhoneRow.Click += (_, _) => PairPhoneWindow.Open(network);
        qrSetting = QrSetting.In(pin.Folder);
        network.Qr.Allowed = qrSetting.Enabled;
        qrPairRow.Click += (_, _) => SaveQrPairing(qrPairRow.Checked);
        wakeRow.Click += (_, _) => ToggleWake(wakeRow.Checked);
        SystemEvents.PowerModeChanged += OnPowerModeChanged;

        // An update is a new exe with no rule. Held before the first listen, or Windows' own alert would come first.
        var followExe = networkSettings.Load().Enabled && FirewallMemory.IsNew(firewallMemory.Load(), Environment.ProcessPath);
        allowingNetwork = followExe;
        ApplyNetwork();
        if (followExe)
        {
            // Posted, for the same reason as the question below: the firewall step needs the tray running.
            ui.Post(_ => FollowExe(), null);
        }

        updateTimer.Tick += (_, _) => _ = CheckForUpdateAsync();
        if (!networkSettings.HasChoice)
        {
            // Posted, so it waits for the tray to be up and running rather than holding up this constructor. The update
            // check waits for the answer: its balloon must not be the first thing a new owner sees.
            ui.Post(
                _ =>
                {
                    AskFirstRun();
                    StartUpdateChecks();
                },
                null);
        }
        else
        {
            StartUpdateChecks();
        }

        _ = StartMediaAsync();

        // A newer Edgepad asks this one to quit through the event, so running an update takes over cleanly.
        new Thread(() => WaitForQuit(quit)) { IsBackground = true, Name = "edgepad-quit" }.Start();
    }

    private void WaitForQuit(EventWaitHandle quit)
    {
        try
        {
            quit.WaitOne();
        }
        catch (ObjectDisposedException)
        {
            // This copy is already shutting down.
            return;
        }

        Log.Write("A newer Edgepad asked this one to quit");
        ui.Post(_ => ExitThread(), null);
    }

    private async Task StartMediaAsync()
    {
        try
        {
            await media.StartAsync();
        }
        catch (Exception e)
        {
            // Without it the media corner shows nothing; every other control still works.
            Log.Write($"Media sessions unavailable: {e}");
        }
    }

    private async Task StartServerAsync()
    {
        try
        {
            await server.StartAsync();
        }
        catch (Exception e)
        {
            // Top-level boundary of a fire-and-forget task: an escaped exception here would be lost silently.
            Log.Write($"Bluetooth service failed to start: {e}");
            SetStatus(LaptopStatus.BluetoothUnavailable);
        }
    }

    // A method rather than a lambda in the constructor, where the server is not assigned yet. A session can only
    // end once the server has started, after the constructor.
    private void OnSessionEnded(Func<bool> end) => server.OnSessionEnded(end);

    /// <summary>One notice, and what clicking it does. The Windows shell shows one balloon at a time, so the last wins.</summary>
    private void Balloon(string text, ToolTipIcon kind, Action? onClick = null, string title = "Edgepad")
    {
        balloonAction = onClick;
        icon.ShowBalloonTip(0, title, text, kind);
    }

    /// <summary>The first launch of a new exe with the network on: says why Windows is about to ask, then asks.</summary>
    private void FollowExe()
    {
        Balloon(Strings.Balloon_NewFile, ToolTipIcon.Info);
        AllowThenListen();
    }

    /// <summary>Says a macro was added from the phone. Called from a session's thread, so the balloon is posted to the UI thread.</summary>
    private void AnnounceMacro(string name) =>
        ui.Post(_ => Balloon(Strings.Balloon_MacroAdded.Fill(name), ToolTipIcon.Info), null);

    /// <summary>
    /// Restart as administrator: in the menu only while input is being refused, since that is when it is the answer; in
    /// Settings the rest of the time. Never offered to a copy that already has the rights.
    /// </summary>
    private void RefreshAdminRows()
    {
        var offer = !Environment.IsPrivilegedProcess;
        restartAdminRow.Available = offer && inputBlocked;
        restartAdminSettingsRow.Available = offer && !inputBlocked;
        restartSeparator.Available = restartAdminSettingsRow.Available;
        RestyleIfOpen();
    }

    /// <summary>From a session's thread: the injector started or stopped being refused.</summary>
    private void OnInputBlocked(bool blocked) => ui.Post(
        _ =>
        {
            inputBlocked = blocked;
            RefreshAdminRows();
        },
        null);

    /// <summary>A row shown or hidden while the menu is open changes its height, so it is measured again.</summary>
    private void RestyleIfOpen()
    {
        if (menu.Visible)
        {
            menu.Restyle();
        }
    }

    private string PhoneLabel()
    {
        if (host.CurrentAddress is { } address)
        {
            lastPhone = host.Shown(address);
        }

        return lastPhone;
    }

    /// <summary>The pairing window may open behind whatever has focus; the notification is what the owner notices.</summary>
    private void AnnouncePairing(string phoneName, Action front) => ui.Post(
        _ => Balloon(Strings.Balloon_WantsToPair.Fill(phoneName), ToolTipIcon.Info, front),
        null);

    /// <summary>A phone asked for the controller and there is no driver. Once per run; clicking it opens the download.</summary>
    private void OnDriverMissing() => ui.Post(
        _ =>
        {
            if (announcedDriver)
            {
                return;
            }

            announcedDriver = true;
            Balloon(Strings.Balloon_DriverMissing, ToolTipIcon.Info, () => Open(DriverUrl, Strings.What_DriverPage));
        },
        null);

    private void SetStatus(LaptopStatus status) => ui.Post(_ => ApplyStatus(status), null);

    /// <summary>The header, the tooltip, the icon's dot and the connect/drop notice, for one status. On the UI thread only.</summary>
    private void ApplyStatus(LaptopStatus status)
    {
        var now = Environment.TickCount64;
        if (statusMemory.ShouldAnnounce(status, now))
        {
            Balloon(status.Text, ToolTipIcon.Warning);
        }

        var shown = statusMemory.Resolve(status, now);
        shownNow = shown;
        menu.Header.SetStatus(shown);
        icon.Text = TrayStatus.Tooltip(shown.Text, MaxTooltipLength);

        var connected = shown.IsConnected;
        if (connected == wasConnected)
        {
            return;
        }

        wasConnected = connected;
        ArmDropCircle();
        if (!connected && inputBlocked)
        {
            // The refusal belonged to the session that just ended.
            inputBlocked = false;
            RefreshAdminRows();
        }

        ApplyTrayIcon();
        if (now - startedAt < SettleMs)
        {
            return;
        }

        // A drop the owner caused (Forget, the Security window) needs no pill; any other is the one they want to see.
        if (connected)
        {
            overlay.ShowNotice(Strings.Phone_Connected);
        }
        else if (!securing && now >= ownHangUpUntil)
        {
            overlay.ShowNotice(Strings.Phone_Disconnected, dropped: true);
        }
    }

    /// <summary>
    /// Starts a copy with administrator rights and quits this one, so the lock is free for it. Declining the UAC prompt
    /// (error 1223) leaves this copy running.
    /// </summary>
    private void RestartAsAdministrator()
    {
        var sid = SingleInstance.CurrentUserSid();
        var path = Environment.ProcessPath;
        if (sid is null || path is null)
        {
            Log.Write("Restart as administrator: the user or the exe path is unknown");
            return;
        }

        // Asked before the new copy starts, so declining leaves exactly one running.
        if (!ConfirmQuit())
        {
            return;
        }

        try
        {
            using var started = Process.Start(new ProcessStartInfo(path, SingleInstance.RestartArguments(sid))
            {
                UseShellExecute = true,
                Verb = "runas",
            });
        }
        catch (Win32Exception e) when (e.NativeErrorCode == SingleInstance.UacDeclined)
        {
            return;
        }
        catch (Exception e) when (e is Win32Exception or InvalidOperationException)
        {
            Log.Write($"Restart as administrator: {e.Message}");
            return;
        }

        QuitWhenIdle();
    }

    private static MenuRow Row(string text, string glyph, Action run, string? hint = null)
    {
        var row = new MenuRow(text, glyph) { Hint = hint };
        row.Click += (_, _) => run();
        return row;
    }

    /// <summary>
    /// Opens the menu exactly as a right-click does. The shell only dismisses a tray menu cleanly when its
    /// owner took the foreground first, and NotifyIcon does that in a private method rather than a public one;
    /// showing the strip directly works, but can leave it open after a click elsewhere. So the private method is
    /// asked for by name, with the plain Show as the fallback should a WinForms release rename it.
    /// </summary>
    private void ShowMenu()
    {
        var show = typeof(NotifyIcon).GetMethod(
            "ShowContextMenu", System.Reflection.BindingFlags.Instance | System.Reflection.BindingFlags.NonPublic);
        if (show is not null)
        {
            show.Invoke(icon, null);
        }
        else
        {
            menu.Show(Cursor.Position);
        }
    }

    private void OpenLog()
    {
        if (File.Exists(Log.FilePath))
        {
            Open(Log.FilePath, Strings.What_Log);
        }
    }

    /// <summary>Hands a file or a link to whatever Windows opens it with, as a double-click would.</summary>
    private void Open(string target, string what)
    {
        try
        {
            using var _ = Process.Start(new ProcessStartInfo(target) { UseShellExecute = true });
        }
        catch (Exception e) when (e is Win32Exception or InvalidOperationException or FileNotFoundException)
        {
            // No default browser or editor, or the shell refused the handler. A menu item must never
            // take the tray app down with it: an unhandled exception here ends the process.
            Log.Write($"Could not open {what}: {e.Message}");
            Balloon(Strings.Open_Failed.Fill(what), ToolTipIcon.Warning);
        }
    }

    private void OnPreferenceChanged(object sender, UserPreferenceChangedEventArgs e)
    {
        if (e.Category == UserPreferenceCategory.General)
        {
            ui.Post(_ => ApplyTrayIcon(), null);
        }
    }

    /// <summary>
    /// Shows the tile that suits the taskbar, with a dot in the corner while a phone is connected, since across the room
    /// the icon is all the owner sees. Anything missing or failing leaves the icon as it is.
    /// </summary>
    private void ApplyTrayIcon()
    {
        Icon? next = null;
        try
        {
            var name = Palette.TaskbarIsDark ? "Edgepad.Assets.tray-dark.ico" : "Edgepad.Assets.tray-light.ico";
            using var stream = typeof(TrayContext).Assembly.GetManifestResourceStream(name);
            if (stream is null)
            {
                return;
            }

            // The size the tray draws at, so the shell does not scale a large icon down and soften the dot.
            next = new Icon(stream, SystemInformation.SmallIconSize);
            Icon shown = next;
            Icon? dot = null;
            nint handle = 0;
            if (wasConnected || updateReady)
            {
                using var bitmap = next.ToBitmap();
                using (var graphics = Graphics.FromImage(bitmap))
                {
                    graphics.SmoothingMode = System.Drawing.Drawing2D.SmoothingMode.AntiAlias;
                    var size = Math.Max(4, bitmap.Width * 0.42f);
                    using var ring = new SolidBrush(Palette.TaskbarIsDark ? Color.Black : Color.White);
                    if (wasConnected)
                    {
                        var spot = new RectangleF(bitmap.Width - size, bitmap.Height - size, size - 1, size - 1);
                        using var fill = new SolidBrush(Theme.Connected);
                        graphics.FillEllipse(ring, RectangleF.Inflate(spot, 1.2f, 1.2f));
                        graphics.FillEllipse(fill, spot);
                    }

                    if (updateReady)
                    {
                        // Top right, opposite the connected dot, so both can show at once.
                        var spot = new RectangleF(bitmap.Width - size, 0, size - 1, size - 1);
                        using var fill = new SolidBrush(Palette.Current.Accent);
                        graphics.FillEllipse(ring, RectangleF.Inflate(spot, 1.2f, 1.2f));
                        graphics.FillEllipse(fill, spot);
                    }
                }

                handle = bitmap.GetHicon();
                dot = Icon.FromHandle(handle);
                shown = dot;
            }

            // Only now are the previous icons let go: a failure above leaves them in place and in use.
            icon.Icon = shown;
            var oldDot = dotted;
            var oldHandle = dottedHandle;
            dotted = dot;
            dottedHandle = handle;
            themed?.Dispose();
            themed = next;
            next = null;
            oldDot?.Dispose();
            if (oldHandle != 0)
            {
                Theme.DestroyIcon(oldHandle);
            }
        }
        catch (Exception e) when (e is ArgumentException or IOException or Win32Exception or ExternalException)
        {
            // GetHicon reports a GDI+ failure as a plain ExternalException.
            next?.Dispose();
            Log.Write($"The tray icon could not follow the taskbar theme: {e.Message}");
        }
    }

    /// <summary>The exe's own icon (ApplicationIcon in the project), or the stock one when it cannot be read.</summary>
    private static Icon? ExeIcon()
    {
        try
        {
            return Environment.ProcessPath is { } exe ? Icon.ExtractAssociatedIcon(exe) : null;
        }
        catch (Exception e) when (e is ArgumentException or IOException or Win32Exception or UnauthorizedAccessException)
        {
            Log.Write($"The exe icon could not be read: {e.Message}");
            return null;
        }
    }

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
            sendFileRow.Dispose();
            pairPhoneRow.Dispose();
            qrPairRow.Dispose();
            wakeRow.Dispose();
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
            laptopNotifyRow.Dispose();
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
