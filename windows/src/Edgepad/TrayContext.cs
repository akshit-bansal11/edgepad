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
    private readonly TrayMenu connectionsMenu = new(withHeader: false);
    private readonly TrayMenu integrationsMenu = new(withHeader: false);
    private readonly MenuRow clipboardGroup = new(Strings.Menu_Group_Clipboard, Icons.Clipboard);
    private readonly MenuRow connectionsGroup = new(Strings.Menu_Group_Connections, Icons.Wifi);
    private readonly MenuRow integrationsGroup = new(Strings.Menu_Group_Integrations, Icons.Plug);
    private readonly MenuRow documentationRow = new(Strings.Menu_Documentation, Icons.BookOpen) { Hint = new Uri(DocumentationUrl).Host };
    private readonly MenuRow discordRow = new(Strings.Menu_Discord, Icons.MessageCircle) { Hint = new Uri(DiscordUrl).Host };
    private readonly MenuRow supportRow = new(Strings.Menu_Support, Icons.Mail) { Hint = SupportEmail };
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

    public TrayContext(EventWaitHandle quit)
    {
        // First, because the menu's Opening handler below reads it.
        networkSettings = NetworkSettings.ForCurrentUser(pin.Folder);
        firewallMemory = FirewallMemory.ForCurrentUser(pin.Folder);
        clipboardSetting = ClipboardSetting.ForCurrentUser(pin.Folder);
        hotkeySetting = ClipboardHotkeySetting.ForCurrentUser(pin.Folder);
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
        hotkeyRow.Click += (_, _) => ShowHotkeyWindow();
        checkUpdates.Click += (_, _) => SaveCheckUpdates(checkUpdates.Checked);
        documentationRow.Click += (_, _) => Open(DocumentationUrl, "the documentation");
        discordRow.Click += (_, _) => Open(DiscordUrl, "the Discord invite");
        supportRow.Click += (_, _) => Open("mailto:" + SupportEmail, "the support email");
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
        bluetoothRow.Click += (_, _) => Open("ms-settings:bluetooth", "Bluetooth settings");
        networkProblem.Click += (_, _) => OpenLog();
        openLog.Click += (_, _) => OpenLog();
        VirtualPad.DriverMissing += OnDriverMissing;
        Session.InputBlocked += OnInputBlocked;

        // The rows set once and left alone live one level down, so the menu itself is the things used every day.
        // Three groups: the switches, the update rows, the links; then, only when it can be used, the elevation row.
        settingsMenu.Items.Add(startWithWindows);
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

        connectionsMenu.Items.Add(networkRow);
        connectionsMenu.Items.Add(securityRow);
        connectionsMenu.Items.Add(qrPairRow);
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
            transfersRow.Available = feed.View.Phase == TransferPhase.Running;
            developerRow.Checked = integrations.Settings.Flag(IntegrationSettings.Developer);
            securityRow.Hint = SecurityWindow.LevelName(pin.Level);
            RefreshAdminRows();
            RefreshNetworkRows();
            bluetoothRow.Available = trust.TrustedPhones.Count == 0;
            RefreshClipboardRows();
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
            onTransferPaused: OnTransferPaused);

        // A paused batch held between files would wait out its cap when the phone is gone; ending it is what the session ending does.
        host.ConnectedEnded += () => PostToUi(EndPausedBatch);

        // Handlers run under the queue's lock: they only post to the toast, and never call back into the queue.
        toast = new TransferToast
        {
            OnPause = PauseTransfer,
            OnResume = ResumeTransfer,
            OnStop = StopTransfer,
            OnRetry = Retry,
            OnClose = () => feed.Dismiss(),
            PhoneName = PhoneLabel,
        };
        feed.Changed += toast.Show;
        receiveEnd.Tick += (_, _) => EndReceiveBatch();
        queue = new SendQueue(
            (path, _, ct) => host.SendFile(path, sent => feed.Bytes(sent), ct),
            feed,
            path => File.Exists(path) ? new FileInfo(path).Length : null,
            () => host.PauseTransfer(sending: true),
            () => host.ResumeTransfer(sending: true));
        SendPipe.EnsureShortcut();
        sendPipe = new SendPipe((paths, skipped) => ui.Post(_ => SendFiles(paths, skipped), null));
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

    private void SaveStartWithWindows(bool on)
    {
        if (RunAtLogin.Set(on))
        {
            return;
        }

        // The tick must not claim what the registry refused: policy can block the Run key, and the owner would find
        // out at the next sign-in, when Edgepad is not there.
        startWithWindows.Checked = !on;
        Balloon(Strings.Balloon_StartWithWindowsNotSaved, ToolTipIcon.Warning);
    }

    /// <summary>
    /// Once now and once a day after, for a tray app that is left running for weeks; neither when the owner has turned
    /// "Check for updates daily" off.
    /// </summary>
    private void StartUpdateChecks()
    {
        if (updateSetting.Enabled)
        {
            updateTimer.Start();
            _ = CheckForUpdateAsync();
        }
    }

    /// <summary>
    /// The Wi-Fi and USB switch. Turning it on says first what will happen; a no there leaves it off.
    /// </summary>
    private void ToggleNetwork(bool on)
    {
        // The question or the elevation prompt is still open: a second toggle would start a second AllowThenListen.
        if (allowingNetwork)
        {
            networkRow.Checked = !on;
            return;
        }

        if (on && AskNetwork(firstRun: false) is not { On: true })
        {
            networkRow.Checked = false;
            return;
        }

        SaveNetwork(on);
    }

    /// <summary>
    /// The first launch's one screen, with Not now the default so a stray Enter opens nothing. Nothing listens until it is
    /// answered, and closing it is not an answer. Not now is saved, so it is never asked again; the switch in the menu
    /// is the way back. It carries the clipboard question too, a separate choice: nothing is shared until it is ticked.
    /// </summary>
    private void AskFirstRun()
    {
        allowingNetwork = true;
        (bool On, bool Share)? answer;
        try
        {
            answer = AskNetwork(firstRun: true);
        }
        finally
        {
            allowingNetwork = false;
        }

        if (answer is not { } chosen)
        {
            // Nothing listens, and the next launch asks again.
            return;
        }

        if (!clipboardSetting.Set(chosen.Share))
        {
            Balloon(Strings.Balloon_ShareClipboardNotSaved, ToolTipIcon.Warning);
        }

        // A dialog holds one tick box, so this third choice is its own short question. Off unless chosen.
        if (AskStartWithWindows() && !RunAtLogin.Set(true))
        {
            Balloon(Strings.Balloon_StartWithWindowsNotSaved, ToolTipIcon.Warning);
        }

        SaveNetwork(chosen.On);
    }

    /// <summary>The first run's third question, with Not now the default. False when declined or when it cannot be put.</summary>
    private static bool AskStartWithWindows()
    {
        var start = new TaskDialogButton(Strings.Dialog_StartWithWindows);
        var notNow = new TaskDialogButton(Strings.Common_NotNow);
        var page = new TaskDialogPage
        {
            Caption = "Edgepad",
            Heading = Strings.Dialog_StartHeading,
            Text = Strings.Dialog_StartText,
            Icon = TaskDialogIcon.Information,
            RightToLeftLayout = Theme.IsRtl,
            Buttons = { start, notNow },
            DefaultButton = notNow,
        };

        try
        {
            return TaskDialog.ShowDialog(page, TaskDialogStartupLocation.CenterScreen) == start;
        }
        catch (Exception e) when (e is InvalidOperationException or Win32Exception)
        {
            Log.Write($"Could not ask about starting with Windows: {e.Message}");
            return false;
        }
    }

    /// <summary>
    /// The Wi-Fi and USB question, as one dialog wherever it is asked from. First run adds where Edgepad lives and the
    /// clipboard choice; null means the dialog could not be shown.
    /// </summary>
    private static (bool On, bool Share)? AskNetwork(bool firstRun)
    {
        var allow = new TaskDialogButton(firstRun ? Strings.Dialog_Allow : Strings.Dialog_TurnOn);
        var notNow = new TaskDialogButton(firstRun ? Strings.Common_NotNow : Strings.Common_Cancel);
        var share = firstRun ? new TaskDialogVerificationCheckBox(Strings.Dialog_ShareClipboard) : null;
        var page = new TaskDialogPage
        {
            Caption = firstRun ? "Edgepad" : Strings.Network_Title,
            Heading = firstRun ? Strings.Dialog_NetworkFirstHeading : Strings.Dialog_NetworkHeading,
            Text = firstRun ? $"{Strings.Network_Notice}\n\n{Strings.Network_ClipboardNotice}\n\n{Strings.Network_WhereItLives}" : Strings.Network_Notice,
            Icon = TaskDialogIcon.Shield,
            RightToLeftLayout = Theme.IsRtl,
            Buttons = { allow, notNow },
            DefaultButton = notNow,
            Verification = share,

            // Windows 11 (build 22000) parks a new tray icon behind the ^ arrow, and the first right-click then needs two.
            Footnote = firstRun && Environment.OSVersion.Version.Build >= 22000 ? new TaskDialogFootnote(Strings.Dialog_PinIcon) : null,
        };

        try
        {
            var on = TaskDialog.ShowDialog(page, TaskDialogStartupLocation.CenterScreen) == allow;
            return (on, share?.Checked ?? false);
        }
        catch (Exception e) when (e is InvalidOperationException or Win32Exception)
        {
            Log.Write($"Could not ask about Wi-Fi and USB phones: {e.Message}");
            return null;
        }
    }

    /// <summary>
    /// Saves the owner's answer and acts on it: turning on runs the firewall step and listens only after it, whatever
    /// it reported, so the rule is in place first. A setting that cannot be saved leaves things as they were.
    /// </summary>
    private void SaveNetwork(bool on)
    {
        if (!networkSettings.SetEnabled(on))
        {
            networkRow.Checked = !on;
            Ask.Message(
                null,
                Strings.Error_SettingNotSaved,
                Strings.Network_Title,
                MessageBoxIcon.Error);
            return;
        }

        if (!on)
        {
            ApplyNetwork();
            return;
        }

        AllowThenListen();
    }

    /// <summary>The first launch of a new exe with the network on: says why Windows is about to ask, then asks.</summary>
    private void FollowExe()
    {
        Balloon(Strings.Balloon_NewFile, ToolTipIcon.Info);
        AllowThenListen();
    }

    /// <summary>The firewall step, then listening whatever it reported, so nothing listens before the rule exists.</summary>
    private void AllowThenListen()
    {
        allowingNetwork = true;
        AllowFirewall(allowed =>
        {
            allowingNetwork = false;
            ReportFirewall(allowed);
            ApplyNetwork();
        });
    }

    /// <summary>
    /// Every way to the firewall step. The exe is remembered whatever the answer, so a no is not asked again at the next
    /// launch; the menu's Allow row, shown after a no, is the way back.
    /// </summary>
    private void AllowFirewall(Action<bool> done)
    {
        Firewall.Allow(allowed =>
        {
            if (Environment.ProcessPath is { } exe)
            {
                firewallMemory.Remember(exe);
            }

            done(allowed);
        });
    }

    /// <summary>Says a macro was added from the phone. Called from a session's thread, so the balloon is posted to the UI thread.</summary>
    private void AnnounceMacro(string name) =>
        ui.Post(_ => Balloon(Strings.Balloon_MacroAdded.Fill(name), ToolTipIcon.Info), null);

    /// <summary>One notice when the rule did not go in, a declined prompt among the reasons. Asks nothing again.</summary>
    private void ReportFirewall(bool allowed)
    {
        firewallRefused = !allowed;
        RefreshNetworkRows();
        if (!allowed)
        {
            Balloon(
                Strings.Balloon_FirewallNotChanged,
                ToolTipIcon.Warning);
        }
    }

    /// <summary>
    /// The network switch and the rows that hang off it. Run as the menu opens and again whenever the switch, the firewall
    /// step or the listener changes, so an open menu never shows the old answer.
    /// </summary>
    private void RefreshNetworkRows()
    {
        networkRow.Checked = networkSettings.Load().Enabled;
        networkRow.Enabled = !allowingNetwork;
        pairPhoneRow.Available = network.Port is not null && qrSetting.Enabled;
        qrPairRow.Checked = qrSetting.Enabled;
        networkProblem.Text = Mnemonic.Escape(networkTrouble ?? string.Empty);
        networkProblem.Available = networkRow.Checked && networkTrouble is not null;
        firewallRow.Available = networkRow.Checked && firewallRefused && !allowingNetwork;
        RestyleIfOpen();
    }

    /// <summary>
    /// The Pair with a QR code switch. Turning it on first shows the risks and asks once; Cancel leaves it off. Off takes
    /// effect at once: the code on screen dies with its window and the laptop refuses QR pairings. Phones already paired
    /// stay paired either way.
    /// </summary>
    private void SaveQrPairing(bool on)
    {
        if (on && !Ask.Confirm(null, CoreStrings.Qr_Risks, CoreStrings.Qr_Setting, MessageBoxIcon.Warning, Strings.Dialog_TurnOn, Strings.Common_Cancel))
        {
            on = false;
        }

        if (!qrSetting.Set(on))
        {
            Balloon(Strings.Error_SettingNotSaved, ToolTipIcon.Warning);
        }

        network.Qr.Allowed = on;
        if (!on)
        {
            PairPhoneWindow.CloseShown();
        }

        RefreshNetworkRows();
    }

    /// <summary>The Share clipboard switch and the history row that is off with it. Same two moments as the network rows.</summary>
    private void RefreshClipboardRows()
    {
        clipboardRow.Checked = clipboardSetting.Enabled;

        // The panel only lists what sharing recorded, so it is off with sharing (owner, 2026-11-18).
        clipHistoryRow.Enabled = clipboardSetting.Enabled;
        var keyed = hotkey?.Registered == true;
        var keys = ClipboardHotkeySetting.Display(hotkeySetting.Chord);
        clipHistoryRow.Hint = keyed ? keys : null;
        clipHistoryRow.ToolTipText = keyed || !clipboardSetting.Enabled ? Strings.Menu_ClipboardHistoryTip : Strings.Hotkey_Taken.Fill(keys);
        hotkeyRow.Enabled = clipboardSetting.Enabled;
        hotkeyRow.Hint = keys;
    }

    /// <summary>
    /// The window that changes the clipboard shortcut. Save takes the new keys before letting go of the old; when another app
    /// owns them the window says so and the old ones stay.
    /// </summary>
    private void ShowHotkeyWindow()
    {
        using var window = new HotkeyWindow(hotkeySetting.Chord, ApplyHotkey);
        window.ShowDialog();
        RefreshClipboardRows();
    }

    private bool ApplyHotkey(IReadOnlyList<ushort> chord)
    {
        // Off with sharing there is no key held, so nothing can be taken; the choice is kept for when it is on.
        if (hotkey is { } live && !live.Change(chord))
        {
            return false;
        }

        _ = hotkeySetting.Set(chord);
        return true;
    }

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

    /// <summary>
    /// The Share clipboard switch. It holds from this moment whether or not it could be saved, because a session reads it
    /// at every step; a phone already connected keeps showing the old state until it next connects.
    /// </summary>
    private void SaveClipboard(bool on)
    {
        if (!clipboardSetting.Set(on))
        {
            Balloon(Strings.Balloon_ShareClipboardNotSaved, ToolTipIcon.Warning);
        }

        SetHotkey(on);

        // Nothing is kept while sharing is off.
        if (!on)
        {
            history.Clear();
            clipPanel?.Close();
        }

        RefreshClipboardRows();
    }

    /// <summary>Win+Alt+V exists only while sharing is on; off, the key goes back to Windows and any other app.</summary>
    private void SetHotkey(bool on)
    {
        if (on)
        {
            hotkey ??= new ClipboardHotkey(() => ShowClipboardPanel(paste: true), hotkeySetting.Chord);
            return;
        }

        hotkey?.Dispose();
        hotkey = null;
    }

    private void OnLaptopCopy()
    {
        if (clipboardSetting.Enabled && clipboard.ReadText() is { } text)
        {
            history.Record(text, ClipSide.Laptop);
        }
    }

    /// <summary>
    /// Win+Alt+V (paste) or the tray row (copy only). A second call while the panel is open closes it. The window to paste
    /// into is taken before the panel activates.
    /// </summary>
    private void ShowClipboardPanel(bool paste)
    {
        if (!clipboardSetting.Enabled)
        {
            return;
        }

        if (clipPanel is { IsDisposed: false } open)
        {
            open.Close();
            return;
        }

        var target = paste ? NativeMethods.GetForegroundWindow() : 0;
        var panelHost = new ClipPanelHost(
            clipboardSetting.Enabled,
            () => shownNow?.IsConnected == true,
            entry => Pick(entry, target),
            async entry =>
            {
                var sent = await host.SendClipboardText(entry.Text) == true;
                overlay.ShowNotice(sent ? Strings.Clip_Sent : Strings.Clip_SendFailed, dropped: !sent);
                return sent;
            },
            entry => history.Remove(entry.Text),
            history.Clear,
            PhoneLabel());
        var panel = new ClipboardPanel(history.Items, panelHost);
        panel.Location = ClipPanelPlacement.Place(Cursor.Position, panel.Size, LevelOverlay.Metrics.Where(), 8);

        // A copy that arrives while the panel is open is handed to it on the UI thread; the subscription ends with the panel.
        void Changed() => ui.Post(_ => panel.Reload(history.Items), null);
        history.Changed += Changed;
        panel.FormClosed += (_, _) =>
        {
            history.Changed -= Changed;
            if (ReferenceEquals(clipPanel, panel))
            {
                clipPanel = null;
            }

            panel.Dispose();
        };
        clipPanel = panel;
        panel.Show();
    }

    /// <summary>
    /// A row was picked: close the panel, put the text on the clipboard without telling the phone, and, when a window
    /// had the focus, give it back and press Ctrl+V once Win/Alt/Shift are up. Otherwise say it is only copied.
    /// </summary>
    private void Pick(ClipEntry entry, nint target)
    {
        clipPanel?.Close();
        var copied = clipboard.SetTextQuietly(entry.Text);
        history.Record(entry.Text, entry.Side);
        if (!copied)
        {
            // Another app held the clipboard: Ctrl+V now would paste what was there before. OnUi has logged it.
            overlay.ShowNotice(Strings.Clip_NotCopied, dropped: true);
            return;
        }

        // A window that closed, or one Windows would not bring forward, would let Ctrl+V land somewhere else.
        if (target == 0 || !NativeMethods.IsWindow(target) || !NativeMethods.SetForegroundWindow(target))
        {
            overlay.ShowNotice(Strings.Clip_CopiedOnly);
            return;
        }

        var timer = new System.Windows.Forms.Timer { Interval = 80 };
        var waited = 0;
        timer.Tick += (_, _) =>
        {
            waited += timer.Interval;
            if (waited < 500 && ModifierDown())
            {
                return;
            }

            timer.Dispose();
            if (NativeMethods.GetForegroundWindow() != target)
            {
                overlay.ShowNotice(Strings.Clip_CopiedOnly);
                return;
            }

            var keys = PasteKeys.CtrlV();
            if (NativeMethods.SendInput((uint)keys.Length, keys, Marshal.SizeOf<NativeInput>()) == 0)
            {
                overlay.ShowNotice(Strings.Clip_CopiedOnly);
            }
        };
        timer.Start();
    }

    // Methods, not lambdas over the field: the toast is built in the constructor before the queue is assigned.
    // Only a send's failures, and through the tray pick's path, so no phone gives its notice and nothing is an empty batch.
    private void Retry()
    {
        if (queue.FailedPaths is { Count: > 0 } failed)
        {
            SendFiles(failed, 0);
        }
    }

    // The card's buttons. A send is held and stopped through the queue, which owns the batch; a receive has no queue, so the
    // receiver is asked directly and the card is told it is stopping, since the sender's answer can take a moment.
    // Methods, not lambdas over the fields: both are assigned after the lambdas that reach them are made.
    private void RevealTransfers() => toast.Reveal();

    private void EndPausedBatch()
    {
        if (queue.IsPaused)
        {
            queue.Cancel();
        }
    }

    private void PauseTransfer(bool sending) => _ = sending ? queue.Pause() : host.PauseTransfer(sending: false);

    private void ResumeTransfer(bool sending) => _ = sending ? queue.Resume() : host.ResumeTransfer(sending: false);

    private void StopTransfer(bool sending)
    {
        if (sending)
        {
            queue.Cancel();
            return;
        }

        feed.RequestCancel();
        _ = host.StopReceive();
    }

    // Session or pool thread. The sender reports the batch going out and the receiver the one coming in; the one that is
    // hidden behind the other, or a release that comes while the queue still holds the batch between files, is not shown.
    private void OnTransferPaused(bool sending, bool held)
    {
        if (sending ? queue.IsRunning && (held || !queue.IsPaused) : !ReceiveHidden())
        {
            feed.SetPaused(held);
            if (!sending && !held)
            {
                PostToUi(() =>
                {
                    if (receiving)
                    {
                        RestartReceiveEnd();
                    }
                });
            }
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

    // The high bit (a negative short) means the key is down now.
    private static bool ModifierDown() =>
        NativeMethods.GetAsyncKeyState((int)Keys.LWin) < 0 || NativeMethods.GetAsyncKeyState((int)Keys.RWin) < 0
            || NativeMethods.GetAsyncKeyState((int)Keys.Menu) < 0 || NativeMethods.GetAsyncKeyState((int)Keys.ShiftKey) < 0;

    /// <summary>
    /// The Check for updates daily switch. Off stops the daily timer; on starts it and checks once now. It holds from
    /// this moment whether or not it could be saved.
    /// </summary>
    private void SaveCheckUpdates(bool on)
    {
        if (!updateSetting.Set(on))
        {
            Balloon(Strings.Balloon_CheckUpdatesNotSaved, ToolTipIcon.Warning);
        }

        if (on)
        {
            updateTimer.Start();
            _ = CheckForUpdateAsync();
        }
        else
        {
            updateTimer.Stop();
        }
    }

    /// <summary>Listens or stops as network.txt says, and notes why not if it cannot. On the UI thread only.</summary>
    private void ApplyNetwork()
    {
        // The question or the firewall step is open, and the end of that calls this. A wake now must not listen first.
        if (allowingNetwork)
        {
            return;
        }

        var config = networkSettings.Load();
        if (!config.Enabled)
        {
            network.Stop();
            networkTrouble = null;
        }
        else
        {
            networkTrouble = NetworkStatus.Problem(network.Start(config.Port), network.IsAnnounced);
        }

        RefreshNetworkRows();
    }

    // Sockets opened before sleep may not survive it. Raised on SystemEvents' thread; the listener is the UI thread's.
    private void OnPowerModeChanged(object sender, PowerModeChangedEventArgs e)
    {
        if (e.Mode == PowerModes.Resume)
        {
            ui.Post(_ => ApplyNetwork(), null);
        }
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
            Balloon(Strings.Balloon_DriverMissing, ToolTipIcon.Info, () => Open(DriverUrl, "the driver page"));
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

    private static void OpenLog()
    {
        if (File.Exists(Log.FilePath))
        {
            Open(Log.FilePath, "the log");
        }
    }

    /// <summary>Hands a file or a link to whatever Windows opens it with, as a double-click would.</summary>
    private static void Open(string target, string what)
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
            sendFileRow.Dispose();
            pairPhoneRow.Dispose();
            qrPairRow.Dispose();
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
            checkUpdates.Dispose();
            openLog.Dispose();
            update.Dispose();
            installRow.Dispose();
            laterRow.Dispose();
            skipRow.Dispose();
            updateTimer.Dispose();
            receiveEnd.Dispose();
            toast.Dispose();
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
