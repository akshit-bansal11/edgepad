using System.Diagnostics;
using System.Text.Json;
using Edgepad.Blob;
using Edgepad.Controls;
using Edgepad.Dashboard;
using Edgepad.DesktopApp;
using Edgepad.Macros;
using Edgepad.Net;
using Edgepad.Network;
using Edgepad.Notify;
using Edgepad.Startup;
using Edgepad.Streaming;
using Edgepad.Transfer;
using Edgepad.Trust;
using Edgepad.Ui;
using Edgepad.Updates;
using Microsoft.Win32;

namespace Edgepad;

/// <summary>
/// The engine's side of the desktop app, which draws the tray and the window: it runs the app, tells it the state and does
/// what it asks. Nothing here carries a PIN, a relay address or a key to it. UI thread unless said otherwise.
/// </summary>
internal sealed partial class TrayContext
{
    private const string AppExe = "EdgepadApp.exe";

    private const string WebViewUrl = "https://developer.microsoft.com/microsoft-edge/webview2/";

    // The phone's own picture on this laptop: the media streams of Session.Viewing.
    private const byte PhoneStream = 2;
    private const byte CameraStream = 3;

    private readonly RecentFiles recent = new();
    private readonly DesktopSections sections = new();
    private readonly DesktopMark mark = new(HiddenViews.Shared);

    // ponytail: the state is polled; per-store change events if idle CPU shows.
    private readonly System.Windows.Forms.Timer publishTimer = new() { Interval = 500 };
    private IntegrationSettings desktopSettings = null!;
    private DesktopDispatch dispatch = null!;
    private AppHost app = null!;
    private IReadOnlyList<FileStream> appFiles = [];

    // True from the app being sent the state until it is gone.
    private bool appReady;
    private bool showPending;
    private bool gaveUpShown;

    // What a dialog opened by a command stands on, while that command runs.
    private IWin32Window? dialogOwner;

    // A PIN chosen in the app and not yet saved. Never sent, never logged.
    private string? stagedPin;
    private bool closeSecurityPending;

    // The code to pair by, only between openPairing and closePairing. It carries the pairing secret.
    private IReadOnlyList<string> pairingRows = [];
    private long pairingDeadline;

    private uint batch;
    private TransferPhase batchPhase;

    /// <summary>Makes the app's host, and starts it once what is already queued on the UI thread has run.</summary>
    private void SetUpDesktop(EventWaitHandle open, bool show)
    {
        desktopSettings = new IntegrationSettings(Path.Combine(pin.Folder, Program.DesktopSettingsFile));
        showPending = show;
        dispatch = new DesktopDispatch(
            Run,
            () => securing,
            (id, error) => app.Send(new AnswerMessage(id, error is null, error)),
            action => ui.Post(_ => action(), null),
            () =>
            {
                if (closeSecurityPending)
                {
                    CloseSecurity();
                }

                Publish();
            });
        app = new AppHost(StartInfo, Hello, ui, new AppHostEvents(
            (id, command) =>
            {
                dispatch.Handle(id, command);
                Publish();
            },
            OnAppReady,
            OnAppDied,
            OnAppGaveUp));

        // Raised under the feed's lock: it only counts the batches.
        feed.Changed += view =>
        {
            if (view.Phase == TransferPhase.Running && batchPhase != TransferPhase.Running)
            {
                batch++;
            }

            batchPhase = view.Phase;
        };
        network.Qr.Spent += _ => PostToUi(ClosePairing);
        HiddenViews.Shared.Changed += OnViews;
        SystemEvents.SessionEnding += OnSessionEnding;
        SystemEvents.SessionEnded += OnSignedOut;
        publishTimer.Tick += (_, _) => Publish();
        publishTimer.Start();
        new Thread(() => WaitForOpen(open)) { IsBackground = true, Name = "edgepad-open" }.Start();
        ui.Post(_ => app.Start(), null);
    }

    private void StopDesktop()
    {
        SystemEvents.SessionEnding -= OnSessionEnding;
        SystemEvents.SessionEnded -= OnSignedOut;
        HiddenViews.Shared.Changed -= OnViews;
        publishTimer.Dispose();
        appReady = false;
        app.Dispose();
        foreach (var file in appFiles)
        {
            file.Dispose();
        }
    }

    // A sign-out can still be cancelled when Windows asks, so only its happening ends the restarts for good.
    private void OnSessionEnding(object sender, SessionEndingEventArgs e) => app.SignOutAsked();

    private void OnSignedOut(object sender, SessionEndedEventArgs e) => app.SignedOut();

    /// <summary>Unpacks the app and says how it is started. Any thread; AppHost calls it one at a time.</summary>
    private ProcessStartInfo StartInfo()
    {
        var elevated = Environment.IsPrivilegedProcess;
        var anchor = AppFiles.Anchor(elevated);
        var folder = Path.Combine("Edgepad", "app", Program.Version);
        var files = AppFiles.Prepare(
            name => typeof(TrayContext).Assembly.GetManifestResourceStream("app/" + name)
                ?? throw new IOException("This build carries no desktop app"),
            [AppExe],
            anchor,
            folder,
            elevated);
        foreach (var file in appFiles)
        {
            file.Dispose();
        }

        appFiles = files;
        AppFiles.Prune(Path.Combine(AppFiles.Root(elevated), "app"), Program.Version);
        var info = new ProcessStartInfo(Path.Combine(anchor, folder, AppExe));
        info.ArgumentList.Add("--engine");
        info.ArgumentList.Add("--tray");
        info.ArgumentList.Add("--data");
        info.ArgumentList.Add(AppFiles.Folder(anchor, Path.Combine("Edgepad", "webview"), elevated));
        return info;
    }

    private static HelloMessage Hello() => new(DesktopMessage.Protocol, Program.Version, Theme.IsRtl, AppStrings());

    private static Dictionary<string, string> AppStrings()
    {
        static string Word(string text) => Mnemonic.Plain(text).Replace("{0}", "{name}", StringComparison.Ordinal);

        return new Dictionary<string, string>
        {
            ["tray.stopViewing"] = Word(Strings.Viewing_StopName),
            ["tray.send"] = Word(Strings.Menu_SendFile),
            ["tray.pair"] = Word(Strings.Pair_Title),
            ["tray.transfers"] = Word(Strings.Menu_Transfers),
            ["tray.update"] = Word(Strings.Menu_UpdateVersion),
            ["tray.update.later"] = Word(Strings.Menu_UpdateLater),
            ["tray.update.skip"] = Word(Strings.Menu_UpdateSkip),
            ["tray.network"] = Word(Strings.Network_Title),
            ["tray.firewall"] = Word(Strings.Menu_Firewall),
            ["tray.bluetooth"] = Word(Strings.Menu_BluetoothSettings),
            ["tray.admin"] = Word(Strings.Menu_RestartAdmin),
            ["tray.clipboardGroup"] = Word(Strings.Menu_Group_Clipboard),
            ["tray.clipboard"] = Word(Strings.Menu_ShareClipboard),
            ["tray.history"] = Word(Strings.Menu_ClipboardHistory),
            ["tray.notifications"] = Word(Strings.Menu_Group_Notifications),
            ["tray.notifyPhone"] = Word(Strings.Menu_ShowPhoneNotifications),
            ["tray.notifyTransfer"] = Word(Strings.Menu_ShowTransferNotifications),
            ["tray.notifyLaptop"] = Word(Strings.Menu_SendLaptopNotifications),
            ["tray.connections"] = Word(Strings.Menu_Group_Connections),
            ["tray.wifiUsb"] = Word(Strings.Menu_Network),
            ["tray.secondPlayer"] = Word(Strings.Menu_SecondPlayer),
            ["tray.check"] = Word(Strings.Menu_CheckUpdatesNow),
            ["tray.settings"] = Word(Strings.Menu_Settings),
            ["tray.quit"] = Word(Strings.Menu_Quit),
            ["tray.open"] = Word(Strings.Tray_Open),
            ["tray.showScreen"] = Word(Strings.Tray_ShowScreen),
            ["tray.useCamera"] = Word(Strings.Tray_UseCamera),
            ["tray.stopCamera"] = Word(Strings.Tray_StopCamera),
        };
    }

    private static string Camel<T>(T value)
        where T : struct, Enum => JsonNamingPolicy.CamelCase.ConvertName(value.ToString());

    private void OnAppReady()
    {
        var snapshot = ReadSnapshot();
        sections.Reset(snapshot);
        mark.Published(snapshot.Screen.Viewer);
        app.Send(new StateMessage(snapshot));
        appReady = true;
        if (showPending)
        {
            showPending = false;
            app.Send(new ShowMessage(null));
        }
    }

    // Nobody may view this screen without a sign and a way to stop it, and the sign went with the app.
    private void OnAppDied()
    {
        appReady = false;
        mark.Died();
        DesktopWindow.CloseShown();
        AskCloseSecurity();
        ClosePairing();
    }

    private void OnAppGaveUp()
    {
        appReady = false;
        mark.Gone();
        if (gaveUpShown)
        {
            return;
        }

        gaveUpShown = true;
        bool quit;
        using (var owner = Front.Owner())
        {
            quit = Ask.Confirm(owner, Strings.App_GaveUp, "Edgepad", MessageBoxIcon.Warning, Strings.App_Quit, Strings.App_KeepRunning);
        }

        gaveUpShown = false;
        if (quit)
        {
            QuitFromMenu();
        }
    }

    // A second launch asks for the window; the app is started again if it was given up on.
    private void WaitForOpen(EventWaitHandle open)
    {
        try
        {
            while (true)
            {
                open.WaitOne();
                PostToUi(() =>
                {
                    showPending = true;
                    app.Start();
                    if (appReady)
                    {
                        showPending = false;
                        app.Send(new ShowMessage(null));
                    }
                });
            }
        }
        catch (ObjectDisposedException)
        {
            // This copy is shutting down.
        }
    }

    /// <summary>Sends the sections that changed since the last time.</summary>
    private void Publish()
    {
        if (!appReady)
        {
            return;
        }

        var snapshot = ReadSnapshot();
        mark.Published(snapshot.Screen.Viewer);
        ApplyMark();
        foreach (var update in sections.Changes(snapshot))
        {
            app.Send(update);
        }
    }

    private DesktopSnapshot ReadSnapshot()
    {
        try
        {
            return BuildSnapshot();
        }
        catch (Exception e)
        {
            // It runs from a timer: what it throws must not end the engine.
            Log.Write($"The state for the app could not be read: {e.GetType().Name}");
            return DesktopSnapshot.Unreadable(Program.Version);
        }
    }

    private DesktopSnapshot BuildSnapshot()
    {
        if (pairingRows.Count > 0 && (!network.Qr.Showing || Environment.TickCount64 >= pairingDeadline))
        {
            ClosePairing();
        }

        var status = shownNow ?? LaptopStatus.Waiting;
        var current = host.CurrentAddress;
        var listening = networkSettings.Load().Enabled;
        var priv = Environment.IsPrivilegedProcess;
        var now = DateTimeOffset.UtcNow;
        var language = desktopSettings.Text("language");
        var theme = Enum.TryParse<DesktopTheme>(desktopSettings.Text("theme"), ignoreCase: true, out var chosen)
            ? chosen
            : DesktopTheme.System;

        // Whole minutes, so that an old entry is not sent again every second.
        ulong Ago(DateTimeOffset when) => (ulong)Math.Max(0, (now - when).TotalSeconds) / 60 * 60;

        return new DesktopSnapshot(
            new DesktopHealth(DesktopHealthStatus.Ready, null),
            new DesktopStatusLine(status.Text, status.IsProblem, status.IsConnected),
            status.IsConnected && current is not null
                ? new DesktopPhone(host.Shown(current), status.Way == PhoneWay.Bluetooth ? DesktopLink.Bluetooth : DesktopLink.Network, null, null, null)
                : null,
            new DesktopAlerts(
                listening ? networkTrouble : null,
                listening && firewallRefused && !allowingNetwork,
                trust.TrustedPhones.Count == 0,
                !priv && inputBlocked,
                !priv,
                announcedDriver,
                offered is { } version && updateReady ? new DesktopUpdate(version.ToString(), Mnemonic.Plain(updateLabel), installing) : null),
            new DesktopScreen(PhoneViewer.Showing(PhoneStream), mark.Viewer, PhoneMediaStatus(PhoneStream)),
            new DesktopCamera(
                PhoneViewer.Showing(CameraStream), PhoneMediaStatus(CameraStream), DesktopFacing.Back, DesktopQuality.Full, null, [], false),
            new DesktopFiles(
                Transfers(),
                [.. recent.All.Select(file => new DesktopFinished(
                    file.Id, file.Name, file.Size, file.Sending ? DesktopDirection.Send : DesktopDirection.Receive, Ago(file.When), file.Failed))],
                false),
            [],
            [.. TrustedPhones().Select(phone => new DesktopDevice(
                phone.Address, phone.Name, phone.Way, phone.Last is { } last ? Ago(last) : null, phone.Address == current))],
            new DesktopSecurity(pin.Level, pin.HasPin, stagedPin is not null, securing),
            new DesktopPairing(
                qrSetting.Enabled,
                network.Port is not null,
                pairingRows,
                pairingRows.Count > 0 ? (uint)Math.Max(0, (pairingDeadline - Environment.TickCount64) / 1000) : null),
            new DesktopSettings(
                Switches(),
                theme,
                language.Length > 0 ? language : Program.SystemLanguage,
                !firewallRefused,
                Program.Version,
                ClipboardHotkeySetting.Display(hotkeySetting.Chord),
                relay.AddressText.Length > 0,
                WindowsNotificationMonitor.Offered));
    }

    private Dictionary<string, bool> Switches() => new()
    {
        [Camel(DesktopSwitch.StartWithWindows)] = RunAtLogin.IsEnabled,
        [Camel(DesktopSwitch.DropCircle)] = dropCircleSetting.Enabled,
        [Camel(DesktopSwitch.ContextMenu)] = sendMenuSetting.Enabled,
        [Camel(DesktopSwitch.WifiUsb)] = networkSettings.Load().Enabled,
        [Camel(DesktopSwitch.ShareClipboard)] = clipboardSetting.Enabled,
        [Camel(DesktopSwitch.PhoneNotifications)] = phoneNotifySetting.Enabled,
        [Camel(DesktopSwitch.TransferNotices)] = transferNotifySetting.Enabled,
        [Camel(DesktopSwitch.LaptopNotifications)] = laptopNotifySetting.Enabled,
        [Camel(DesktopSwitch.SecondPlayer)] = guestSetting.Enabled,
        [Camel(DesktopSwitch.Wake)] = wakeSetting.Enabled,
        [Camel(DesktopSwitch.QrPairing)] = qrSetting.Enabled,
        [Camel(DesktopSwitch.AutoUpdate)] = updateSetting.Enabled,
        [Camel(DesktopSwitch.Developer)] = integrations.Settings.Flag(IntegrationSettings.Developer),
        [Camel(DesktopSwitch.KeepOnTop)] = desktopSettings.Flag("keepOnTop"),
        [Camel(DesktopSwitch.MirrorCamera)] = !desktopSettings.Flag("noMirror"),
    };

    private DesktopTransfer[] Transfers()
    {
        var view = feed.View;
        if (view.Phase == TransferPhase.Idle)
        {
            return [];
        }

        var name = view.Folder.Length > 0 ? view.Folder : view.Several ? Strings.Xfer_Files.Fill(view.Total) : view.Name;
        return
        [
            new DesktopTransfer(
                batch,
                name,
                view.BatchSize > 0 ? view.BatchSize : view.Size,
                view.BatchDone + view.Sent,
                view.Sending ? DesktopDirection.Send : DesktopDirection.Receive,
                view.Paused,
                view.Index,
                view.Total,
                view.Percent,
                view.BytesPerSecond,
                view.Phase == TransferPhase.Finished,
                view.Cancelling,
                queue.FailedItems is { Count: > 0 },
                [.. view.Failed.Select(failed => new DesktopFailedFile(failed.Name, Camel(failed.Why)))]),
        ];
    }

    // The two answers the next step fills in: the message by which the laptop asks the phone to start its picture.
    private static DesktopOutcome StartOnPhone() => new(DesktopError.Unsupported);

    private static DesktopMediaStatus PhoneMediaStatus(byte stream) =>
        PhoneViewer.Showing(stream) ? DesktopMediaStatus.Live : DesktopMediaStatus.Off;

    private DesktopOutcome SetPhoneMedia(byte stream, bool on)
    {
        if (on)
        {
            // Asked for here: a phone its window was closed on may share again.
            PhoneViewer.Lift();
            return host.CurrentAddress is null ? new(DesktopError.NoPhone) : StartOnPhone();
        }

        // Closing the window is how the phone's picture is stopped from here.
        if (PhoneViewer.Showing(stream))
        {
            DesktopWindow.CloseShown();
        }

        return default;
    }

    private DesktopOutcome Dialog(Action show) => new(Dialog: () =>
    {
        using var owner = Front.Owner();
        dialogOwner = owner;
        try
        {
            show();
        }
        finally
        {
            dialogOwner = null;
        }
    });

    // Each command of the contract, row by row. What opens a dialog returns it, so that the answer goes first.
    private DesktopOutcome Run(DesktopCommand command)
    {
        switch (command)
        {
            case DesktopCommand.SetSwitch c:
                return SetSwitch(c.Key, c.On);
            case DesktopCommand.SetTheme c:
                return Saved(desktopSettings.Set("theme", Camel(c.Theme)));
            case DesktopCommand.SetLanguage c:
                return SetLanguage(c.Language);
            case DesktopCommand.Refresh:
                return default;
            case DesktopCommand.Marked c:
                mark.Marked(c.Viewer);
                ApplyMark();
                return default;
            case DesktopCommand.Failed:
                return Dialog(() =>
                {
                    if (Ask.Confirm(dialogOwner, Strings.App_WebViewMissing, "Edgepad", MessageBoxIcon.Warning, Strings.App_Download, Strings.Common_Close))
                    {
                        Open(WebViewUrl, "WebView2");
                    }
                });
            case DesktopCommand.Quit:
                return Dialog(QuitFromMenu);
            case DesktopCommand.CheckUpdates:
                _ = CheckNowAsync();
                return default;
            case DesktopCommand.InstallUpdate:
                return offered is null || !updateReady ? new(DesktopError.NotFound) : Dialog(() => _ = InstallUpdateAsync());
            case DesktopCommand.UpdateLater:
                if (!updateReady)
                {
                    return new(DesktopError.NotFound);
                }

                LaterUpdate();
                return default;
            case DesktopCommand.UpdateSkip:
                if (!updateReady)
                {
                    return new(DesktopError.NotFound);
                }

                SkipUpdate();
                return default;
            case DesktopCommand.RestartAsAdministrator:
                return Environment.IsPrivilegedProcess ? new(DesktopError.Unsupported) : Dialog(RestartAsAdministrator);
            case DesktopCommand.AllowFirewall:
                return Dialog(() => AllowFirewall(ReportFirewall));
            case DesktopCommand.OpenLink c:
                OpenLink(c.What);
                return default;
            case DesktopCommand.StopViewing:
                foreach (var view in HiddenViews.Shared.Live)
                {
                    view.Stop();
                }

                return default;
            case DesktopCommand.SendFiles c:
                if (host.CurrentAddress is null)
                {
                    return new(DesktopError.NoPhone);
                }

                if (c.Paths.Count == 0)
                {
                    return Dialog(PickAndSendFile);
                }

                // Posted: a folder is walked before the first file goes.
                PostToUi(() => SendDropped(c.Paths));
                return default;
            case DesktopCommand.SendFolder:
                return host.CurrentAddress is null ? new(DesktopError.NoPhone) : Dialog(PickAndSendFolder);
            case DesktopCommand.PauseTransfer c:
                if (!IsRunning(c.Id))
                {
                    return new(DesktopError.NotFound);
                }

                if (c.Paused)
                {
                    PauseTransfer(feed.View.Sending);
                }
                else
                {
                    ResumeTransfer(feed.View.Sending);
                }

                return default;
            case DesktopCommand.StopTransfer c:
                if (!IsRunning(c.Id))
                {
                    return new(DesktopError.NotFound);
                }

                StopTransfer(feed.View.Sending);
                return default;
            case DesktopCommand.RetryTransfer:
                if (queue.FailedItems is not { Count: > 0 })
                {
                    return new(DesktopError.NotFound);
                }

                Retry();
                return default;
            case DesktopCommand.ShowTransfers:
                RevealTransfers();
                return default;
            case DesktopCommand.Reveal c:
                if (recent.Target(c.Id) is not { } target)
                {
                    return new(DesktopError.NotFound);
                }

                FolderOpener.Open(target);
                return default;
            case DesktopCommand.Mirror c:
                return SetPhoneMedia(PhoneStream, c.On);
            case DesktopCommand.CameraLive c:
                return SetPhoneMedia(CameraStream, c.On);
            case DesktopCommand.ShowClipboard:
                if (!clipboardSetting.Enabled)
                {
                    return new(DesktopError.Unsupported);
                }

                ShowClipboardPanel(paste: false);
                return default;
            case DesktopCommand.ChangeHotkey:
                return Dialog(ShowHotkeyWindow);
            case DesktopCommand.ChangeRemote:
                return Dialog(ChangeRemote);
            case DesktopCommand.OpenSecurity:
                OpenSecurity();
                return default;
            case DesktopCommand.CloseSecurity:
                AskCloseSecurity();
                return default;
            case DesktopCommand.ChoosePin:
                return Dialog(ChoosePin);
            case DesktopCommand.SaveSecurity c:
                return SaveSecurity(c.Level);
            case DesktopCommand.ForgetDevice c:
                return ForgetDevice(c.Id);
            case DesktopCommand.ForgetAll:
                return Dialog(ConfirmForgetAll);
            case DesktopCommand.ResetSecurity:
                return Dialog(ConfirmReset);
            case DesktopCommand.OpenPairing:
                return OpenPairing();
            case DesktopCommand.ClosePairing:
                ClosePairing();
                return default;
            case DesktopCommand.OpenMacros:
                return Dialog(() => MacroEditor.Show(macros));
            case DesktopCommand.OpenIntegrations:
                ShowIntegrations();
                return default;
            case DesktopCommand.OpenDevelopers:
                ShowDevelopers();
                return default;
            default:
                // What only the app's sample engine does.
                return new(DesktopError.Unsupported);
        }
    }

    private static DesktopOutcome Saved(bool saved) => saved ? default : new(DesktopError.Failed);

    private bool IsRunning(uint id) => id == batch && feed.View.Phase == TransferPhase.Running;

    private DesktopOutcome SetSwitch(DesktopSwitch key, bool on)
    {
        switch (key)
        {
            case DesktopSwitch.StartWithWindows:
                SaveStartWithWindows(on);
                return default;
            case DesktopSwitch.DropCircle:
                SaveDropCircle(on);
                return default;
            case DesktopSwitch.ContextMenu:
                SaveSendMenu(on);
                return default;
            case DesktopSwitch.WifiUsb:
                return allowingNetwork ? new(DesktopError.Busy) : Dialog(() => ToggleNetwork(on));
            case DesktopSwitch.ShareClipboard:
                SaveClipboard(on);
                return default;
            case DesktopSwitch.PhoneNotifications:
                SaveSwitch(phoneNotifySetting, on);
                return default;
            case DesktopSwitch.TransferNotices:
                SaveSwitch(transferNotifySetting, on);
                return default;
            case DesktopSwitch.LaptopNotifications:
                if (!WindowsNotificationMonitor.Offered)
                {
                    return new(DesktopError.Unsupported);
                }

                _ = SaveLaptopNotifyAsync(on);
                return default;
            case DesktopSwitch.SecondPlayer:
                SaveGuest(on);
                return default;
            case DesktopSwitch.Wake:
                return wakeApplying ? new(DesktopError.Busy) : Dialog(() => ToggleWake(on));
            case DesktopSwitch.QrPairing:
                return Dialog(() => SaveQrPairing(on));
            case DesktopSwitch.AutoUpdate:
                SaveCheckUpdates(on);
                return default;
            case DesktopSwitch.Developer:
                integrations.SetDeveloper(on);
                return default;
            case DesktopSwitch.KeepOnTop:
                return Saved(desktopSettings.SetFlag("keepOnTop", on));
            case DesktopSwitch.MirrorCamera:
                return Saved(desktopSettings.SetFlag("noMirror", !on));
            default:
                return new(DesktopError.Invalid);
        }
    }

    private DesktopOutcome SetLanguage(string language)
    {
        if (!Program.UseLanguage(language))
        {
            return new(DesktopError.Invalid);
        }

        var saved = desktopSettings.Set("language", language);
        app.Send(new StringsMessage(Theme.IsRtl, AppStrings()));
        return Saved(saved);
    }

    private void OpenLink(DesktopOpen what)
    {
        switch (what)
        {
            case DesktopOpen.Bluetooth:
                Open("ms-settings:bluetooth", Strings.What_Bluetooth);
                break;
            case DesktopOpen.Docs:
                Open(DocumentationUrl, Strings.What_Documentation);
                break;
            case DesktopOpen.Discord:
                Open(DiscordUrl, Strings.What_Discord);
                break;
            case DesktopOpen.Support:
                Open("mailto:" + SupportEmail, Strings.What_Support);
                break;
            case DesktopOpen.Drivers:
                Open(DriverUrl, Strings.What_DriverPage);
                break;
            case DesktopOpen.Log:
                OpenLog();
                break;
        }
    }

    private void PickAndSendFolder()
    {
        using var dialog = new FolderBrowserDialog();
        if (dialog.ShowDialog() == DialogResult.OK)
        {
            SendDropped([dialog.SelectedPath]);
        }
    }

    /// <summary>A connected phone is a keyboard and could otherwise answer what follows, so it is held off first.</summary>
    private void OpenSecurity()
    {
        closeSecurityPending = false;
        if (securing)
        {
            return;
        }

        securing = true;
        host.HoldOff();
        network.DropPending();
    }

    // The phones stay held off while a security question is still on screen.
    private void AskCloseSecurity()
    {
        if (dispatch.DialogOpen)
        {
            closeSecurityPending = true;
        }
        else
        {
            CloseSecurity();
        }
    }

    private void CloseSecurity()
    {
        closeSecurityPending = false;
        stagedPin = null;
        if (securing)
        {
            host.Resume();
            securing = false;
        }
    }

    private void ChoosePin()
    {
        using var dialog = new PinDialog(Palette.Current);
        if (dialog.ShowDialog(dialogOwner) == DialogResult.OK && securing && !closeSecurityPending)
        {
            stagedPin = dialog.Digits;
        }
    }

    private DesktopOutcome SaveSecurity(int level)
    {
        if (level > 1 && stagedPin is null && !pin.HasPin)
        {
            return new(DesktopError.NeedsPin);
        }

        // The PIN first: SetLevel refuses level 2 or 3 without one.
        if (stagedPin is not null)
        {
            if (!pin.SetPin(stagedPin))
            {
                return new(DesktopError.Failed);
            }

            stagedPin = null;
        }

        return level != pin.Level && !pin.SetLevel(level) ? new(DesktopError.Failed) : default;
    }

    private DesktopOutcome ForgetDevice(string id)
    {
        if (TrustedPhones().FirstOrDefault(phone => phone.Address == id) is not { } found)
        {
            return new(DesktopError.NotFound);
        }

        return Dialog(() =>
        {
            if (Ask.Forget(
                    dialogOwner!,
                    Strings.Security_ForgetOneHeading.Fill(found.Name),
                    Strings.Security_ForgetOneText.Fill(found.Name, found.Way))
                && securing)
            {
                _ = ForgetPhone(dialogOwner!, found);
            }
        });
    }

    private void ConfirmForgetAll()
    {
        var names = string.Join(", ", TrustedPhones().Select(phone => phone.Name));
        if (Ask.Forget(
                dialogOwner!,
                Strings.Security_ForgetAllHeading,
                names.Length > 0 ? Strings.Security_ForgetAllNamed.Fill(names) : Strings.Security_ForgetAllEvery)
            && securing)
        {
            ForgetAllPhones(dialogOwner!);
        }
    }

    private void ConfirmReset()
    {
        if (!Ask.Forget(dialogOwner!, Strings.Security_ResetHeading, Strings.Security_ResetText) || !securing)
        {
            return;
        }

        // Trust first, and the PIN only once the phones are gone: a PIN deleted while they stay trusted would start
        // the next run at level 1, where a stolen trusted phone gets in with nothing to answer. The phone is hung up
        // on either way, so a half-done reset leaves none connected.
        var forgotten = trust.Forget();

        // Every way of forgetting phones forgets the network pairings too, whatever became of the trust file: a
        // paired phone would otherwise resume its link and meet only the trust question.
        ForgetPairedLinks(dialogOwner!);

        var pinGone = forgotten && pin.Reset();
        HangUpForgotten();
        if (!forgotten)
        {
            Ask.Message(dialogOwner, Strings.Error_ResetTrust.Fill(trust.FilePath), Strings.Security_Title, MessageBoxIcon.Error);
        }
        else if (!pinGone)
        {
            Ask.Message(dialogOwner, Strings.Error_ResetPin.Fill(pin.Folder), Strings.Security_Title, MessageBoxIcon.Error);
        }

        closeSecurityPending = true;
    }

    private DesktopOutcome OpenPairing()
    {
        if (pairingRows.Count > 0 && network.Qr.Showing)
        {
            return default;
        }

        if (!qrSetting.Enabled || network.Port is null || network.NewQrText() is not { } text)
        {
            return new(DesktopError.Unsupported);
        }

        pairingRows = [.. QrMatrix.Of(text).Select(row => string.Concat(row.Select(dark => dark ? '1' : '0')))];
        pairingDeadline = Environment.TickCount64 + (long)QrPairing.Lifetime.TotalMilliseconds;
        return default;
    }

    private void ClosePairing()
    {
        pairingRows = [];
        network.Qr.Withdraw();
    }
}
