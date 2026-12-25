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
    public TrayContext(EventWaitHandle quit, EventWaitHandle open, bool show)
    {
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
        dragWatch = new DragWatch(SendDropped);
        updateSetting = UpdateSetting.ForCurrentUser(pin.Folder);
        updateChoice = new UpdateChoice(Path.Combine(pin.Folder, "update-choice.txt"));

        // Made here; its events and Start() wait for the UI thread further down.
        integrations = new WindowsIntegrations(pin.Folder, Program.Version);

        // An install from before the first-run question asked about the clipboard had it on without a file. It keeps
        // what it had, written down so it is a stored value from now on; only an install that never answered asks.
        if (networkSettings.HasChoice && !clipboardSetting.HasChoice)
        {
            clipboardSetting.Set(true);
        }

        VirtualPad.DriverMissing += OnDriverMissing;
        Session.InputBlocked += OnInputBlocked;

        // The WinForms context for this thread, installed before anything posts to it: status updates arrive from
        // Bluetooth threads and are marshalled back here.
        ui = SynchronizationContext.Current ?? new WindowsFormsSynchronizationContext();
        SynchronizationContext.SetSynchronizationContext(ui);
        notices = new PhoneToast(() => true);

        // A pairing key this account cannot open: that phone pairs again, and the owner is told once.
        pairedLinks.KeyUnreadable = name =>
            ui.Post(_ => Balloon(Strings.Balloon_PairAgain.Fill(name), ToolTipIcon.Warning), null);
        SetHotkey(clipboardSetting.Enabled);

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
            onFileFailed: (name, code) => PostReceiveEnd(() => OnReceiveFailed(name, code)),
            integrations: integrations,
            onTransferPaused: OnTransferPaused,
            notify: new NotifyHooks(() => phoneNotifySetting.Enabled, phoneToast.Show, () => laptopNotifySetting.Enabled && WindowsNotificationMonitor.Offered),
            wakeOn: () => wakeSetting.Enabled,
            onFolder: folder => PostReceiveEnd(() => OnFolderAnnounced(folder)),
            relayAddress: () => relay?.AddressText ?? "",
            takesGuest: () => guestSetting.Enabled);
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
        pairedLinks.Changed = relay.Reconcile;
        relay.Away = ShowAway;
        relay.Use(relaySetting.Load());
        qrSetting = QrSetting.In(pin.Folder);
        network.Qr.Allowed = qrSetting.Enabled;
        SystemEvents.PowerModeChanged += OnPowerModeChanged;

        // An update is a new exe with no rule. Held before the first listen, or Windows' own alert would come first.
        var followExe = networkSettings.Load().Enabled && FirewallMemory.IsNew(firewallMemory.Load(), Environment.ProcessPath);
        allowingNetwork = followExe;
        ApplyNetwork();
        if (followExe)
        {
            // Posted, for the same reason as the question below: the firewall step needs the message loop running.
            ui.Post(_ => FollowExe(), null);
        }

        updateTimer.Tick += (_, _) => _ = CheckForUpdateAsync();
        if (!networkSettings.HasChoice)
        {
            // Posted, so it waits for the message loop rather than holding up this constructor. The update
            // check waits for the answer: its balloon must not be the first thing a new owner sees.
            askingFirstRun = true;
            ui.Post(
                _ =>
                {
                    AskFirstRun();
                    StartUpdateChecks();
                    askingFirstRun = false;
                    app.Start();
                },
                null);
        }
        else
        {
            StartUpdateChecks();
        }

        _ = StartMediaAsync();

        // After the first-run question was posted, so that it is asked first.
        SetUpDesktop(open, show);

        // A newer Edgepad asks this one to quit through the event, so running an update takes over cleanly.
        new Thread(() => WaitForQuit(quit)) { IsBackground = true, Name = "edgepad-quit" }.Start();
    }
}
