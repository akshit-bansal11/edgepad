using Edgepad.Blob;
using Edgepad.Bluetooth;
using Edgepad.Controls;
using Edgepad.Dashboard;
using Edgepad.Dispatch;
using Edgepad.Gamepad;
using Edgepad.Macros;
using Edgepad.Net;
using Edgepad.Network;
using Edgepad.Notify;
using Edgepad.Power;
using Edgepad.Startup;
using Edgepad.Streaming;
using Edgepad.Transfer;
using Edgepad.Trust;
using Edgepad.Ui;
using Edgepad.Updates;
using Microsoft.Win32;

namespace Edgepad;

internal sealed partial class TrayContext
{
    public TrayContext(EventWaitHandle quit, bool atSignIn)
    {
        // First, because the menu's Opening handler below reads it.
        networkSettings = NetworkSettings.ForCurrentUser(pin.Folder);
        firewallMemory = FirewallMemory.ForCurrentUser(pin.Folder);
        clipboardSetting = ClipboardSetting.ForCurrentUser(pin.Folder);
        hotkeySetting = ClipboardHotkeySetting.ForCurrentUser(pin.Folder);
        phoneNotifySetting = PhoneNotifySetting.In(pin.Folder);
        transferNotifySetting = TransferNotifySetting.In(pin.Folder);
        laptopNotifySetting = LaptopNotifySetting.In(pin.Folder);
        dropCircleSetting = DropCircleSetting.In(pin.Folder);
        sendMenuSetting = ShellMenu.SettingIn(pin.Folder);
        wakeSetting = WakeSetting.In(pin.Folder);
        relaySetting = RelaySetting.In(pin.Folder, new DpapiKeyProtector());
        guestSetting = GuestSetting.In(pin.Folder);
        dragWatch = new DragWatch(SendPicked);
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
        sendFilesRow.Click += (_, _) => PickAndSendFiles();
        sendFolderRow.Click += (_, _) => PickAndSendFolder();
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
        transferNotifyRow.Click += (_, _) => SaveSwitch(transferNotifySetting, transferNotifyRow.Checked);
        laptopNotifyRow.Click += (_, _) => _ = SaveLaptopNotifyAsync(laptopNotifyRow.Checked);
        hotkeyRow.Click += (_, _) => ShowHotkeyWindow();
        checkUpdates.Click += (_, _) => SaveCheckUpdates(checkUpdates.Checked);
        documentationRow.Click += (_, _) => Open(DocumentationUrl, Strings.What_Documentation);
        discordRow.Click += (_, _) => Open(DiscordUrl, Strings.What_Discord);
        supportRow.Click += (_, _) => Open("mailto:" + SupportEmail, Strings.What_Support);
        installRow.Click += (_, _) => _ = InstallUpdateAsync();
        laterRow.Click += (_, _) => LaterUpdate();
        skipRow.Click += (_, _) => SkipUpdate();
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
        settingsMenu.Opening += (_, _) =>
        {
            TrayRows.Trim(settingsMenu.Items);
            settingsMenu.Restyle();
        };

        clipboardMenu.Items.Add(clipboardRow);
        clipboardMenu.Items.Add(hotkeyRow);
        clipboardGroup.DropDown = clipboardMenu;
        clipboardMenu.Opening += (_, _) => clipboardMenu.Restyle();

        notificationsMenu.Items.Add(phoneNotifyRow);
        notificationsMenu.Items.Add(phoneNotifyHintRow);
        notificationsMenu.Items.Add(transferNotifyRow);
        notificationsMenu.Items.Add(laptopNotifyRow);
        notificationsMenu.Items.Add(laptopNotifyHintRow);
        notificationsGroup.DropDown = notificationsMenu;
        notificationsMenu.Opening += (_, _) => notificationsMenu.Restyle();

        connectionsMenu.Items.Add(networkRow);
        connectionsMenu.Items.Add(remoteRow);
        connectionsMenu.Items.Add(wakeRow);
        connectionsMenu.Items.Add(new MenuSeparator());
        connectionsMenu.Items.Add(securityRow);
        connectionsMenu.Items.Add(qrPairRow);
        connectionsMenu.Items.Add(new MenuSeparator());
        connectionsMenu.Items.Add(guestRow);
        connectionsGroup.DropDown = connectionsMenu;
        connectionsMenu.Opening += (_, _) => connectionsMenu.Restyle();

        integrationsMenu.Items.Add(integrationsRow);
        integrationsMenu.Items.Add(developerRow);
        integrationsMenu.Items.Add(developerIntegrationsRow);
        integrationsGroup.DropDown = integrationsMenu;
        integrationsMenu.Opening += (_, _) => integrationsMenu.Restyle();

        // The header is the menu's own. Under it, the groups in TrayRows' order.
        updateMenu.Items.Add(installRow);
        updateMenu.Items.Add(laterRow);
        updateMenu.Items.Add(skipRow);
        updateMenu.Opening += (_, _) => updateMenu.Restyle();

        sendTrayMenu.Items.Add(sendFilesRow);
        sendTrayMenu.Items.Add(sendFolderRow);
        sendRow.DropDown = sendTrayMenu;
        sendTrayMenu.Opening += (_, _) => sendTrayMenu.Restyle();

        camerasMenu.Items.Add(phoneCameraRow);
        camerasMenu.Items.Add(laptopCameraRow);
        camerasMenu.Items.Add(screenAllowRow);
        camerasMenu.Items.Add(cameraSetupRow);
        camerasGroup.DropDown = camerasMenu;
        camerasMenu.Opening += (_, _) => camerasMenu.Restyle();

        displayMenu.Items.Add(displaySetupRow);
        displayMenu.Items.Add(displayRemoveRow);
        displayGroup.DropDown = displayMenu;
        displayMenu.Opening += (_, _) => displayMenu.Restyle();

        var rows = new Dictionary<TrayRow, ToolStripItem>
        {
            [TrayRow.Update] = update,
            [TrayRow.NetworkProblem] = networkProblem,
            [TrayRow.Firewall] = firewallRow,
            [TrayRow.Bluetooth] = bluetoothRow,
            [TrayRow.RestartAdmin] = restartAdminRow,
            [TrayRow.Driver] = driverRow,
            [TrayRow.ShowScreen] = showScreenRow,
            [TrayRow.ShowCamera] = showCameraRow,
            [TrayRow.SendFile] = sendRow,
            [TrayRow.Transfers] = transfersRow,
            [TrayRow.ClipboardHistory] = clipHistoryRow,
            [TrayRow.Macros] = macrosRow,
            [TrayRow.Cameras] = camerasGroup,
            [TrayRow.ActAsDisplay] = displayGroup,
            [TrayRow.Clipboard] = clipboardGroup,
            [TrayRow.Notifications] = notificationsGroup,
            [TrayRow.PairPhone] = pairPhoneRow,
            [TrayRow.Connections] = connectionsGroup,
            [TrayRow.Integrations] = integrationsGroup,
            [TrayRow.Settings] = settingsRow,
            [TrayRow.Quit] = Row(Strings.Menu_Quit, Icons.Close, QuitFromMenu),
        };
        foreach (var group in TrayRows.Groups)
        {
            menu.Items.Add(new MenuSeparator());

            // The viewer and camera rows come and go: ApplyViews puts them in.
            foreach (var row in group)
            {
                if (rows.TryGetValue(row, out var item))
                {
                    menu.Items.Add(item);
                }
            }
        }

        showScreenRow.Click += (_, _) => ToggleShowScreen();
        showCameraRow.Click += (_, _) => ToggleShowCamera();
        driverRow.Click += (_, _) => Open(DriverUrl, Strings.What_DriverPage);
        phoneCameraRow.Click += (_, _) => SetPhoneCamera(phoneCameraRow.Checked);
        laptopCameraRow.Click += (_, _) => SetLaptopCamera(laptopCameraRow.Checked);
        screenAllowRow.Click += (_, _) => SetScreenSwitch(screenAllowRow.Checked);
        cameraSetupRow.Click += (_, _) => _ = SetUpCameraAsync();
        displaySetupRow.Click += (_, _) => _ = ChangeDriverAsync(install: true);
        displayRemoveRow.Click += (_, _) => _ = ChangeDriverAsync(install: false);

        // Read the settings each time the menu opens, so it never shows a stale state.
        menu.Opening += (_, _) =>
        {
            startWithWindows.Checked = RunAtLogin.IsEnabled;
            dropCircleRow.Checked = dropCircleSetting.Enabled;
            sendMenuRow.Checked = sendMenuSetting.Enabled;
            wakeRow.Checked = wakeSetting.Enabled;
            guestRow.Checked = guestSetting.Enabled;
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
            RefreshScreenRow();
            RefreshCameraRows();
            RefreshDisplayRows();
            ApplyViews();
            TrayRows.Trim(menu.Items);
            menu.Restyle();
        };

        // The exe's own icon (ApplicationIcon in the project), so the tray shows the Edgepad mark.
        var mark = ExeIcon();
        icon = new NotifyIcon { Icon = mark ?? SystemIcons.Application, Text = "Edgepad", ContextMenuStrip = menu, Visible = true };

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
        notices = new PhoneToast(() => true);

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
        var remoteServer = RemoteConfig.Enabled ? RemoteConfig.Server : null;
        phoneToast = new PhoneToast(() => phoneNotifySetting.Enabled);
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
            onFileSaving: () => PostReceiveEnd(OnReceiveSaving),
            onCameraRefused: name => ui.Post(_ => Balloon(Strings.Balloon_CameraRefused.Fill(name), ToolTipIcon.Warning), null),
            onShotNeedsClipboard: () => ui.Post(_ => Balloon(Strings.Balloon_ShotNeedsClipboard, ToolTipIcon.Info), null),
            onFileFailed: (name, code) => PostReceiveEnd(() => OnReceiveFailed(name, code)),
            integrations: integrations,
            onTransferPaused: OnTransferPaused,
            notify: new NotifyHooks(() => phoneNotifySetting.Enabled, phoneToast.Show, () => laptopNotifySetting.Enabled && WindowsNotificationMonitor.Offered),
            wakeOn: () => wakeSetting.Enabled,
            onFolder: folder => PostReceiveEnd(() => OnFolderAnnounced(folder)),
            relayAddress: () => relay?.AddressText ?? "",
            takesGuest: () => guestSetting.Enabled,
            remoteJoin: remoteServer is not null ? linkId => remote?.JoinMessage(linkId) : null,
            remoteJoined: remoteServer is not null ? (linkId, payload) => { _ = remote?.HandleJoined(linkId, payload); } : null);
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
            Notices = () => transferNotifySetting.Enabled,
            Target = () => receivedAt,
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

        // Off, and connecting nowhere, until the owner has typed a relay address. It hands phones to the same host.
        relay = new RelayHost(identity, pairedLinks, host.Accept, () => host.IsRefusing, address => trust.Connections.Record(address, DateTimeOffset.UtcNow), Log.Write);
        relay.Away = ShowAway;
        if (remoteServer is not null)
        {
            try
            {
                var store = new RemoteStore(Path.Combine(pin.Folder, RemoteStore.FileName), new DpapiKeyProtector());
                remoteStore = store;
                remoteKey = new CngDeviceKey();
                var activeRemote = new RemoteHost(
                    identity,
                    pairedLinks,
                    store,
                    remoteKey,
                    remoteServer,
                    host.Accept,
                    () => host.IsRefusing,
                    address => trust.Connections.Record(address, DateTimeOffset.UtcNow),
                    Log.Write);
                remote = activeRemote;
                activeRemote.Away = ShowAway;
                pairedLinks.Changed = () =>
                {
                    relay.Reconcile();
                    activeRemote.Reconcile();
                };
                if (store.Load() is { On: true })
                {
                    activeRemote.Enable();
                }
            }
            catch (Exception e)
            {
                Log.Write($"Remote access unavailable ({e.GetType().Name})");
                remote?.Dispose();
                remote = null;
                remoteStore = null;
                remoteKey?.Dispose();
                remoteKey = null;
                pairedLinks.Changed = relay.Reconcile;
            }
        }
        else
        {
            pairedLinks.Changed = relay.Reconcile;
        }
        LiveViews.Shared.Changed += OnViews;
        LaptopCamera.In(pin.Folder).Changed += OnViews;
        phoneCamera = new CameraHost(host, pin.Folder);
        phoneCamera.StateChanged += OnViews;
        relay.Use(RelayOffered ? relaySetting.Load() : null);
        remoteRow.Click += (_, _) => ChangeRemote();
        pairPhoneRow.Click += (_, _) => PairPhoneWindow.Open(network);
        qrSetting = QrSetting.In(pin.Folder);
        network.Qr.Allowed = qrSetting.Enabled;
        qrPairRow.Click += (_, _) => SaveQrPairing(qrPairRow.Checked);
        wakeRow.Click += (_, _) => ToggleWake(wakeRow.Checked);
        guestRow.Click += (_, _) => SaveGuest(guestRow.Checked);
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
                    _ = StartCameraAsync(atSignIn);
                },
                null);
        }
        else
        {
            StartUpdateChecks();
            _ = StartCameraAsync(atSignIn);
        }

        _ = StartMediaAsync();

        new Thread(() => WaitForQuit(quit)) { IsBackground = true, Name = "edgepad-quit" }.Start();
    }
}
